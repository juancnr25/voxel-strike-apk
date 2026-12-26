package pe.juancnr.ytdownloader

import android.content.Context
import android.os.Environment
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class FaseMotor { PREPARANDO, ACTUALIZANDO, LISTO, FALLA }

data class EstadoMotor(val fase: FaseMotor = FaseMotor.PREPARANDO, val version: String = "", val aviso: String = "")

/** Error con un texto claro para la pantalla y el detalle técnico aparte. */
class FalloDescarga(val claro: String, val detalle: String) : Exception(claro)
class Detenida : Exception()

/**
 * Envoltorio de yt-dlp: Python + yt-dlp + ffmpeg (youtubedl-android) y QuickJS, que resuelve
 * los desafíos JavaScript de YouTube. Sin ese motor JS, YouTube responde 403.
 */
object Motor {
    private val _e = MutableStateFlow(EstadoMotor())
    val estado: StateFlow<EstadoMotor> = _e
    private val listo = CompletableDeferred<Unit>()

    private lateinit var binDir: File
    private lateinit var cacheDir: File
    private lateinit var app: Context

    // Clientes de YouTube que se prueban en orden cuando aparece un bloqueo
    private val CLIENTES = listOf("", "visionos,web_embedded,mweb", "android_vr,web_safari", "tv,ios")

