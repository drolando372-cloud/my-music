package com.drolando.mymusic

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

class Senal(val magnitudes: FloatArray, val onda: ByteArray, val hzPorPunto: Float)

/** Lo que está sonando; null si no hay permiso, está en pausa o el celular no lo permite. */
@Composable
fun capturarAudio(sonando: Boolean, nivelReal: Boolean = false): Senal? {
    val context = LocalContext.current
    var permiso by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permiso = it }
    LaunchedEffect(Unit) { if (!permiso) pedir.launch(Manifest.permission.RECORD_AUDIO) }

    // El analizador solo trabaja con la pantalla a la vista.
    val dueno = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(dueno.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) }
    DisposableEffect(dueno) {
        val oyente = androidx.lifecycle.LifecycleEventObserver { _, evento ->
            if (evento == androidx.lifecycle.Lifecycle.Event.ON_START) visible = true
            if (evento == androidx.lifecycle.Lifecycle.Event.ON_STOP) visible = false
        }
        dueno.lifecycle.addObserver(oyente)
        onDispose { dueno.lifecycle.removeObserver(oyente) }
    }

    var senal by remember { mutableStateOf<Senal?>(null) }
    DisposableEffect(permiso, sonando, nivelReal, visible) {
        var visor: Visualizer? = null
        if (permiso && sonando && visible) {
            runCatching {
                val nuevo = Visualizer(Efectos.sesion)
                visor = nuevo
                nuevo.setCaptureSize(Visualizer.getCaptureSizeRange()[1])
                // Por defecto Android estira la señal; para medir niveles se pide tal como suena.
                nuevo.setScalingMode(
                    if (nivelReal) Visualizer.SCALING_MODE_AS_PLAYED else Visualizer.SCALING_MODE_NORMALIZED
                )
                var onda = ByteArray(0)
                nuevo.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, datos: ByteArray?, hz: Int) {
                        if (datos != null) onda = datos.copyOf()
                    }

                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, hz: Int) {
                        if (fft == null) return
                        // "hz" llega en milihercios.
                        senal = Senal(Dsp.magnitudes(fft), onda, hz / 1000f / fft.size)
                    }
                }, Visualizer.getMaxCaptureRate(), true, true)
                nuevo.setEnabled(true)
            }
        }
        onDispose {
            runCatching { visor?.setEnabled(false); visor?.release() }
            senal = null
        }
    }
    return senal
}

/** Alturas de 0 a 1 para las barras; si no hay señal real, una animación suave. */
fun alturas(senal: Senal?, cuantas: Int, sonando: Boolean, fase: Float): FloatArray {
    if (senal != null) {
        val db = Dsp.bandas(senal.magnitudes, senal.hzPorPunto, cuantas)
        return FloatArray(cuantas) { ((db[it] + 48f) / 48f).coerceIn(0.03f, 1f) }
    }
    return FloatArray(cuantas) {
        if (sonando) 0.2f + 0.35f * kotlin.math.abs(kotlin.math.sin(fase * 2 + it * 0.55f)) else 0.05f
    }
}
