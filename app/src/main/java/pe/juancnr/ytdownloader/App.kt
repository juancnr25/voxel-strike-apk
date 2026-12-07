package pe.juancnr.ytdownloader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        crearCanal()
        alcance.launch { prepararMotor() }
    }

    private fun crearCanal() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Descargas", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progreso de las descargas de YT_DOWNLOADER"
                setShowBadge(false)
            }
        )
    }

    private fun prepararMotor() {
        Estado.log("YT_DOWNLOADER Android v${BuildConfigLite.version(this)}")
        Estado.estado("Preparando motor (la primera vez tarda unos segundos)…")
        try {
            Motor.iniciar(this)
        } catch (e: Exception) {
            Estado.log("ERROR al iniciar el motor: ${e.message}")
            Estado.cambiar { it.copy(preparando = false) }
            Estado.estado("✘  No se pudo iniciar el motor", Tono.ERROR)
            return
        }
        val qjs = Motor.qjs.exists()
        val ff = Motor.ffmpeg.exists()
        Estado.cambiar { it.copy(quickJs = qjs, ffmpeg = ff) }
        if (!qjs) Estado.log("AVISO: falta QuickJS. YouTube responderá 403.")

        // El yt-dlp incluido en la librería es de nov-2025: se actualiza en el primer arranque
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (YoutubeDL.getInstance().version(this) == null || !prefs.getBoolean(CLAVE_AUTO, false)) {
            Estado.estado("Actualizando yt-dlp por primera vez…", Tono.AVISO)
            try {
                Motor.actualizar(this, nightly = false)
                prefs.edit().putBoolean(CLAVE_AUTO, true).apply()
                Estado.log("yt-dlp actualizado en el primer arranque")
            } catch (e: Exception) {
                Estado.log("AVISO: no se pudo actualizar yt-dlp ahora (${e.message}). Usa ACTUALIZAR MOTOR con internet.")
            }
        }

        val v = Motor.version(this)
        Estado.log("yt-dlp $v  |  QuickJS ${if (qjs) "✔" else "✘"}  |  ffmpeg ${if (ff) "✔" else "✘"}")
        Estado.log("Destino: ${Motor.carpetaDestino.absolutePath}")
        Estado.cambiar { it.copy(motorListo = true, preparando = false, ytdlpVersion = v) }
        Estado.estado("Listo. Pega o comparte un link de YouTube.")
    }

    companion object {
        const val CANAL = "descargas"
        const val PREFS = "ajustes"
        const val CLAVE_AUTO = "auto_actualizado_v1"
        const val CLAVE_VIBRAR = "vibrar"
        const val CLAVE_CALIDAD = "calidad"
        const val CLAVE_FORMATO = "formato"
    }
}

object BuildConfigLite {
    fun version(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }
}
