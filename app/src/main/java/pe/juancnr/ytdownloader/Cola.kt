package pe.juancnr.ytdownloader

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class Pedido { PAUSAR, QUITAR }

/** Todas las tareas: la cola y la biblioteca. Se guarda en disco y sobrevive a cierres de la app. */
object Cola {
    private val _t = MutableStateFlow<List<Tarea>>(emptyList())
    val tareas: StateFlow<List<Tarea>> = _t

    /** La última que terminó, se pausó o falló: es la que ocupa la portada cuando no hay nada bajando. */
    val foco = MutableStateFlow<String?>(null)

    /** Lo que se pidió hacer con una descarga en curso; el servicio lo atiende al detener el proceso. */
    val pedidos = ConcurrentHashMap<String, Pedido>()

    private lateinit var disco: AtomicFile
    lateinit var miniaturas: File; private set

    @OptIn(FlowPreview::class)
    fun cargar(ctx: Context, alcance: CoroutineScope) {
        disco = AtomicFile(File(ctx.filesDir, "tareas.json"))
        miniaturas = File(ctx.filesDir, "miniaturas").apply { mkdirs() }
        _t.value = runCatching {
            val a = JSONArray(String(disco.readFully()))
            (0 until a.length()).mapNotNull { i -> runCatching { Tarea.deJson(a.getJSONObject(i)) }.getOrNull() }
        }.getOrDefault(emptyList()).let(::separar)
        alcance.launch {
            // Solo se escribe cuando cambia algo que vale la pena guardar, no con cada avance
            _t.map { l -> JSONArray(l.map { it.aJson() }).toString() }.distinctUntilChanged().debounce(300).collect(::escribir)
        }
        alcance.launch { sincronizarCarpeta() }
    }

    /**
     * Hasta la 4.1.4, un video con el mismo título que otro no se bajaba y quedaba apuntando al archivo del primero.
     * El que terminó antes es el verdadero; los demás pasan a error para que se puedan reintentar.
     */
    private fun separar(l: List<Tarea>): List<Tarea> {
        val duenos = l.filter { it.fase == Fase.LISTA && it.archivo.isNotBlank() }.groupBy { it.archivo }
            .mapValues { (_, g) -> g.minBy { it.terminada } }
        return l.mapNotNull { t ->
            val d = duenos[t.archivo]
            when {
                t.fase != Fase.LISTA || d == null || d.id == t.id -> t
                t.url.isBlank() || t.url == d.url -> null   // el mismo video, anotado dos veces
                else -> t.copy(fase = Fase.ERROR, archivo = "", bytes = 0, progreso = 0f, terminada = 0,
                    error = "Este video no se bajó: tenía el mismo título que otro. Toca Reintentar.")
            }
        }
    }

    @Synchronized private fun escribir(json: String) {
        runCatching {
            val o = disco.startWrite()
            try { o.write(json.toByteArray()); disco.finishWrite(o) } catch (e: Exception) { disco.failWrite(o); throw e }
        }.onFailure { Registro.anotar("No se guardó la lista: ${it.message}") }
    }

    /** Quita lo que borraste desde otra app y suma lo que bajaste con la versión 3.1. */
    @Synchronized fun sincronizarCarpeta() {
        val conocidos = _t.value.filter { it.archivo.isNotBlank() }.map { it.archivo }.toSet()
        val medios = setOf("mp4", "mkv", "webm", "mov", "mp3", "m4a", "opus", "ogg", "flac")
        val nuevos = Motor.carpeta.listFiles().orEmpty()
            .filter { it.isFile && it.length() > 0 && it.extension.lowercase() in medios && it.absolutePath !in conocidos }
            .map { f ->
                val audio = f.extension.lowercase() in setOf("mp3", "m4a", "opus", "ogg", "flac")
                val (seg, alto) = medir(f)
                Tarea(id = UUID.randomUUID().toString(), url = "", titulo = f.nameWithoutExtension, duracion = seg,
                    tipo = if (audio) Tipo.AUDIO else Tipo.VIDEO, etiqueta = if (alto > 0) "${resComercial(alto)}p" else "",
                    contenedor = f.extension.lowercase(), fase = Fase.LISTA, bytes = f.length(), archivo = f.absolutePath,
                    creada = f.lastModified(), terminada = f.lastModified())
            }
        _t.update { l ->
            val yaEstan = l.map { it.archivo }.toSet()
            l.filter { it.fase != Fase.LISTA || File(it.archivo).exists() } + nuevos.filter { it.archivo !in yaEstan }
        }
    }