    val carpeta: File
        get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "YT_DOWNLOADER")

    fun archivoCookies(ctx: Context) = File(ctx.filesDir, "cookies.txt")

    /** Archivos a medio bajar: una carpeta por tarea, para poder pausar y reanudar. */
    fun temporal(id: String) = File(File(carpeta, "tmp"), id)
    private fun terminados(id: String) = File(temporal(id), "listo")

    suspend fun preparar(ctx: Context, alcance: CoroutineScope) {
        app = ctx.applicationContext
        binDir = File(ctx.applicationInfo.nativeLibraryDir)
        cacheDir = File(ctx.cacheDir, "yt-dlp").apply { mkdirs() }
        try {
            YoutubeDL.getInstance().init(app)
            FFmpeg.getInstance().init(app)
        } catch (e: Exception) {
            Registro.anotar("El motor no arrancó: ${e.message}")
            _e.value = EstadoMotor(FaseMotor.FALLA, "", e.message ?: "")
            listo.completeExceptionally(FalloDescarga("El motor no arrancó. Reinstala la app.", e.message ?: ""))
            return
        }
        val semana = 7L * 24 * 3600 * 1000
        if (Ajustes.motorVersion.isBlank()) Ajustes.motorVersion = YoutubeDL.getInstance().version(app) ?: preguntarVersion()
        if (System.currentTimeMillis() - Ajustes.motorRevisado > semana) {
            _e.value = EstadoMotor(FaseMotor.ACTUALIZANDO, Ajustes.motorVersion)
            val trabajo = alcance.async { runCatching { instalarUltima() } }
            // Con internet lento no se bloquea la app: sigue con la versión que ya tiene
            val r = withTimeoutOrNull(45_000) { trabajo.await() }
            if (r?.isSuccess != true) Registro.anotar("Revisión del motor: ${r?.exceptionOrNull() ?: "sin respuesta en 45 s"}")
        }
        _e.value = EstadoMotor(FaseMotor.LISTO, Ajustes.motorVersion)
        Registro.anotar("yt-dlp ${_e.value.version}, QuickJS ${qjs().exists()}, ffmpeg ${File(binDir, "libffmpeg.so").exists()}")
        listo.complete(Unit)
    }

    suspend fun esperar() = listo.await()

    private fun qjs() = File(binDir, "libqjs.so")

    private fun preguntarVersion(): String = runCatching {
        YoutubeDL.getInstance().execute(YoutubeDLRequest(emptyList<String>()).addOption("--version"), null, false, null).out.trim().lines().last()
    }.getOrDefault("incluida")

    /**
     * Instala la última versión de yt-dlp si es distinta de la que hay. Pregunta por la página de
     * publicaciones y no por la API de GitHub, que corta a quienes comparten IP con otros usuarios.
     */
    private fun instalarUltima() {
        val repo = if (Ajustes.actual.nightly) "yt-dlp/yt-dlp-nightly-builds" else "yt-dlp/yt-dlp"
        val c = URL("https://github.com/$repo/releases/latest").openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false; c.connectTimeout = 10_000; c.readTimeout = 15_000
        val version = try { c.getHeaderField("Location").orEmpty().substringAfter("/tag/", "") } finally { c.disconnect() }
        if (version.isBlank()) throw java.io.IOException("GitHub no informó la última versión")
        if (version != Ajustes.motorVersion) {
            val dir = File(File(app.noBackupFilesDir, YoutubeDL.baseName), YoutubeDL.ytdlpDirName).apply { mkdirs() }
            val nuevo = File(dir, "yt-dlp.nuevo")
            val d = URL("https://github.com/$repo/releases/download/$version/yt-dlp").openConnection() as HttpURLConnection
            d.connectTimeout = 10_000; d.readTimeout = 20_000
            try {
                val total = d.contentLengthLong
                d.inputStream.use { e -> nuevo.outputStream().use { e.copyTo(it) } }
                if (nuevo.length() < 1_000_000 || (total > 0 && nuevo.length() != total)) throw java.io.IOException("la descarga del motor llegó incompleta")
                if (!nuevo.renameTo(File(dir, "yt-dlp"))) throw java.io.IOException("no se pudo instalar el motor")
            } finally { d.disconnect(); nuevo.delete() }
            Registro.anotar("Motor: ${Ajustes.motorVersion} → $version")
            Ajustes.motorVersion = version
        }
        Ajustes.motorRevisado = System.currentTimeMillis()
    }

    /** Devuelve el texto que se muestra al terminar. Bloquea: llamar desde un hilo de fondo. */
    fun actualizar(): String {
        val antes = Ajustes.motorVersion
        _e.value = _e.value.copy(fase = FaseMotor.ACTUALIZANDO)
        return try {
            instalarUltima()
            val v = Ajustes.motorVersion
            _e.value = EstadoMotor(FaseMotor.LISTO, v)
            if (v == antes) "El motor ya estaba al día" else "Motor actualizado a $v"
        } catch (e: Exception) {
            _e.value = _e.value.copy(fase = FaseMotor.LISTO)
            Registro.anotar("Actualizar motor: $e")
            "No se pudo actualizar. Revisa tu conexión."
        }
    }

    /** Días desde que salió la versión instalada; los sitios cambian y un motor viejo deja de entenderlos. */
    private fun edadDias(): Long = runCatching {
        val (a, m, d) = Ajustes.motorVersion.split('.').map { it.toInt() }
        java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.of(a, m, d), java.time.LocalDate.now())
    }.getOrDefault(0)

    /** Qué componentes ve yt-dlp de verdad: sirve para saber si puede con los desafíos de YouTube. */
    fun diagnostico() {
        val out = try {
            YoutubeDL.getInstance().execute(base("").addOption("-v"), "diagnostico", false, null).out
        } catch (e: Exception) { e.message.orEmpty() }
        out.lines().filter { l -> listOf("yt-dlp version", "exe versions", "JS runtimes", "Optional libraries", "Plugin").any { it in l } }
            .forEach { Registro.anotar(it.removePrefix("[debug] ")) }
    }

    fun matar(proceso: String) = YoutubeDL.getInstance().destroyProcessById(proceso)

    private fun base(url: String): YoutubeDLRequest {
        val r = YoutubeDLRequest(url)
            .addOption("--no-mtime")
            .addOption("--socket-timeout", 20)
            .addOption("--cache-dir", cacheDir.absolutePath)
            .addOption("--remote-components", "ejs:github")
        if (qjs().exists()) r.addOption("--js-runtimes", "quickjs:${qjs().absolutePath}")
        val c = archivoCookies(app)
        if (c.exists()) {
            // yt-dlp reescribe el archivo de cookies: trabaja sobre una copia
            val copia = File(cacheDir, "cookies-${Thread.currentThread().id}.txt")
            runCatching { c.copyTo(copia, overwrite = true); r.addOption("--cookies", copia.absolutePath) }
        }
        return r
    }

    fun esYouTube(url: String) = Regex("""(^|[/.])(youtube\.com|youtu\.be|youtube-nocookie\.com)/""").containsMatchIn(url)

    // ───────────────────────── Análisis del link ─────────────────────────

    /** Devuelve [InfoVideo] o [InfoLista]. [comoLista] abre la lista completa de un video que pertenece a una. */
    fun analizar(url: String, proceso: String, comoLista: Boolean = false): Any {
        var ultimo: FalloDescarga? = null
        for (clientes in if (esYouTube(url)) CLIENTES else listOf("")) {
            val r = base(url).addOption("-J").addOption("--flat-playlist").addOption("--playlist-end", 200)
                .addOption(if (comoLista) "--yes-playlist" else "--no-playlist")
            if (clientes.isNotEmpty()) r.addOption("--extractor-args", "youtube:player_client=$clientes")
            try {
                val out = YoutubeDL.getInstance().execute(r, proceso, false, null).out
                val o = JSONObject(out.substring(out.indexOf('{')))
                return if (o.optString("_type") == "playlist") leerLista(url, o) else leerVideo(url, o)
            } catch (e: YoutubeDL.CanceledException) {
                throw Detenida()
            } catch (e: InterruptedException) {
                throw Detenida()
            } catch (e: YoutubeDLException) {
                val d = lineaError(e.message)
                Registro.anotar("Leer ${hostDe(url)}${if (clientes.isEmpty()) "" else " [$clientes]"}: $d")
                ultimo = FalloDescarga(traducir(d, url), d)
                if (!esBloqueo(d)) break
            } catch (e: org.json.JSONException) {
                ultimo = FalloDescarga("El sitio respondió algo que la app no entiende.", e.message ?: "")
                break
            }
        }
        throw ultimo ?: FalloDescarga("No se pudo leer el link.", "")
    }

    private fun JSONObject.texto(k: String) = if (isNull(k)) "" else optString(k)

    private fun leerLista(url: String, o: JSONObject): Any {
        val e = o.optJSONArray("entries") ?: JSONArray()
        val entradas = (0 until e.length()).mapNotNull { i ->
            val x = e.optJSONObject(i) ?: return@mapNotNull null
            val u = x.texto("url").ifBlank { x.texto("webpage_url") }
            if (!u.startsWith("http")) return@mapNotNull null
            EntradaLista(u, x.texto("title").ifBlank { hostDe(u) }, x.texto("channel").ifBlank { x.texto("uploader") },
                miniaturaDe(x, 480), x.optDouble("duration", 0.0).let { if (it.isNaN()) 0 else it.toInt() })
        }
        // Publicaciones con un solo video llegan como lista de uno, ya con sus formatos
        if (e.length() == 1 && e.optJSONObject(0)?.has("formats") == true) return leerVideo(url, e.getJSONObject(0))
        if (entradas.isEmpty()) throw FalloDescarga("Esa publicación no tiene videos.", "playlist sin entradas")
        return InfoLista(url, o.texto("title").ifBlank { "Lista" }, o.texto("channel").ifBlank { o.texto("uploader") }, entradas)
    }

    private fun miniaturaDe(o: JSONObject, ancho: Int): String {
        val t = o.optJSONArray("thumbnails")
        if (t != null && t.length() > 0) {
            val l = (0 until t.length()).mapNotNull { t.optJSONObject(it) }.filter { it.texto("url").startsWith("http") }
            l.filter { it.optInt("width") >= ancho }.minByOrNull { it.optInt("width") }?.let { return it.texto("url") }
            l.maxByOrNull { it.optInt("width") }?.let { if (it.optInt("width") > 0) return it.texto("url") }
        }
        return o.texto("thumbnail").ifBlank { t?.optJSONObject(t.length() - 1)?.texto("url").orEmpty() }
    }

    /** Mismo orden que usa la descarga (-S vcodec:h264): H.264 primero, luego los que exigen más al equipo. */
    private fun ordenCodec(v: String) = when {
        Regex("^(avc|h264|x264)").containsMatchIn(v) -> 0
        Regex("^(hev|hvc|h265|x265)").containsMatchIn(v) -> 1
        Regex("^vp0?9\\.0?2").containsMatchIn(v) -> 3
        Regex("^vp0?9").containsMatchIn(v) -> 2
        Regex("^av0?1").containsMatchIn(v) -> 4
        else -> 1
    }

    private fun leerVideo(url: String, o: JSONObject): InfoVideo {
        val dur = o.optDouble("duration", 0.0).let { if (it.isNaN()) 0 else it.toInt() }
        val arr = o.optJSONArray("formats") ?: JSONArray().put(o)
        val fs = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filter { it.texto("ext") != "mhtml" && !(it.texto("vcodec") == "none" && it.texto("acodec") == "none") }

        fun peso(f: JSONObject): Long {
            val b = f.optLong("filesize", 0).takeIf { it > 0 } ?: f.optDouble("filesize_approx", 0.0).let { if (it.isNaN()) 0L else it.toLong() }
            if (b > 0) return b
            val tbr = f.optDouble("tbr", 0.0)
            return if (tbr.isNaN() || dur == 0) 0 else (tbr * 125 * dur).toLong()
        }

        val audios = fs.filter { it.texto("vcodec") == "none" }
        val videos = fs.filter { it.texto("vcodec") != "none" }

        // Pistas de audio (original y doblajes)
        val porIdioma = audios.filter { it.texto("language").isNotBlank() }.groupBy { it.texto("language") }
        val prefMax = porIdioma.values.flatten().maxOfOrNull { it.optInt("language_preference", -1) } ?: -1
        val idiomas = if (porIdioma.size < 2) emptyList() else porIdioma.map { (c, l) ->
            IdiomaAudio(c, nombreIdioma(c), l.any { it.optInt("language_preference", -1) == prefMax })
        }.sortedWith(compareByDescending<IdiomaAudio> { it.original }.thenByDescending { it.codigo.startsWith("es") }.thenBy { it.nombre })

        val mejorAudio = audios.filter { porIdioma.size < 2 || it.optInt("language_preference", -1) == prefMax }
            .sortedWith(compareByDescending<JSONObject> { it.texto("acodec").startsWith("mp4a") }.thenByDescending { it.optDouble("tbr", 0.0) })
            .firstOrNull()
        val bytesAudio = mejorAudio?.let(::peso) ?: (dur * 16_000L)

        // Calidades que existen de verdad, con su peso (video + audio)
        val calidades = videos.mapNotNull { f ->
            val w = f.optInt("width"); val h = f.optInt("height")
            val res = listOf(w, h).filter { it > 0 }.minOrNull() ?: 0
            // YouTube llama "1080p" a un video de cine de 1920x804: se respeta su nombre
            val nota = Regex("^(\\d{3,4})p").find(f.texto("format_note"))?.groupValues?.get(1)?.toIntOrNull()
            Triple(nota ?: resComercial(res), res, f)
        }.groupBy { it.first }.map { (nominal, l) ->
            val f = l.sortedWith(compareBy<Triple<Int, Int, JSONObject>> { ordenCodec(it.third.texto("vcodec")) }
                .thenByDescending { it.third.optDouble("fps", 0.0).let { x -> if (x.isNaN()) 0.0 else x } }
                .thenByDescending { it.third.optDouble("tbr", 0.0).let { x -> if (x.isNaN()) 0.0 else x } }).first()
            val soloVideo = f.third.texto("acodec") == "none"
            val b = peso(f.third)
            Calidad(l.maxOf { it.second }, if (nominal > 0) "${nominal}p" else "Original", if (b == 0L) 0 else b + if (soloVideo) bytesAudio else 0)
        }.sortedByDescending { it.res }.let { c -> c.filter { it.res >= 240 }.ifEmpty { c } }

        // Subtítulos en español: primero los escritos por el autor, luego los automáticos
        fun claveEs(k: String): String? {
            val s = o.optJSONObject(k) ?: return null
            val claves = s.keys().asSequence().toList()
            return listOf("es-419", "es-MX", "es-US", "es", "es-ES", "es-orig").firstOrNull { it in claves }
                ?: claves.firstOrNull { it.startsWith("es-") || it.startsWith("es_") }
        }
        val subs = claveEs("subtitles"); val auto = if (subs == null) claveEs("automatic_captions") else null

        return InfoVideo(
            url = o.texto("webpage_url").ifBlank { url },
            titulo = tituloLimpio(o.texto("title")).ifBlank { hostDe(url) },
            autor = o.texto("channel").ifBlank { o.texto("uploader") },
            sitio = nombreSitio(o.texto("extractor_key"), url),
            miniatura = miniaturaDe(o, 1000),
            duracion = dur,
            calidades = calidades,
            bytesAudio = bytesAudio,
            idiomas = idiomas,
            subtitulos = subs ?: auto ?: "",
            subtitulosAuto = subs == null && auto != null,
            tieneVideo = videos.isNotEmpty(),
            urlLista = if (esYouTube(url) && Regex("[?&]list=").containsMatchIn(url)) url else "",
        )
    }

    private fun nombreSitio(clave: String, url: String) = when {
        clave == "Generic" || clave.isBlank() -> hostDe(url)
        clave.startsWith("Youtube") -> "YouTube"
        clave.startsWith("TikTok") -> "TikTok"
        clave.startsWith("Twitter") -> "X"
        clave.startsWith("ArchiveOrg", true) -> "archive.org"
        else -> clave
    }

    // ───────────────────────── Descarga ─────────────────────────

    private fun construir(t: Tarea, clientes: String): YoutubeDLRequest {
        carpeta.mkdirs()
        val tmp = temporal(t.id).apply { mkdirs() }
        // La galería ignora lo que está a medio bajar
        runCatching { File(tmp.parentFile, ".nomedia").createNewFile() }

        val sufijo = buildString {
            if (t.tipo == Tipo.VIDEO && t.etiqueta.isNotBlank()) append(" [${t.etiqueta}]")
            if (t.esFragmento) append(" [${tiempoVisible(t.desde)} a ${tiempoVisible(t.hasta)}]".replace(':', '.'))
        }
        val r = base(t.url)
            // Termina en una carpeta propia: así yt-dlp no confunde este video con otro del mismo título
            .addOption("-P", "home:${terminados(t.id).absolutePath}")
            .addOption("-P", "temp:${tmp.absolutePath}")
            .addOption("-o", "%(title).120B$sufijo.%(ext)s")
            .addOption("--windows-filenames")
            .addOption("--no-playlist")
            .addOption("--playlist-items", "1")
            .addOption("--ignore-errors")
            .addOption("--newline")
            .addOption("--no-quiet")
            .addOption("--progress")
            .addOption("--progress-delta", "0.4")
            .addOption("--progress-template", "download:[jc]%(progress.status)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s|%(info.format_id)s")
            .addOption("--print", "after_move:[archivo]%(filepath)s")
            .addOption("--retries", 20)
            .addOption("--fragment-retries", 20)
            .addOption("--retry-sleep", "linear=1:10:2")
            .addOption("--concurrent-fragments", 4)
            .addOption("--embed-metadata")
            .addCommands(listOf("--replace-in-metadata", "title", CUENTAS_FACEBOOK, ""))

        val idioma = t.idiomaAudio
        val ba = if (idioma.isNotBlank()) "ba[language=$idioma]/ba" else "ba"
        if (t.tipo == Tipo.AUDIO) {
            r.addOption("-f", "$ba/b")
                .addOption("-S", if (t.contenedor == "opus") "acodec:opus" else "acodec:aac")
                .addOption("-x")
                .addOption("--audio-format", t.contenedor)
                .addOption("--audio-quality", "0")
                .addOption("--embed-thumbnail")
                .addOption("--convert-thumbnails", "jpg")
        } else {
            val f = if (idioma.isNotBlank()) "bv*+ba[language=$idioma]/bv*+ba/b" else "bv*+ba/b"
            val codec = if (t.contenedor == "webm") "vcodec:vp9,acodec:opus" else "vcodec:h264,fps,acodec:aac"
            r.addOption("-f", f)
                .addOption("-S", if (t.res > 0) "res:${t.res},$codec" else "res,$codec")
                .addOption("--merge-output-format", when (t.contenedor) { "webm" -> "webm/mkv"; else -> t.contenedor })
                // Cambia solo el envase, sin volver a codificar
                .addOption("--remux-video", "flv>mp4/ts>mp4/m4v>mp4/3gp>mp4")
            if (t.subtitulos.isNotBlank()) {
                if (t.subtitulosAuto) r.addOption("--write-auto-subs")
                r.addOption("--embed-subs").addOption("--sub-langs", t.subtitulos).addOption("--convert-subs", "srt")
            }
        }
        if (t.esFragmento) r.addOption("--download-sections", "*${t.desde}-${t.hasta}")
        if (t.sinPatrocinios && esYouTube(t.url)) r.addOption("--sponsorblock-remove", "sponsor,selfpromo,interaction")
        if (clientes.isNotEmpty()) r.addOption("--extractor-args", "youtube:player_client=$clientes")
        return r
    }

    /**
     * Baja la tarea y devuelve el archivo final. Lanza [Detenida] si se pausó o canceló,
     * o [FalloDescarga] con el motivo. Bloquea el hilo.
     */
    fun descargar(t: Tarea, detener: () -> Boolean, alAvanzar: (Avance) -> Unit): File {
        var ultimo: FalloDescarga? = null
        for ((i, clientes) in (if (esYouTube(t.url)) CLIENTES else listOf("")).withIndex()) {
            if (detener()) throw Detenida()
            if (i > 0) Registro.anotar("Reintento con otros clientes de YouTube: $clientes")
            val lector = LectorAvance(t, alAvanzar)
            try {
                YoutubeDL.getInstance().execute(construir(t, clientes), t.id, false) { _, _, linea ->
                    if (detener()) matar(t.id) else lector.linea(linea)
                }
                val f = lector.archivo?.let(::File)?.takeIf { it.exists() }
                    ?: throw FalloDescarga("La descarga terminó, pero el archivo no aparece.", lector.ultimas.joinToString("\n"))
                val final = Cola.publicar(t.id, f)
                temporal(t.id).deleteRecursively()
                return final
            } catch (e: YoutubeDL.CanceledException) {
                throw Detenida()
            } catch (e: InterruptedException) {
                throw Detenida()
            } catch (e: YoutubeDLException) {
                if (detener()) throw Detenida()
                val d = lineaError(e.message)
                Registro.anotar("${t.sitio.ifBlank { hostDe(t.url) }}: $d")
                ultimo = FalloDescarga(traducir(d, t.url), d)
                if (!esBloqueo(d)) break
            }
        }
        throw ultimo ?: FalloDescarga("No se pudo descargar.", "")
    }

    // ───────────────────────── Errores ─────────────────────────

    fun esBloqueo(m: String): Boolean {
        val s = m.lowercase()
        return listOf("403", "forbidden", "po token", "requested format is not available", "not a bot",
            "unable to download video data", "n challenge", "page needs to be reloaded").any { it in s }
    }

    private fun lineaError(m: String?): String {
        val l = (m ?: "").lines().map { it.trim() }.filter { it.isNotEmpty() }
        return (l.lastOrNull { it.startsWith("ERROR") }?.removePrefix("ERROR:") ?: l.lastOrNull() ?: "error sin detalle").trim().take(500)
    }

    /** Qué pasó y qué hacer, en vez del mensaje en inglés de yt-dlp. */
    private fun traducir(d: String, url: String): String {
        val s = d.lowercase()
        fun hay(vararg k: String) = k.any { it in s }
        return when {
            hay("getaddrinfo", "resolve host", "no address associated", "name resolution", "network is unreachable", "timed out", "connection reset", "connection refused") ->
                "No hay conexión con ${hostDe(url).ifBlank { "el sitio" }}. Revisa tu internet y reintenta."
            hay("no space left") -> "No queda espacio en el celular. Libera espacio y reintenta."
            hay("not a bot") -> "YouTube pide comprobar que no eres un robot. Reintenta en unos minutos o carga tus cookies en Ajustes."
            hay("private video", "members-only", "login", "log in", "sign in", "cookies", "age-restricted", "registered users") ->
                "Ese contenido pide iniciar sesión. Carga tus cookies en Ajustes y reintenta."
            edadDias() > 45 && !hay("404", "removed", "geo") -> "El sitio cambió y tu motor es antiguo (${Ajustes.motorVersion}). Actualízalo en Ajustes y reintenta."
            hay("unsupported url") -> "La app no reconoce un video en ese link."
            hay("no video formats", "there is no video", "no video could be found", "no media found") -> "Esa publicación no tiene video."
            hay("premieres in", "will begin in", "live event") -> "Ese video todavía no empieza."
            hay("not available in your country", "geo") -> "El video está bloqueado en tu país."
            hay("video unavailable", "has been removed", "404", "not available", "does not exist") -> "El video ya no está disponible."
            esBloqueo(d) -> "${if (esYouTube(url)) "YouTube" else "El sitio"} rechazó la descarga. Actualiza el motor en Ajustes y reintenta."
            hay("ffmpeg", "postprocessing", "conversion failed") -> "El video bajó, pero falló al unirlo. Prueba con otra calidad."
            else -> "El motor no pudo con ese link. Actualízalo en Ajustes o prueba con otro."
        }
    }
}

