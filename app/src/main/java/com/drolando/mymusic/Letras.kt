package com.drolando.mymusic

import android.content.Context
import android.net.Uri
import java.io.DataInputStream
import java.io.File
import java.util.UUID

/** ms es null cuando la letra no está sincronizada. */
data class Linea(val ms: Long?, val texto: String)

object Letras {
    private val marca = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val etiqueta = Regex("""^\[[a-zA-Z#]+:.*]$""")

    fun interpretar(texto: String): List<Linea> {
        val sincronizadas = mutableListOf<Linea>()
        val sueltas = mutableListOf<Linea>()
        texto.removePrefix("﻿").lines().forEach { cruda ->
            val linea = cruda.trim()
            val tiempos = marca.findAll(linea).toList()
            if (tiempos.isNotEmpty()) {
                val frase = marca.replace(linea, "").trim()
                tiempos.forEach {
                    val (min, seg, fraccion) = it.destructured
                    val ms = min.toLong() * 60000 + seg.toLong() * 1000 + fraccion.padEnd(3, '0').toLong()
                    sincronizadas.add(Linea(ms, frase))
                }
            } else if (!etiqueta.matches(linea)) {
                sueltas.add(Linea(null, linea))
            }
        }
        return if (sincronizadas.isNotEmpty()) sincronizadas.sortedBy { it.ms } else sueltas
    }

    fun aLrc(lineas: List<Linea>): String = lineas.joinToString("\n") {
        val ms = it.ms ?: 0L
        "[%02d:%02d.%02d]%s".format(ms / 60000, ms / 1000 % 60, ms % 1000 / 10, it.texto)
    }

    private fun archivo(context: Context, uri: String): File {
        val carpeta = File(context.filesDir, "letras").apply { mkdirs() }
        return File(carpeta, UUID.nameUUIDFromBytes(uri.toByteArray()).toString() + ".lrc")
    }

    /** Primero la guardada en la app; si no hay, la incluida en el MP3. */
    fun cargar(context: Context, uri: String): String {
        val guardada = archivo(context, uri)
        if (guardada.exists()) return guardada.readText()
        return runCatching { incluida(context, Uri.parse(uri)) }.getOrNull() ?: ""
    }

    fun guardar(context: Context, uri: String, texto: String) = archivo(context, uri).writeText(texto)

    fun borrar(context: Context, uri: String) {
        archivo(context, uri).delete()
    }

    fun leerArchivo(context: Context, origen: Uri): String? = runCatching<String?> {
        val bytes = context.contentResolver.openInputStream(origen)?.use { entrada ->
            val buffer = ByteArray(200_001)
            var total = 0
            while (total < buffer.size) {
                val n = entrada.read(buffer, total, buffer.size - total)
                if (n < 0) break
                total += n
            }
            if (total > 200_000) null else buffer.copyOf(total)
        } ?: return@runCatching null
        if (bytes.any { it == 0.toByte() }) return@runCatching null // no es un archivo de texto
        val utf8 = String(bytes, Charsets.UTF_8)
        if ('�' in utf8) String(bytes, Charsets.ISO_8859_1) else utf8
    }.getOrNull()

    /** Lee el campo USLT (letra) de las etiquetas ID3v2.3 / 2.4 de un MP3. */
    private fun incluida(context: Context, uri: Uri): String? {
        return context.contentResolver.openInputStream(uri)?.use { flujo ->
            val entrada = DataInputStream(flujo.buffered())
            val cabecera = ByteArray(10).also { entrada.readFully(it) }
            if (String(cabecera, 0, 3) != "ID3") return null
            val version = cabecera[3].toInt()
            if (version != 3 && version != 4) return null
            val total = seguro(cabecera, 6)
            if (total <= 0 || total > 8_000_000) return null
            val datos = ByteArray(total).also { entrada.readFully(it) }
            var p = 0
            while (p + 10 <= datos.size) {
                val id = String(datos, p, 4, Charsets.ISO_8859_1)
                val largo = if (version == 4) seguro(datos, p + 4) else normal(datos, p + 4)
                if (largo <= 0 || largo > datos.size - p - 10) break
                if (id == "USLT") return uslt(datos.copyOfRange(p + 10, p + 10 + largo))
                p += 10 + largo
            }
            null
        }
    }

    private fun seguro(b: ByteArray, i: Int): Int =
        (0..3).fold(0) { n, k -> (n shl 7) or (b[i + k].toInt() and 0x7F) }

    private fun normal(b: ByteArray, i: Int): Int =
        (0..3).fold(0) { n, k -> (n shl 8) or (b[i + k].toInt() and 0xFF) }

    private fun uslt(cuadro: ByteArray): String? {
        if (cuadro.size < 5) return null
        val codigo = cuadro[0].toInt()
        val juego = when (codigo) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val ancho = if (codigo == 1 || codigo == 2) 2 else 1
        var p = 4 // codificación + idioma
        while (p + ancho <= cuadro.size && !(0 until ancho).all { cuadro[p + it] == 0.toByte() }) p += ancho
        p += ancho
        if (p >= cuadro.size) return null
        return String(cuadro, p, cuadro.size - p, juego).trimEnd('\u0000').replace("\r\n", "\n").replace('\r', '\n')
    }
}
