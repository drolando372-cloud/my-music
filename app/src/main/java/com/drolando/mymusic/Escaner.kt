package com.drolando.mymusic

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns

class Hallazgo(val nuevas: List<Cancion>, val perdidas: Set<String>)

private class Fila(
    val uri: String, val titulo: String?, val artista: String?, val duracion: Long,
    val nombre: String?, val bytes: Long, val sistema: Boolean, val ruta: String
)

/** Busca música nueva en el teléfono para agregarla sola a la biblioteca. */
class Escaner(private val context: Context) {
    private val prefs = context.getSharedPreferences("auto", Context.MODE_PRIVATE)
    private val claves = context.getSharedPreferences("auto_claves", Context.MODE_PRIVATE)

    /** null = todavía no se le preguntó al usuario. */
    var activado: Boolean?
        get() = if (prefs.contains("activado")) prefs.getBoolean("activado", false) else null
        set(valor) {
            val e = prefs.edit()
            if (valor == null) e.remove("activado") else e.putBoolean("activado", valor)
            e.apply()
        }

    /** 0 = Música y Descargas, 1 = todo el audio. */
    var zona: Int
        get() = prefs.getInt("zona", 0)
        set(valor) { prefs.edit().putInt("zona", valor).apply() }

    /** Canciones que el usuario quitó: no vuelven a entrar solas. */
    var ocultas: Set<String>
        get() = prefs.getStringSet("ocultas", emptySet())?.toSet() ?: emptySet()
        set(valor) { prefs.edit().putStringSet("ocultas", valor).apply() }

    var ultima: Long
        get() = prefs.getLong("ultima", 0L)
        private set(valor) { prefs.edit().putLong("ultima", valor).apply() }

    fun permiso(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    fun tienePermiso(): Boolean = context.checkSelfPermission(permiso()) == PackageManager.PERMISSION_GRANTED

    /** Nombre y tamaño del archivo: sirve para no repetir una canción que ya se agregó a mano. */
    private fun claveDe(uri: String): String? {
        claves.getString(uri, null)?.let { return it }
        val k = runCatching {
            context.contentResolver.query(
                Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null
            )?.use { if (it.moveToFirst() && !it.isNull(1)) "${it.getString(0)}|${it.getLong(1)}" else null }
        }.getOrNull()
        if (k != null) claves.edit().putString(uri, k).apply()
        return k
    }

    fun ocultar(uris: Set<String>) {
        val nuevas = HashSet(ocultas)
        for (u in uris) {
            if (u.startsWith("content://media/")) {
                nuevas.add(u)
                claveDe(u)?.let { nuevas.add(it) }
            }
        }
        ocultas = nuevas
    }

    private fun aceptable(f: Fila): Boolean {
        if (f.sistema) return false
        if (f.duracion in 1..29_999) return false
        val r = "/" + f.ruta
        val ruido = listOf("/android/media/", "whatsapp", "/recordings/", "/sounds/", "/ringtones/", "/notifications/", "/alarms/")
        if (ruido.any { it in r }) return false
        return if (zona == 0) ("/music/" in r || "/download/" in r || "/downloads/" in r) else true
    }

    /** Tarda un poco: llamar fuera del hilo principal. Devuelve null si no se pudo leer. */
    fun buscar(existentes: List<Cancion>): Hallazgo? {
        if (!tienePermiso()) return null
        val api29 = Build.VERSION.SDK_INT >= 29
        val base = if (api29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columnaRuta = if (api29) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        val proyeccion = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.IS_RINGTONE, MediaStore.Audio.Media.IS_NOTIFICATION, MediaStore.Audio.Media.IS_ALARM,
            columnaRuta
        )
        val todos = HashSet<String>()
        val validas = ArrayList<Fila>()
        val cursor = context.contentResolver.query(base, proyeccion, null, null, MediaStore.Audio.Media.DATE_ADDED + " ASC")
            ?: return null
        cursor.use { c ->
            while (c.moveToNext()) {
                val uri = ContentUris.withAppendedId(base, c.getLong(0)).toString()
                todos.add(uri)
                val fila = Fila(
                    uri, c.getString(1), c.getString(2), c.getLong(3), c.getString(4), c.getLong(5),
                    c.getInt(6) == 1 || c.getInt(7) == 1 || c.getInt(8) == 1, (c.getString(9) ?: "").lowercase()
                )
                if (aceptable(fila)) validas.add(fila)
            }
        }

        val urisExistentes = existentes.map { it.uri }.toHashSet()
        val clavesExistentes = HashSet<String>()
        existentes.forEach { e -> claveDe(e.uri)?.let { clavesExistentes.add(it) } }
        val bloqueadas = this.ocultas
        val nuevas = ArrayList<Cancion>()
        val aGuardar = claves.edit()
        for (f in validas) {
            val clave = "${f.nombre}|${f.bytes}"
            if (f.uri in urisExistentes || clave in clavesExistentes || f.uri in bloqueadas || clave in bloqueadas) continue
            clavesExistentes.add(clave)
            aGuardar.putString(f.uri, clave)
            val titulo = f.titulo?.takeIf { it.isNotBlank() } ?: f.nombre?.substringBeforeLast('.') ?: "Sin título"
            val artista = f.artista?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Artista desconocido"
            nuevas.add(Nombres.limpiar(Cancion(f.uri, titulo, artista, f.duracion)))
        }
        aGuardar.apply()
        // Solo se quitan las canciones cuyo archivo ya no existe en el teléfono.
        val perdidas = if (todos.isEmpty()) emptySet()
        else existentes.map { it.uri }.filter { it.startsWith("content://media/") && it !in todos }.toSet()
        ultima = System.currentTimeMillis()
        return Hallazgo(nuevas, perdidas)
    }
}
