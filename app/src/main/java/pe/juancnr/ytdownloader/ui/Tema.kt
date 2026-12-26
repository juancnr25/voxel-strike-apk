package pe.juancnr.ytdownloader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import pe.juancnr.ytdownloader.R

val Negro = Color(0xFF000000)          // apaga los píxeles de la pantalla AMOLED
val Superficie = Color(0xFF1B1A19)
val Marfil = Color(0xFFF4F1EC)
val Gris = Color(0xFFA8A19A)
val Tenue = Color(0xFF8F8983)
val Rojo = Color(0xFFFF3C3C)
val RojoHondo = Color(0xFF2A1312)
val Verde = Color(0xFF3FCB78)
val Ambar = Color(0xFFF2C230)
val Apagado = Color(0xFF3A3734)
val Linea = Color(0xFF1F1E1C)

/** Las barras de ajuste de la televisión: la señal de la app cuando todavía no hay video. */
val BARRAS = listOf(0xFFC9C6C1, 0xFFF2C230, 0xFF2FC3CE, 0xFF3FCB78, 0xFFD4489F, 0xFFFF3C3C, 0xFF3F62E8).map { Color(it) }
val CAIDA = listOf(.40f, .62f, .84f, 1f, .84f, .62f, .40f)

private fun familia(id: Int) = FontFamily(Font(id))
private val Texto = familia(R.font.archivo_texto)
private val Medio = familia(R.font.archivo_medio)
private val Fuerte = familia(R.font.archivo_fuerte)
private val Titulo = familia(R.font.archivo_titulo)

private fun estilo(f: FontFamily, t: Double, alto: Double, espacio: Double = 0.0, titulo: Boolean = false) = TextStyle(
    fontFamily = f, fontSize = t.sp, lineHeight = (t * alto).sp, letterSpacing = espacio.sp, color = Marfil,
    fontFeatureSettings = "tnum", lineBreak = if (titulo) LineBreak.Heading else LineBreak.Paragraph,
)

object Letra {
    val portada = estilo(Titulo, 25.0, 1.12, -.4, true)
    val video = estilo(Titulo, 18.5, 1.18, -.2, true)
    val avance = estilo(Titulo, 43.0, .95, -1.5)
    val avanceSigno = estilo(Titulo, 21.0, 1.0)
    val grupo = estilo(Fuerte, 14.5, 1.2)
    val tarea = estilo(Fuerte, 15.5, 1.25, titulo = true)
    val boton = estilo(Fuerte, 16.0, 1.1)
    val botonChico = estilo(Fuerte, 14.0, 1.1)
    val calidad = estilo(Fuerte, 16.0, 1.1)
    val ajuste = estilo(Medio, 14.8, 1.2)
    val fila = estilo(Medio, 13.8, 1.24)
    val ficha = estilo(Medio, 14.0, 1.1)
    val pestana = estilo(Medio, 11.5, 1.1)
    val cuerpo = estilo(Texto, 14.5, 1.3)
    val campo = estilo(Texto, 14.5, 1.2)
    val apoyo = estilo(Texto, 13.0, 1.4).copy(color = Gris)
    val dato = estilo(Texto, 12.6, 1.3).copy(color = Gris)
}

@Composable
fun TemaYT(contenido: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Rojo, onPrimary = Negro, secondary = Verde, background = Negro, onBackground = Marfil,
        surface = Negro, onSurface = Marfil, surfaceContainerLow = Superficie, surfaceContainer = Superficie, error = Rojo,
    ),
    content = contenido,
)
