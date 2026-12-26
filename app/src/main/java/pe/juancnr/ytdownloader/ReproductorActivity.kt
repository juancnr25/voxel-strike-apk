package pe.juancnr.ytdownloader

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import java.io.File

/** Reproductor propio: recuerda dónde quedaste, muestra los subtítulos y sigue en ventana flotante. */
@OptIn(UnstableApi::class)
class ReproductorActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private lateinit var vista: PlayerView
    private lateinit var cabecera: View
    private var tarea: Tarea? = null
    private var privado = false
    private val posiciones by lazy { getSharedPreferences("posiciones", Context.MODE_PRIVATE) }
    private var proporcion = Rational(16, 9)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra("id").orEmpty()
        privado = intent.getBooleanExtra("privado", false)
        val fuente = if (privado) Boveda.fuente() else null
        if (privado) {
            proteger(true)
            if (fuente == null) { finish(); return }
        }
        val t = (if (privado) Boveda.estado.value.items.firstOrNull { it.t.id == id }?.t else Cola.buscar(id))?.takeIf { File(it.archivo).exists() }
        if (t == null) {
            Toast.makeText(this, "Ese archivo ya no está en el celular", Toast.LENGTH_SHORT).show()
            finish(); return
        }
        tarea = t
        setContentView(R.layout.reproductor)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        vista = findViewById(R.id.vista); cabecera = findViewById(R.id.cabecera)
        findViewById<TextView>(R.id.titulo).text = t.nombreVisible
        findViewById<View>(R.id.cerrar).setOnClickListener { finish() }
        findViewById<View>(R.id.compartir).apply { if (privado) visibility = View.GONE else setOnClickListener { startActivity(Compartir.intento(this@ReproductorActivity, t)) } }
        ViewCompat.setOnApplyWindowInsetsListener(cabecera) { v, i ->
            val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, 0)
            // Los controles quedan por encima de los botones de Android, aunque estén ocultos en ese momento
            val n = i.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout())
            vista.findViewById<View>(androidx.media3.ui.R.id.exo_controller)?.setPadding(n.left, 0, n.right, n.bottom)
            i
        }
        val barras = WindowCompat.getInsetsController(window, window.decorView)
        barras.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        val p = ExoPlayer.Builder(this).apply { if (fuente != null) setMediaSourceFactory(DefaultMediaSourceFactory(fuente)) }.setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build()
        player = p
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(if (t.tipo == Tipo.AUDIO) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        p.setHandleAudioBecomingNoisy(true)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setPreferredTextLanguage("es").build()
        p.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(s: VideoSize) {
                if (s.width > 0 && s.height > 0) {
                    val r = (s.width.toFloat() / s.height).coerceIn(.42f, 2.39f)
                    proporcion = Rational((r * 1000).toInt(), 1000); parametrosPip()
                }
            }
            override fun onIsPlayingChanged(j: Boolean) = parametrosPip()
            override fun onPlayerError(e: PlaybackException) {
                Registro.anotar("Reproductor: ${e.errorCodeName}")
                if (privado) {
                    Toast.makeText(this@ReproductorActivity, "Este celular no reproduce ese formato aquí. Sácalo de Privados para abrirlo con otra app.", Toast.LENGTH_LONG).show()
                    finish(); return
                }
                Toast.makeText(this@ReproductorActivity, "Este celular no reproduce ese formato aquí. Prueba con otra app.", Toast.LENGTH_LONG).show()
                Compartir.abrirCon(this@ReproductorActivity, t); finish()
            }
        })
        vista.player = p
        vista.setShowSubtitleButton(true)
        vista.setShowNextButton(false); vista.setShowPreviousButton(false)
        // Pantalla completa aunque tengas bloqueado el giro del celular
        if (t.tipo == Tipo.VIDEO) vista.setFullscreenButtonClickListener { completa ->
            requestedOrientation = if (completa && proporcion.toFloat() > 1f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        vista.controllerAutoShow = true
        vista.controllerHideOnTouch = true
        if (t.tipo == Tipo.AUDIO) {
            vista.controllerShowTimeoutMs = 0
            if (privado) Boveda.miniatura(id)?.let { b -> vista.defaultArtwork = BitmapDrawable(resources, BitmapFactory.decodeByteArray(b, 0, b.size)) }
            else if (t.miniaturaLocal.isNotBlank()) vista.defaultArtwork = android.graphics.drawable.Drawable.createFromPath(t.miniaturaLocal)
        }
        vista.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
            cabecera.visibility = v
            if (v == View.VISIBLE) barras.show(WindowInsetsCompat.Type.systemBars()) else barras.hide(WindowInsetsCompat.Type.systemBars())
        })
        p.setMediaItem(MediaItem.fromUri(File(t.archivo).toUri()))
        posiciones.getLong(t.id, 0L).takeIf { it > 5_000 }?.let { p.seekTo(it) }
        p.prepare(); p.play()
    }

    private val puedePip get() = !privado && tarea?.tipo == Tipo.VIDEO && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun parametrosPip() {
        if (!puedePip) return
        val b = PictureInPictureParams.Builder().setAspectRatio(proporcion)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) b.setAutoEnterEnabled(player?.isPlaying == true)
        runCatching { setPictureInPictureParams(b.build()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && puedePip && player?.isPlaying == true)
            runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(proporcion).build()) }
    }

    override fun onPictureInPictureModeChanged(enPip: Boolean, c: Configuration) {
        super.onPictureInPictureModeChanged(enPip, c)
        vista.useController = !enPip
        if (enPip) cabecera.visibility = View.GONE
    }

    override fun onStop() {
        super.onStop()
        val p = player ?: return; val t = tarea ?: return
        val casiFin = p.duration > 0 && p.currentPosition > p.duration - 8_000
        posiciones.edit().putLong(t.id, if (casiFin) 0 else p.currentPosition).apply()
        p.pause()
        // Al salir de la app Privados se cierra, y con él lo que se estaba viendo
        if (privado && !isChangingConfigurations) finish()
    }

    override fun onDestroy() { player?.release(); player = null; super.onDestroy() }

    companion object {
        fun intento(ctx: Context, t: Tarea): Intent = Intent(ctx, ReproductorActivity::class.java).putExtra("id", t.id)
        fun intentoPrivado(ctx: Context, t: Tarea): Intent = intento(ctx, t).putExtra("privado", true)
    }
}
