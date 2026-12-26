package pe.juancnr.ytdownloader.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import pe.juancnr.ytdownloader.R
import pe.juancnr.ytdownloader.Tarea
import pe.juancnr.ytdownloader.Tipo
import java.io.File

val R12 = RoundedCornerShape(12.dp)
val R10 = RoundedCornerShape(10.dp)

@Composable
fun Icono(@DrawableRes id: Int, tam: Dp = 22.dp, color: Color = Marfil, texto: String? = null, modifier: Modifier = Modifier) =
    Icon(painterResource(id), texto, modifier.size(tam), tint = color)

// ───────────────────────── Imagen que se colorea con el avance ─────────────────────────

private val EN_GRIS = ColorFilter.colorMatrix(ColorMatrix().apply {
    setToSaturation(0f)
    val m = this
    for (f in 0..2) for (c in 0..3) m[f, c] = m[f, c] * .5f
})

/** Miniatura, o las barras de color cuando el sitio no da una. */
@Composable
private fun Cuadro(modelo: Any?, gris: Boolean, modifier: Modifier) {
    var falla by remember(modelo) { mutableStateOf(modelo == null) }
    if (falla) Canvas(modifier) {
        val w = size.width / BARRAS.size
        BARRAS.forEachIndexed { i, c ->
            val l = (c.red * .3f + c.green * .59f + c.blue * .11f) * .45f
            drawRect(if (gris) Color(l, l, l) else c, Offset(i * w, 0f), Size(w + 1f, size.height))
        }
    } else AsyncImage(modelo, null, modifier, onError = { falla = true }, contentScale = ContentScale.Crop,
        colorFilter = if (gris) EN_GRIS else null)
}

/** La barra de progreso de la app: la imagen pasa de gris a color, de izquierda a derecha. */
@Composable
fun ImagenConAvance(modelo: Any?, avance: Float?, modifier: Modifier = Modifier, cabezal: Dp = 2.dp) {
    if (avance == null) { Cuadro(modelo, false, modifier); return }
    val a by animateFloatAsState(avance.coerceIn(0f, 1f), tween(450), label = "avance")
    Box(modifier) {
        Cuadro(modelo, true, Modifier.fillMaxSize())
        Cuadro(modelo, false, Modifier.fillMaxSize().drawWithContent { clipRect(right = size.width * a) { this@drawWithContent.drawContent() } })
        Canvas(Modifier.fillMaxSize()) {
            val g = cabezal.toPx()
            drawRect(Rojo, Offset((size.width * a - g / 2).coerceIn(0f, size.width - g), 0f), Size(g, size.height))
        }
    }
}

fun imagenDe(t: Tarea): Any? = when {
    t.miniaturaLocal.isNotBlank() && File(t.miniaturaLocal).exists() -> File(t.miniaturaLocal)
    t.miniatura.isNotBlank() -> t.miniatura
    t.archivo.isNotBlank() && t.tipo == Tipo.VIDEO -> File(t.archivo)
    else -> null
}

// ───────────────────────── Botones ─────────────────────────

