package pe.juancnr.ytdownloader

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import javax.crypto.Cipher

/** El aviso de huella del propio Android. Solo se ofrece con sensores de clase fuerte, los que pueden custodiar una clave. */
object Huella {
    fun disponible(ctx: Context): Boolean = Build.VERSION.SDK_INT >= 30 &&
        ctx.getSystemService(BiometricManager::class.java)?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    @RequiresApi(30)
    fun pedir(act: Activity, titulo: String, cifrador: Cipher, alFallar: (String) -> Unit = {}, alLograr: (Cipher) -> Unit) {
        val hilo = act.mainExecutor
        BiometricPrompt.Builder(act).setTitle(titulo)
            .setNegativeButton("Usar contraseña", hilo) { _, _ -> }
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(false).build()
            .authenticate(BiometricPrompt.CryptoObject(cifrador), CancellationSignal(), hilo, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { r.cryptoObject?.cipher?.let(alLograr) }
                override fun onAuthenticationError(codigo: Int, texto: CharSequence?) {
                    // 5 y 10: se canceló. 13: tocó "Usar contraseña". No hace falta decir nada
                    if (codigo !in setOf(5, 10, 13)) alFallar(texto?.toString() ?: "El sensor no respondió")
                }
            })
    }
}
