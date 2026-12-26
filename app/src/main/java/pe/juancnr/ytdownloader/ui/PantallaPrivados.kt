package pe.juancnr.ytdownloader.ui

import android.app.Activity
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.juancnr.ytdownloader.Boveda
import pe.juancnr.ytdownloader.EstadoBoveda
import pe.juancnr.ytdownloader.Intento
import pe.juancnr.ytdownloader.Privado
import pe.juancnr.ytdownloader.R
import pe.juancnr.ytdownloader.Registro
import pe.juancnr.ytdownloader.Tarea
import pe.juancnr.ytdownloader.Trabajo
import pe.juancnr.ytdownloader.pesoVisible
import kotlin.math.sin
import kotlin.random.Random

private const val MINIMO = 4

/** Privados: crear la contraseña, abrir y ver lo guardado. [porGuardar] se cifra apenas se abre. */
@Composable
fun PantallaPrivados(porGuardar: List<Tarea>, alGuardar: () -> Unit, acc: Acciones, volver: () -> Unit) {
    val e by Boveda.estado.collectAsState()
    val act: Activity? = LocalContext.current as? Activity
    var cambiar by remember { mutableStateOf(false) }
    var golpe by remember { mutableIntStateOf(0) }
    var pideHuella by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        acc.proteger(true)
        // Salir de esta pantalla la cierra; girar el celular, no
        onDispose { acc.proteger(false); if (act?.isChangingConfigurations != true) { Boveda.cerrar(); volver() } }
    }
    LaunchedEffect(e.abierta, porGuardar) { if (e.abierta && porGuardar.isNotEmpty()) { acc.bloquear(porGuardar); alGuardar() } }
    LaunchedEffect(e.abierta, pideHuella) { if (e.abierta && pideHuella) { acc.activarHuella(); pideHuella = false } }
    BackHandler { if (cambiar) cambiar = false else volver() }

    Column(Modifier.fillMaxSize()) {
        val lista = e.abierta && !cambiar
        SenalCifrada(lista, golpe)
        when {
            !e.creada -> CrearClave("Crea tu contraseña", porGuardar.size, true, acc, volver) { clave, huella -> Boveda.crear(clave); pideHuella = huella }
            lista -> ListaPrivada(e, acc, volver) { cambiar = true }
            e.abierta -> CrearClave("Pon una contraseña nueva", 0, false, acc, { cambiar = false }) { clave, _ -> if (Boveda.cambiarClave(clave)) acc.avisar("Contraseña cambiada"); cambiar = false }
            else -> Puerta(e, porGuardar.size, acc, volver) { golpe++ }
        }
    }
}

/** Las barras de color con las líneas corridas, como un canal codificado. Al abrir se alinean. */
@Composable
private fun SenalCifrada(abierta: Boolean, golpe: Int) {
    val arriba = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val alto by animateDpAsState(if (abierta) arriba else (LocalConfiguration.current.screenHeightDp * .19f).dp, tween(420), label = "alto")
    val orden by animateFloatAsState(if (abierta) 0f else 1f, tween(420), label = "orden")
    val sacudida = remember { Animatable(0f) }
    LaunchedEffect(golpe) { if (golpe > 0) { sacudida.snapTo(1f); sacudida.animateTo(0f, tween(520)) } }
    val corrida = remember { Random(7).let { r -> List(24) { (r.nextInt(-10, 11)) / 10f } } }
    Canvas(Modifier.fillMaxWidth().height(alto).clipToBounds()) {
        val w = size.width / 7; val h = size.height / corrida.size
        corrida.forEachIndexed { f, c ->
            val dx = (c * 2.2f * orden + sin(f * 2.4f) * sacudida.value * .9f) * w
            for (i in -7..13) {
                val x = i * w + dx
                if (x < size.width && x + w > 0) drawRect(BARRAS[Math.floorMod(i, 7)], Offset(x, f * h), Size(w + .6f, h + .6f))
            }
        }
        drawRect(Color(0x73000000), size = Size(size.width, arriba.toPx().coerceAtMost(size.height)))
    }
}

