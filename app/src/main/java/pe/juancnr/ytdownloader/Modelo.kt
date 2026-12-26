package pe.juancnr.ytdownloader

import org.json.JSONObject
import java.util.Locale

enum class Tipo { VIDEO, AUDIO }

enum class Fase { EN_COLA, LEYENDO, DESCARGANDO, PROCESANDO, PAUSADA, LISTA, ERROR;
    val activa get() = this == LEYENDO || this == DESCARGANDO || this == PROCESANDO
}

/** Una descarga: en cola, en curso o ya terminada (la biblioteca son las que están en LISTA). */
data class Tarea(
    val id: String,
    val url: String,
    val titulo: String = "",
    val autor: String = "",
    val sitio: String = "",
    val miniatura: String = "",
    val miniaturaLocal: String = "",
    val duracion: Int = 0,
    val tipo: Tipo = Tipo.VIDEO,
    /** Lado menor del video en píxeles que se pide a yt-dlp; 0 = la mejor disponible. */
    val res: Int = 1080,
    val etiqueta: String = "",
    val contenedor: String = "mp4",
    val idiomaAudio: String = "",
    val subtitulos: String = "",
    val subtitulosAuto: Boolean = false,
    val sinPatrocinios: Boolean = false,
    val desde: Int = 0,
    val hasta: Int = 0,
    val fase: Fase = Fase.EN_COLA,
    val bytes: Long = 0,
    val archivo: String = "",
    val error: String = "",
    val detalle: String = "",
    val creada: Long = System.currentTimeMillis(),
    val terminada: Long = 0,
    /** false = solo se conoce el link (o vino de una lista) y el servicio debe leer el resto. */
    val completa: Boolean = false,
    // Valores del momento: no se guardan en disco
    val progreso: Float = 0f,
    val bajados: Long = 0,
    val velocidad: Long = 0,
    val faltan: Int = -1,
    val paso: String = "",
) {
    val esFragmento get() = hasta > desde
    val nombreVisible get() = tituloLimpio(titulo).ifBlank { sitio.ifBlank { hostDe(url) } }

    /** "1080p MP4", "MP3", … */
    val formatoVisible: String
        get() = listOf(if (tipo == Tipo.VIDEO) etiqueta else "", contenedor.uppercase(Locale.US))
            .filter { it.isNotBlank() }.joinToString(" ")

    fun aJson(): JSONObject = JSONObject()
        .put("id", id).put("url", url).put("titulo", titulo).put("autor", autor).put("sitio", sitio)
        .put("miniatura", miniatura).put("miniaturaLocal", miniaturaLocal).put("duracion", duracion)
        .put("tipo", tipo.name).put("res", res).put("etiqueta", etiqueta).put("contenedor", contenedor)
        .put("idiomaAudio", idiomaAudio).put("subtitulos", subtitulos).put("subtitulosAuto", subtitulosAuto)
        .put("sinPatrocinios", sinPatrocinios).put("desde", desde).put("hasta", hasta)
        .put("fase", fase.name).put("bytes", bytes).put("archivo", archivo)
        .put("error", error).put("detalle", detalle).put("creada", creada).put("terminada", terminada)
        .put("completa", completa).put("avance", (progreso * 100).toInt())

    companion object {
        fun deJson(o: JSONObject): Tarea {
            val fase = runCatching { Fase.valueOf(o.optString("fase")) }.getOrDefault(Fase.PAUSADA)
            return Tarea(
                id = o.getString("id"), url = o.optString("url"), titulo = o.optString("titulo"),
                autor = o.optString("autor"), sitio = o.optString("sitio"),
                miniatura = o.optString("miniatura"), miniaturaLocal = o.optString("miniaturaLocal"),
                duracion = o.optInt("duracion"),
                tipo = runCatching { Tipo.valueOf(o.optString("tipo")) }.getOrDefault(Tipo.VIDEO),
                res = o.optInt("res", 1080), etiqueta = etiquetaComercial(o.optString("etiqueta")),
                contenedor = o.optString("contenedor", "mp4"), idiomaAudio = o.optString("idiomaAudio"),
                subtitulos = o.optString("subtitulos"), subtitulosAuto = o.optBoolean("subtitulosAuto"),
                sinPatrocinios = o.optBoolean("sinPatrocinios"),
                desde = o.optInt("desde"), hasta = o.optInt("hasta"),
                // Si la app se cerró a mitad de una descarga, queda en pausa y se puede reanudar
                fase = if (fase.activa || fase == Fase.EN_COLA) Fase.PAUSADA else fase,
                bytes = o.optLong("bytes"), archivo = o.optString("archivo"),
                error = o.optString("error"), detalle = o.optString("detalle"),
                creada = o.optLong("creada"), terminada = o.optLong("terminada"),
                completa = o.optBoolean("completa"), progreso = o.optInt("avance") / 100f,
            )
        }
    }
}

