package pe.juancnr.ytdownloader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pe.juancnr.ytdownloader.Ajustes
import pe.juancnr.ytdownloader.EstadoMotor
import pe.juancnr.ytdownloader.Eleccion
import pe.juancnr.ytdownloader.Fase
import pe.juancnr.ytdownloader.FaseMotor
import pe.juancnr.ytdownloader.InfoVideo
import pe.juancnr.ytdownloader.Lector
import pe.juancnr.ytdownloader.Lectura
import pe.juancnr.ytdownloader.R
import pe.juancnr.ytdownloader.Tarea
import pe.juancnr.ytdownloader.Tipo
import pe.juancnr.ytdownloader.extraerLinks
import pe.juancnr.ytdownloader.faltanVisible
import pe.juancnr.ytdownloader.hostDe
import pe.juancnr.ytdownloader.pesoVisible
import pe.juancnr.ytdownloader.tiempoVisible

@Composable
fun PantallaDescargar(lectura: Lectura, tareas: List<Tarea>, foco: String?, motor: EstadoMotor, acc: Acciones) {
    val pendientes = tareas.filter { it.fase != Fase.LISTA }
    val portada = remember(tareas, foco) { elegirPortada(tareas, foco) }
    BackHandler(lectura !is Lectura.Vacia) { Lector.cerrar() }
    when (lectura) {
        is Lectura.Leyendo -> Leyendo(lectura.url, motor)
        is Lectura.ConVideo -> ConVideo(lectura.info, lectura.e, acc)
        is Lectura.ConLista -> ConLista(lectura, acc)
        is Lectura.Fallo -> Fallo(lectura, acc)
        Lectura.Vacia -> if (portada == null) Vacia(motor, acc) else EnCurso(portada, pendientes.filter { it.id != portada.id }, acc)
    }
}

/** Primero lo que está bajando; después lo último que terminó, se pausó o falló. */
private fun elegirPortada(l: List<Tarea>, foco: String?): Tarea? =
    l.filter { it.fase.activa }.minByOrNull { it.creada }
        ?: l.filter { it.fase == Fase.EN_COLA }.minByOrNull { it.creada }
        ?: l.firstOrNull { it.id == foco }
        ?: l.filter { it.fase == Fase.PAUSADA || it.fase == Fase.ERROR }.maxByOrNull { it.creada }

// ───────────────────────── Barras de color ─────────────────────────

/** Cuelgan del borde de arriba y apuntan al campo del link. Mientras se lee uno, suben y bajan. */
@Composable
private fun BarrasDeColor(alto: Dp, leyendo: Boolean, modifier: Modifier = Modifier) {
    var visto by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { visto = true }
    val caida by animateFloatAsState(if (visto) 1f else 0f, spring(dampingRatio = .8f, stiffness = 180f), label = "caida")
    val onda = rememberInfiniteTransition(label = "onda")
    val fases = List(7) { i ->
        if (!leyendo) null else onda.animateFloat(.18f, 1f, infiniteRepeatable(tween(520 + i % 3 * 130, i * 70, FastOutSlowInEasing), RepeatMode.Reverse), label = "b$i")
    }
    Canvas(modifier.fillMaxWidth().height(alto)) {
        val w = size.width / 7
        BARRAS.forEachIndexed { i, c ->
            val h = size.height * (fases[i]?.value ?: CAIDA[i]) * caida.coerceAtLeast(0f)
            drawRect(c, Offset(i * w, 0f), Size(w + .6f, h))
        }
    }
}

/** Sombra para que la hora y la batería se lean sobre la imagen. */
@Composable
private fun BoxScope.SombraSuperior() = Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Brush.verticalGradient(0f to Color(0xA6000000), .5f to Color(0x80000000), 1f to Color.Transparent))) {
    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars)); Spacer(Modifier.height(26.dp))
}

@Composable
private fun altoPortada(fraccion: Float): Dp = (LocalConfiguration.current.screenHeightDp * fraccion).dp