@Composable
private fun CampoClave(valor: String, sugerencia: String, ver: Boolean, alVer: () -> Unit, ultimo: Boolean, modifier: Modifier = Modifier, alEnviar: () -> Unit = {}, alCambiar: (String) -> Unit) =
    Row(modifier.fillMaxWidth().clip(R12).background(Superficie).heightIn(min = 58.dp).padding(start = 16.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(valor, { alCambiar(it.take(64)) }, Modifier.weight(1f).padding(vertical = 14.dp).describir(sugerencia), textStyle = Letra.campo, singleLine = true, cursorBrush = SolidColor(Rojo),
            visualTransformation = if (ver) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (ultimo) ImeAction.Done else ImeAction.Next, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { alEnviar() }),
            decorationBox = { c -> Box(contentAlignment = Alignment.CenterStart) { if (valor.isEmpty()) Text(sugerencia, style = Letra.campo, color = Tenue, maxLines = 1, overflow = TextOverflow.Ellipsis); c() } })
        BotonIcono(if (ver) R.drawable.i_ocultar else R.drawable.i_ver, if (ver) "Ocultar contraseña" else "Ver contraseña", alTocar = alVer)
    }

private fun cuantos(n: Int) = if (n == 1) "1 archivo espera para bloquearse." else "$n archivos esperan para bloquearse."

@Composable
private fun CrearClave(titulo: String, esperan: Int, nueva: Boolean, acc: Acciones, volver: () -> Unit, guardar: (String, Boolean) -> Unit) {
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }
    var ver by remember { mutableStateOf(false) }; var ocupado by remember { mutableStateOf(false) }
    val hay = remember { acc.hayHuella() }
    var huella by remember { mutableStateOf(hay && nueva) }
    val foco = LocalFocusManager.current; val alcance = rememberCoroutineScope()
    val lista = a.length >= MINIMO && a == b && !ocupado
    fun enviar() {
        if (!lista) return
        foco.clearFocus(); ocupado = true
        alcance.launch {
            val bien = withContext(Dispatchers.Default) { runCatching { guardar(a, huella) }.onFailure { Registro.anotar("Privados: $it") }.isSuccess }
            ocupado = false
            if (!bien) acc.avisar("No se pudo guardar la contraseña")
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 20.dp, bottom = 20.dp)) {
        Text(titulo, style = Letra.portada)
        if (nueva) Text("Los archivos que bloquees salen de la galería y de Descargas, y quedan cifrados dentro de la app.", Modifier.padding(top = 6.dp), style = Letra.apoyo)
        if (esperan > 0) Text(cuantos(esperan), Modifier.padding(top = 6.dp), style = Letra.apoyo, color = Marfil)
        Spacer(Modifier.height(16.dp))
        CampoClave(a, "Contraseña", ver, { ver = !ver }, false) { a = it }
        CampoClave(b, "Repite la contraseña", ver, { ver = !ver }, true, Modifier.padding(top = 10.dp), ::enviar) { b = it }
        Text(when {
            a.isNotEmpty() && a.length < MINIMO -> "Usa $MINIMO letras o números como mínimo."
            b.isNotEmpty() && b.length >= a.length && a != b -> "Las dos contraseñas no coinciden."
            else -> "Letras, números o los dos. $MINIMO como mínimo."
        }, Modifier.padding(top = 8.dp), style = Letra.dato, color = if (b.isNotEmpty() && b.length >= a.length && a != b) Ambar else Gris)
        if (hay && nueva) FilaInterruptor("Entrar también con tu huella", huella, R.drawable.i_huella) { huella = it }
        if (nueva) Text("Anótala en un lugar seguro. Nadie puede recuperarla, ni la app. Si desinstalas la app o borras sus datos, lo bloqueado se pierde.", Modifier.padding(top = 8.dp), style = Letra.apoyo, color = Ambar)
        Spacer(Modifier.height(16.dp))
        BotonGrande(if (ocupado) "Guardando" else if (nueva) "Crear contraseña" else "Cambiar contraseña", R.drawable.i_candado, activo = lista, alTocar = ::enviar)
        BotonClaro("Volver", Modifier.fillMaxWidth().padding(top = 10.dp), oscuro = true, alTocar = volver)
    }
}

