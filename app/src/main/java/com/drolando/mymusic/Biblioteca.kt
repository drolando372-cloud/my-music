package com.drolando.mymusic

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.UUID
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

data class Cancion(val uri: String, val titulo: String, val artista: String, val duracion: Long = 0L)

/** Sube cuando entra una canción nueva a la biblioteca desde otra pantalla (por ejemplo, una copia mejorada). */
object Cambios {
    var version by mutableStateOf(0)

    /** Sube cuando hay que volver a buscar música nueva (al abrir la app o cuando el teléfono avisa). */
    var visita by mutableStateOf(0)
}

/** Cambia cuando se elige una carátula, para volver a dibujarla. */
object Caratulas {
    var version by mutableStateOf(0)
}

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
        get() = estiloGuardado(context).coerceIn(0, Tema.estilos.lastIndex)
        set(valor) = prefs.edit().putInt("estilo6", valor).apply()

    companion object {
        /** Estilo elegido. La v6 quitó tres estilos al inicio: el número viejo se corre tres lugares. */
        fun estiloGuardado(context: Context): Int {
            val p = context.getSharedPreferences("biblioteca", Context.MODE_PRIVATE)
            if (p.contains("estilo6")) return p.getInt("estilo6", 0)
            return (p.getInt("estilo", 3) - 3).coerceAtLeast(0)
        }
    }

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
            Cancion(o.getString("uri"), o.getString("titulo"), o.getString("artista"), o.optLong("duracion"))
        }
    }

    fun guardar(lista: List<Cancion>) {
        val json = JSONArray()
        lista.forEach {
            json.put(JSONObject().put("uri", it.uri).put("titulo", it.titulo).put("artista", it.artista).put("duracion", it.duracion))
        }
        prefs.edit().putString("canciones", json.toString()).apply()
    }

    /** Conserva el permiso de lectura y lee título y artista. */
    fun leer(uri: Uri): Cancion? = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        var titulo: String? = null
        var artista: String? = null
        var duracion = -1L
        val datos = MediaMetadataRetriever()
        try {
            datos.setDataSource(context, uri)
            titulo = datos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artista = datos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            duracion = datos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
        } catch (_: Exception) {
            // Sin etiquetas: se usa el nombre del archivo.
        } finally {
            datos.release()
        }
        Nombres.limpiar(Cancion(uri.toString(), titulo ?: nombre(uri), artista ?: "Artista desconocido", duracion))
    }.getOrNull()

    /** Carátula incluida en el audio, reducida para no gastar memoria. */
    fun caratula(uri: String, maximo: Int = 800): Bitmap? = runCatching {
        val propia = archivoCaratula(uri)
        if (propia.exists()) {
            return@runCatching reducir(propia.readBytes(), maximo)
        }
        val datos = MediaMetadataRetriever()
        try {
            datos.setDataSource(context, Uri.parse(uri))
            datos.embeddedPicture?.let { reducir(it, maximo) }
        } finally {
            datos.release()
        }
    }.getOrNull()

    private fun reducir(bytes: ByteArray, maximo: Int): Bitmap? {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, medidas)
        var escala = 1
        while (maxOf(medidas.outWidth, medidas.outHeight) / escala > maximo) escala *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = escala })
    }

    private fun archivoCaratula(uri: String): File {
        val carpeta = File(context.filesDir, "caratulas").apply { mkdirs() }
        return File(carpeta, UUID.nameUUIDFromBytes(uri.toByteArray()).toString() + ".jpg")
    }

    /** Copia una imagen de la galería como carátula de la canción. */
    fun ponerCaratula(uri: String, imagen: Uri): Boolean = runCatching {
        val bytes = context.contentResolver.openInputStream(imagen)!!.use { it.readBytes() }
        val mapa = reducir(bytes, 1000)!!
        archivoCaratula(uri).outputStream().use { mapa.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        olvidarMiniatura(uri)
    }.isSuccess

    /** Copia la carátula de una canción a otra (por ejemplo, a su copia mejorada). */
    fun copiarCaratula(origen: String, destino: String) {
        runCatching {
            val imagen = caratula(origen, 1000) ?: return
            archivoCaratula(destino).outputStream().use { imagen.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            olvidarMiniatura(destino)
        }
    }

    private fun olvidarMiniatura(uri: String) {
        miniaturas.remove(uri)
        sinCaratula.remove(uri)
    }

    fun duracionDe(uri: String): Long = runCatching {
        val datos = MediaMetadataRetriever()
        try {
            datos.setDataSource(context, Uri.parse(uri))
            datos.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
        } finally {
            datos.release()
        }
    }.getOrDefault(-1L)

    // ---- Listas de reproducción ----
    fun listas(): Map<String, List<String>> {
        val json = JSONObject(prefs.getString("listas", "{}") ?: "{}")
        return json.keys().asSequence().toList().sorted().associateWith { nombre ->
            val a = json.getJSONArray(nombre)
            List(a.length()) { a.getString(it) }
        }
    }

    fun guardarListas(listas: Map<String, List<String>>) {
        val json = JSONObject()
        listas.forEach { (nombre, uris) -> json.put(nombre, JSONArray(uris)) }
        prefs.edit().putString("listas", json.toString()).apply()
    }

    var orden: Int
        get() = prefs.getInt("orden", 0)
        set(valor) = prefs.edit().putInt("orden", valor).apply()

    // ---- Veces escuchada y punto donde iba cada audio largo ----
    private val escuchas = context.getSharedPreferences("escuchas", Context.MODE_PRIVATE)
    private val marcas = context.getSharedPreferences("marcas", Context.MODE_PRIVATE)

    fun conteos(): Map<String, Int> = escuchas.all.mapValues { (it.value as? Int) ?: 0 }
    fun contar(uri: String) = escuchas.edit().putInt(uri, escuchas.getInt(uri, 0) + 1).apply()
    fun marca(uri: String): Long = marcas.getLong(uri, 0L)
    fun marcar(uri: String, ms: Long) = marcas.edit().putLong(uri, ms).apply()

    /** Quita la canción de Resonancia. El archivo original no se toca. */
    fun olvidar(uri: String) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Letras.borrar(context, uri)
        archivoCaratula(uri).delete()
        olvidarMiniatura(uri)
        escuchas.edit().remove(uri).apply()
        marcas.edit().remove(uri).apply()
        context.getSharedPreferences("eq_canciones", Context.MODE_PRIVATE).edit().remove(uri).apply()
        context.getSharedPreferences("volumen", Context.MODE_PRIVATE).edit().remove(uri).apply()
    }

    private fun nombre(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.substringBeforeLast('.') ?: "Sin título"
}
