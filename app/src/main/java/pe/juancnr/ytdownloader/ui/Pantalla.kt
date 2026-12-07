package pe.juancnr.ytdownloader.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.juancnr.ytdownloader.EstadoUi
import pe.juancnr.ytdownloader.Motor
import pe.juancnr.ytdownloader.Tono

/** Acciones que la pantalla pide a la actividad. */
class Acciones(
    val alCambiarUrl: (String) -> Unit,
    val alPegar: () -> Unit,
    val alLimpiar: () -> Unit,
    val alElegirCalidad: (String) -> Unit,
    val alElegirFormato: (String) -> Unit,
    val alDescargar: () -> Unit,
    val alCancelar: () -> Unit,
    val alActualizar: () -> Unit,
    val alCambiarNightly: (Boolean) -> Unit,
    val alCambiarVibrar: (Boolean) -> Unit,
    val alAbrirArchivo: () -> Unit,
)

@Composable
fun Pantalla(
    ui: EstadoUi,
    url: String,
    calidad: String,
    formato: String,
    nightly: Boolean,
    vibrar: Boolean,
    acc: Acciones,
) {
    val vista = LocalView.current
    fun toque(fuerte: Boolean = false) {
        if (!vibrar) return
        val tipo = if (fuerte && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        vista.performHapticFeedback(tipo)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Negro)
            .imePadding()
    ) {
        // Franja roja + cabecera, debajo de la barra de estado
        Box(Modifier.fillMaxWidth().background(Rojo).statusBarsPadding().height(4.dp))
        Cabecera(ui)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(2.dp))

            TarjetaYT("🔗  URL DEL VIDEO") {
                OutlinedTextField(
                    value = url,
                    onValueChange = { toque(); acc.alCambiarUrl(it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("https://youtu.be/…", fontFamily = Mono, color = Apagado) },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Mono, fontSize = 15.sp, color = Texto),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { toque(true); acc.alDescargar() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Rojo,
                        unfocusedBorderColor = Borde,
                        cursorColor = Rojo,
                        focusedContainerColor = Entrada,
                        unfocusedContainerColor = Entrada,
                    ),
                    shape = RoundedCornerShape(8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotonPlano("⎘  PEGAR", Rojo, Modifier.weight(1f)) { toque(); acc.alPegar() }
                    BotonPlano("✕  LIMPIAR", Apagado, Modifier.weight(1f)) { toque(); acc.alLimpiar() }
                }
                Text(
                    "También puedes usar Compartir → YT_DOWNLOADER desde la app de YouTube.",
                    color = Apagado, fontSize = 12.sp,
                )
            }

            TarjetaYT("⚙  CALIDAD") {
                Chips(Motor.CALIDADES, calidad, habilitado = formato != "mp3 (audio)") {
                    toque(); acc.alElegirCalidad(it)
                }
            }

            TarjetaYT("🎞  FORMATO") {
                Chips(Motor.FORMATOS, formato) { toque(); acc.alElegirFormato(it) }
            }

            TarjetaYT("📊  PROGRESO") {
                val pct by animateFloatAsState(ui.progreso.coerceIn(0f, 1f), label = "progreso")
                Text(
                    ui.estado, fontFamily = Mono, fontSize = 13.sp,
                    color = colorTono(ui.tono), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Superficie)
                        .border(1.dp, Borde, RoundedCornerShape(7.dp))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(pct)
                            .height(14.dp)
                            .background(if (ui.tono == Tono.EXITO) Exito else Rojo)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (ui.descargando) "${(pct * 100).toInt()}%" else "",
                        color = Apagado, fontFamily = Mono, fontSize = 12.sp,
                    )
                    Text(ui.velocidad, color = Aviso, fontFamily = Mono, fontSize = 12.sp)
                }
                if (ui.ultimoArchivo != null && !ui.descargando) {
                    BotonPlano("▶  ABRIR ARCHIVO", Exito, Modifier.fillMaxWidth()) { toque(); acc.alAbrirArchivo() }
                }
            }

            TarjetaYT("🛠  MOTOR") {
                Text(
                    "yt-dlp ${ui.ytdlpVersion}\nGuarda en: Download/YT_DOWNLOADER",
                    color = Apagado, fontFamily = Mono, fontSize = 12.sp,
                )
                BotonPlano(
                    if (ui.actualizando) "⟳  ACTUALIZANDO…" else "⟳  ACTUALIZAR MOTOR",
                    Naranja, Modifier.fillMaxWidth(),
                    habilitado = ui.motorListo && !ui.descargando && !ui.actualizando,
                ) { toque(); acc.alActualizar() }
                Interruptor("Canal nightly (más reciente, menos probado)", nightly) {
                    toque(); acc.alCambiarNightly(it)
                }
                Interruptor("Vibración al tocar", vibrar) { acc.alCambiarVibrar(it); if (it) vista.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
            }

            TarjetaYT("📋  LOG") {
                val scrollLog = rememberScrollState()
                LaunchedEffect(ui.log.size) { scrollLog.scrollTo(scrollLog.maxValue) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF050505))
                        .verticalScroll(scrollLog)
                        .padding(8.dp)
                ) {
                    Text(
                        ui.log.takeLast(120).joinToString("\n"),
                        color = Consola, fontFamily = Mono, fontSize = 11.sp, lineHeight = 15.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Botón principal en la zona del pulgar, sobre la barra de gestos
        Box(
            Modifier
                .fillMaxWidth()
                .background(Negro)
                .border(BorderStroke(1.dp, Borde))
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (ui.descargando) {
                Button(
                    onClick = { toque(true); acc.alCancelar() },
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3A), contentColor = Texto),
                ) { Text("■   CANCELAR", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            } else {
                Button(
                    onClick = { toque(true); acc.alDescargar() },
                    enabled = ui.motorListo && !ui.actualizando,
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Rojo, contentColor = Negro,
                        disabledContainerColor = Color(0xFF3A3A3A), disabledContentColor = Apagado,
                    ),
                ) {
                    Text(
                        if (ui.preparando) "⏳  PREPARANDO MOTOR…" else "⬇   DESCARGAR VIDEO   ⬇",
                        fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun Cabecera(ui: EstadoUi) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "▶ YT_DOWNLOADER", color = Texto, fontFamily = Mono,
                fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f),
            )
            Text("v3.1", color = Rojo, fontFamily = Mono, fontSize = 12.sp)
        }
        val ok = ui.quickJs && ui.ffmpeg
        Text(
            "yt-dlp ${ui.ytdlpVersion}  ·  QuickJS ${marca(ui.quickJs)}  ·  ffmpeg ${marca(ui.ffmpeg)}",
            color = if (ui.preparando) Apagado else if (ok) Exito else Aviso,
            fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun marca(b: Boolean) = if (b) "✔" else "✘"

private fun colorTono(t: Tono) = when (t) {
    Tono.NEUTRO -> Apagado
    Tono.AVISO -> Aviso
    Tono.EXITO -> Exito
    Tono.ERROR -> Rojo
}

@Composable
private fun TarjetaYT(titulo: String, contenido: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Tarjeta)
            .border(1.dp, Borde, RoundedCornerShape(12.dp))
    ) {
        Text(
            titulo, color = Rojo, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().background(CabeceraTarjeta).padding(horizontal = 14.dp, vertical = 9.dp),
        )
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { contenido() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(opciones: List<String>, elegido: String, habilitado: Boolean = true, alElegir: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        opciones.forEach { op ->
            val sel = op == elegido
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel && habilitado) Rojo else Entrada)
                    .border(1.dp, if (sel) Rojo else Borde, RoundedCornerShape(8.dp))
                    .clickable(enabled = habilitado) { alElegir(op) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    op, fontFamily = Mono, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = when {
                        !habilitado -> Borde
                        sel -> Negro
                        else -> Texto
                    },
                )
            }
        }
    }
}

@Composable
private fun BotonPlano(
    texto: String,
    color: Color,
    modifier: Modifier = Modifier,
    habilitado: Boolean = true,
    alTocar: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Superficie)
            .border(1.dp, if (habilitado) color else Borde, RoundedCornerShape(8.dp))
            .clickable(enabled = habilitado, onClick = alTocar)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = if (habilitado) color else Apagado, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Interruptor(texto: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { alCambiar(!valor) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, color = Texto, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = valor,
            onCheckedChange = alCambiar,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Negro, checkedTrackColor = Rojo,
                uncheckedThumbColor = Apagado, uncheckedTrackColor = Superficie, uncheckedBorderColor = Borde,
            ),
        )
    }
}
