package com.drolando.mymusic

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Temporizador para dormir. La pantalla lo configura y el servicio lo cumple. */
object Temporizador {
    var fin by mutableStateOf(0L)
        private set
    var alTerminarCancion by mutableStateOf(false)
        private set

    val activo get() = fin > 0L || alTerminarCancion

    fun minutos(n: Int) {
        alTerminarCancion = false
        fin = SystemClock.elapsedRealtime() + n * 60_000L
    }

    fun finDeCancion() {
        fin = 0L
        alTerminarCancion = true
    }

    fun cancelar() {
        fin = 0L
        alTerminarCancion = false
    }

    fun restanteMinutos(): Long = ((fin - SystemClock.elapsedRealtime()) / 60_000L + 1).coerceAtLeast(0)
}
