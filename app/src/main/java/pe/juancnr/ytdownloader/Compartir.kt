package pe.juancnr.ytdownloader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import java.io.File

/** Abrir y compartir archivos con otras apps. */
object Compartir {
    fun mime(t: Tarea): String {
        val ext = File(t.archivo).extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: if (t.tipo == Tipo.AUDIO) "audio/*" else "video/*"
    }

    fun uri(ctx: Context, t: Tarea): Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.archivos", File(t.archivo))

    fun intento(ctx: Context, t: Tarea): Intent = Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType(mime(t)).putExtra(Intent.EXTRA_STREAM, uri(ctx, t)).putExtra(Intent.EXTRA_TITLE, t.nombreVisible)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = android.content.ClipData.newRawUri("", uri(ctx, t)) }, null)

    fun intentoVarios(ctx: Context, l: List<Tarea>): Intent {
        if (l.size == 1) return intento(ctx, l.first())
        val uris = ArrayList(l.map { uri(ctx, it) })
        val tipo = if (l.all { it.tipo == Tipo.VIDEO }) "video/*" else if (l.all { it.tipo == Tipo.AUDIO }) "audio/*" else "*/*"
        val clip = android.content.ClipData.newRawUri("", uris.first()).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        return Intent.createChooser(Intent(Intent.ACTION_SEND_MULTIPLE).setType(tipo).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = clip }, null)
    }

    fun abrirCon(ctx: Context, t: Tarea) {
        try {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, t), mime(t)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, "No tienes una app que abra este archivo", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * Recibe el link cuando tocas Compartir en otra app. Con "Descargar al compartir" activo lo pone en cola
 * sin sacarte de donde estás; si no, abre la app con el video ya leído.
 */
class CompartirActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val links = extraerLinks(intent?.getStringExtra(Intent.EXTRA_TEXT) ?: intent?.dataString)
        when {
            links.isEmpty() -> Toast.makeText(this, "Ese contenido no trae un link", Toast.LENGTH_SHORT).show()
            Ajustes.actual.directoAlCompartir -> {
                Cola.agregar(this, links.mapIndexed { i, u -> tareaRapida(u, orden = i) })
                Toast.makeText(this, "En cola, ${Ajustes.actual.calidad}p", Toast.LENGTH_SHORT).show()
            }
            else -> startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.ABRIR_LINK)
                .putExtra(Intent.EXTRA_TEXT, links.first()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        finish()
    }
}
