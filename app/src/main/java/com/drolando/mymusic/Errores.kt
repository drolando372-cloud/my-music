package com.drolando.mymusic

import android.content.Context
import java.io.File

/** Si la app se cierra por un fallo, guarda el motivo para mostrarlo al abrirla. */
object Errores {
    private var puesto = false

    fun instalar(context: Context) {
        if (puesto) return
        puesto = true
        val archivo = File(context.filesDir, "ultimo_error.txt")
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            runCatching { archivo.writeText(android.util.Log.getStackTraceString(error).take(3000)) }
            anterior?.uncaughtException(hilo, error)
        }
    }

    fun pendiente(context: Context): String? =
        File(context.filesDir, "ultimo_error.txt").takeIf { it.exists() }?.readText()

    fun borrar(context: Context) {
        File(context.filesDir, "ultimo_error.txt").delete()
    }
}
