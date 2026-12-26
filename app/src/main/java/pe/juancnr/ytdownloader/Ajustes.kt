package pe.juancnr.ytdownloader

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Preferencias(
    val calidad: Int = 1080,
    val formatoVideo: String = "mp4",
    val formatoAudio: String = "mp3",
    val aLaVez: Int = 2,
    val sinPatrocinios: Boolean = false,
    val subtitulos: Boolean = false,
    val directoAlCompartir: Boolean = false,
    val vibrar: Boolean = true,
    val nightly: Boolean = false,
    val cookies: Boolean = false,
)

object Ajustes {
    val CALIDADES = listOf(2160, 1440, 1080, 720, 480, 360)
    val VIDEO = listOf("mp4", "mkv", "webm")
    val AUDIO = listOf("mp3", "m4a", "opus")

    private lateinit var sp: SharedPreferences
    private val _p = MutableStateFlow(Preferencias())
    val flujo: StateFlow<Preferencias> = _p
    val actual get() = _p.value

    fun cargar(ctx: Context) {
        sp = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        // Conserva lo que ya elegiste en la versión 3.1
        val viejaCalidad = sp.getString("calidad", null)?.removeSuffix("p")?.toIntOrNull()
        _p.value = Preferencias(
            calidad = sp.getInt("calidad4", viejaCalidad ?: 1080),
            formatoVideo = sp.getString("formatoVideo", null)
                ?: sp.getString("formato", "mp4")!!.takeIf { it in VIDEO } ?: "mp4",
            formatoAudio = sp.getString("formatoAudio", "mp3")!!,
            aLaVez = sp.getInt("aLaVez", 2),
            sinPatrocinios = sp.getBoolean("sinPatrocinios", false),
            subtitulos = sp.getBoolean("subtitulos", false),
            directoAlCompartir = sp.getBoolean("directo", false),
            vibrar = sp.getBoolean("vibrar", true),
            nightly = sp.getBoolean("nightly", false),
            cookies = Motor.archivoCookies(ctx).exists(),
        )
    }

    fun cambiar(f: (Preferencias) -> Preferencias) {
        val n = f(_p.value); _p.value = n
        sp.edit().putInt("calidad4", n.calidad).putString("formatoVideo", n.formatoVideo)
            .putString("formatoAudio", n.formatoAudio).putInt("aLaVez", n.aLaVez)
            .putBoolean("sinPatrocinios", n.sinPatrocinios).putBoolean("subtitulos", n.subtitulos)
            .putBoolean("directo", n.directoAlCompartir).putBoolean("vibrar", n.vibrar)
            .putBoolean("nightly", n.nightly).apply()
    }

    var motorVersion: String
        get() = sp.getString("motorVersion", "")!!
        set(v) = sp.edit().putString("motorVersion", v).apply()

    var motorRevisado: Long
        get() = sp.getLong("motorRevisado", 0)
        set(v) = sp.edit().putLong("motorRevisado", v).apply()
}

/** Registro técnico: lo que se ve en Ajustes → Registro, para diagnosticar fallas. */
object Registro {
    private val _l = MutableStateFlow<List<String>>(emptyList())
    val lineas: StateFlow<List<String>> = _l
    private val hora = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized fun anotar(msg: String) {
        android.util.Log.i("YTD", msg)
        _l.value = (_l.value + "${hora.format(Date())}  ${msg.trim()}").takeLast(400)
    }
}
