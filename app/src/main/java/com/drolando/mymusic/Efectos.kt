package com.drolando.mymusic

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlin.math.ln

/** Ecualizador y refuerzo de bajos. Lo crea el servicio y lo usa la pantalla. */
object Efectos {
    private var eq: Equalizer? = null
    private var bajos: BassBoost? = null
    private var prefs: SharedPreferences? = null

    var sesion = 0
        private set
    var activo = false
        private set
    var fuerzaBajos = 0
        private set

    // Ganancia en dB para 60, 230, 910, 3600 y 14000 Hz.
    val ajustes = linkedMapOf(
        "Plano" to floatArrayOf(0f, 0f, 0f, 0f, 0f),
        "Rock" to floatArrayOf(5f, 2f, -2f, 2f, 5f),
        "Pop" to floatArrayOf(-1f, 2f, 5f, 2f, -1f),
        "Voz" to floatArrayOf(-3f, 0f, 4f, 4f, 0f),
        "Bajos" to floatArrayOf(7f, 4f, 0f, 0f, 0f),
        "Agudos" to floatArrayOf(0f, 0f, 0f, 4f, 7f)
    )

    val disponible get() = eq != null
    val hayBajos get() = bajos != null

    fun iniciar(context: Context, sesion: Int) {
        liberar()
        this.sesion = sesion
        val p = context.getSharedPreferences("ecualizador", Context.MODE_PRIVATE)
        prefs = p
        eq = runCatching { Equalizer(0, sesion) }.getOrNull()
        bajos = runCatching { BassBoost(0, sesion).takeIf { it.strengthSupported } }.getOrNull()
        for (i in 0 until bandas()) {
            if (p.contains("banda$i")) ponerNivel(i, p.getInt("banda$i", 0), false)
        }
        ponerBajos(p.getInt("bajos", 0))
        activar(p.getBoolean("activo", false))
    }

    fun activar(si: Boolean) {
        activo = si
        runCatching { eq?.enabled = si }
        runCatching { bajos?.enabled = si }
        prefs?.edit()?.putBoolean("activo", si)?.apply()
    }

    fun bandas(): Int = eq?.numberOfBands?.toInt() ?: 0
    fun frecuencia(i: Int): Int = (eq?.getCenterFreq(i.toShort()) ?: 0) / 1000
    fun nivel(i: Int): Int = eq?.getBandLevel(i.toShort())?.toInt() ?: 0
    fun minimo(): Int = eq?.bandLevelRange?.get(0)?.toInt() ?: -1500
    fun maximo(): Int = eq?.bandLevelRange?.get(1)?.toInt() ?: 1500

    fun ponerNivel(i: Int, milibeles: Int, guardar: Boolean = true) {
        val valor = milibeles.coerceIn(minimo(), maximo())
        runCatching { eq?.setBandLevel(i.toShort(), valor.toShort()) }
        if (guardar) prefs?.edit()?.putInt("banda$i", valor)?.apply()
    }

    fun ponerBajos(fuerza: Int) {
        fuerzaBajos = fuerza.coerceIn(0, 1000)
        runCatching { bajos?.setStrength(fuerzaBajos.toShort()) }
        prefs?.edit()?.putInt("bajos", fuerzaBajos)?.apply()
    }

    /** Aplica un ajuste a las bandas que tenga este celular. */
    fun aplicar(nombre: String) {
        val db = ajustes[nombre] ?: return
        val referencia = intArrayOf(60, 230, 910, 3600, 14000)
        for (i in 0 until bandas()) {
            val hz = frecuencia(i).coerceAtLeast(1)
            val cercana = referencia.indices.minByOrNull {
                kotlin.math.abs(ln(hz.toDouble()) - ln(referencia[it].toDouble()))
            } ?: 0
            ponerNivel(i, (db[cercana] * 100).toInt())
        }
        activar(true)
    }

    fun liberar() {
        runCatching { eq?.release() }
        runCatching { bajos?.release() }
        eq = null
        bajos = null
    }
}