data class Avance(val progreso: Float, val bajados: Long, val total: Long, val velocidad: Long, val faltan: Int, val paso: String)

/** Convierte la salida de yt-dlp en un solo avance de 0 a 1, aunque video y audio bajen por separado. */
class LectorAvance(private val t: Tarea, private val avisar: (Avance) -> Unit) {
    var archivo: String? = null; private set
    val ultimas = ArrayDeque<String>()
    private var partes = 1
    private var parte = 0
    private var previos = 0L
    private var maximo = 0f
    private var totalParte = 0L

    fun linea(l: String) {
        when {
            l.startsWith("[jc]") -> avance(l.removePrefix("[jc]").split('|'))
            l.startsWith("[archivo]") -> archivo = l.removePrefix("[archivo]").trim()
            else -> {
                if (l.isNotBlank()) { ultimas.addLast(l); if (ultimas.size > 12) ultimas.removeFirst() }
                Regex("""Downloading \d+ format\(s\): (\S+)""").find(l)?.let { partes = it.groupValues[1].split('+').size }
                val paso = when {
                    l.startsWith("[Merger]") -> "Uniendo audio y video"
                    l.startsWith("[ExtractAudio]") -> "Convirtiendo a ${t.contenedor.uppercase()}"
                    l.startsWith("[EmbedSubtitle]") -> "Agregando subtítulos"
                    l.startsWith("[ModifyChapters]") -> "Quitando patrocinios"
                    l.startsWith("[download] Destination") && t.esFragmento -> "Cortando el fragmento"
                    else -> null
                }
                if (paso != null) avisar(Avance(maximo, previos, 0, 0, -1, paso))
            }
        }
    }

