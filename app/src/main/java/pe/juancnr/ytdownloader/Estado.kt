package pe.juancnr.ytdownloader

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tono { NEUTRO, AVISO, EXITO, ERROR }

data class EstadoUi(
    val motorListo: Boolean = false,
    val preparando: Boolean = true,
    val ytdlpVersion: String = "…",
    val quickJs: Boolean = false,
    val ffmpeg: Boolean = false,
    val descargando: Boolean = false,
    val actualizando: Boolean = false,
    val progreso: Float = 0f,
    val estado: String = "Preparando motor…",
    val tono: Tono = Tono.NEUTRO,
    val velocidad: String = "",
    val log: List<String> = emptyList(),
    val ultimoArchivo: String? = null,
    val ultimoUri: Uri? = null,
)

/** Estado compartido entre la pantalla y el servicio de descarga. */
object Estado {
    private val _ui = MutableStateFlow(EstadoUi())
    val ui: StateFlow<EstadoUi> = _ui

    private val hora = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun cambiar(f: (EstadoUi) -> EstadoUi) = _ui.update(f)

    fun log(msg: String) {
        val linea = "${hora.format(Date())} > ${msg.trim()}"
        _ui.update { it.copy(log = (it.log + linea).takeLast(300)) }
    }

    fun estado(txt: String, tono: Tono = Tono.NEUTRO) =
        _ui.update { it.copy(estado = txt, tono = tono) }
}
