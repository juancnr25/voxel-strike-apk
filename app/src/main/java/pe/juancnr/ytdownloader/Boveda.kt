package pe.juancnr.ytdownloader

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.math.BigInteger
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Un archivo guardado en Privados. [nombre] y [huella] (SHA-256) permiten devolverlo idéntico. */
data class Privado(val t: Tarea, val nombre: String, val huella: String)

data class Trabajo(val texto: String, val hechos: Int, val total: Int, val avance: Float)

data class EstadoBoveda(
    val creada: Boolean = false,
    val huella: Boolean = false,
    val abierta: Boolean = false,
    val items: List<Privado> = emptyList(),
    val trabajo: Trabajo? = null,
)

sealed interface Intento {
    data object Bien : Intento
    data class Mala(val quedan: Int) : Intento
    data class Espera(val segundos: Int) : Intento
}

/**
 * Privados: los archivos se cifran con AES-256 dentro de la carpeta interna de la app y se borran de Descargas.
 *
 * Una clave maestra al azar cifra todo. Esa clave solo existe en disco envuelta: una copia con la contraseña
 * (PBKDF2) y, si lo activas, otra con una clave del chip de seguridad que exige tu huella. La contraseña no se guarda.
 */
object Boveda {
    private const val VUELTAS = 210_000
    private const val ALIAS = "privados"
    private const val INTENTOS = 5

