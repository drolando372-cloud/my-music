package com.drolando.mymusic

import kotlin.math.*

/** Cálculos de audio sin nada de Android, para poder probarlos. */
object Dsp {
    const val OBJETIVO_DB = -16f

    /** Magnitud de cada frecuencia a partir del formato FFT de Android. */
    fun magnitudes(fft: ByteArray): FloatArray = FloatArray(fft.size / 2) { k ->
        if (k == 0) 0f else hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
    }

    /** Decibelios relativos: 0 es el máximo posible de la captura. */
    fun decibelios(magnitud: Float): Float = (20f * log10(magnitud.coerceAtLeast(0.001f) / 181f)).coerceIn(-60f, 0f)

    /** Barras repartidas logarítmicamente entre 40 Hz y 16 kHz, en dB. */
    fun bandas(mags: FloatArray, hzPorPunto: Float, cuantas: Int): FloatArray = FloatArray(cuantas) { i ->
        val desde = 40f * 400f.pow(i.toFloat() / cuantas)
        val hasta = 40f * 400f.pow((i + 1f) / cuantas)
        val a = (desde / hzPorPunto).toInt().coerceIn(1, mags.size - 1)
        val b = (hasta / hzPorPunto).toInt().coerceIn(a, mags.size - 1)
        var maximo = 0f
        for (k in a..b) maximo = max(maximo, mags[k])
        decibelios(maximo)
    }

    /** Frecuencia más fuerte en Hz; 0 si hay silencio. */
    fun pico(mags: FloatArray, hzPorPunto: Float): Float {
        var k = 0
        for (i in 1 until mags.size) if (mags[i] > mags[k]) k = i
        return if (mags[k] < 2f) 0f else k * hzPorPunto
    }

    /** Porcentaje de energía en graves, medios y agudos. */
    fun reparto(mags: FloatArray, hzPorPunto: Float): Triple<Int, Int, Int> {
        var graves = 0f
        var medios = 0f
        var agudos = 0f
        for (k in 1 until mags.size) {
            val e = mags[k] * mags[k]
            val hz = k * hzPorPunto
            if (hz < 250) graves += e else if (hz < 4000) medios += e else agudos += e
        }
        val total = graves + medios + agudos
        if (total <= 0f) return Triple(0, 0, 0)
        return Triple((graves * 100 / total).roundToInt(), (medios * 100 / total).roundToInt(), (agudos * 100 / total).roundToInt())
    }

    /** Nivel promedio (RMS) de la onda capturada, que viene sin signo y centrada en 128. */
    fun rms(onda: ByteArray): Float {
        if (onda.isEmpty()) return -60f
        var suma = 0.0
        for (b in onda) {
            val x = ((b.toInt() and 0xFF) - 128) / 128.0
            suma += x * x
        }
        return (20 * log10(sqrt(suma / onda.size).coerceAtLeast(0.001))).toFloat()
    }

    /** Cuánto subir o bajar una canción (dB) sin que las subidas saturen demasiado. */
    fun ganancia(rmsDb: Float, picoDb: Float): Float {
        val deseada = OBJETIVO_DB - rmsDb
        val tope = if (deseada > 0) min(9f, max(0f, 3f - picoDb)) else 9f
        return deseada.coerceIn(-12f, tope)
    }
}
