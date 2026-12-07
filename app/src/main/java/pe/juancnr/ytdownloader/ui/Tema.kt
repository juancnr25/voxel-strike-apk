package pe.juancnr.ytdownloader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// Paleta del YT_DOWNLOADER de escritorio, con fondo negro puro para la pantalla AMOLED del Xiaomi 12
val Negro = Color(0xFF000000)
val Superficie = Color(0xFF0E0E0E)
val Tarjeta = Color(0xFF151515)
val CabeceraTarjeta = Color(0xFF1C1C1C)
val Borde = Color(0xFF2E2E2E)
val Rojo = Color(0xFFFF3C3C)
val Naranja = Color(0xFFFF6B35)
val Texto = Color(0xFFFFFFFF)
val Apagado = Color(0xFF8A8A8A)
val Exito = Color(0xFF00E676)
val Aviso = Color(0xFFFFCC00)
val Consola = Color(0xFF00FF88)
val Entrada = Color(0xFF0A0A0A)

val Mono = FontFamily.Monospace

@Composable
fun TemaYT(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Rojo,
            onPrimary = Negro,
            secondary = Naranja,
            background = Negro,
            surface = Superficie,
            onSurface = Texto,
            onBackground = Texto,
            error = Rojo,
        ),
        content = contenido,
    )
}