@Composable
private fun CampoLink(sugerencia: String, modifier: Modifier = Modifier, alFinal: @Composable () -> Unit = {}, alEnviar: (String) -> Unit) {
    var texto by rememberSaveable { mutableStateOf("") }
    val foco = LocalFocusManager.current
    fun enviar() { if (texto.isNotBlank()) { foco.clearFocus(); val t = texto; texto = ""; alEnviar(t) } }
    Row(modifier.fillMaxWidth().clip(R12).background(Superficie).heightIn(min = 58.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(texto, onValueChange = { n ->
            // Al pegar un link completo se lee de inmediato, sin otro toque
            val pegado = n.length - texto.length > 8 && extraerLinks(n).isNotEmpty()
            texto = n
            if (pegado) enviar()
        }, Modifier.weight(1f).padding(vertical = 12.dp).describir(sugerencia), textStyle = Letra.campo, cursorBrush = SolidColor(Rojo), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { enviar() }),
            decorationBox = { campo -> Box(contentAlignment = Alignment.CenterStart) { if (texto.isEmpty()) Text(sugerencia, style = Letra.campo, color = Tenue, maxLines = 1, overflow = TextOverflow.Ellipsis); campo() } })
        if (texto.isBlank()) alFinal() else BotonClaro("Abrir") { enviar() }
    }
}

// ───────────────────────── Estados ─────────────────────────

@Composable
private fun Vacia(motor: EstadoMotor, acc: Acciones) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Box { BarrasDeColor(altoPortada(.36f), false); SombraSuperior() }
    Column(Modifier.padding(horizontal = 18.dp).padding(top = 24.dp, bottom = 20.dp)) {
        Text("Pega el link\nde un video", style = Letra.portada)
        Spacer(Modifier.height(16.dp))
        CampoLink("youtube.com, tiktok.com, instagram.com…", alEnviar = acc.abrirTexto)
        Spacer(Modifier.height(10.dp))
        BotonGrande("Pegar link", R.drawable.i_pegar, alTocar = acc.pegar)
        Text(when (motor.fase) {
            FaseMotor.PREPARANDO -> "Preparando el motor de descargas. Ya puedes pegar el link."
            FaseMotor.ACTUALIZANDO -> "Actualizando el motor de descargas. Ya puedes pegar el link."
            FaseMotor.FALLA -> "El motor de descargas no arrancó. Reinstala la app."
            FaseMotor.LISTO -> "También puedes tocar Compartir en YouTube, TikTok, Instagram, Facebook o X y elegir YT_DOWNLOADER."
        }, Modifier.padding(top = 14.dp), style = Letra.apoyo)
    }
}

@Composable
private fun Leyendo(url: String, motor: EstadoMotor) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Box { BarrasDeColor(altoPortada(.36f), true); SombraSuperior() }
    Column(Modifier.padding(horizontal = 18.dp).padding(top = 24.dp, bottom = 20.dp)) {
        Text(if (motor.fase == FaseMotor.LISTO) "Leyendo el link" else "Preparando el motor", style = Letra.portada)
        Text(url, Modifier.padding(top = 8.dp, bottom = 18.dp), style = Letra.apoyo, maxLines = 2, overflow = TextOverflow.Ellipsis)
        BotonClaro("Cancelar", oscuro = true) { Lector.cerrar() }
    }
}

@Composable
private fun Fallo(f: Lectura.Fallo, acc: Acciones) {
    var ver by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box {
            Canvas(Modifier.fillMaxWidth().height(altoPortada(.22f))) {
                val w = size.width / 7
                BARRAS.forEachIndexed { i, c -> val l = (c.red * .3f + c.green * .59f + c.blue * .11f) * .4f; drawRect(Color(l, l, l), Offset(i * w, 0f), Size(w + .6f, size.height * CAIDA[i])) }
            }
            SombraSuperior()
        }
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 24.dp, bottom = 20.dp)) {
            Text(f.claro, style = Letra.video)
            Text(f.url, Modifier.padding(top = 8.dp, bottom = 18.dp), style = Letra.apoyo, maxLines = 2, overflow = TextOverflow.Ellipsis)
            BotonGrande("Reintentar", R.drawable.i_reintentar) { acc.leer(f.url, f.comoLista) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonClaro("Usar otro link", Modifier.weight(1f), oscuro = true) { Lector.cerrar() }
                if (f.detalle.isNotBlank()) BotonClaro(if (ver) "Ocultar detalle" else "Ver detalle", Modifier.weight(1f), oscuro = true) { ver = !ver }
            }
            if (ver) Text(f.detalle, Modifier.padding(top = 14.dp), style = Letra.dato)
        }
    }
}

