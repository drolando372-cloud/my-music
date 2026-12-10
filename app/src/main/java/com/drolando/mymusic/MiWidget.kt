package com.drolando.mymusic

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray

class MiWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, vista(context))
    }

    companion object {
        private val FONDOS = intArrayOf(
            R.drawable.widget_fondo_0, R.drawable.widget_fondo_1, R.drawable.widget_fondo_2,
            R.drawable.widget_fondo_3, R.drawable.widget_fondo_4, R.drawable.widget_fondo_5,
            R.drawable.widget_fondo_6, R.drawable.widget_fondo_7, R.drawable.widget_fondo_8
        )
        private val BOTONES = intArrayOf(
            R.drawable.widget_play_0, R.drawable.widget_play_1, R.drawable.widget_play_2,
            R.drawable.widget_play_3, R.drawable.widget_play_4, R.drawable.widget_play_5,
            R.drawable.widget_play_6, R.drawable.widget_play_7, R.drawable.widget_play_8
        )
        private val MARCOS = intArrayOf(
            R.drawable.widget_marco_0, R.drawable.widget_marco_1, R.drawable.widget_marco_2,
            R.drawable.widget_marco_3, R.drawable.widget_marco_4, R.drawable.widget_marco_5,
            R.drawable.widget_marco_6, R.drawable.widget_marco_7, R.drawable.widget_marco_8
        )

        // La carátula solo se vuelve a leer cuando cambia la canción.
        private var cacheUri: String? = null
        private var cacheImagen: Bitmap? = null

        fun actualizar(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MiWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, vista(context))
        }

        private fun caratula(context: Context, uri: String?): Bitmap? {
            if (uri == null) return null
            if (uri == cacheUri) return cacheImagen
            val imagen = runCatching { Biblioteca(context.applicationContext).caratula(uri, 160) }.getOrNull()
            cacheUri = uri
            cacheImagen = imagen
            return imagen
        }

        private fun vista(context: Context): RemoteViews {
            val sesion = context.getSharedPreferences("sesion", Context.MODE_PRIVATE)
            val titulo = sesion.getString("titulo", null)
            val sonando = sesion.getBoolean("sonando", false)
            val indice = Biblioteca.estiloGuardado(context).coerceIn(0, Tema.estilos.lastIndex)
            val e = Tema.estilos[indice]
            val vistas = RemoteViews(context.packageName, R.layout.widget)

            // Colores y fondo del tema elegido
            vistas.setInt(R.id.raiz, "setBackgroundResource", FONDOS[indice])
            vistas.setInt(R.id.play, "setBackgroundResource", BOTONES[indice])
            vistas.setInt(R.id.caratula, "setBackgroundResource", MARCOS[indice])
            vistas.setInt(R.id.linea, "setBackgroundColor", e.acento.toArgb())
            vistas.setTextColor(R.id.etiqueta, e.principal.toArgb())
            vistas.setTextColor(R.id.titulo, e.texto.toArgb())
            vistas.setTextColor(R.id.artista, e.gris.toArgb())
            listOf(R.id.anterior, R.id.play, R.id.siguiente).forEach {
                vistas.setInt(it, "setColorFilter", e.texto.toArgb())
            }

            // Textos
            vistas.setTextViewText(R.id.etiqueta, "${e.etiqueta} ▸ ${if (sonando) "SONANDO" else "EN PAUSA"}")
            vistas.setTextViewText(R.id.titulo, titulo ?: "Resonancia")
            vistas.setTextViewText(R.id.artista, sesion.getString("artista", null) ?: "Toca para elegir música")
            vistas.setImageViewResource(R.id.play, if (sonando) R.drawable.ic_pausa else R.drawable.ic_play)

            // Carátula de la canción, o una nota musical del color del tema
            val uri = runCatching {
                JSONArray(sesion.getString("cola", "[]")).optString(sesion.getInt("indice", 0)).takeIf { it.isNotBlank() }
            }.getOrNull()
            val imagen = if (titulo != null) caratula(context, uri) else null
            if (imagen != null) {
                vistas.setImageViewBitmap(R.id.caratula, imagen)
                vistas.setInt(R.id.caratula, "setColorFilter", 0)
            } else {
                vistas.setImageViewResource(R.id.caratula, R.drawable.widget_nota)
                vistas.setInt(R.id.caratula, "setColorFilter", e.principal.toArgb())
            }

            val abrir = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            vistas.setOnClickPendingIntent(R.id.raiz, abrir)
            // Sin canción guardada, los botones solo abren la app.
            val hay = titulo != null
            vistas.setOnClickPendingIntent(R.id.anterior, if (hay) tecla(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS) else abrir)
            vistas.setOnClickPendingIntent(R.id.play, if (hay) tecla(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else abrir)
            vistas.setOnClickPendingIntent(R.id.siguiente, if (hay) tecla(context, KeyEvent.KEYCODE_MEDIA_NEXT) else abrir)
            return vistas
        }

        /** Envía al servicio la misma señal que un botón de audífonos. */
        private fun tecla(context: Context, codigo: Int): PendingIntent {
            val intento = Intent(Intent.ACTION_MEDIA_BUTTON)
                .setComponent(ComponentName(context, PlaybackService::class.java))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, codigo))
            val banderas = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (codigo == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                PendingIntent.getForegroundService(context, codigo, intento, banderas)
            } else {
                PendingIntent.getService(context, codigo, intento, banderas)
            }
        }
    }
}
