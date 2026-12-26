package pe.juancnr.ytdownloader

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaScannerConnection
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import java.io.File

/** Atiende la cola en primer plano: sigue con la pantalla apagada y muestra el avance en la notificación. */
class DescargaService : Service() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ocupadas = mutableSetOf<String>()
    private var ultimoInicio = 0
    private var wakeLock: PowerManager.WakeLock? = null
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ytdownloader:descarga").apply { setReferenceCounted(false) }
        alcance.launch { Cola.tareas.sample(700).collect { if (synchronized(ocupadas) { ocupadas.isNotEmpty() }) nm.notify(NOTIF, notificacion()) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ultimoInicio = startId
        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIF, notificacion(), tipo)
        when (intent?.action) {
            PAUSAR_TODO -> Cola.tareas.value.filter { it.fase.activa || it.fase == Fase.EN_COLA }.forEach { Cola.pausar(it.id) }
        }
        bombear()
        return START_NOT_STICKY
    }

    /** Llena los espacios libres con lo que sigue en la cola; si no queda nada, apaga el servicio. */
    private fun bombear() {
        synchronized(ocupadas) {
            Cola.siguientes(Ajustes.actual.aLaVez - ocupadas.size, ocupadas).forEach { t ->
                ocupadas += t.id
                alcance.launch {
                    try { ejecutar(t) } finally {
                        synchronized(ocupadas) { ocupadas -= t.id }
                        bombear()
                    }
                }
            }
            if (ocupadas.isEmpty()) {
                wakeLock?.let { if (it.isHeld) it.release() }
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf(ultimoInicio)
            } else wakeLock?.acquire(6 * 60 * 60 * 1000L)
        }
    }

    private suspend fun ejecutar(inicial: Tarea) {
        val id = inicial.id
        val detener = { Cola.pedidos.containsKey(id) }
        try {
            Cola.cambiar(id) { it.copy(fase = Fase.LEYENDO, paso = "Conectando", velocidad = 0, faltan = -1) }
            Motor.esperar()
            // Las que llegan por Compartir directo o de una lista todavía no tienen datos completos
            var t = Cola.buscar(id) ?: return
            if (!t.completa) t = completar(t)
            Cola.yaDescargada(t)?.let { ya ->
                Registro.anotar("Ese video ya estaba descargado en ${ya.formatoVisible}")
                Cola.descartar(t)
                avisarFin(ya)
                return
            }
            guardarMiniatura(t)
            t = Cola.buscar(id) ?: return
            // El registro no guarda títulos: seguirían a la vista después de pasar un video a Privados
            Registro.anotar("Descargar de ${t.sitio.ifBlank { hostDe(t.url) }}: ${t.formatoVisible}")

            // Si la app se cerró justo después de guardar el archivo, no hace falta bajarlo de nuevo
            val archivo = File(t.archivo).takeIf { t.archivo.isNotBlank() && it.exists() } ?: Motor.descargar(t, detener) { a ->
                Cola.cambiar(id) {
                    it.copy(
                        fase = if (a.paso.isBlank()) Fase.DESCARGANDO else Fase.PROCESANDO,
                        progreso = maxOf(it.progreso, a.progreso), bajados = a.bajados, velocidad = a.velocidad,
                        bytes = if (a.total > 0) a.total else it.bytes, faltan = a.faltan, paso = a.paso,
                    )
                }
            }
            MediaScannerConnection.scanFile(this, arrayOf(archivo.absolutePath), null, null)
            // Lo que dice el archivo manda: duración real y, si el sitio no la dio, su resolución
            val (segundos, lado) = medir(archivo)
            Cola.cambiar(id) {
                it.copy(fase = Fase.LISTA, progreso = 1f, archivo = archivo.absolutePath, bytes = archivo.length(),
                    contenedor = archivo.extension.lowercase(), duracion = if (segundos > 0) segundos else it.duracion,
                    etiqueta = it.etiqueta.ifBlank { if (it.tipo == Tipo.VIDEO && lado > 0) "${resComercial(lado)}p" else "" }, terminada = System.currentTimeMillis(), paso = "", error = "", detalle = "")
            }
            Registro.anotar("Listo: ${archivo.extension.uppercase()}, ${pesoVisible(archivo.length())}")
            avisarFin(Cola.buscar(id) ?: return)
        } catch (e: Detenida) {
            atenderPedido(id)
        } catch (e: Exception) {
            if (detener()) { atenderPedido(id); return }
            val f = e as? FalloDescarga
            Registro.anotar("Falló: ${f?.detalle ?: e}")
            Cola.cambiar(id) { it.copy(fase = Fase.ERROR, error = f?.claro ?: "Algo falló al descargar. Reintenta.", detalle = f?.detalle ?: e.toString(), velocidad = 0, paso = "") }
            avisarFin(Cola.buscar(id) ?: return)
        } finally {
            Cola.pedidos.remove(id)
        }
    }

    private fun atenderPedido(id: String) {
        when (Cola.pedidos[id]) {
            Pedido.QUITAR -> Cola.buscar(id)?.let(Cola::descartar)
            else -> { Cola.foco.value = id; Cola.cambiar(id) { it.copy(fase = Fase.PAUSADA, velocidad = 0, faltan = -1, paso = "") } }
        }
    }

    private fun completar(t: Tarea): Tarea {
        Cola.cambiar(t.id) { it.copy(paso = "Leyendo el link") }
        val info = Motor.analizar(t.url, "leer-${t.id}")
        if (info !is InfoVideo) throw FalloDescarga("Ese link es una lista. Ábrelo en la app para elegir los videos.", "playlist")
        val nueva = conInfo(t, info)
        Cola.cambiar(t.id) { nueva.copy(fase = Fase.LEYENDO) }
        return nueva
    }

    private suspend fun guardarMiniatura(t: Tarea) {
        if (t.miniatura.isBlank() || t.miniaturaLocal.isNotBlank()) return
        val r = imageLoader.execute(ImageRequest.Builder(this).data(t.miniatura).size(960).allowHardware(false).build())
        val b = ((r as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return
        val f = File(Cola.miniaturas, "${t.id}.jpg")
        runCatching {
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 86, it) }
            Cola.cambiar(t.id) { it.copy(miniaturaLocal = f.absolutePath) }
        }
    }


    // ───────────────────────── Notificaciones ─────────────────────────

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)

    private fun notificacion(): Notification {
        val l = Cola.tareas.value
        val activas = l.filter { it.fase.activa }
        val enFila = l.count { it.fase == Fase.EN_COLA }
        val t = activas.firstOrNull()
        val titulo = when {
            t == null -> "Preparando la descarga"
            activas.size + enFila > 1 -> "Descargando ${activas.size} de ${activas.size + enFila}"
            else -> t.nombreVisible
        }
        val texto = when {
            t == null -> ""
            t.paso.isNotBlank() -> t.paso
            else -> listOf(if (activas.size + enFila > 1) t.nombreVisible.take(36) else "",
                if (t.velocidad > 0) "${pesoVisible(t.velocidad)}/s" else "", faltanVisible(t.faltan)).filter { it.isNotBlank() }.joinToString(", ")
        }
        val pct = if (activas.isEmpty()) 0 else (activas.sumOf { it.progreso.toDouble() } / activas.size * 100).toInt()
        return NotificationCompat.Builder(this, App.CANAL)
            .setSmallIcon(R.drawable.ic_notif).setColor(ROJO)
            .setContentTitle(titulo).setContentText(texto)
            .setProgress(100, pct, t == null || t.fase == Fase.LEYENDO || (t.fase == Fase.PROCESANDO))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(abrirApp())
            .addAction(0, "Pausar", PendingIntent.getService(this, 1, Intent(this, DescargaService::class.java).setAction(PAUSAR_TODO), PendingIntent.FLAG_IMMUTABLE))
            .build()
    }

    private fun avisarFin(t: Tarea) {
        val ok = t.fase == Fase.LISTA
        Cola.foco.value = t.id
        if (Ajustes.actual.vibrar) runCatching {
            val v = getSystemService(android.os.Vibrator::class.java)
            v.vibrate(if (ok) android.os.VibrationEffect.createOneShot(60, 160) else android.os.VibrationEffect.createWaveform(longArrayOf(0, 60, 90, 60), -1))
        }
        val b = NotificationCompat.Builder(this, App.CANAL_FIN)
            .setSmallIcon(R.drawable.ic_notif).setColor(ROJO)
            .setContentTitle(t.nombreVisible)
            .setContentText(if (ok) "Descargado, ${pesoVisible(t.bytes)}" else t.error)
            .setStyle(if (ok) null else NotificationCompat.BigTextStyle().bigText(t.error))
            .setAutoCancel(true)
        if (t.miniaturaLocal.isNotBlank()) BitmapFactory.decodeFile(t.miniaturaLocal, BitmapFactory.Options().apply { inSampleSize = 2 })?.let { b.setLargeIcon(it) }
        if (ok) {
            val n = t.id.hashCode()
            b.setContentIntent(PendingIntent.getActivity(this, n, ReproductorActivity.intento(this, t), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            b.addAction(0, "Compartir", PendingIntent.getActivity(this, n + 1, Compartir.intento(this, t), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else b.setContentIntent(abrirApp())
        nm.notify(t.id.hashCode(), b.build())
    }

    /** Android 15 limita a 6 horas al día este tipo de servicio: se pausa y se puede reanudar desde la app. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Cola.tareas.value.filter { it.fase.activa || it.fase == Fase.EN_COLA }.forEach { Cola.pausar(it.id) }
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF = 31
        private const val PAUSAR_TODO = "pausar"
        private const val ROJO = 0xFFFF3C3C.toInt()

        fun despertar(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, DescargaService::class.java))
    }
}

/** Completa una tarea con lo que se leyó del link, según tus preferencias. */
fun conInfo(t: Tarea, i: InfoVideo): Tarea {
    val p = Ajustes.actual
    val c = i.calidades.preferida(t.res)
    val audio = t.tipo == Tipo.AUDIO || !i.tieneVideo
    return t.copy(
        titulo = t.titulo.ifBlank { i.titulo }, autor = i.autor.ifBlank { t.autor }, sitio = i.sitio, miniatura = i.miniatura, duracion = i.duracion,
        tipo = if (audio) Tipo.AUDIO else Tipo.VIDEO,
        res = c?.res ?: 0, etiqueta = if (audio) "" else c?.visible.orEmpty(),
        contenedor = if (audio && t.contenedor !in Ajustes.AUDIO) p.formatoAudio else t.contenedor,
        bytes = if (audio) i.bytesAudio else c?.bytes ?: 0,
        subtitulos = if (p.subtitulos && !audio) i.subtitulos else "", subtitulosAuto = i.subtitulosAuto, completa = true,
    )
}

/** Tarea que solo sabe el link: el servicio lee el resto. */
fun tareaRapida(url: String, titulo: String = "", autor: String = "", miniatura: String = "", duracion: Int = 0, tipo: Tipo = Tipo.VIDEO, orden: Int = 0): Tarea {
    val p = Ajustes.actual
    return Tarea(
        id = java.util.UUID.randomUUID().toString(), url = url, titulo = titulo, autor = autor, miniatura = miniatura, duracion = duracion,
        sitio = if (Motor.esYouTube(url)) "YouTube" else hostDe(url), tipo = tipo, res = p.calidad,
        etiqueta = if (tipo == Tipo.VIDEO) "${p.calidad}p" else "", contenedor = if (tipo == Tipo.VIDEO) p.formatoVideo else p.formatoAudio,
        sinPatrocinios = p.sinPatrocinios, creada = System.currentTimeMillis() + orden,
    )
}