@Composable
fun BotonGrande(texto: String, @DrawableRes icono: Int?, modifier: Modifier = Modifier, activo: Boolean = true, alTocar: () -> Unit) {
    val fondo by animateColorAsState(if (activo) Rojo else Superficie, label = "fondo")
    Row(modifier.fillMaxWidth().clip(R12).background(fondo).clickable(enabled = activo, role = Role.Button, onClick = alTocar)
        .heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        val c = if (activo) Negro else Tenue
        if (icono != null) Icono(icono, 22.dp, c)
        Text(texto, style = Letra.boton, color = c, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BotonClaro(texto: String, modifier: Modifier = Modifier, @DrawableRes icono: Int? = null, oscuro: Boolean = false, activo: Boolean = true, alTocar: () -> Unit) {
    val c = if (!activo) Tenue else if (oscuro) Marfil else Negro
    Row(modifier.clip(RoundedCornerShape(9.dp)).background(if (oscuro || !activo) Apagado.copy(alpha = .7f) else Marfil)
        .clickable(enabled = activo, role = Role.Button, onClick = alTocar).heightIn(min = 46.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (icono != null) Icono(icono, 20.dp, c)
        Text(texto, style = Letra.botonChico, color = c, maxLines = 1)
    }
}

@Composable
fun BotonIcono(@DrawableRes icono: Int, texto: String, modifier: Modifier = Modifier, fondo: Color = Color.Transparent, color: Color = Gris, tam: Dp = 48.dp, dibujo: Dp = 21.dp, redondo: Boolean = false, alTocar: () -> Unit) =
    Box(modifier.size(tam).clip(if (redondo) CircleShape else R12).background(fondo).clickable(role = Role.Button, onClick = alTocar),
        contentAlignment = Alignment.Center) { Icono(icono, dibujo, color, texto) }

// ───────────────────────── Selección ─────────────────────────

data class Opcion<T>(val valor: T, val texto: String, @DrawableRes val icono: Int? = null)

/** Dos o tres opciones lado a lado, con la elegida en claro. */
@Composable
fun <T> Segmentos(opciones: List<Opcion<T>>, elegida: T, modifier: Modifier = Modifier, alto: Dp = 46.dp, ancho: Dp? = null, alElegir: (T) -> Unit) {
    Row(modifier.clip(R12).background(Superficie).padding(4.dp)) {
        opciones.forEach { o ->
            val si = o.valor == elegida
            val fondo by animateColorAsState(if (si) Marfil else Color.Transparent, tween(160), label = "segmento")
            Row((if (ancho != null) Modifier.width(ancho) else Modifier.weight(1f)).height(alto).clip(RoundedCornerShape(9.dp)).background(fondo)
                .selectable(selected = si, role = Role.RadioButton) { alElegir(o.valor) },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                if (o.icono != null) Icono(o.icono, 19.dp, if (si) Negro else Gris)
                Text(o.texto, style = Letra.ficha, color = if (si) Negro else Gris, maxLines = 1)
            }
        }
    }
}

/** Celda de calidad o formato: nombre arriba, peso abajo. */
@Composable
fun RowScope.Celda(titulo: String, dato: String, elegida: Boolean, alTocar: () -> Unit) {
    val fondo by animateColorAsState(if (elegida) RojoHondo else Superficie, tween(160), label = "celda")
    Column(Modifier.weight(1f).clip(R10).background(fondo).border(BorderStroke(2.dp, if (elegida) Rojo else Color.Transparent), R10)
        .selectable(selected = elegida, role = Role.RadioButton, onClick = alTocar).heightIn(min = 60.dp).padding(horizontal = 13.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Text(titulo, style = Letra.calidad, maxLines = 1)
        if (dato.isNotBlank()) Text(dato, style = Letra.dato, color = if (elegida) Marfil else Gris, maxLines = 1)
    }
}

@Composable
fun Interruptor(si: Boolean, modifier: Modifier = Modifier) {
    val fondo by animateColorAsState(if (si) Verde else Apagado, tween(160), label = "interruptor")
    val x by animateDpAsState(if (si) 23.dp else 4.dp, tween(160), label = "perilla")
    Box(modifier.size(46.dp, 27.dp).clip(CircleShape).background(fondo)) {
        Box(Modifier.offset(x, 4.dp).size(19.dp).clip(CircleShape).background(if (si) Negro else Gris))
    }
}

@Composable
fun FilaInterruptor(texto: String, si: Boolean, @DrawableRes icono: Int, alCambiar: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(si, role = Role.Switch, onValueChange = alCambiar).heightIn(min = 52.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icono(icono, 22.dp, Gris)
        Text(texto, Modifier.weight(1f), style = Letra.cuerpo)
        Interruptor(si)
    }

@Composable
fun FilaValor(texto: String, valor: String, @DrawableRes icono: Int, alTocar: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = alTocar).heightIn(min = 52.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icono(icono, 22.dp, Gris)
        Text(texto, Modifier.weight(1f), style = Letra.cuerpo)
        Text(valor, style = Letra.grupo, color = Ambar, maxLines = 1)
    }

// ───────────────────────── Hojas ─────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Hoja(alCerrar: () -> Unit, contenido: @Composable () -> Unit) = ModalBottomSheet(
    onDismissRequest = alCerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Superficie, contentColor = Marfil, scrimColor = Color(0xB3000000), shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 4.dp).clip(CircleShape).background(Apagado)) },
) { Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * .84f).dp).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 10.dp)) { contenido() } }