    private class Llaves(maestra: ByteArray) {
        val archivos = derivar(maestra, "archivos"); val indice = derivar(maestra, "indice"); val copia = maestra
        private fun derivar(m: ByteArray, uso: String) =
            SecretKeySpec(Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(m, "HmacSHA256")) }.doFinal(uso.toByteArray()), "AES")
    }

    private val azar = SecureRandom()
    private lateinit var sp: SharedPreferences
    private lateinit var dir: File
    private lateinit var archivoIndice: AtomicFile
    @Volatile private var llaves: Llaves? = null
    private var indice: List<Privado> = emptyList()
    @Volatile private var ocupada = false
    @Volatile private var cerrarAlTerminar = false

    private val _e = MutableStateFlow(EstadoBoveda())
    val estado: StateFlow<EstadoBoveda> = _e

    fun cargar(ctx: Context) {
        sp = ctx.getSharedPreferences("privados", Context.MODE_PRIVATE)
        dir = File(ctx.filesDir, "privados").apply { mkdirs() }
        archivoIndice = AtomicFile(File(dir, "indice"))
        _e.value = EstadoBoveda(creada = sp.contains("envuelta"), huella = sp.contains("huella"))
    }

    // ───────────────────────── Abrir y cerrar ─────────────────────────

    /** Crea la clave maestra. Lento a propósito (PBKDF2): llamar fuera del hilo principal. */
    @Synchronized fun crear(clave: String) {
        check(!sp.contains("envuelta"))
        val maestra = ByteArray(32).also(azar::nextBytes)
        guardarEnvuelta(maestra, clave)
        entrar(Llaves(maestra))
    }

    @Synchronized fun abrir(clave: String): Intento {
        val ahora = System.currentTimeMillis()
        val hasta = sp.getLong("esperaHasta", 0)
        // Si alguien atrasa el reloj para saltarse la espera, la espera sigue en pie
        if (ahora < hasta) return Intento.Espera(((hasta - ahora) / 1000 + 1).coerceAtMost(3600).toInt())
        val m = desenvolver(clave)
        if (m == null) {
            val f = sp.getInt("fallos", 0) + 1
            val e = sp.edit().putInt("fallos", f)
            return if (f >= INTENTOS) {
                val s = (30L shl (f - INTENTOS).coerceAtMost(7)).coerceAtMost(3600)
                e.putLong("esperaHasta", ahora + s * 1000).commit(); Intento.Espera(s.toInt())
            } else { e.commit(); Intento.Mala(INTENTOS - f) }
        }
        entrar(Llaves(m))
        return Intento.Bien
    }

    private fun entrar(ll: Llaves) {
        sp.edit().remove("fallos").remove("esperaHasta").apply()
        // Si quedó un trabajo en curso, su índice en memoria es el más nuevo
        if (!ocupada) {
            indice = leerIndice(ll)
            // Restos de un bloqueo interrumpido: el original sigue en Descargas porque se borra al final
            val validos = indice.map { it.t.id }.toSet()
            dir.listFiles().orEmpty().filter { it.name.endsWith(".tmp") || (it.extension in setOf("bin", "min") && it.nameWithoutExtension !in validos) }.forEach { it.delete() }
        }
        llaves = ll; cerrarAlTerminar = false
        publicar()
    }

    private fun publicar() = _e.update { it.copy(creada = sp.contains("envuelta"), huella = sp.contains("huella"), abierta = true, items = indice) }

    /** Olvida la clave. Se llama al salir de Privados y cada vez que la app deja de verse. */
    fun cerrar() {
        if (!_e.value.abierta && llaves == null) return
        _e.update { it.copy(abierta = false, items = emptyList()) }
        if (ocupada) cerrarAlTerminar = true else { llaves = null; indice = emptyList() }
    }

    /** Requiere estar adentro: quien ya abrió Privados puede poner otra contraseña. */
    @Synchronized fun cambiarClave(nueva: String): Boolean {
        val ll = llaves ?: return false
        guardarEnvuelta(ll.copia, nueva); return true
    }

    /** Borra lo guardado y la contraseña. No hay vuelta atrás. */
    @Synchronized fun borrarTodo() {
        if (ocupada) return
        llaves = null; indice = emptyList()
        dir.listFiles().orEmpty().forEach { it.delete() }
        sp.edit().clear().commit()
        runCatching { almacen().deleteEntry(ALIAS) }
        _e.value = EstadoBoveda()
    }

    private fun derivada(clave: String, sal: ByteArray): SecretKey {
        val s = PBEKeySpec(clave.toCharArray(), sal, VUELTAS, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).encoded, "AES") } finally { s.clearPassword() }
    }

    private fun guardarEnvuelta(maestra: ByteArray, clave: String) {
        val sal = ByteArray(16).also(azar::nextBytes)
        val b = sal + sellar(derivada(clave, sal), maestra)
        if (!sp.edit().putString("envuelta", Base64.encodeToString(b, Base64.NO_WRAP)).commit()) throw IOException("no se guardó la contraseña")
    }

    private fun desenvolver(clave: String): ByteArray? {
        val b = Base64.decode(sp.getString("envuelta", ""), Base64.NO_WRAP)
        return try { abrirSello(derivada(clave, b.copyOf(16)), b.copyOfRange(16, b.size)) } catch (e: AEADBadTagException) { null }
    }

    // ───────────────────────── Huella ─────────────────────────

    private fun almacen() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    /** Cifrador que el sensor debe autorizar para guardar la copia de la clave maestra. */
    @RequiresApi(30)
    fun cifradorHuella(): Cipher {
        runCatching { almacen().deleteEntry(ALIAS) }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true).setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true).build())
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, g.generateKey()) }
    }

    @Synchronized fun guardarHuella(c: Cipher): Boolean {
        val ll = llaves ?: return false
        val b = c.iv + c.doFinal(ll.copia)
        sp.edit().putString("huella", Base64.encodeToString(b, Base64.NO_WRAP)).commit()
        _e.update { it.copy(huella = true) }
        return true
    }

    /** null si cambiaste las huellas del celular: Android invalida la clave y hay que activarla otra vez. */
    fun descifradorHuella(): Cipher? = try {
        val b = Base64.decode(sp.getString("huella", ""), Base64.NO_WRAP)
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, almacen().getKey(ALIAS, null) as SecretKey, GCMParameterSpec(128, b, 0, 12)) }
    } catch (e: KeyPermanentlyInvalidatedException) { quitarHuella(); null } catch (e: Exception) { Registro.anotar("Huella: $e"); quitarHuella(); null }

    @Synchronized fun abrirConHuella(c: Cipher): Boolean = try {
        val b = Base64.decode(sp.getString("huella", ""), Base64.NO_WRAP)
        entrar(Llaves(c.doFinal(b, 12, b.size - 12))); true
    } catch (e: Exception) { Registro.anotar("Huella: $e"); false }

    fun quitarHuella() {
        sp.edit().remove("huella").commit(); runCatching { almacen().deleteEntry(ALIAS) }
        _e.update { it.copy(huella = false) }
    }

    // ───────────────────────── Guardar, sacar y borrar ─────────────────────────

    /**
     * Mueve archivos a Privados. El original se borra al final, después de releer la copia cifrada completa
     * y de comprobar que descifra igual; si la app se cierra a la mitad, no se pierde nada.
     */
    fun guardar(ctx: Context, tareas: List<Tarea>): String = trabajar { ll ->
        var bien = 0; var negados = 0; var fallas = 0; var espacio = false
        val nm = ctx.getSystemService(NotificationManager::class.java)
        tareas.forEachIndexed { k, t ->
            val origen = File(t.archivo)
            if (!origen.exists()) { Cola.descartar(t); return@forEachIndexed }
            if (dir.usableSpace < origen.length() + 80_000_000) { espacio = true; return@forEachIndexed }
            val aviso = { p: Float -> informar("Bloqueando", k, tareas.size, p) }
            aviso(0f)
            val tmp = File(dir, "${t.id}.tmp"); val bin = File(dir, "${t.id}.bin"); val mini = File(dir, "${t.id}.min")
            try {
                val huella = cifrar(ll, origen, tmp) { aviso(it * .6f) }
                if (descifrar(ll, tmp, null) { aviso(.6f + it * .4f) } != huella) throw IOException("la copia cifrada no coincide")
                val cuadro = cuadroDe(t)
                if (!tmp.renameTo(bin)) throw IOException("no se pudo guardar la copia")
                if (cuadro != null) mini.writeBytes(sellar(ll.indice, cuadro)) else mini.delete()
                val antes = indice
                indice = antes.filter { it.t.id != t.id } + Privado(t.copy(archivo = bin.absolutePath, miniaturaLocal = "", miniatura = ""), origen.name, huella)
                escribirIndice(ll)
                if (!origen.delete() && origen.exists()) {
                    // Android no deja borrar el original: se deshace para no dejarlo a la vista creyendo que está protegido
                    indice = antes; escribirIndice(ll); bin.delete(); mini.delete(); negados++
                    return@forEachIndexed
                }
                MediaScannerConnection.scanFile(ctx, arrayOf(t.archivo), null, null)
                nm.cancel(t.id.hashCode())
                olvidarImagen(ctx, t)
                Cola.descartar(t)
                bien++
                if (_e.value.abierta) publicar()
            } catch (e: Exception) {
                tmp.delete(); fallas++
                Registro.anotar("Privados, guardar: $e")
            }
        }
        listOfNotNull(
            when (bien) { 0 -> null; 1 -> "1 archivo bloqueado"; else -> "$bien archivos bloqueados" },
            if (negados > 0) "Android no dejó mover $negados" else null,
            if (espacio) "Falta espacio para el resto" else null,
            if (fallas > 0) "$fallas no se pudieron bloquear" else null,
        ).joinToString(". ")
    }

    /** Devuelve los archivos a Descargas con su nombre original. */
    fun sacar(ctx: Context, lista: List<Privado>): String = trabajar { ll ->
        var bien = 0; var fallas = 0; var espacio = false
        val taller = File(Motor.carpeta, "tmp").apply { mkdirs() }
        runCatching { File(taller, ".nomedia").createNewFile() }
        lista.forEachIndexed { k, p ->
            val bin = File(p.t.archivo); val tmp = File(taller, "${p.t.id}.sacar")
            if (dir.usableSpace < bin.length() + 80_000_000) { espacio = true; return@forEachIndexed }
            informar("Devolviendo a Descargas", k, lista.size, 0f)
            try {
                if (descifrar(ll, bin, tmp) { informar("Devolviendo a Descargas", k, lista.size, it) } != p.huella) throw IOException("el archivo cifrado está dañado")
                val mini = miniatura(ll, p.t.id)?.let { b -> File(Cola.miniaturas, "${p.t.id}.jpg").apply { writeBytes(b) } }
                val destino = Cola.recibir(tmp, p.nombre, p.t.copy(miniaturaLocal = mini?.absolutePath.orEmpty()))
                indice = indice.filter { it.t.id != p.t.id }; escribirIndice(ll)
                bin.delete(); File(dir, "${p.t.id}.min").delete()
                MediaScannerConnection.scanFile(ctx, arrayOf(destino.absolutePath), null, null)
                bien++
                if (_e.value.abierta) publicar()
            } catch (e: Exception) {
                tmp.delete(); fallas++
                Registro.anotar("Privados, sacar: $e")
            }
        }
        listOfNotNull(
            when (bien) { 0 -> null; 1 -> "1 archivo devuelto a Descargas"; else -> "$bien archivos devueltos a Descargas" },
            if (espacio) "Falta espacio para el resto" else null,
            if (fallas > 0) "$fallas no se pudieron sacar" else null,
        ).joinToString(". ")
    }

    fun borrar(lista: List<Privado>): String = trabajar { ll ->
        val ids = lista.map { it.t.id }.toSet()
        indice = indice.filter { it.t.id !in ids }; escribirIndice(ll)
        ids.forEach { File(dir, "$it.bin").delete(); File(dir, "$it.min").delete() }
        if (ids.size == 1) "Archivo borrado" else "${ids.size} archivos borrados"
    }

    private fun trabajar(f: (Llaves) -> String): String {
        val ll = synchronized(this) {
            if (ocupada) return "Espera a que termine lo anterior"
            llaves?.also { ocupada = true } ?: return "Abre Privados primero"
        }
        return try { f(ll) } finally {
            synchronized(this) {
                ocupada = false
                if (cerrarAlTerminar) { llaves = null; indice = emptyList(); cerrarAlTerminar = false } else if (_e.value.abierta) publicar()
                _e.update { it.copy(trabajo = null) }
            }
        }
    }

    private fun informar(texto: String, k: Int, total: Int, p: Float) = _e.update { it.copy(trabajo = Trabajo(texto, k + 1, total, (k + p) / total)) }

    // ───────────────────────── Imágenes ─────────────────────────

    /** Miniatura descifrada; null si no hay o si Privados está cerrado. */
    fun miniatura(id: String): ByteArray? = llaves?.let { miniatura(it, id) }

    private fun miniatura(ll: Llaves, id: String): ByteArray? =
        File(dir, "$id.min").takeIf { it.exists() }?.let { f -> runCatching { abrirSello(ll.indice, f.readBytes()) }.getOrNull() }

    private fun cuadroDe(t: Tarea): ByteArray? = runCatching {
        val local = File(t.miniaturaLocal)
        if (t.miniaturaLocal.isNotBlank() && local.exists()) return@runCatching local.readBytes()
        val b: Bitmap? = MediaMetadataRetriever().use { m ->
            m.setDataSource(t.archivo)
            if (t.tipo == Tipo.AUDIO) m.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            else m.getFrameAtTime((t.duracion / 10).coerceAtMost(8) * 1_000_000L)
        }
        b?.let { o ->
            val k = 640f / maxOf(o.width, o.height)
            val chico = if (k < 1) Bitmap.createScaledBitmap(o, (o.width * k).toInt().coerceAtLeast(1), (o.height * k).toInt().coerceAtLeast(1), true) else o
            ByteArrayOutputStream().also { chico.compress(Bitmap.CompressFormat.JPEG, 84, it) }.toByteArray()
        }
    }.getOrNull()

    /** Que no quede una copia de la miniatura en la memoria de imágenes. */
    @kotlin.OptIn(ExperimentalCoilApi::class)
    private fun olvidarImagen(ctx: Context, t: Tarea) = runCatching {
        ctx.imageLoader.memoryCache?.clear()
        if (t.miniatura.isNotBlank()) ctx.imageLoader.diskCache?.remove(t.miniatura)
    }

    // ───────────────────────── Índice ─────────────────────────

    private fun escribirIndice(ll: Llaves) {
        val j = JSONArray(indice.map { JSONObject().put("t", it.t.aJson()).put("nombre", it.nombre).put("huella", it.huella) }).toString()
        val o = archivoIndice.startWrite()
        try { o.write(sellar(ll.indice, j.toByteArray())); archivoIndice.finishWrite(o) } catch (e: Exception) { archivoIndice.failWrite(o); throw e }
    }

    private fun leerIndice(ll: Llaves): List<Privado> {
        if (!archivoIndice.baseFile.exists() && !File(archivoIndice.baseFile.path + ".bak").exists()) return emptyList()
        val a = JSONArray(String(abrirSello(ll.indice, archivoIndice.readFully())))
        return (0 until a.length()).map { val o = a.getJSONObject(it); Privado(Tarea.deJson(o.getJSONObject("t")), o.getString("nombre"), o.getString("huella")) }
    }

    // ───────────────────────── Cifrado ─────────────────────────

    /** AES-GCM: además de cifrar, detecta si alguien alteró el contenido. */
    private fun sellar(k: SecretKey, datos: ByteArray): ByteArray {
        val iv = ByteArray(12).also(azar::nextBytes)
        return iv + Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)) }.doFinal(datos)
    }

    private fun abrirSello(k: SecretKey, b: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12)

    /** AES-CTR: permite saltar a cualquier punto del video sin descifrar lo anterior. */
    private fun ctr(modo: Int, k: SecretKey, iv: ByteArray, posicion: Long): Cipher {
        val n = BigInteger(1, iv).add(BigInteger.valueOf(posicion / 16)).toByteArray()
        val bloque = ByteArray(16).also { b -> val u = n.takeLast(16).toByteArray(); u.copyInto(b, 16 - u.size) }
        return Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(modo, k, IvParameterSpec(bloque))
            (posicion % 16).toInt().let { if (it > 0) update(ByteArray(it)) }
        }
    }

    private fun MessageDigest.texto() = digest().joinToString("") { "%02x".format(it) }

    /** Formato: 16 bytes al azar y luego el contenido cifrado. Devuelve el SHA-256 del original. */
    private fun cifrar(ll: Llaves, origen: File, destino: File, avisar: (Float) -> Unit): String {
        val iv = ByteArray(16).also(azar::nextBytes)
        val c = ctr(Cipher.ENCRYPT_MODE, ll.archivos, iv, 0); val d = MessageDigest.getInstance("SHA-256")
        val total = origen.length().coerceAtLeast(1); var van = 0L; val b = ByteArray(1 shl 20)
        FileInputStream(origen).use { e ->
            FileOutputStream(destino).use { s ->
                s.write(iv)
                while (true) {
                    val n = e.read(b); if (n < 0) break
                    d.update(b, 0, n); c.update(b, 0, n)?.let(s::write)
                    van += n; avisar(van.toFloat() / total)
                }
                c.doFinal()?.let(s::write)
                s.fd.sync()
            }
        }
        return d.texto()
    }

    /** Con [destino] null solo comprueba. Devuelve el SHA-256 de lo descifrado. */
    private fun descifrar(ll: Llaves, origen: File, destino: File?, avisar: (Float) -> Unit): String {
        val d = MessageDigest.getInstance("SHA-256"); val total = (origen.length() - 16).coerceAtLeast(1); var van = 0L; val b = ByteArray(1 shl 20)
        FileInputStream(origen).use { e ->
            val iv = ByteArray(16); var l = 0
            while (l < 16) { val n = e.read(iv, l, 16 - l); if (n < 0) throw IOException("archivo cifrado incompleto"); l += n }
            val c = ctr(Cipher.DECRYPT_MODE, ll.archivos, iv, 0)
            val s = destino?.let(::FileOutputStream)
            try {
                fun sale(x: ByteArray?) { if (x != null && x.isNotEmpty()) { d.update(x); s?.write(x) } }
                while (true) {
                    val n = e.read(b); if (n < 0) break
                    sale(c.update(b, 0, n)); van += n; avisar(van.toFloat() / total)
                }
                sale(c.doFinal()); s?.fd?.sync()
            } finally { s?.close() }
        }
        return d.texto()
    }

    /** Para el reproductor: descifra al vuelo, sin dejar una copia en el celular. */
    @OptIn(UnstableApi::class)
    fun fuente(): DataSource.Factory? = llaves?.let { ll -> DataSource.Factory { FuenteCifrada(ll.archivos) } }

    @OptIn(UnstableApi::class)
    private class FuenteCifrada(private val k: SecretKey) : BaseDataSource(false) {
        private var uri: Uri? = null
        private var f: RandomAccessFile? = null
        private var c: Cipher? = null
        private var restan = 0L

        override fun open(s: DataSpec): Long {
            uri = s.uri
            transferInitializing(s)
            val a = RandomAccessFile(File(s.uri.path!!), "r").also { f = it }
            val total = a.length() - 16
            if (s.position > total) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            val iv = ByteArray(16); a.readFully(iv); a.seek(16 + s.position)
            c = ctr(Cipher.DECRYPT_MODE, k, iv, s.position)
            restan = if (s.length == C.LENGTH_UNSET.toLong()) total - s.position else minOf(s.length, total - s.position)
            transferStarted(s)
            return restan
        }

        override fun read(b: ByteArray, desde: Int, largo: Int): Int {
            if (largo == 0) return 0
            if (restan == 0L) return C.RESULT_END_OF_INPUT
            val n = f!!.read(b, desde, minOf(largo.toLong(), restan).toInt())
            if (n < 0) return C.RESULT_END_OF_INPUT
            c!!.update(b, desde, n)?.copyInto(b, desde)
            restan -= n; bytesTransferred(n)
            return n
        }

        override fun getUri() = uri
        override fun close() {
            val abierto = f != null
            uri = null; c = null
            try { f?.close() } finally { f = null; if (abierto) transferEnded() }
        }
    }
}
