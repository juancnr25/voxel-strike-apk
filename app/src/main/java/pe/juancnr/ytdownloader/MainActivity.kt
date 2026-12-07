package pe.juancnr.ytdownloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.launch
import pe.juancnr.ytdownloader.ui.Acciones
import pe.juancnr.ytdownloader.ui.Pantalla
import pe.juancnr.ytdownloader.ui.TemaYT
import java.io.File

class MainActivity : ComponentActivity() {

    private var url by mutableStateOf("")
    private var calidad by mutableStateOf("720p")
    private var formato by mutableStateOf("mp4")
    private var nightly by mutableStateOf(false)
    private var vibrar by mutableStateOf(true)

    private val prefs by lazy { getSharedPreferences(App.PREFS, Context.MODE_PRIVATE) }

    private val pedirNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        iniciarDescarga()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Borde a borde con iconos claros sobre negro AMOLED
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        pedirTasaMaxima()

        calidad = prefs.getString(App.CLAVE_CALIDAD, "720p") ?: "720p"
        formato = prefs.getString(App.CLAVE_FORMATO, "mp4") ?: "mp4"
        vibrar = prefs.getBoolean(App.CLAVE_VIBRAR, true)
        leerCompartido(intent)

        setContent {
            val ui by Estado.ui.collectAsStateWithLifecycle()
            TemaYT {
                Pantalla(
                    ui = ui, url = url, calidad = calidad, formato = formato,
                    nightly = nightly, vibrar = vibrar,
                    acc = Acciones(
                        alCambiarUrl = { url = it },
                        alPegar = { pegar() },
                        alLimpiar = { url = "" },
                        alElegirCalidad = { calidad = it; prefs.edit().putString(App.CLAVE_CALIDAD, it).apply() },
                        alElegirFormato = { formato = it; prefs.edit().putString(App.CLAVE_FORMATO, it).apply() },
                        alDescargar = { descargar() },
                        alCancelar = { cancelar() },
                        alActualizar = { actualizarMotor() },
                        alCambiarNightly = { nightly = it },
                        alCambiarVibrar = { vibrar = it; prefs.edit().putBoolean(App.CLAVE_VIBRAR, it).apply() },
                        alAbrirArchivo = { abrirArchivo() },
                    ),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leerCompartido(intent)
    }

    /** La pantalla del Xiaomi 12 llega a 120 Hz: pedimos la tasa más alta con la misma resolución. */
    private fun pedirTasaMaxima() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val pantalla = display ?: return
        val actual = pantalla.mode
        val mejor = pantalla.supportedModes
            .filter { it.physicalWidth == actual.physicalWidth && it.physicalHeight == actual.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = mejor.modeId }
    }

    private fun extraerUrl(texto: String?): String? =
        texto?.let { Regex("""https?://\S+""").find(it)?.value }

    private fun leerCompartido(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            extraerUrl(i.getStringExtra(Intent.EXTRA_TEXT))?.let {
                url = it
                Estado.log("Link recibido desde Compartir")
            }
        }
    }

    private fun pegar() {
        val cm = getSystemService(ClipboardManager::class.java)
        val texto = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        val encontrado = extraerUrl(texto)
        if (encontrado != null) url = encontrado
        else Toast.makeText(this, "No hay un link en el portapapeles", Toast.LENGTH_SHORT).show()
    }

    private fun descargar() {
        if (url.isBlank()) {
            Toast.makeText(this, "Pega el link del video primero", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pedirNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        iniciarDescarga()
    }

    private fun iniciarDescarga() {
        val i = Intent(this, DescargaService::class.java)
            .putExtra(DescargaService.EXTRA_URL, url.trim())
            .putExtra(DescargaService.EXTRA_CALIDAD, calidad)
            .putExtra(DescargaService.EXTRA_FORMATO, formato)
        ContextCompat.startForegroundService(this, i)
    }

    private fun cancelar() {
        startService(Intent(this, DescargaService::class.java).setAction(DescargaService.ACCION_CANCELAR))
    }

    private fun actualizarMotor() {
        val app = application as App
        Estado.cambiar { it.copy(actualizando = true) }
        Estado.estado("Buscando versión nueva de yt-dlp…", Tono.AVISO)
        app.alcance.launch {
            try {
                val r = Motor.actualizar(app, nightly)
                val v = Motor.version(app)
                Estado.cambiar { it.copy(ytdlpVersion = v) }
                if (r == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) {
                    Estado.log("yt-dlp ya estaba al día ($v)")
                    Estado.estado("✔  yt-dlp ya estaba al día", Tono.EXITO)
                } else {
                    Estado.log("yt-dlp actualizado a $v")
                    Estado.estado("✔  yt-dlp actualizado a $v", Tono.EXITO)
                }
            } catch (e: Exception) {
                Estado.log("ERROR al actualizar: ${e.message}")
                Estado.estado("✘  No se pudo actualizar (¿hay internet?)", Tono.ERROR)
            } finally {
                Estado.cambiar { it.copy(actualizando = false) }
            }
        }
    }

    private fun abrirArchivo() {
        val ui = Estado.ui.value
        val ruta = ui.ultimoArchivo ?: return
        val uri = ui.ultimoUri
        if (uri == null) {
            Toast.makeText(this, "Archivo en: $ruta", Toast.LENGTH_LONG).show()
            return
        }
        val ext = File(ruta).extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (ext == "mp3") "audio/mpeg" else "video/*"
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (e: Exception) {
            Toast.makeText(this, "No hay una app para abrir .$ext", Toast.LENGTH_SHORT).show()
        }
    }
}