@Composable
fun FilaHoja(texto: String, @DrawableRes icono: Int?, color: Color = Marfil, marcado: Boolean = false, alTocar: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = alTocar).heightIn(min = 54.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (icono != null) Icono(icono, 22.dp, if (color == Marfil) Gris else color)
        Text(texto, Modifier.weight(1f), style = Letra.ajuste, color = color)
        if (marcado) Icono(R.drawable.i_check, 21.dp, Verde, "Elegido")
    }

/** Elegir un valor de una lista corta. */
@Composable
fun <T> HojaOpciones(titulo: String, opciones: List<Pair<T, String>>, elegida: T, alCerrar: () -> Unit, alElegir: (T) -> Unit) = Hoja(alCerrar) {
    Text(titulo, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = Letra.video)
    opciones.forEach { (v, n) -> FilaHoja(n, null, marcado = v == elegida) { alElegir(v); alCerrar() } }
}

// ───────────────────────── Fila de video ─────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaVideo(modelo: Any?, titulo: String, dato: String, modifier: Modifier = Modifier, avance: Float? = null, colorDato: Color = Gris, alTocar: (() -> Unit)? = null, alMantener: (() -> Unit)? = null, elegida: Boolean = false, acciones: @Composable RowScope.() -> Unit = {}) =
    Row(modifier.fillMaxWidth().background(if (elegida) RojoHondo else Color.Transparent).then(if (alTocar != null) Modifier.combinedClickable(onLongClick = alMantener, onClick = alTocar) else Modifier).padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ImagenConAvance(modelo, avance, Modifier.size(104.dp, 59.dp).clip(RoundedCornerShape(5.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = Letra.fila, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(dato, Modifier.padding(top = 2.dp), style = Letra.dato, color = colorDato, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        acciones()
    }

@Composable
fun Casilla(si: Boolean, modifier: Modifier = Modifier) =
    Box(modifier.padding(horizontal = 10.dp).size(26.dp).clip(RoundedCornerShape(7.dp)).background(if (si) Verde else Apagado), contentAlignment = Alignment.Center) { if (si) Icono(R.drawable.i_check, 17.dp, Negro) }

/** Reemplaza el título mientras eliges varios archivos. */
@Composable
fun CabeceraEleccion(n: Int, dato: String, todos: Boolean, cerrar: () -> Unit, alTodos: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 18.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonIcono(R.drawable.i_cerrar, "Dejar de elegir", color = Marfil, alTocar = cerrar)
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(if (n == 1) "1 elegido" else "$n elegidos", style = Letra.video)
            Text(dato, style = Letra.apoyo)
        }
        BotonClaro(if (todos) "Ninguno" else "Todos", oscuro = true, alTocar = alTodos)
    }

data class Accion(val texto: String, @DrawableRes val icono: Int, val color: Color = Marfil, val hacer: () -> Unit)

/** Qué hacer con los elegidos, fijo abajo. */
@Composable
fun BarraAcciones(l: List<Accion>) = Row(Modifier.fillMaxWidth().background(Superficie).padding(horizontal = 6.dp, vertical = 6.dp)) {
    l.forEach { a ->
        Column(Modifier.weight(1f).clip(R12).clickable(role = Role.Button, onClick = a.hacer).heightIn(min = 60.dp).padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
            Icono(a.icono, 23.dp, a.color)
            Text(a.texto, style = Letra.pestana, color = a.color, maxLines = 1)
        }
    }
}

@Composable
fun Confirmar(titulo: String, texto: String, accion: String, @DrawableRes icono: Int, cerrar: () -> Unit, hacer: () -> Unit) = Hoja(cerrar) {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp)) {
        Text(titulo, style = Letra.tarea)
        Text(texto, Modifier.padding(top = 4.dp, bottom = 14.dp), style = Letra.apoyo)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonClaro("Conservar", Modifier.weight(1f), oscuro = true, alTocar = cerrar)
            BotonClaro(accion, Modifier.weight(1f), icono) { cerrar(); hacer() }
        }
    }
}

@Composable
fun Titular(texto: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.grupo) = Text(texto, modifier, style = estilo)

/** Zona tocable sin onda, para quitar el teclado al tocar afuera. */
@Composable
fun Modifier.toqueMudo(alTocar: () -> Unit) = clickable(remember { MutableInteractionSource() }, null, onClick = alTocar)

fun Modifier.describir(t: String) = semantics { contentDescription = t }
