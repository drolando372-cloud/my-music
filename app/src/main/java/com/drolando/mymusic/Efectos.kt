package com.drolando.mymusic

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.ln

/** Ecualizador, bajos y volumen. Lo crea el servicio y lo usa la pantalla. */
object Efectos {
    private var eq: Equalizer? = null
    private var bajos: BassBoost? = null
    private var realce: LoudnessEnhancer? = null
    private var prefs: SharedPreferences? = null
    private var porCancion: SharedPreferences? = null
    private var perfiles: SharedPreferences? = null

    /** Cambia con cada ajuste para que la pantalla se vuelva a dibujar. */
    var version by mutableStateOf(0)
        private set

    var sesion = 0
        private set
    var activo = false
        private set
    var fuerzaBajos = 0
        private set

    /** Canción que está sonando y si tiene un ajuste propio. */
    var cancion: String? = null
        private set
    var propia = false
        private set

    // Ganancia en dB para 60, 230, 910, 3600 y 14000 Hz.
    val ajustes = linkedMapOf(
        "Plano" to floatArrayOf(0f, 0f, 0f, 0f, 0f),
        "Rock" to floatArrayOf(5f, 2f, -2f, 2f, 5f),
        "Pop" to floatArrayOf(-1f, 2f, 5f, 2f, -1f),
        "Voz" to floatArrayOf(-3f, 0f, 4f, 4f, 0f),
        "Bajos" to floatArrayOf(7f, 4f, 0f, 0f, 0f),
        "Agudos" to floatArrayOf(0f, 0f, 0f, 4f, 7f),
        "Clásica" to floatArrayOf(3f, 1f, -1f, 2f, 3f),
        "Jazz" to floatArrayOf(3f, 2f, -1f, 2f, 4f),
        "Metal" to floatArrayOf(5f, 3f, -3f, 3f, 4f),
        "Podcast" to floatArrayOf(-5f, -1f, 4f, 3f, -2f)
    )

    val disponible get() = eq != null
    val hayBajos get() = bajos != null

    fun iniciar(context: Context, sesion: Int) {
        liberar()
        this.sesion = sesion
        prefs = context.getSharedPreferences("ecualizador", Context.MODE_PRIVATE)
        porCancion = context.getSharedPreferences("eq_canciones", Context.MODE_PRIVATE)
        perfiles = context.getSharedPreferences("eq_perfiles", Context.MODE_PRIVATE)
        eq = runCatching { Equalizer(0, sesion) }.getOrNull()
        bajos = runCatching { BassBoost(0, sesion).takeIf { it.strengthSupported } }.getOrNull()
        realce = runCatching { LoudnessEnhancer(sesion) }.getOrNull()
        cancion = null
        propia = false
        cargarGeneral()
    }

    private fun cargarGeneral() {
        val p = prefs ?: return
        for (i in 0 until bandas()) ponerBanda(i, p.getInt("banda$i", 0))
        fijarBajos(p.getInt("bajos", 0))
        encender(p.getBoolean("activo", false))
        version++
    }

    /** Estado como texto: "activo;bajos;banda,banda,..." */
    private fun estado(): String = "$activo;$fuerzaBajos;" + (0 until bandas()).joinToString(",") { nivel(it).toString() }

    private fun aplicarEstado(texto: String) {
        val partes = texto.split(";")
        if (partes.size != 3) return
        partes[2].split(",").forEachIndexed { i, v -> v.toIntOrNull()?.let { if (i < bandas()) ponerBanda(i, it) } }
        fijarBajos(partes[1].toIntOrNull() ?: 0)
        encender(partes[0] == "true")
        version++
    }

    /** Los cambios se guardan en la canción si tiene ajuste propio; si no, en el general. */
    private fun guardar() {
        val uri = cancion
        if (propia && uri != null) {
            porCancion?.edit()?.putString(uri, estado())?.apply()
        } else {
            val editor = prefs?.edit() ?: return
            for (i in 0 until bandas()) editor.putInt("banda$i", nivel(i))
            editor.putInt("bajos", fuerzaBajos).putBoolean("activo", activo).apply()
        }
        version++
    }

    fun cambiarCancion(uri: String?) {
        if (uri == cancion) return
        cancion = uri
        val guardado = uri?.let { porCancion?.getString(it, null) }
        val teniaPropia = propia
        propia = guardado != null
        if (guardado != null) aplicarEstado(guardado) else if (teniaPropia) cargarGeneral() else version++
    }

    fun soloParaEstaCancion(si: Boolean) {
        val uri = cancion ?: return
        propia = si
        if (si) {
            porCancion?.edit()?.putString(uri, estado())?.apply()
            version++
        } else {
            porCancion?.edit()?.remove(uri)?.apply()
            cargarGeneral()
        }
    }

    private fun encender(si: Boolean) {
        activo = si
        runCatching { eq?.enabled = si }
        runCatching { bajos?.enabled = si }
    }

    private fun ponerBanda(i: Int, milibeles: Int) {
        runCatching { eq?.setBandLevel(i.toShort(), milibeles.coerceIn(minimo(), maximo()).toShort()) }
    }

    private fun fijarBajos(fuerza: Int) {
        fuerzaBajos = fuerza.coerceIn(0, 1000)
        runCatching { bajos?.setStrength(fuerzaBajos.toShort()) }
    }

    fun activar(si: Boolean) {
        encender(si)
        guardar()
    }

    fun bandas(): Int = eq?.numberOfBands?.toInt() ?: 0
    fun frecuencia(i: Int): Int = (eq?.getCenterFreq(i.toShort()) ?: 0) / 1000
    fun nivel(i: Int): Int = eq?.getBandLevel(i.toShort())?.toInt() ?: 0
    fun minimo(): Int = eq?.bandLevelRange?.get(0)?.toInt() ?: -1500
    fun maximo(): Int = eq?.bandLevelRange?.get(1)?.toInt() ?: 1500

    fun ponerNivel(i: Int, milibeles: Int) {
        ponerBanda(i, milibeles)
        guardar()
    }

    fun ponerBajos(fuerza: Int) {
        fijarBajos(fuerza)
        guardar()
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
            ponerBanda(i, (db[cercana] * 100).toInt())
        }
        encender(true)
        guardar()
    }

    // ---- Perfiles propios ----
    fun misPerfiles(): List<String> = perfiles?.all?.keys?.sorted() ?: emptyList()
    fun guardarPerfil(nombre: String) {
        perfiles?.edit()?.putString(nombre, estado())?.apply()
        version++
    }
    fun usarPerfil(nombre: String) {
        aplicarEstado(perfiles?.getString(nombre, null) ?: return)
        guardar()
    }
    fun borrarPerfil(nombre: String) {
        perfiles?.edit()?.remove(nombre)?.apply()
        version++
    }

    /** Sube el volumen de canciones suaves (milibelios). */
    fun realzar(milibeles: Int) {
        runCatching {
            realce?.setTargetGain(milibeles)
            realce?.enabled = milibeles > 0
        }
    }

    fun liberar() {
        runCatching { eq?.release() }
        runCatching { bajos?.release() }
        runCatching { realce?.release() }
        eq = null
        bajos = null
        realce = null
    }
}
