package pe.juancnr.ytdownloader

import android.content.Context
import android.os.Environment
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/** Opciones elegidas en pantalla para una descarga. */
data class Pedido(val url: String, val calidad: String, val formato: String)

sealed class Resultado {
    data class Ok(val archivo: String?) : Resultado()
    data class Fallo(val mensaje: String) : Resultado()
    data object Cancelado : Resultado()
}

/**
 * Envoltorio de yt-dlp para Android:
 *  - Python 3.12 + yt-dlp + ffmpeg vienen de youtubedl-android.
 *  - QuickJS (libqjs.so) resuelve los desafíos JavaScript de YouTube.
 *    Sin un motor JS, YouTube responde 403 (el mismo problema del .exe v3.0).
 */
object Motor {
    val CALIDADES = listOf("1080p", "720p", "480p", "360p")
    val FORMATOS = listOf("mp4", "mkv", "webm", "mp3 (audio)")

    // Clientes de YouTube que se prueban en orden cuando aparece un 403
    private val INTENTOS = listOf(
        "por defecto" to null,
        "visionos + web_embedded + mweb" to "visionos,web_embedded,mweb",
        "android" to "android",
        "tv + web_safari" to "tv,web_safari",
    )

    private var procesoActual: String? = null
    @Volatile private var cancelado = false

    lateinit var binDir: File
        private set
    lateinit var cacheDir: File
        private set

    val carpetaDestino: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "YT_DOWNLOADER"
        )

    val qjs: File get() = File(binDir, "libqjs.so")
    val ffmpeg: File get() = File(binDir, "libffmpeg.so")

    /** Descomprime Python/ffmpeg (solo la primera vez) y detecta componentes. */
    fun iniciar(ctx: Context) {
        binDir = File(ctx.applicationInfo.nativeLibraryDir)
        cacheDir = File(ctx.cacheDir, "yt-dlp").apply { mkdirs() }
        YoutubeDL.getInstance().init(ctx)
        FFmpeg.getInstance().init(ctx)
    }

    fun version(ctx: Context): String {
        YoutubeDL.getInstance().version(ctx)?.let { return it }
        return try {
            val r = YoutubeDLRequest(emptyList<String>()).addOption("--version")
            YoutubeDL.getInstance().execute(r, null, false, null).out.trim().lines().lastOrNull() ?: "?"
        } catch (e: Exception) {
            "?"
        }
    }

    fun actualizar(ctx: Context, nightly: Boolean): YoutubeDL.UpdateStatus? {
        val canal = if (nightly) YoutubeDL.UpdateChannel.NIGHTLY else YoutubeDL.UpdateChannel.STABLE
        return YoutubeDL.getInstance().updateYoutubeDL(ctx, canal)
    }

    fun cancelar() {
        cancelado = true
        procesoActual?.let { YoutubeDL.getInstance().destroyProcessById(it) }
    }

    fun esBloqueo(msg: String?): Boolean {
        val m = (msg ?: "").lowercase()
        return listOf(
            "403", "forbidden", "po token", "requested format is not available",
            "sign in to confirm", "unable to download video data"
        ).any { it in m }
    }

    private fun limpiar(msg: String?): String =
        (msg ?: "Error desconocido").lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .lastOrNull { it.startsWith("ERROR") }?.removePrefix("ERROR:")?.trim()
            ?: (msg ?: "Error desconocido").trim().take(400)

    private fun construir(p: Pedido, clientes: String?): YoutubeDLRequest {
        val h = p.calidad.removeSuffix("p").toIntOrNull() ?: 720
        val destino = carpetaDestino.apply { mkdirs() }
        val r = YoutubeDLRequest(p.url)
            .addOption("-o", "${destino.absolutePath}/%(title)s.%(ext)s")
            .addOption("--no-playlist")
            .addOption("--no-mtime")
            .addOption("--windows-filenames")
            .addOption("--trim-filenames", 150)
            .addOption("--newline")
            .addOption("--no-quiet")
            .addOption("--progress")
            .addOption("--print", "after_move:filepath")
            .addOption("--retries", 10)
            .addOption("--fragment-retries", 10)
            .addOption("--cache-dir", cacheDir.absolutePath)
            .addOption("--js-runtimes", "quickjs:${qjs.absolutePath}")
            .addOption("--remote-components", "ejs:github")
            .addOption("--ffmpeg-location", ffmpeg.absolutePath)

        when (p.formato) {
            "mp3 (audio)" -> r.addOption("-f", "ba/b")
                .addOption("-x")
                .addOption("--audio-format", "mp3")
                .addOption("--audio-quality", "0")
                .addOption("--embed-metadata")
            "mp4" -> r.addOption(
                "-f",
                // avc1 + m4a: se reproduce en la galería de MIUI/HyperOS sin recodificar
                "bv*[height<=$h][ext=mp4][vcodec^=avc1]+ba[ext=m4a]/" +
                    "bv*[height<=$h][ext=mp4]+ba[ext=m4a]/" +
                    "bv*[height<=$h]+ba/b[height<=$h]/b"
            ).addOption("--merge-output-format", "mp4/mkv")
            "webm" -> r.addOption(
                "-f",
                "bv*[height<=$h][ext=webm]+ba[ext=webm]/bv*[height<=$h]+ba/b[height<=$h]/b"
            ).addOption("--merge-output-format", "webm/mkv")
            else -> r.addOption("-f", "bv*[height<=$h]+ba/b[height<=$h]/b")
                .addOption("--merge-output-format", "mkv")
        }
        if (clientes != null) r.addOption("--extractor-args", "youtube:player_client=$clientes")
        return r
    }

    /**
     * Descarga con reintentos. [alProgreso] recibe (porcentaje, eta en segundos, línea).
     * Bloquea el hilo: llamar desde un hilo de fondo.
     */
    fun descargar(
        p: Pedido,
        alProgreso: (Float, Long, String) -> Unit,
        alLog: (String) -> Unit,
    ): Resultado {
        cancelado = false
        var ultimo = "Error desconocido"
        for ((i, intento) in INTENTOS.withIndex()) {
            val (nombre, clientes) = intento
            if (cancelado) return Resultado.Cancelado
            if (i > 0) alLog("Reintentando con cliente: $nombre")
            val id = "dl-${System.currentTimeMillis()}"
            procesoActual = id
            try {
                val resp = YoutubeDL.getInstance().execute(construir(p, clientes), id, false) { pct, eta, linea ->
                    alProgreso(pct, eta, linea)
                }
                resp.err.lines().filter { it.startsWith("WARNING") }.distinct().take(5)
                    .forEach { alLog("AVISO: " + it.removePrefix("WARNING:").trim()) }
                val archivo = resp.out.lines().map { it.trim() }
                    .lastOrNull { it.startsWith(carpetaDestino.absolutePath) && File(it).exists() }
                return Resultado.Ok(archivo)
            } catch (e: YoutubeDL.CanceledException) {
                return Resultado.Cancelado
            } catch (e: YoutubeDLException) {
                if (cancelado) return Resultado.Cancelado
                ultimo = limpiar(e.message)
                alLog("ERROR: $ultimo")
                if (!esBloqueo(ultimo)) break
            } catch (e: InterruptedException) {
                return Resultado.Cancelado
            } finally {
                procesoActual = null
            }
        }
        return Resultado.Fallo(ultimo)
    }
}