// ───────────────────────── Video leído ─────────────────────────

@Composable
private fun ConVideo(i: InfoVideo, e: Eleccion, acc: Acciones) {
    var idiomas by remember { mutableStateOf(false) }
    val p = Ajustes.actual
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box {
                ImagenConAvance(i.miniatura.ifBlank { null }, null, Modifier.fillMaxWidth().height(256.dp))
                Spacer(Modifier.fillMaxWidth().height(90.dp).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))))
                BotonIcono(R.drawable.i_cerrar, "Cerrar", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(6.dp), Color(0xA6000000), Marfil, redondo = true, dibujo = 19.dp) { Lector.cerrar() }
                if (i.duracion > 0) Text(tiempoVisible(i.duracion), Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(5.dp)).background(Negro).padding(horizontal = 7.dp, vertical = 4.dp), style = Letra.dato, color = Marfil)
            }
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 6.dp)) {
                Text(i.titulo, style = Letra.video, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(listOf(i.autor, i.sitio).filter { it.isNotBlank() }.distinct().joinToString(", "), Modifier.padding(top = 5.dp), style = Letra.apoyo, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(16.dp))
                if (i.tieneVideo) {
                    Segmentos(listOf(Opcion(Tipo.VIDEO, "Video", R.drawable.i_video), Opcion(Tipo.AUDIO, "Solo audio", R.drawable.i_audio)), e.tipo, Modifier.fillMaxWidth()) { t -> Lector.elegir { it.copy(tipo = t) } }
                    Spacer(Modifier.height(12.dp))
                }
                if (e.tipo == Tipo.VIDEO) Rejilla(i.calidades) { c ->
                    Celda(c.etiqueta, pesoVisible(c.bytes), c == e.calidad) { Lector.elegir { it.copy(calidad = c) } }
                } else Rejilla(Ajustes.AUDIO) { f ->
                    Celda(f.uppercase(), pesoVisible(Lector.pesoDe(i, e.copy(formatoAudio = f, fragmento = false))), f == e.formatoAudio) { Lector.elegir { it.copy(formatoAudio = f) } }
                }
                Spacer(Modifier.height(8.dp))
                if (i.idiomas.isNotEmpty()) FilaValor("Audio", i.idiomas.firstOrNull { it.codigo == e.idioma }?.nombre ?: "Original", R.drawable.i_idioma) { idiomas = true }
                if (e.tipo == Tipo.VIDEO && i.subtitulos.isNotBlank())
                    FilaInterruptor(if (i.subtitulosAuto) "Subtítulos en español (automáticos)" else "Subtítulos en español", e.subtitulos, R.drawable.i_subtitulos) { s -> Lector.elegir { it.copy(subtitulos = s) } }
                if (i.duracion > 1) {
                    FilaInterruptor("Descargar solo un fragmento", e.fragmento, R.drawable.i_tijeras) { s -> Lector.elegir { it.copy(fragmento = s) } }
                    if (e.fragmento) Fragmento(i.duracion, e)
                }
                if (i.urlLista.isNotBlank()) FilaValor("Este video es parte de una lista", "Ver lista", R.drawable.i_lista) { acc.leer(i.urlLista, true) }
            }
        }
        val peso = Lector.pesoDe(i, e)
        val que = if (e.tipo == Tipo.VIDEO) e.calidad?.etiqueta?.takeIf { it != "Original" } ?: p.formatoVideo.uppercase() else e.formatoAudio.uppercase()
        val aprox = if (e.tipo == Tipo.AUDIO || e.fragmento) "unos " else ""
        BotonGrande("Descargar $que" + if (peso > 0) ", $aprox${pesoVisible(peso)}" else "", R.drawable.i_descargar,
            Modifier.padding(horizontal = 18.dp, vertical = 10.dp), activo = !e.fragmento || e.hasta > e.desde, alTocar = acc.descargar)
    }
    if (idiomas) HojaOpciones("Idioma del audio", i.idiomas.map { it.codigo to if (it.original) "${it.nombre} (original)" else it.nombre },
        e.idioma.ifBlank { i.idiomas.firstOrNull { it.original }?.codigo.orEmpty() }, { idiomas = false }) { c -> Lector.elegir { it.copy(idioma = c) } }
}

