package com.drolando.mymusic

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

data class Cancion(val uri: String, val titulo: String, val artista: String)

/** Guarda la lista de canciones en el propio celular. */
class Biblioteca(private val context: Context) {
    private val prefs = context.getSharedPreferences("biblioteca", Context.MODE_PRIVATE)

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
        Cancion(uri.toString(), titulo ?: nombre(uri), artista ?: "Artista desconocido")
    }.getOrNull()

    private fun nombre(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.substringBeforeLast('.') ?: "Sin título"
}