@Composable
private fun Puerta(e: EstadoBoveda, esperan: Int, acc: Acciones, volver: () -> Unit, alFallar: () -> Unit) {
    var clave by remember { mutableStateOf("") }; var ver by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }; var olvido by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }; var espera by remember { mutableIntStateOf(0) }
    val foco = LocalFocusManager.current; val alcance = rememberCoroutineScope()
    val toque = LocalHapticFeedback.current; val ciclo = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { if (Boveda.estado.value.huella) { ciclo.lifecycle.withResumed { }; delay(250); acc.abrirConHuella() } }
    LaunchedEffect(espera > 0) { while (espera > 0) { delay(1000); espera-- } }
    fun enviar() {
        if (clave.isEmpty() || ocupado || espera > 0) return
        ocupado = true
        alcance.launch {
            val r = withContext(Dispatchers.Default) { runCatching { Boveda.abrir(clave) }.onFailure { Registro.anotar("Privados, abrir: $it") } }
            ocupado = false
            when (val i = r.getOrNull()) {
                null -> aviso = "La contraseña es correcta, pero no se pudo leer la lista. Revisa Ajustes, Registro."
                Intento.Bien -> foco.clearFocus()
                is Intento.Mala -> { aviso = if (i.quedan == 1) "Contraseña incorrecta. Queda 1 intento antes de esperar." else "Contraseña incorrecta. Quedan ${i.quedan} intentos."; clave = "" }
                is Intento.Espera -> { aviso = ""; espera = i.segundos; clave = "" }
            }
            if (r.getOrNull() !is Intento.Bien) { toque.performHapticFeedback(HapticFeedbackType.LongPress); alFallar() }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 20.dp, bottom = 20.dp)) {
        Text("Privados", style = Letra.portada)
        Text(if (esperan > 0) cuantos(esperan) else "Escribe tu contraseña para ver lo que bloqueaste.", Modifier.padding(top = 6.dp), style = Letra.apoyo)
        e.trabajo?.let { Avanza(it, Modifier.padding(top = 14.dp)) }
        Spacer(Modifier.height(16.dp))
        CampoClave(clave, "Contraseña", ver, { ver = !ver }, true, alEnviar = ::enviar) { clave = it; aviso = "" }
        val nota = if (espera > 0) "Demasiados intentos. Prueba otra vez en ${if (espera >= 120) "${espera / 60} min" else "$espera s"}." else aviso
        if (nota.isNotBlank()) Text(nota, Modifier.padding(top = 8.dp), style = Letra.apoyo, color = Ambar)
        Spacer(Modifier.height(10.dp))
        BotonGrande(if (ocupado) "Abriendo" else "Abrir", R.drawable.i_abierto, activo = clave.isNotEmpty() && !ocupado && espera == 0, alTocar = ::enviar)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonClaro("Volver", Modifier.weight(1f), oscuro = true, alTocar = volver)
            if (e.huella) BotonClaro("Usar huella", Modifier.weight(1f), R.drawable.i_huella, oscuro = true, alTocar = acc.abrirConHuella)
        }
        Text("Olvidé mi contraseña", Modifier.padding(top = 8.dp).clickable { olvido = true }.padding(vertical = 14.dp), style = Letra.apoyo)
    }
    if (olvido) Hoja({ olvido = false }) {
        var seguro by remember { mutableStateOf(false) }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (seguro) "¿Borrar todo lo bloqueado?" else "Olvidé mi contraseña", style = Letra.video)
            Text(when {
                seguro -> "Se borran para siempre los archivos de Privados y la contraseña. No se puede deshacer."
                e.huella -> "Entra con tu huella, toca ⋮ y elige Cambiar contraseña. Tus archivos se quedan donde están."
                else -> "La contraseña es la única llave de esos archivos y no está guardada en ningún lado, así que no se puede recuperar. Si ya no la recuerdas, solo queda borrar Privados y empezar de nuevo."
            }, style = Letra.apoyo)
            if (seguro) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonClaro("Conservar", Modifier.weight(1f), oscuro = true) { olvido = false }
                BotonClaro("Borrar todo", Modifier.weight(1f), R.drawable.i_borrar) { olvido = false; Boveda.borrarTodo() }
            } else {
                if (e.huella) BotonGrande("Usar huella", R.drawable.i_huella) { olvido = false; acc.abrirConHuella() }
                BotonClaro("Borrar Privados", Modifier.fillMaxWidth(), oscuro = true) { seguro = true }
            }
        }
    }
}

@Composable
private fun Avanza(t: Trabajo, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    Text(if (t.total == 1) t.texto else "${t.texto} ${t.hechos} de ${t.total}", style = Letra.grupo)
    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Apagado)) {
        Box(Modifier.fillMaxWidth(t.avance.coerceIn(0f, 1f)).height(6.dp).background(Rojo))
    }
    Text("No cierres la app hasta que termine.", style = Letra.dato)
}