@Composable
private fun <T> Rejilla(l: List<T>, celda: @Composable androidx.compose.foundation.layout.RowScope.(T) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        l.chunked(3).forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { celda(it) }
                repeat(3 - fila.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

@Composable
private fun Fragmento(dur: Int, e: Eleccion) = Column(Modifier.padding(bottom = 6.dp)) {
    RangeSlider(e.desde.toFloat()..e.hasta.toFloat(), { r -> Lector.elegir { it.copy(desde = r.start.toInt(), hasta = r.endInclusive.toInt()) } },
        valueRange = 0f..dur.toFloat(), colors = SliderDefaults.colors(thumbColor = Rojo, activeTrackColor = Rojo, inactiveTrackColor = Apagado))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CampoTiempo("Desde", e.desde, Modifier.weight(1f)) { s -> Lector.elegir { it.copy(desde = s.coerceIn(0, dur)) } }
        CampoTiempo("Hasta", e.hasta, Modifier.weight(1f)) { s -> Lector.elegir { it.copy(hasta = s.coerceIn(0, dur)) } }
    }
    if (e.hasta <= e.desde) Text("El final debe ir después del inicio.", Modifier.padding(top = 8.dp), style = Letra.dato, color = Ambar)
}

/** Acepta 1:25, 1:02:30 o segundos sueltos. */
@Composable
private fun CampoTiempo(nombre: String, valor: Int, modifier: Modifier, alCambiar: (Int) -> Unit) {
    var texto by remember { mutableStateOf(tiempoVisible(valor)) }
    var ultimo by remember { mutableStateOf(valor) }
    if (valor != ultimo) { ultimo = valor; texto = tiempoVisible(valor) }
    Row(modifier.clip(R10).background(Superficie).heightIn(min = 48.dp).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nombre, Modifier.weight(1f), style = Letra.dato)
        BasicTextField(texto, onValueChange = { t ->
            texto = t.filter { it.isDigit() || it == ':' || it == '.' }.replace('.', ':').take(8)
            val partes = texto.split(':').map { it.toIntOrNull() }
            if (partes.isNotEmpty() && partes.none { it == null }) { val s = partes.fold(0) { a, b -> a * 60 + b!! }; ultimo = s; alCambiar(s) }
        }, Modifier.size(74.dp, 24.dp).describir("$nombre, minutos y segundos"), textStyle = Letra.calidad, singleLine = true, cursorBrush = SolidColor(Rojo),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done))
    }
}

// ───────────────────────── Lista de reproducción ─────────────────────────

