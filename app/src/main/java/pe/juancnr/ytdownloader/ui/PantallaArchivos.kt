package pe.juancnr.ytdownloader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pe.juancnr.ytdownloader.Fase
import pe.juancnr.ytdownloader.R
import pe.juancnr.ytdownloader.Tarea
import pe.juancnr.ytdownloader.Tipo
import pe.juancnr.ytdownloader.pesoVisible
import pe.juancnr.ytdownloader.tiempoVisible
import java.text.Normalizer

private fun llano(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

@Composable
fun PantallaArchivos(tareas: List<Tarea>, acc: Acciones) {
    var privados by rememberSaveable { mutableStateOf(false) }
    var porGuardar by remember { mutableStateOf<List<Tarea>>(emptyList()) }
    if (privados) PantallaPrivados(porGuardar, { porGuardar = emptyList() }, acc) { porGuardar = emptyList(); privados = false }
    else Publicos(tareas, acc) { l -> porGuardar = l; privados = true }
}

internal fun datoArchivo(t: Tarea) = listOf(t.formatoVisible, if (t.duracion > 0) tiempoVisible(t.duracion) else "", pesoVisible(t.bytes)).filter { it.isNotBlank() }.joinToString(", ")

@Composable
private fun Publicos(tareas: List<Tarea>, acc: Acciones, irAPrivados: (List<Tarea>) -> Unit) {
    val todos = remember(tareas) { tareas.filter { it.fase == Fase.LISTA }.sortedByDescending { it.terminada } }
    var filtro by rememberSaveable { mutableStateOf(0) }
    var texto by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf<Tarea?>(null) }
    var elegidos by remember { mutableStateOf<Set<String>?>(null) }
    var borrar by remember { mutableStateOf(false) }
    val vista = remember(todos, filtro, texto) {
        val b = llano(texto.trim())
        todos.filter { (filtro == 0 || (it.tipo == Tipo.VIDEO) == (filtro == 1)) && (b.isEmpty() || b in llano("${it.titulo} ${it.autor} ${it.sitio}")) }
    }
    val videos = todos.count { it.tipo == Tipo.VIDEO }; val audios = todos.size - videos
    val marcados = todos.filter { it.id in elegidos.orEmpty() }
    val toque = LocalHapticFeedback.current
    fun marcar(t: Tarea) { val e = elegidos.orEmpty(); elegidos = (if (t.id in e) e - t.id else e + t.id).ifEmpty { null } }
    BackHandler(elegidos != null) { elegidos = null }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (elegidos != null) CabeceraEleccion(marcados.size, pesoVisible(marcados.sumOf { it.bytes }), marcados.size == vista.size, { elegidos = null }) {
            elegidos = if (marcados.size == vista.size) null else vista.map { it.id }.toSet()
        }
        LazyColumn(Modifier.weight(1f)) {
            if (elegidos == null) item(key = "titulo") {
                Row(Modifier.padding(horizontal = 18.dp).padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Archivos", style = Letra.portada)
                        if (todos.isNotEmpty()) Text(listOfNotNull(cuenta(videos, "video"), cuenta(audios, "audio")).joinToString(" y ") + ", " + pesoVisible(todos.sumOf { it.bytes }), Modifier.padding(top = 5.dp), style = Letra.apoyo)
                    }
                    BotonClaro("Privados", icono = R.drawable.i_candado, oscuro = true) { irAPrivados(emptyList()) }
                }
            }
            if (todos.isEmpty()) item(key = "vacio") {
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 8.dp)) {
                    Text("Aquí verás lo que descargues. También queda en la carpeta Descargas, dentro de YT_DOWNLOADER.", style = Letra.apoyo)
                    BotonGrande("Descargar un video", R.drawable.i_descargar, Modifier.padding(top = 20.dp), alTocar = acc.irADescargar)
                }
            }
            if (todos.isNotEmpty()) item(key = "filtros") {
                Column(Modifier.padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 6.dp)) {
                    Row(Modifier.fillMaxWidth().clip(R12).background(Superficie).heightIn(min = 50.dp).padding(start = 14.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icono(R.drawable.i_buscar, 20.dp, Tenue)
                        BasicTextField(texto, { texto = it }, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp).describir("Buscar"), textStyle = Letra.campo, singleLine = true, cursorBrush = SolidColor(Rojo),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            decorationBox = { c -> Box(contentAlignment = Alignment.CenterStart) { if (texto.isEmpty()) Text("Buscar", style = Letra.campo, color = Tenue); c() } })
                        if (texto.isNotEmpty()) BotonIcono(R.drawable.i_cerrar, "Borrar búsqueda", dibujo = 18.dp) { texto = "" }
                    }
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Todo", "Videos", "Audio").forEachIndexed { k, n ->
                            val si = filtro == k
                            Box(Modifier.clip(CircleShape).background(if (si) Marfil else Superficie).selectable(si, role = Role.Tab) { filtro = k }.heightIn(min = 40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                Text(n, style = Letra.ficha, color = if (si) Negro else Gris)
                            }
                        }
                    }
                }
            }
            items(vista, key = { it.id }) { t ->
                val si = t.id in elegidos.orEmpty()
                FilaVideo(imagenDe(t), t.nombreVisible, datoArchivo(t), Modifier.animateItem(), elegida = si,
                    alTocar = { if (elegidos != null) marcar(t) else acc.reproducir(t) },
                    alMantener = { toque.performHapticFeedback(HapticFeedbackType.LongPress); marcar(t) }) {
                    if (elegidos != null) Casilla(si) else BotonIcono(R.drawable.i_mas, "Opciones de ${t.nombreVisible}", tam = 44.dp, dibujo = 23.dp) { menu = t }
                }
            }
            if (todos.isNotEmpty() && vista.isEmpty()) item(key = "nada") {
                Text(if (texto.isBlank()) "No tienes archivos de este tipo." else "Nada coincide con “${texto.trim()}”.", Modifier.padding(18.dp), style = Letra.apoyo)
            }
            item(key = "fin") { Spacer(Modifier.height(16.dp)) }
        }
        if (elegidos != null) BarraAcciones(listOf(
            Accion("Bloquear", R.drawable.i_candado) { val l = marcados; elegidos = null; irAPrivados(l) },
            Accion("Compartir", R.drawable.i_compartir) { acc.compartirVarios(marcados); elegidos = null },
            Accion("Borrar", R.drawable.i_borrar, Rojo) { borrar = true },
        ))
    }
    menu?.let { t -> MenuArchivo(t, acc, { menu = null; irAPrivados(listOf(t)) }, { elegidos = setOf(t.id) }) { menu = null } }
    if (borrar) Confirmar(if (marcados.size == 1) "¿Borrar este archivo?" else "¿Borrar ${marcados.size} archivos?", "Se quitan de tu celular. No se puede deshacer.", "Borrar", R.drawable.i_borrar, { borrar = false }) {
        val l = marcados; elegidos = null; acc.borrarVarios(l)
    }
}