/** La miniatura también está cifrada: se abre en memoria, solo para mostrarla. */
@Composable
private fun miniaturaDe(id: String): Any? = produceState<Any?>(null, id) {
    value = withContext(Dispatchers.IO) { Boveda.miniatura(id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
}.value

@Composable
private fun ListaPrivada(e: EstadoBoveda, acc: Acciones, volver: () -> Unit, cambiar: () -> Unit) {
    val items = remember(e.items) { e.items.sortedByDescending { it.t.terminada } }
    var elegidos by remember { mutableStateOf<Set<String>?>(null) }
    var menu by remember { mutableStateOf<Privado?>(null) }
    var opciones by remember { mutableStateOf(false) }; var borrar by remember { mutableStateOf<List<Privado>>(emptyList()) }
    val marcados = items.filter { it.t.id in elegidos.orEmpty() }
    val toque = LocalHapticFeedback.current
    fun marcar(p: Privado) { val s = elegidos.orEmpty(); elegidos = (if (p.t.id in s) s - p.t.id else s + p.t.id).ifEmpty { null } }
    BackHandler(elegidos != null) { elegidos = null }

    Column(Modifier.fillMaxSize()) {
        if (elegidos != null) CabeceraEleccion(marcados.size, pesoVisible(marcados.sumOf { it.t.bytes }), marcados.size == items.size, { elegidos = null }) {
            elegidos = if (marcados.size == items.size) null else items.map { it.t.id }.toSet()
        } else Row(Modifier.padding(start = 6.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonIcono(R.drawable.i_atras, "Volver a Archivos", color = Marfil, alTocar = volver)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Privados", style = Letra.portada)
                if (items.isNotEmpty()) Text((if (items.size == 1) "1 archivo" else "${items.size} archivos") + ", " + pesoVisible(items.sumOf { it.t.bytes }), Modifier.padding(top = 3.dp), style = Letra.apoyo)
            }
            BotonIcono(R.drawable.i_mas, "Opciones de Privados", color = Marfil, dibujo = 24.dp) { opciones = true }
        }
        LazyColumn(Modifier.weight(1f)) {
            e.trabajo?.let { t -> item(key = "trabajo") { Avanza(t, Modifier.padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 8.dp)) } }
            if (items.isEmpty() && e.trabajo == null) item(key = "vacio") {
                Text("Todavía no bloqueas nada. En Archivos, mantén presionado un video, elige los que quieras y toca Bloquear.", Modifier.padding(horizontal = 18.dp, vertical = 14.dp), style = Letra.apoyo)
            }
            item(key = "aire") { Spacer(Modifier.height(8.dp)) }
            items(items, key = { it.t.id }) { p ->
                val si = p.t.id in elegidos.orEmpty()
                FilaVideo(miniaturaDe(p.t.id), p.t.nombreVisible, datoArchivo(p.t), Modifier.animateItem(), elegida = si,
                    alTocar = { if (elegidos != null) marcar(p) else acc.reproducirPrivado(p.t) },
                    alMantener = { toque.performHapticFeedback(HapticFeedbackType.LongPress); marcar(p) }) {
                    if (elegidos != null) Casilla(si) else BotonIcono(R.drawable.i_mas, "Opciones de ${p.t.nombreVisible}", tam = 44.dp, dibujo = 23.dp) { menu = p }
                }
            }
            item(key = "fin") { Spacer(Modifier.height(16.dp)) }
        }
        if (elegidos != null) BarraAcciones(listOf(
            Accion("Quitar bloqueo", R.drawable.i_abierto) { acc.sacar(marcados); elegidos = null },
            Accion("Borrar", R.drawable.i_borrar, Rojo) { borrar = marcados },
        ))
    }
    menu?.let { p -> Hoja({ menu = null }) {
        Text(p.t.nombreVisible, Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 10.dp), style = Letra.tarea, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FilaHoja("Reproducir", R.drawable.i_play) { menu = null; acc.reproducirPrivado(p.t) }
        FilaHoja("Quitar bloqueo y devolver a Descargas", R.drawable.i_abierto) { menu = null; acc.sacar(listOf(p)) }
        FilaHoja("Elegir varios", R.drawable.i_varios) { menu = null; elegidos = setOf(p.t.id) }
        FilaHoja("Borrar", R.drawable.i_borrar, Rojo) { menu = null; borrar = listOf(p) }
    } }
    val lista = borrar
    if (lista.isNotEmpty()) Confirmar(if (borrar.size == 1) "¿Borrar este archivo?" else "¿Borrar ${borrar.size} archivos?", "Se quitan de tu celular para siempre. No se puede deshacer.", "Borrar", R.drawable.i_borrar, { borrar = emptyList() }) {
        acc.borrarPrivados(lista); elegidos = null
    }
    if (opciones) Hoja({ opciones = false }) {
        Text("Privados", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = Letra.video)
        FilaHoja("Cambiar contraseña", R.drawable.i_llave) { opciones = false; cambiar() }
        if (e.huella) FilaHoja("Dejar de usar la huella", R.drawable.i_huella) { opciones = false; Boveda.quitarHuella() }
        else if (acc.hayHuella()) FilaHoja("Entrar con tu huella", R.drawable.i_huella) { opciones = false; acc.activarHuella() }
        FilaHoja("Cerrar ahora", R.drawable.i_candado) { opciones = false; volver() }
    }
}
