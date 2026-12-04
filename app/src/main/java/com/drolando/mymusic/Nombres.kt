package com.drolando.mymusic

import java.text.Normalizer

object Nombres {
    private const val DESCONOCIDO = "Artista desconocido"
    private val relleno = Regex(
        """\s*[(\[][^)\]]*(video|lyric|letra|official|oficial|audio|subtitulad|\bhd\b)[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val sobrante = Regex(
        """(official |oficial )?(music |lyric )?(video|audio|letra)( letra| lyrics?| oficial| official)?""",
        RegexOption.IGNORE_CASE
    )

    /** "Artista - Título [Lyric Video] - Canal" pasa a título y artista separados. */
    fun limpiar(c: Cancion): Cancion {
        if (c.artista != DESCONOCIDO || c.titulo.startsWith(".trashed-")) return c
        val partes = c.titulo.replace(relleno, "").split(" - ").map { it.trim() }
            .takeWhile { !sobrante.matches(it) }
            .filter { it.isNotEmpty() }
        return when {
            partes.size >= 2 -> c.copy(artista = partes[0], titulo = partes[1])
            partes.size == 1 -> c.copy(titulo = partes[0])
            else -> c
        }
    }

    private fun plano(texto: String) =
        Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("""\p{Mn}+"""), "").lowercase()

    /** Búsqueda sin distinguir mayúsculas ni tildes. */
    fun coincide(c: Cancion, busqueda: String): Boolean =
        busqueda.isBlank() || plano("${c.titulo} ${c.artista}").contains(plano(busqueda.trim()))
}
