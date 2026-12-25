package pe.juancnr.ytdownloader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pe.juancnr.ytdownloader.Ajustes
import pe.juancnr.ytdownloader.EstadoMotor
import pe.juancnr.ytdownloader.FaseMotor
import pe.juancnr.ytdownloader.Motor
import pe.juancnr.ytdownloader.Preferencias
import pe.juancnr.ytdownloader.R
import pe.juancnr.ytdownloader.Registro

private enum class HojaAbierta { CALIDAD, VIDEO, AUDIO, COOKIES, REGISTRO }

@Composable
fun PantallaAjustes(p: Preferencias, motor: EstadoMotor, version: String, acc: Acciones) {
    var hoja by remember { mutableStateOf<HojaAbierta?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Text("Ajustes", Modifier.padding(top = 14.dp), style = Letra.portada)

        Grupo("Al descargar")
        Valor("Calidad preferida", "La que se marca al abrir un link", "${p.calidad}p") { hoja = HojaAbierta.CALIDAD }
        Valor("Formato de video", when (p.formatoVideo) { "mp4" -> "Abre en cualquier app"; "mkv" -> "Guarda todo, no abre en WhatsApp"; else -> "Pesa menos, abre en pocas apps" }, p.formatoVideo.uppercase()) { hoja = HojaAbierta.VIDEO }
        Valor("Formato de audio", when (p.formatoAudio) { "mp3" -> "Abre en cualquier equipo"; "m4a" -> "El sonido original, sin convertir"; else -> "Pesa menos, abre en pocas apps" }, p.formatoAudio.uppercase()) { hoja = HojaAbierta.AUDIO }
        Fila("Descargas a la vez", "") { Segmentos(listOf(1, 2, 3).map { Opcion(it, "$it") }, p.aLaVez, alto = 38.dp, ancho = 40.dp) { n -> Ajustes.cambiar { it.copy(aLaVez = n) }; acc.revisarCola() } }
        Cambio("Subtítulos en español", "Los agrega cuando el video los tiene", p.subtitulos) { s -> Ajustes.cambiar { it.copy(subtitulos = s) } }
        Cambio("Quitar patrocinios", "Corta la publicidad que lee el creador, en YouTube", p.sinPatrocinios) { s -> Ajustes.cambiar { it.copy(sinPatrocinios = s) } }

        Grupo("Uso")
        Cambio("Descargar al compartir", "Baja de una vez, sin abrir la app", p.directoAlCompartir) { s -> Ajustes.cambiar { it.copy(directoAlCompartir = s) } }
        Cambio("Vibrar al terminar", "", p.vibrar) { s -> Ajustes.cambiar { it.copy(vibrar = s) } }

        Grupo("Motor")
        val ocupado = motor.fase == FaseMotor.ACTUALIZANDO || motor.fase == FaseMotor.PREPARANDO
        Fila("yt-dlp ${motor.version}".trim(), when (motor.fase) {
            FaseMotor.PREPARANDO -> "Preparando"; FaseMotor.ACTUALIZANDO -> "Buscando una versión nueva"
            FaseMotor.FALLA -> "No arrancó. Reinstala la app."; FaseMotor.LISTO -> "Se actualiza solo cada semana"
        }) { BotonClaro(if (ocupado) "Espera" else "Actualizar", activo = !ocupado, alTocar = acc.actualizarMotor) }
        Cambio("Versión de prueba", "Úsala si un sitio deja de funcionar", p.nightly) { s -> Ajustes.cambiar { it.copy(nightly = s) }; acc.actualizarMotor() }
        Valor("Cookies", if (p.cookies) "Cargadas. Sirven para contenido con cuenta" else "Para contenido que pide iniciar sesión", if (p.cookies) "Quitar" else "Cargar") { if (p.cookies) acc.quitarCookies() else hoja = HojaAbierta.COOKIES }
        Valor("Registro", "Qué hizo el motor, por si algo falla", "Ver") { hoja = HojaAbierta.REGISTRO }

        Text("YT_DOWNLOADER $version\nLos archivos quedan en Descargas, carpeta YT_DOWNLOADER.", Modifier.padding(top = 20.dp, bottom = 24.dp), style = Letra.dato)
    }
    val cerrar = { hoja = null }
    when (hoja) {
        HojaAbierta.CALIDAD -> HojaOpciones("Calidad preferida", Ajustes.CALIDADES.map { it to when (it) { 2160 -> "2160p (4K)"; 1440 -> "1440p (2K)"; else -> "${it}p" } }, p.calidad, cerrar) { c -> Ajustes.cambiar { it.copy(calidad = c) } }
        HojaAbierta.VIDEO -> HojaOpciones("Formato de video", Ajustes.VIDEO.map { it to it.uppercase() }, p.formatoVideo, cerrar) { c -> Ajustes.cambiar { it.copy(formatoVideo = c) } }
        HojaAbierta.AUDIO -> HojaOpciones("Formato de audio", Ajustes.AUDIO.map { it to it.uppercase() }, p.formatoAudio, cerrar) { c -> Ajustes.cambiar { it.copy(formatoAudio = c) } }
        HojaAbierta.COOKIES -> Hoja(cerrar) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Cargar cookies", style = Letra.video)
                Text("Algunos sitios solo muestran el video si iniciaste sesión. Exporta tus cookies desde el navegador de tu PC con una extensión que genere cookies.txt, pásalo al celular y elígelo aquí.", style = Letra.apoyo)
                Text("Ese archivo da acceso a tu cuenta. No lo compartas y bórralo de Descargas después de cargarlo.", style = Letra.apoyo, color = Ambar)
                BotonGrande("Elegir cookies.txt", R.drawable.i_carpeta) { cerrar(); acc.cargarCookies() }
            }
        }
        HojaAbierta.REGISTRO -> Hoja(cerrar) {
            val lineas by Registro.lineas.collectAsState()
            LaunchedEffect(Unit) { withContext(Dispatchers.IO) { if (motor.fase == FaseMotor.LISTO && Registro.lineas.value.none { "exe versions" in it }) Motor.diagnostico() } }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                Text("Registro", style = Letra.video)
                BotonClaro("Copiar todo", Modifier.padding(vertical = 12.dp), R.drawable.i_copiar) { acc.copiar(lineas.joinToString("\n"), "Registro copiado") }
                Text(lineas.takeLast(120).reversed().joinToString("\n\n").ifBlank { "Todavía no hay movimientos." }, style = Letra.dato)
            }
        }
        null -> {}
    }
}

@Composable
private fun Grupo(t: String) = Text(t, Modifier.padding(top = 26.dp, bottom = 4.dp), style = Letra.grupo, color = Tenue)

@Composable
private fun Fila(titulo: String, dato: String, modifier: Modifier = Modifier, alFinal: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = Letra.ajuste)
            if (dato.isNotBlank()) { Spacer(Modifier.height(2.dp)); Text(dato, style = Letra.dato) }
        }
        alFinal()
    }

@Composable
private fun Valor(titulo: String, dato: String, valor: String, alTocar: () -> Unit) =
    Fila(titulo, dato, Modifier.clickable(role = Role.Button, onClick = alTocar)) { Text(valor, style = Letra.grupo, color = Ambar, maxLines = 1) }

@Composable
private fun Cambio(titulo: String, dato: String, si: Boolean, alCambiar: (Boolean) -> Unit) =
    Fila(titulo, dato, Modifier.toggleable(si, role = Role.Switch, onValueChange = alCambiar)) { Interruptor(si) }