    private fun avance(c: List<String>) {
        // Los subtítulos también reportan avance, pero no tienen formato: no cuentan
        if (c.getOrNull(6).let { it == null || it == "NA" }) return
        fun n(i: Int) = c.getOrNull(i)?.toDoubleOrNull()?.toLong() ?: 0L
        val bajados = n(1)
        val total = n(2).takeIf { it > 0 } ?: n(3)
        if (total > 0) totalParte = total
        // Con el peso estimado del análisis se reparte bien; si no se sabe, el video vale 92 % y el audio 8 %
        val real = if (totalParte > 0) (bajados.toFloat() / totalParte).coerceIn(0f, 1f) else 0f
        val p = when {
            partes <= 1 -> real
            t.bytes > 0 -> ((previos + bajados).toFloat() / maxOf(t.bytes, previos + totalParte)).coerceIn(0f, .995f)
            parte == 0 -> real * .92f
            else -> .92f + real * .08f
        }
        maximo = maxOf(maximo, p)
        avisar(Avance(maximo, previos + bajados, maxOf(t.bytes, previos + totalParte), n(4), c.getOrNull(5)?.toDoubleOrNull()?.toInt() ?: -1, ""))
        if (c[0] == "finished") { parte++; previos += maxOf(bajados, totalParte); totalParte = 0 }
    }
}
