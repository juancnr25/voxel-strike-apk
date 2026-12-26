package pe.juancnr.ytdownloader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pe.juancnr.ytdownloader.Ajustes
import pe.juancnr.ytdownloader.Cola
import pe.juancnr.ytdownloader.Lector
import pe.juancnr.ytdownloader.Motor
import pe.juancnr.ytdownloader.Privado
import pe.juancnr.ytdownloader.R
import pe.juancnr.ytdownloader.Tarea

/** Todo lo que la interfaz le puede pedir a la actividad. */
class Acciones(
    val pegar: () -> Unit,
    val abrirTexto: (String) -> Unit,
    val leer: (String, Boolean) -> Unit,
    val descargar: () -> Unit,
    val pausar: (Tarea) -> Unit,
    val reanudar: (Tarea) -> Unit,
    val quitar: (Tarea) -> Unit,
    val cerrarPortada: () -> Unit,
    val reproducir: (Tarea) -> Unit,
    val compartir: (Tarea) -> Unit,
    val abrirCon: (Tarea) -> Unit,
    val borrar: (Tarea) -> Unit,
    val copiar: (String, String) -> Unit,
    val actualizarMotor: () -> Unit,
    val cargarCookies: () -> Unit,
    val quitarCookies: () -> Unit,
    val revisarCola: () -> Unit,
    val irADescargar: () -> Unit,
    val compartirVarios: (List<Tarea>) -> Unit,
    val borrarVarios: (List<Tarea>) -> Unit,
    val bloquear: (List<Tarea>) -> Unit,
    val sacar: (List<Privado>) -> Unit,
    val borrarPrivados: (List<Privado>) -> Unit,
    val reproducirPrivado: (Tarea) -> Unit,
    val hayHuella: () -> Boolean,
    val abrirConHuella: () -> Unit,
    val activarHuella: () -> Unit,
    val proteger: (Boolean) -> Unit,
    val avisar: (String) -> Unit,
)

@Composable
fun Raiz(pestana: Int, version: String, acc: Acciones, alCambiar: (Int) -> Unit) {
    val lectura by Lector.lectura.collectAsStateWithLifecycle()
    val tareas by Cola.tareas.collectAsStateWithLifecycle()
    val foco by Cola.foco.collectAsStateWithLifecycle()
    val motor by Motor.estado.collectAsStateWithLifecycle()
    val prefs by Ajustes.flujo.collectAsStateWithLifecycle()
    val guardado = rememberSaveableStateHolder()
    val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BackHandler(pestana != 0) { alCambiar(0) }

    Column(Modifier.fillMaxSize().background(Negro).imePadding()) {
        Box(Modifier.weight(1f)) {
            guardado.SaveableStateProvider(pestana) {
                when (pestana) {
                    0 -> PantallaDescargar(lectura, tareas, foco, motor, acc)
                    1 -> PantallaArchivos(tareas, acc)
                    else -> PantallaAjustes(prefs, motor, version, acc)
                }
            }
        }
        // Con el teclado abierto la barra de abajo solo quita espacio
        if (!teclado) Barra(pestana, alCambiar)
    }
}

@Composable
private fun Barra(actual: Int, alCambiar: (Int) -> Unit) = Column(Modifier.navigationBarsPadding()) {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Linea))
    Row(Modifier.fillMaxWidth()) {
        listOf(
            Triple("Descargar", R.drawable.i_descargar, R.drawable.i_descargar_lleno),
            Triple("Archivos", R.drawable.i_carpeta, R.drawable.i_carpeta_llena),
            Triple("Ajustes", R.drawable.i_ajustes, R.drawable.i_ajustes_lleno),
        ).forEachIndexed { k, (n, linea, lleno) ->
            val si = k == actual; val c = if (si) Marfil else Tenue
            Column(Modifier.weight(1f).selectable(si, role = Role.Tab) { alCambiar(k) }.heightIn(min = 66.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
                Icono(if (si) lleno else linea, 23.dp, c)
                Text(n, style = Letra.pestana, color = c, maxLines = 1)
            }
        }
    }
}