/** Una calidad que el sitio ofrece de verdad para ese video. */
data class Calidad(val res: Int, val etiqueta: String, val bytes: Long) {
    /** Vacío cuando el sitio no dice la resolución. */
    val visible: String get() = etiqueta.takeIf { it != "Original" }.orEmpty()
    /** El número que ve la gente: un video de cine 1920x804 se conoce como 1080p. */
    val nominal: Int get() = etiqueta.removeSuffix("p").toIntOrNull() ?: res
}

/** La mejor calidad que no pasa de la que prefieres; si todas la pasan, la más baja. */
fun List<Calidad>.preferida(tope: Int): Calidad? = firstOrNull { it.nominal in 1..tope } ?: lastOrNull()

data class IdiomaAudio(val codigo: String, val nombre: String, val original: Boolean)

data class InfoVideo(
    val url: String,
    val titulo: String,
    val autor: String,
    val sitio: String,
    val miniatura: String,
    val duracion: Int,
    val calidades: List<Calidad>,
    val bytesAudio: Long,
    val idiomas: List<IdiomaAudio>,
    val subtitulos: String,
    val subtitulosAuto: Boolean,
    val tieneVideo: Boolean,
    val urlLista: String = "",
)

data class EntradaLista(val url: String, val titulo: String, val autor: String, val miniatura: String, val duracion: Int)

data class InfoLista(val url: String, val titulo: String, val autor: String, val entradas: List<EntradaLista>)

// ───────────────────────── Textos ─────────────────────────

/** Facebook antepone las cuentas al título: "58K views · 2K reactions | Nombre del video". */
const val CUENTAS_FACEBOOK = "(?i)^(?:[\\d.,]+\\s*(?:K|M|B|mil|mill?\\.?)?\\s*(?:de\\s+)?" +
    "(?:views?|reactions?|shares?|comments?|likes?|plays?|vistas?|visualizaciones|reproducciones|reacciones|comentarios?|veces compartido|compartidos?|me gusta)" +
    "\\s*[·•,]?\\s*)+[|｜]\\s*"
private val CUENTAS = Regex(CUENTAS_FACEBOOK)

fun tituloLimpio(s: String): String = s.replace(CUENTAS, "").ifBlank { s }

/** Un video de 1278x718 se conoce como 720p. */
fun resComercial(x: Int): Int = listOf(4320, 2160, 1440, 1080, 720, 480, 360, 240, 144).firstOrNull { kotlin.math.abs(x - it) * 100 <= it * 3 } ?: x

private fun etiquetaComercial(e: String): String = e.removeSuffix("p").toIntOrNull()?.let { "${resComercial(it)}p" } ?: e

fun hostDe(url: String): String =
    runCatching { java.net.URI(url).host.orEmpty().removePrefix("www.").removePrefix("m.") }.getOrDefault("")

fun extraerLinks(texto: String?): List<String> =
    texto?.let { t -> Regex("""https?://[^\s"'<>]+""").findAll(t).map { it.value.trimEnd('.', ',', ')', ';') }.distinct().toList() }
        ?: emptyList()

fun pesoVisible(b: Long): String = when {
    b <= 0 -> ""
    b >= 1_000_000_000 -> String.format(ES, "%.1f GB", b / 1e9)
    b >= 10_000_000 -> String.format(ES, "%.0f MB", b / 1e6)
    b >= 1_000_000 -> String.format(ES, "%.1f MB", b / 1e6)
    else -> String.format(ES, "%.0f KB", b / 1e3)
}

fun tiempoVisible(s: Int): String {
    val h = s / 3600; val m = s % 3600 / 60; val ss = s % 60
    return if (h > 0) String.format(ES, "%d:%02d:%02d", h, m, ss) else String.format(ES, "%d:%02d", m, ss)
}

fun faltanVisible(s: Int): String = when {
    s < 0 -> ""
    s < 60 -> "faltan $s s"
    s < 3600 -> "faltan ${s / 60} min"
    else -> "faltan ${s / 3600} h ${s % 3600 / 60} min"
}

/** Coma decimal, como se escribe en el Perú para estos textos. */
val ES: Locale = Locale("es", "ES")

fun nombreIdioma(codigo: String): String {
    val l = Locale.forLanguageTag(codigo.replace('_', '-'))
    return l.getDisplayLanguage(Locale("es")).replaceFirstChar { it.uppercase() }.ifBlank { codigo }
}