@Composable
private fun ConLista(l: Lectura.ConLista, acc: Acciones) {
    var calidad by remember { mutableStateOf(false) }
    val n = l.marcados.size; val total = l.info.entradas.size
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(start = 18.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(l.info.titulo, style = Letra.video, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(l.info.autor, if (total == 200) "primeros 200 videos" else "$total videos").filter { it.isNotBlank() }.joinToString(", "), Modifier.padding(top = 4.dp), style = Letra.apoyo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BotonIcono(R.drawable.i_cerrar, "Cerrar", color = Marfil) { Lector.cerrar() }
        }
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 12.dp)) {
            Segmentos(listOf(Opcion(Tipo.VIDEO, "Video", R.drawable.i_video), Opcion(Tipo.AUDIO, "Solo audio", R.drawable.i_audio)), l.tipo, Modifier.fillMaxWidth()) { t -> Lector.cambiarLista { it.copy(tipo = t) } }
            if (l.tipo == Tipo.VIDEO) FilaValor("Calidad máxima", "${l.res}p", R.drawable.i_ajustes) { calidad = true }
            FilaInterruptor("Elegir todos", n == total, R.drawable.i_check) { si -> Lector.cambiarLista { it.copy(marcados = if (si) it.info.entradas.indices.toSet() else emptySet()) } }
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(l.info.entradas) { k, x ->
                val si = k in l.marcados
                Row(Modifier.toggleable(si, role = Role.Checkbox) { Lector.cambiarLista { a -> a.copy(marcados = if (si) a.marcados - k else a.marcados + k) } }, verticalAlignment = Alignment.CenterVertically) {
                    FilaVideo(x.miniatura.ifBlank { null }, x.titulo, listOf(x.autor.takeIf { it != l.info.autor }.orEmpty(), if (x.duracion > 0) tiempoVisible(x.duracion) else "").filter { it.isNotBlank() }.joinToString(", ")) {
                        Box(Modifier.padding(horizontal = 10.dp).size(26.dp).clip(RoundedCornerShape(7.dp)).background(if (si) Verde else Apagado), contentAlignment = Alignment.Center) { if (si) Icono(R.drawable.i_check, 17.dp, Negro) }
                    }
                }
            }
        }
        BotonGrande(when (n) { 0 -> "Elige al menos un video"; 1 -> "Descargar 1 video"; else -> "Descargar $n videos" }.let { if (l.tipo == Tipo.AUDIO && n > 0) it.replace("video", "audio") else it },
            R.drawable.i_descargar, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), activo = n > 0, alTocar = acc.descargar)
    }
    if (calidad) HojaOpciones("Calidad máxima", Ajustes.CALIDADES.map { it to "${it}p" }, l.res, { calidad = false }) { r -> Lector.cambiarLista { it.copy(res = r) } }
}

// ───────────────────────── Descarga en curso ─────────────────────────

@Composable
private fun EnCurso(t: Tarea, resto: List<Tarea>, acc: Acciones) = LazyColumn(Modifier.fillMaxSize()) {
    item(key = "portada") {
        Box(Modifier.fillMaxWidth().height(256.dp).clickable(enabled = t.fase == Fase.LISTA) { acc.reproducir(t) }) {
            ImagenConAvance(imagenDe(t), if (t.fase == Fase.LISTA) null else t.progreso, Modifier.fillMaxSize(), cabezal = 3.dp)
            Spacer(Modifier.fillMaxWidth().height(80.dp).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))))
            if (t.fase == Fase.LISTA) Box(Modifier.align(Alignment.Center).size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xB3000000)), contentAlignment = Alignment.Center) { Icono(R.drawable.i_play, 32.dp, Marfil, "Reproducir") }
        }
    }
    item(key = "datos") {
        Column(Modifier.padding(horizontal = 18.dp).padding(top = 16.dp)) {
            Encabezado(t, acc)
            Text(t.nombreVisible, Modifier.padding(top = 10.dp), style = Letra.tarea, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(datoDe(t, conEstado = false), Modifier.padding(top = 5.dp), style = Letra.apoyo, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (t.fase == Fase.LISTA) Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonClaro("Reproducir", Modifier.weight(1f), R.drawable.i_play) { acc.reproducir(t) }
                BotonClaro("Compartir", Modifier.weight(1f), R.drawable.i_compartir, oscuro = true) { acc.compartir(t) }
            }
            if (t.fase == Fase.ERROR && t.detalle.isNotBlank()) {
                var ver by remember(t.id) { mutableStateOf(false) }
                Text(if (ver) t.detalle else "Ver detalle", Modifier.clickable { ver = !ver }.padding(vertical = 10.dp), style = Letra.dato, color = if (ver) Gris else Ambar)
            }
            CampoLink("Pega otro link", Modifier.padding(top = 16.dp), { BotonClaro("Pegar", icono = R.drawable.i_pegar, alTocar = acc.pegar) }, acc.abrirTexto)
        }
    }
    if (resto.isNotEmpty()) {
        item(key = "cola") { Titular("En cola", Modifier.padding(start = 18.dp, top = 22.dp, bottom = 4.dp)) }
        items(resto, key = { it.id }) { x ->
            FilaVideo(imagenDe(x), x.nombreVisible, if (x.fase == Fase.ERROR) x.error else datoDe(x), Modifier.animateItem(), x.progreso, if (x.fase == Fase.ERROR) Ambar else Gris) {
                BotonDeFase(x, acc, Color.Transparent, Gris)
                BotonIcono(R.drawable.i_cerrar, "Quitar", Modifier, tam = 42.dp, dibujo = 19.dp) { acc.quitar(x) }
            }
        }
    }
    item(key = "fin") { Spacer(Modifier.height(20.dp)) }
}

