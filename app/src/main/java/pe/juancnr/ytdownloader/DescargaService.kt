package pe.juancnr.ytdownloader

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Servicio en primer plano: la descarga sigue con la pantalla apagada
 * o con la app en segundo plano, y muestra el progreso en la notificación.
 */
class DescargaService : Service() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null
    private var ultimoPctNotif = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_CANCELAR) {
            Motor.cancelar()
            return START_NOT_STICKY
        }
        val url = intent?.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank() || Estado.ui.value.descargando) {
            if (!Estado.ui.value.descargando) stopSelf()
            return START_NOT_STICKY
        }
        val pedido = Pedido(
            url = url,
            calidad = intent.getStringExtra(EXTRA_CALIDAD) ?: "720p",
            formato = intent.getStringExtra(EXTRA_FORMATO) ?: "mp4",
        )

        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notificacion("Iniciando…", 0, true), tipo)

        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ytdownloader:descarga")
            .apply { acquire(3 * 60 * 60 * 1000L) }

        Estado.cambiar {
            it.copy(descargando = true, progreso = 0f, velocidad = "", ultimoArchivo = null, ultimoUri = null)
        }
        Estado.estado("Conectando con YouTube…", Tono.AVISO)
        Estado.log("Iniciando → ${pedido.calidad} / ${pedido.formato}  |  ${pedido.url.take(60)}")

        alcance.launch { ejecutar(pedido) }
        return START_NOT_STICKY
    }

    private fun ejecutar(p: Pedido) {
        val velRegex = Regex("""at\s+(\S+/s)""")
        val etaRegex = Regex("""ETA\s+(\S+)""")
        val res = Motor.descargar(
            p,
            alProgreso = { pct, _, linea ->
                if (pct >= 0f) {
                    val vel = velRegex.find(linea)?.groupValues?.get(1) ?: ""
                    val eta = etaRegex.find(linea)?.groupValues?.get(1) ?: ""
                    Estado.cambiar { it.copy(progreso = pct / 100f, velocidad = vel) }
                    Estado.estado("Descargando  ${"%.1f".format(pct)}%   ETA $eta", Tono.AVISO)
                    val entero = pct.toInt()
                    if (entero != ultimoPctNotif) {
                        ultimoPctNotif = entero
                        actualizarNotif("$entero%  ·  $vel", entero, false)
                    }
                }
                when {
                    linea.startsWith("[Merger]") || linea.startsWith("[VideoRemuxer]") ->
                        Estado.estado("⚙  Uniendo video y audio…", Tono.AVISO)
                    linea.startsWith("[ExtractAudio]") ->
                        Estado.estado("⚙  Convirtiendo a mp3…", Tono.AVISO)
                    linea.startsWith("[youtube]") || linea.startsWith("[info]") ->
                        Estado.log(linea)
                }
            },
            alLog = { Estado.log(it) },
        )

        when (res) {
            is Resultado.Ok -> {
                val nombre = res.archivo?.let { File(it).name } ?: "archivo"
                Estado.log("¡LISTO! → $nombre")
                Estado.cambiar { it.copy(progreso = 1f, velocidad = "", ultimoArchivo = res.archivo) }
                Estado.estado("✔  Completado: $nombre", Tono.EXITO)
                res.archivo?.let { ruta ->
                    MediaScannerConnection.scanFile(this, arrayOf(ruta), null) { _, uri ->
                        Estado.cambiar { it.copy(ultimoUri = uri) }
                    }
                }
                finalizar("Descarga completada", nombre)
            }
            is Resultado.Fallo -> {
                Estado.estado("✘  Error en la descarga", Tono.ERROR)
                Estado.cambiar { it.copy(velocidad = "") }
                if (Motor.esBloqueo(res.mensaje)) {
                    Estado.log("YouTube bloqueó la descarga. Pulsa ACTUALIZAR MOTOR y prueba de nuevo.")
                }
                finalizar("Error en la descarga", res.mensaje.take(120))
            }
            Resultado.Cancelado -> {
                Estado.log("Descarga cancelada")
                Estado.estado("Descarga cancelada", Tono.NEUTRO)
                Estado.cambiar { it.copy(progreso = 0f, velocidad = "") }
                finalizar(null, null)
            }
        }
    }

    private fun finalizar(titulo: String?, texto: String?) {
        Estado.cambiar { it.copy(descargando = false) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (titulo != null) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_FIN_ID, NotificationCompat.Builder(this, App.CANAL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setContentIntent(abrirApp())
                .setAutoCancel(true)
                .build())
        }
        stopSelf()
    }

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun notificacion(texto: String, pct: Int, indeterminado: Boolean): Notification {
        val cancelar = PendingIntent.getService(
            this, 1, Intent(this, DescargaService::class.java).setAction(ACCION_CANCELAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, App.CANAL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Descargando video")
            .setContentText(texto)
            .setProgress(100, pct, indeterminado)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrirApp())
            .addAction(0, "Cancelar", cancelar)
            .build()
    }

    private fun actualizarNotif(texto: String, pct: Int, indeterminado: Boolean) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, notificacion(texto, pct, indeterminado))
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_CALIDAD = "calidad"
        const val EXTRA_FORMATO = "formato"
        const val ACCION_CANCELAR = "cancelar"
        private const val NOTIF_ID = 31
        private const val NOTIF_FIN_ID = 32
    }
}
