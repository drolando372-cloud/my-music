package com.drolando.mymusic

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.widget.RemoteViews

class MiWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, vista(context))
    }

    companion object {
        fun actualizar(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MiWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, vista(context))
        }

        private fun vista(context: Context): RemoteViews {
            val sesion = context.getSharedPreferences("sesion", Context.MODE_PRIVATE)
            val titulo = sesion.getString("titulo", null)
            val estilo = context.getSharedPreferences("biblioteca", Context.MODE_PRIVATE).getInt("estilo", 0)
            val vistas = RemoteViews(context.packageName, R.layout.widget)
            vistas.setInt(
                R.id.raiz, "setBackgroundResource",
                listOf(
                    R.drawable.widget_fondo_0, R.drawable.widget_fondo_1, R.drawable.widget_fondo_2,
                    R.drawable.widget_fondo_3, R.drawable.widget_fondo_4, R.drawable.widget_fondo_5,
                    R.drawable.widget_fondo_6, R.drawable.widget_fondo_7, R.drawable.widget_fondo_8
                ).getOrElse(estilo) { R.drawable.widget_fondo_0 }
            )
            vistas.setTextViewText(R.id.titulo, titulo ?: "My Music")
            vistas.setTextViewText(R.id.artista, sesion.getString("artista", null) ?: "Toca para elegir música")
            vistas.setImageViewResource(
                R.id.play, if (sesion.getBoolean("sonando", false)) R.drawable.ic_pausa else R.drawable.ic_play
            )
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