internal fun cuenta(n: Int, que: String) = when (n) { 0 -> null; 1 -> "1 $que"; else -> "$n ${que}s" }

@Composable
private fun MenuArchivo(t: Tarea, acc: Acciones, bloquear: () -> Unit, elegirVarios: () -> Unit, cerrar: () -> Unit) {
    var borrar by remember { mutableStateOf(false) }
    Hoja(cerrar) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp)) {
            Text(if (borrar) "¿Borrar este archivo?" else t.nombreVisible, style = Letra.tarea, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (borrar) "“${t.nombreVisible.take(60)}” se quita de tu celular. No se puede deshacer." else listOf(t.autor, t.sitio).filter { it.isNotBlank() }.distinct().joinToString(", ").ifBlank { t.formatoVisible },
                Modifier.padding(top = 4.dp), style = Letra.apoyo)
        }
        if (borrar) Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonClaro("Conservar", Modifier.weight(1f), oscuro = true) { borrar = false }
            BotonClaro("Borrar", Modifier.weight(1f), R.drawable.i_borrar) { cerrar(); acc.borrar(t) }
        } else {
            FilaHoja("Reproducir", R.drawable.i_play) { cerrar(); acc.reproducir(t) }
            FilaHoja("Bloquear con contraseña", R.drawable.i_candado) { cerrar(); bloquear() }
            FilaHoja("Compartir", R.drawable.i_compartir) { cerrar(); acc.compartir(t) }
            FilaHoja("Abrir con otra app", R.drawable.i_abrir) { cerrar(); acc.abrirCon(t) }
            if (t.url.isNotBlank()) {
                FilaHoja("Copiar link", R.drawable.i_copiar) { cerrar(); acc.copiar(t.url, "Link copiado") }
                FilaHoja("Descargar en otro formato", R.drawable.i_descargar) { cerrar(); acc.irADescargar(); acc.leer(t.url, false) }
            }
            FilaHoja("Elegir varios", R.drawable.i_varios) { cerrar(); elegirVarios() }
            FilaHoja("Borrar", R.drawable.i_borrar, Rojo) { borrar = true }
        }
    }
}
