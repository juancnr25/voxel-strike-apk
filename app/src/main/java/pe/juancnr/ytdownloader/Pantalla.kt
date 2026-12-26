package pe.juancnr.ytdownloader

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.view.WindowManager

/** Mientras se ve Privados no hay capturas ni vista previa en las apps recientes. */
fun Activity.proteger(si: Boolean) {
    // Solo en la versión de pruebas del emulador, para poder revisar el diseño
    val pruebas = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && Settings.Global.getString(contentResolver, "ytd_capturas") == "1"
    if (si && !pruebas) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