    /** Muchos sitios repiten el título ("Video by…"): el segundo se llama "título (2)". */
    private fun libre(nombre: String): File {
        val base = nombre.substringBeforeLast('.'); val ext = nombre.substringAfterLast('.', "")
        return generateSequence(1) { it + 1 }.map { n -> File(Motor.carpeta, if (n == 1) nombre else "$base ($n).$ext") }.first { !it.exists() }
    }

    /** Pasa a Descargas un video recién bajado, sin pisar otro. La tarea anota su archivo en el mismo paso. */
    @Synchronized fun publicar(id: String, f: File): File {
        val destino = libre(f.name)
        if (!f.renameTo(destino)) throw FalloDescarga("El video bajó, pero no se pudo guardar en Descargas. Reintenta.", destino.name)
        cambiar(id) { it.copy(archivo = destino.absolutePath) }
        return destino
    }

    /** El mismo video en el mismo formato, ya descargado y todavía en el teléfono. */
    fun yaDescargada(t: Tarea) = _t.value.firstOrNull {
        it.id != t.id && it.fase == Fase.LISTA && it.url == t.url && it.tipo == t.tipo && it.contenedor == t.contenedor &&
            (it.etiqueta == t.etiqueta || t.etiqueta.isBlank()) && it.desde == t.desde && it.hasta == t.hasta && it.idiomaAudio == t.idiomaAudio &&
            it.subtitulos == t.subtitulos && it.sinPatrocinios == t.sinPatrocinios && File(it.archivo).exists()
    }

    /** Pone en Descargas un archivo que sale de Privados, sin pisar otro del mismo nombre. */
    @Synchronized fun recibir(tmp: File, nombre: String, t: Tarea): File {
        val destino = libre(nombre)
        if (!tmp.renameTo(destino)) throw java.io.IOException("no se pudo escribir en Descargas")
        _t.update { l -> l.filter { it.id != t.id } + t.copy(archivo = destino.absolutePath, fase = Fase.LISTA) }
        return destino
    }

    fun buscar(id: String) = _t.value.firstOrNull { it.id == id }

    fun cambiar(id: String, f: (Tarea) -> Tarea) = _t.update { l -> l.map { if (it.id == id) f(it) else it } }

    fun agregar(ctx: Context, nuevas: List<Tarea>) {
        _t.update { it + nuevas }
        DescargaService.despertar(ctx)
    }

    /** Las siguientes en la fila, por orden de llegada. */
    fun siguientes(n: Int, ocupadas: Set<String>): List<Tarea> =
        _t.value.filter { it.fase == Fase.EN_COLA && it.id !in ocupadas }.sortedBy { it.creada }.take(n)

    fun pausar(id: String) {
        val t = buscar(id) ?: return
        if (t.fase.activa) { pedidos[id] = Pedido.PAUSAR; detener(id) }
        else if (t.fase == Fase.EN_COLA) cambiar(id) { it.copy(fase = Fase.PAUSADA) }
    }

    /** Reanuda una pausa o reintenta un error: yt-dlp continúa desde lo que ya bajó. */
    fun reanudar(ctx: Context, id: String) {
        cambiar(id) { if (it.fase.activa) it else it.copy(fase = Fase.EN_COLA, error = "", detalle = "", paso = "") }
        DescargaService.despertar(ctx)
    }

    /** Quita la tarea de la lista y borra lo que estaba a medio bajar. */
    fun quitar(id: String) {
        val t = buscar(id) ?: return
        if (t.fase.activa) { pedidos[id] = Pedido.QUITAR; detener(id) } else descartar(t)
    }

    fun descartar(t: Tarea) {
        _t.update { l -> l.filter { it.id != t.id } }
        Motor.temporal(t.id).deleteRecursively()
        if (t.miniaturaLocal.isNotBlank()) File(t.miniaturaLocal).delete()
    }

    private fun detener(id: String) { Motor.matar(id); Motor.matar("leer-$id") }

    /** Borra el archivo del celular. Devuelve false si Android no lo permitió. */
    fun borrarArchivo(ctx: Context, t: Tarea): Boolean {
        val f = File(t.archivo)
        if (f.exists() && !f.delete()) return false
        android.media.MediaScannerConnection.scanFile(ctx, arrayOf(t.archivo), null, null)
        descartar(t)
        return true
    }
}

/** Duración en segundos y lado menor en píxeles, leídos del propio archivo; 0 si no se puede. */
fun medir(f: File): Pair<Int, Int> = runCatching {
    MediaMetadataRetriever().use { m ->
        m.setDataSource(f.absolutePath)
        fun n(k: Int) = m.extractMetadata(k)?.toLongOrNull() ?: 0L
        val lados = listOf(n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)).filter { it > 0 }
        ((n(MediaMetadataRetriever.METADATA_KEY_DURATION) + 500) / 1000).toInt() to (lados.minOrNull() ?: 0L).toInt()
    }
}.getOrDefault(0 to 0)
