package com.drolando.mymusic

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

data class Cancion(val uri: String, val titulo: String, val artista: String)

/** Guarda la lista de canciones en el propio celular. */
class Biblioteca(private val context: Context) {
    private val prefs = context.getSharedPreferences("biblioteca", Context.MODE_PRIVATE)

    private val miniaturas = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val sinCaratula = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun miniatura(uri: String): Bitmap? {
        miniaturas.get(uri)?.let { return it }
        if (uri in sinCaratula) return null
        val imagen = caratula(uri, 150)
        if (imagen == null) sinCaratula.add(uri) else miniaturas.put(uri, imagen)
        return imagen
    }

    var estilo: Int
        get() = prefs.getInt("estilo", 0)
        set(valor) = prefs.edit().putInt("estilo", valor).apply()

    var favoritas: Set<String>
        get() = prefs.getStringSet("favoritas", emptySet())?.toSet() ?: emptySet()
        set(valor) = prefs.edit().putStringSet("favoritas", valor).apply()

    /** Una sola vez: ordena los nombres de las canciones que no traían artista. */
    fun limpiarAntiguas() {
        if (prefs.getBoolean("limpiado", false)) return
        guardar(cargar().map { Nombres.limpiar(it) })
        prefs.edit().putBoolean("limpiado", true).apply()
    }

    fun cargar(): List<Cancion> {
        val json = JSONArray(prefs.getString("canciones", "[]"))
        return List(json.length()) {
            val o = json.getJSONObject(it)
            Cancion(o.getString("uri"), o.getString("titulo"), o.getString("artista"))
        }
    }

    fun guardar(lista: List<Cancion>) {
        val json = JSONArray()
        lista.forEach {
            json.put(JSONObject().put("uri", it.uri).put("titulo", it.titulo).put("artista", it.artista))
        }
        prefs.edit().putString("canciones", json.toString()).apply()
    }

    /** Conserva el permiso de lectura y lee título y artista. */
    fun leer(uri: Uri): Cancion? = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        var titulo: String? = null
        var artista: String? = null
        val datos = MediaMetadataRetriever()
        try {
            datos.setDataSource(context, uri)
            titulo = datos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artista = datos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
        } catch (_: Exception) {
            // Sin etiquetas: se usa el nombre del archivo.
        } finally {
            datos.release()
        }
        Nombres.limpiar(Cancion(uri.toString(), titulo ?: nombre(uri), artista ?: "Artista desconocido"))
    }.getOrNull()

    /** Carátula incluida en el audio, reducida para no gastar memoria. */
    fun caratula(uri: String, maximo: Int = 800): Bitmap? = runCatching {
        val datos = MediaMetadataRetriever()
        try {
            datos.setDataSource(context, Uri.parse(uri))
            datos.embeddedPicture?.let { bytes ->
                val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
                var escala = 1
                while (maxOf(medidas.outWidth, medidas.outHeight) / escala > maximo) escala *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = escala })
            }
        } finally {
            datos.release()
        }
    }.getOrNull()

    /** Quita la canción de My Music. El archivo original no se toca. */
    fun olvidar(uri: String) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Letras.borrar(context, uri)
    }

    private fun nombre(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.substringBeforeLast('.') ?: "Sin título"
}
