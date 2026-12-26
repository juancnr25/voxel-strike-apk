package pe.juancnr.ytdownloader

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.juancnr.ytdownloader.ui.Acciones
import pe.juancnr.ytdownloader.ui.Raiz
import pe.juancnr.ytdownloader.ui.TemaYT
import java.io.File

class MainActivity : ComponentActivity() {
    private var pestana by mutableIntStateOf(0)
    private val alcance get() = (application as App).alcance

    private val permisos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        // Sin avisos se puede descargar igual; sin almacenamiento (Android 9 o menos), no
        if (r[Manifest.permission.WRITE_EXTERNAL_STORAGE] == false) avisar("Sin ese permiso no se puede guardar el archivo")
        else Lector.descargar(this)
    }

    private val elegirCookies = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        alcance.launch {
            val texto = runCatching { contentResolver.openInputStream(uri)!!.use { it.readBytes().take(2_000_000).toByteArray().decodeToString() } }.getOrDefault("")
            val valido = texto.lineSequence().any { l -> l.split('\t').size >= 7 }
            if (valido) {
                Motor.archivoCookies(this@MainActivity).writeText(if (texto.startsWith("# ")) texto else "# Netscape HTTP Cookie File\n$texto")
                Ajustes.cambiar { it.copy(cookies = true) }
            }
            avisar(if (valido) "Cookies cargadas" else "Ese archivo no es un cookies.txt")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        pedirTasaMaxima()
        pestana = savedInstanceState?.getInt("pestana") ?: 0
        if (savedInstanceState == null) recibir(intent)
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        val acc = Acciones(
            pegar = ::pegar,
            abrirTexto = { t -> extraerLinks(if ("://" in t) t else "https://${t.trim()}").firstOrNull()?.let { leer(it) } ?: avisar("Eso no parece un link") },
            leer = { u, lista -> leer(u, lista) },
            descargar = ::descargar,
            pausar = { Cola.pausar(it.id) },
            reanudar = { Cola.reanudar(this, it.id) },
            quitar = { Cola.quitar(it.id) },
            cerrarPortada = { Cola.foco.value = null },
            reproducir = { startActivity(ReproductorActivity.intento(this, it)) },
            compartir = { if (File(it.archivo).exists()) startActivity(Compartir.intento(this, it)) else avisar("Ese archivo ya no está en el celular") },
            abrirCon = { Compartir.abrirCon(this, it) },
            borrar = { t -> alcance.launch { avisar(if (Cola.borrarArchivo(this@MainActivity, t)) "Archivo borrado" else "Android no permitió borrarlo. Hazlo desde Archivos.") } },
            copiar = { t, aviso -> getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("YT_DOWNLOADER", t)); if (Build.VERSION.SDK_INT < 33) avisar(aviso) },
            actualizarMotor = { alcance.launch { avisar(Motor.actualizar()) } },
            cargarCookies = { elegirCookies.launch(arrayOf("text/plain", "application/octet-stream", "*/*")) },
            quitarCookies = { Motor.archivoCookies(this).delete(); Ajustes.cambiar { it.copy(cookies = false) }; avisar("Cookies quitadas") },
            revisarCola = { if (Cola.tareas.value.any { it.fase == Fase.EN_COLA }) DescargaService.despertar(this) },
            irADescargar = { pestana = 0 },
            compartirVarios = { l -> val hay = l.filter { File(it.archivo).exists() }; if (hay.isEmpty()) avisar("Esos archivos ya no están en el celular") else startActivity(Compartir.intentoVarios(this, hay)) },
            borrarVarios = { l -> alcance.launch {
                val n = l.count { Cola.borrarArchivo(this@MainActivity, it) }
                avisar(when { n == l.size && n == 1 -> "Archivo borrado"; n == l.size -> "$n archivos borrados"; else -> "Se borraron $n de ${l.size}. Android no permitió el resto." })
            } },
            bloquear = { l -> alcance.launch { avisar(Boveda.guardar(applicationContext, l)) } },
            sacar = { l -> alcance.launch { avisar(Boveda.sacar(applicationContext, l)) } },
            borrarPrivados = { l -> alcance.launch { avisar(Boveda.borrar(l)) } },
            reproducirPrivado = { startActivity(ReproductorActivity.intentoPrivado(this, it)) },
            hayHuella = { Huella.disponible(this) },
            abrirConHuella = ::abrirConHuella,
            activarHuella = ::activarHuella,
            proteger = { proteger(it) },
            avisar = ::avisar,
        )
        setContent { TemaYT { Raiz(pestana, version, acc) { pestana = it } } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); recibir(intent) }
    override fun onSaveInstanceState(s: Bundle) { super.onSaveInstanceState(s); s.putInt("pestana", pestana) }

    override fun onStart() {
        super.onStart()
        alcance.launch { Cola.sincronizarCarpeta() }
    }

    /** La pantalla del Xiaomi 12 llega a 120 Hz: se pide la tasa más alta con la misma resolución. */
    private fun pedirTasaMaxima() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val d = display ?: return
        val mejor = d.supportedModes.filter { it.physicalWidth == d.mode.physicalWidth && it.physicalHeight == d.mode.physicalHeight }.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = mejor.modeId }
    }

    private fun avisar(t: String) { lifecycleScopeMain { Toast.makeText(this, t, Toast.LENGTH_SHORT).show() } }
    private fun lifecycleScopeMain(f: () -> Unit) { alcance.launch { withContext(Dispatchers.Main) { f() } } }

    private fun recibir(i: Intent?) {
        if (i?.action != ABRIR_LINK) return
        i.getStringExtra(Intent.EXTRA_TEXT)?.let { leer(it) }
    }

    private fun leer(url: String, comoLista: Boolean = false) { pestana = 0; Lector.leer(alcance, url, comoLista) }

    private fun pegar() {
        val c = getSystemService(ClipboardManager::class.java).primaryClip
        val t = c?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        extraerLinks(t).firstOrNull()?.let { leer(it) } ?: avisar("No hay un link copiado")
    }

    private fun descargar() {
        val faltan = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (faltan.isEmpty()) Lector.descargar(this) else permisos.launch(faltan.toTypedArray())
    }

    private fun abrirConHuella() {
        if (Build.VERSION.SDK_INT < 30) return
        val c = Boveda.descifradorHuella() ?: return avisar("Cambiaron las huellas del celular. Entra con tu contraseña y actívala otra vez.")
        runCatching {
            Huella.pedir(this, "Abrir Privados", c, ::avisar) { ok -> alcance.launch { if (!Boveda.abrirConHuella(ok)) avisar("No se pudo abrir con la huella. Usa tu contraseña.") } }
        }.onFailure { Registro.anotar("Huella: $it") }
    }

    private fun activarHuella() {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            Huella.pedir(this, "Activar tu huella para Privados", Boveda.cifradorHuella(), ::avisar) { c -> if (Boveda.guardarHuella(c)) avisar("Huella activada") }
        }.onFailure { Registro.anotar("Huella: $it"); avisar("No se pudo activar la huella") }
    }

    companion object { const val ABRIR_LINK = "pe.juancnr.ytdownloader.ABRIR_LINK" }
}