@Composable
private fun Encabezado(t: Tarea, acc: Acciones) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val pct = (t.progreso * 100).toInt().coerceIn(0, 100)
    when {
        t.fase == Fase.LISTA -> Text("Listo", Modifier.weight(1f), style = Letra.portada)
        t.fase == Fase.ERROR -> Text(t.error, Modifier.weight(1f), style = Letra.tarea, color = Ambar)
        t.fase == Fase.EN_COLA || (t.fase == Fase.LEYENDO && pct == 0) -> Text(if (t.fase == Fase.EN_COLA) "En cola" else t.paso.ifBlank { "Conectando" }, Modifier.weight(1f), style = Letra.portada)
        else -> {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$pct", Modifier.alignByBaseline(), style = Letra.avance)
                Text("%", Modifier.alignByBaseline().padding(start = 2.dp), style = Letra.avanceSigno)
            }
            Column(Modifier.weight(1f)) {
                Text(when {
                    t.fase == Fase.PAUSADA -> "En pausa"
                    t.paso.isNotBlank() -> t.paso
                    t.velocidad > 0 -> "${pesoVisible(t.velocidad)}/s"
                    else -> "Conectando"
                }, style = Letra.grupo, maxLines = 2)
                if (t.fase == Fase.DESCARGANDO && t.faltan >= 0) Text(faltanVisible(t.faltan), style = Letra.apoyo, maxLines = 1)
            }
        }
    }
    BotonDeFase(t, acc, Superficie, Marfil)
    BotonIcono(R.drawable.i_cerrar, if (t.fase == Fase.LISTA) "Cerrar" else "Quitar", fondo = Superficie, color = Marfil) { if (t.fase == Fase.LISTA) acc.cerrarPortada() else acc.quitar(t) }
}

@Composable
private fun BotonDeFase(t: Tarea, acc: Acciones, fondo: Color, color: Color) {
    val tam = if (fondo == Superficie) 48.dp else 42.dp
    when (t.fase) {
        Fase.PAUSADA -> BotonIcono(R.drawable.i_play, "Reanudar", fondo = fondo, color = color, tam = tam) { acc.reanudar(t) }
        Fase.ERROR -> BotonIcono(R.drawable.i_reintentar, "Reintentar", fondo = fondo, color = color, tam = tam) { acc.reanudar(t) }
        Fase.LISTA -> {}
        else -> BotonIcono(R.drawable.i_pausa, "Pausar", fondo = fondo, color = color, tam = tam) { acc.pausar(t) }
    }
}

private fun datoDe(t: Tarea, conEstado: Boolean = true): String {
    val total = pesoVisible(t.bytes)
    val peso = when {
        t.fase == Fase.LISTA || t.fase == Fase.EN_COLA -> total
        t.bajados > 0 && total.isNotBlank() -> "${pesoVisible(t.bajados)} de $total"
        else -> total
    }
    val estado = if (conEstado && t.fase == Fase.PAUSADA) "en pausa" else ""
    return listOf(t.formatoVisible, peso, estado, if (t.titulo.isBlank()) hostDe(t.url) else "").filter { it.isNotBlank() }.joinToString(", ")
}
