package pe.juancnr.ytdownloader

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** Lo que elegiste para el video que está en pantalla. */
data class Eleccion(
    val tipo: Tipo,
    val calidad: Calidad?,
    val formatoAudio: String,
    val idioma: String = "",
    val subtitulos: Boolean = false,
    val fragmento: Boolean = false,
    val desde: Int = 0,
    val hasta: Int = 0,
)

sealed interface Lectura {
    data object Vacia : Lectura
    data class Leyendo(val url: String) : Lectura
    data class ConVideo(val info: InfoVideo, val e: Eleccion) : Lectura
    data class ConLista(val info: InfoLista, val marcados: Set<Int>, val tipo: Tipo, val res: Int) : Lectura
    data class Fallo(val url: String, val claro: String, val detalle: String, val comoLista: Boolean) : Lectura
}

/** Lee el link antes de descargar: título, miniatura y las calidades que existen con su peso. */
object Lector {
    private val _l = MutableStateFlow<Lectura>(Lectura.Vacia)
    val lectura: StateFlow<Lectura> = _l
    private var trabajo: Job? = null
    private var turno = 0

    fun leer(alcance: CoroutineScope, url: String, comoLista: Boolean = false) {
        cerrar()
        val mio = ++turno
        _l.value = Lectura.Leyendo(url)
        trabajo = alcance.launch {
            val r: Lectura = try {
                Motor.esperar()
                if (mio != turno) return@launch
                when (val i = Motor.analizar(url, "leer-ui-$mio", comoLista)) {
                    is InfoVideo -> Lectura.ConVideo(i, eleccionInicial(i))
                    is InfoLista -> Lectura.ConLista(i, i.entradas.indices.toSet(), Tipo.VIDEO, Ajustes.actual.calidad)
                    else -> Lectura.Vacia
                }
            } catch (e: Detenida) {
                return@launch
            } catch (e: FalloDescarga) {
                Lectura.Fallo(url, e.claro, e.detalle, comoLista)
            } catch (e: Exception) {
                Registro.anotar("Leer: $e")
                Lectura.Fallo(url, "No se pudo leer el link.", e.toString(), comoLista)
            }
            if (mio == turno) _l.value = r
        }
    }

    private fun eleccionInicial(i: InfoVideo): Eleccion {
        val p = Ajustes.actual
        return Eleccion(
            tipo = if (i.tieneVideo) Tipo.VIDEO else Tipo.AUDIO,
            calidad = i.calidades.preferida(p.calidad),
            formatoAudio = p.formatoAudio,
            subtitulos = p.subtitulos && i.subtitulos.isNotBlank(),
            hasta = i.duracion,
        )
    }

    fun elegir(f: (Eleccion) -> Eleccion) = _l.update { if (it is Lectura.ConVideo) it.copy(e = f(it.e)) else it }
    fun cambiarLista(f: (Lectura.ConLista) -> Lectura.ConLista) = _l.update { if (it is Lectura.ConLista) f(it) else it }

    fun cerrar() {
        if (_l.value is Lectura.Leyendo) Motor.matar("leer-ui-$turno")
        turno++
        trabajo?.cancel()
        _l.value = Lectura.Vacia
    }

    /** Pasa lo que está en pantalla a la cola. */
    fun descargar(ctx: Context) {
        val p = Ajustes.actual
        val nuevas = when (val l = _l.value) {
            is Lectura.ConVideo -> {
                val i = l.info; val e = l.e; val video = e.tipo == Tipo.VIDEO
                val corte = e.fragmento && e.hasta > e.desde
                listOf(Tarea(
                    id = UUID.randomUUID().toString(), url = i.url, titulo = i.titulo, autor = i.autor, sitio = i.sitio,
                    miniatura = i.miniatura, duracion = if (corte) e.hasta - e.desde else i.duracion, tipo = e.tipo,
                    res = e.calidad?.res ?: 0, etiqueta = if (video) e.calidad?.etiqueta.orEmpty() else "",
                    contenedor = if (video) p.formatoVideo else e.formatoAudio,
                    idiomaAudio = e.idioma,
                    subtitulos = if (video && e.subtitulos) i.subtitulos else "", subtitulosAuto = i.subtitulosAuto,
                    sinPatrocinios = p.sinPatrocinios && !corte,
                    desde = if (corte) e.desde else 0, hasta = if (corte) e.hasta else 0,
                    bytes = pesoDe(i, e), completa = true,
                ))
            }
            is Lectura.ConLista -> l.marcados.sorted().mapIndexed { orden, k ->
                val x = l.info.entradas[k]
                tareaRapida(x.url, x.titulo, x.autor, x.miniatura, x.duracion, l.tipo, orden)
                    .copy(res = l.res, etiqueta = if (l.tipo == Tipo.VIDEO) "${l.res}p" else "")
            }
            else -> return
        }
        if (nuevas.isEmpty()) return
        Cola.foco.value = null
        Cola.agregar(ctx, nuevas)
        cerrar()
    }

    /** Peso aproximado de lo elegido; 0 si el sitio no lo informa. */
    fun pesoDe(i: InfoVideo, e: Eleccion): Long {
        val total = when {
            e.tipo == Tipo.VIDEO -> e.calidad?.bytes ?: 0
            // MP3 en su calidad más alta ocupa cerca de 28 KB por segundo
            e.formatoAudio == "mp3" -> i.duracion * 28_000L
            else -> i.bytesAudio
        }
        return if (e.fragmento && i.duracion > 0) total * (e.hasta - e.desde).coerceAtLeast(0) / i.duracion else total
    }
}
