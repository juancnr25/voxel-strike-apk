package pe.juancnr.ytdownloader

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application(), ImageLoaderFactory {
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Avance de las descargas", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CANAL_FIN, "Descargas terminadas", NotificationManager.IMPORTANCE_DEFAULT).apply { enableVibration(false) })
        Ajustes.cargar(this)
        Cola.cargar(this, alcance)
        Boveda.cargar(this)
        // Privados se cierra apenas la app deja de verse
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var visibles = 0
            override fun onActivityStarted(a: Activity) { visibles++ }
            override fun onActivityStopped(a: Activity) { if (--visibles <= 0 && !a.isChangingConfigurations) Boveda.cerrar() }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        alcance.launch { Motor.preparar(this@App, alcance) }
    }

    /** Las miniaturas que faltan se sacan de un cuadro del propio video. */
    override fun newImageLoader() = ImageLoader.Builder(this).components { add(VideoFrameDecoder.Factory()) }.crossfade(true).build()

    companion object {
        const val CANAL = "descargas"
        const val CANAL_FIN = "terminadas"
    }
}
