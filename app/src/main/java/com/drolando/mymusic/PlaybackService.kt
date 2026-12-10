package com.drolando.mymusic

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.json.JSONArray
import java.util.concurrent.Executors
import kotlin.math.pow

private const val AUDIO_LARGO = 10 * 60_000L

/** Mantiene la música sonando, recuerda dónde ibas y actualiza el widget. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var biblioteca: Biblioteca
    private val reloj = Handler(Looper.getMainLooper())
    private var escuchado = 0L
    private var contada = false
    private var segundos = 0

    private val cadaSegundo = object : Runnable {
        override fun run() {
            revisarTemporizador()
            revisarSonido()
            if (player.isPlaying) {
                val uri = player.currentMediaItem?.mediaId
                if (uri != null) {
                    // Cuenta como escuchada al oír 30 segundos.
                    escuchado += 1000
                    if (!contada && escuchado >= 30_000) {
                        biblioteca.contar(uri)
                        contada = true
                    }
                    val total = player.duration
                    if (total >= AUDIO_LARGO) {
                        val donde = player.currentPosition
                        biblioteca.marcar(uri, if (total - donde < 15_000) 0L else donde)
                    }
                }
                if (++segundos % 5 == 0) guardarSesion()
            }
            reloj.postDelayed(this, 1000)
        }
    }

    private lateinit var volumen: Volumen
    private val medidor = Executors.newSingleThreadExecutor()
    private val intentadas = mutableSetOf<String>()

    /** Aplica el ecualizador de la canción y, si está activa, la normalización. */
    private fun revisarSonido() {
        val uri = player.currentMediaItem?.mediaId
        Efectos.cambiarCancion(uri)
        var db = 0f
        if (volumen.normalizar && uri != null) {
            val medida = volumen.medida(uri)
            if (medida != null) db = Dsp.ganancia(medida.rms, medida.pico)
            else if (intentadas.add(uri)) medidor.execute { volumen.medir(uri) }
        }
        // Las fuertes se bajan; las suaves se realzan.
        val nivel = if (db < 0) 10f.pow(db / 20f) else 1f
        if (player.volume != nivel) player.volume = nivel
        Efectos.realzar(if (db > 0) (db * 100).toInt() else 0)
    }

    private var fallos = 0
    private var colaMezclada = ""

    /** Mezcla nueva y bien aleatoria cada vez que se activa el aleatorio o cambia la cola. */
    private fun mezclar(forzar: Boolean) {
        if (!player.shuffleModeEnabled) {
            colaMezclada = ""
            return
        }
        val cola = (0 until player.mediaItemCount).joinToString("|") { player.getMediaItemAt(it).mediaId }
        if (!forzar && cola == colaMezclada) return
        colaMezclada = cola
        player.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(
            player.mediaItemCount, System.nanoTime()))
    }

    private fun revisarTemporizador() {
        player.pauseAtEndOfMediaItems = Temporizador.alTerminarCancion
        if (Temporizador.fin > 0L && SystemClock.elapsedRealtime() >= Temporizador.fin) {
            player.pause()
            Temporizador.cancelar()
        }
    }

    override fun onCreate() {
        super.onCreate()
        Errores.instalar(applicationContext)
        biblioteca = Biblioteca(applicationContext)
        volumen = Volumen(applicationContext)
        val audio = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audio, false)     // la música sigue sonando durante llamadas de WhatsApp
            .setHandleAudioBecomingNoisy(true)    // pausa al quitar audífonos
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        val sesionAudio = getSystemService(AudioManager::class.java).generateAudioSessionId()
        player.audioSessionId = sesionAudio
        Efectos.iniciar(this, sesionAudio)
        restaurarSesion()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                escuchado = 0L
                contada = false
                revisarSonido()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    oldPosition.mediaItem?.let { biblioteca.marcar(it.mediaId, 0L) }
                }
            }

            override fun onShuffleModeEnabledChanged(activado: Boolean) = mezclar(true)

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = mezclar(false)

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) fallos = 0
            }

            override fun onPlaybackStateChanged(estado: Int) {
                // Con aleatorio, al acabar la cola sigue con otra mezcla en vez de quedarse quieta.
                if (estado == Player.STATE_ENDED && player.shuffleModeEnabled && player.mediaItemCount > 0) {
                    mezclar(true)
                    avanzar(player)
                    player.play()
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // Un archivo que falla no debe detener toda la música.
                if (player.mediaItemCount > 1 && ++fallos < player.mediaItemCount) {
                    avanzar(player)
                    player.prepare()
                    player.play()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) Temporizador.cancelar()
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED
                    )
                ) guardarSesion()
            }
        })

        // Al tocar el reproductor de la barra del celular se abre la app.
        val abrirApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, Botones(player))
            .setSessionActivity(abrirApp)
            .setCallback(object : MediaSession.Callback {
                // Play desde audífonos o casco con la app cerrada: retoma la última cola y posición.
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val r = leerSesion()
                        ?: return Futures.immediateFailedFuture(UnsupportedOperationException("sin cola"))
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(r.first, r.second, r.third))
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { it.buildUpon().setUri(it.mediaId).build() }.toMutableList()
                )
            })
            .build()
        reloj.post(cadaSegundo)
    }

    private fun preferencias() = getSharedPreferences("sesion", Context.MODE_PRIVATE)

    private fun guardarSesion() {
        val cola = JSONArray()
        for (i in 0 until player.mediaItemCount) cola.put(player.getMediaItemAt(i).mediaId)
        val datos = player.currentMediaItem?.mediaMetadata
        preferencias().edit()
            .putString("cola", cola.toString())
            .putInt("indice", player.currentMediaItemIndex)
            .putLong("posicion", player.currentPosition)
            .putBoolean("aleatorio", player.shuffleModeEnabled)
            .putInt("repetir", player.repeatMode)
            .putString("titulo", datos?.title?.toString())
            .putString("artista", datos?.artist?.toString())
            .putBoolean("sonando", player.isPlaying)
            .apply()
        MiWidget.actualizar(this)
    }

    /** Cola, índice y posición guardados; null si no hay nada que retomar. */
    private fun leerSesion(): Triple<List<MediaItem>, Int, Long>? = runCatching {
        val p = preferencias()
        val cola = JSONArray(p.getString("cola", "[]"))
        val porUri = Biblioteca(applicationContext).cargar().associateBy { it.uri }
        val actual = cola.optString(p.getInt("indice", 0))
        val canciones = List(cola.length()) { cola.getString(it) }.mapNotNull { porUri[it] }
        if (canciones.isEmpty()) return@runCatching null
        val elementos = canciones.map {
            MediaItem.Builder().setMediaId(it.uri).setUri(it.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(it.titulo).setArtist(it.artista).build())
                .build()
        }
        val indice = canciones.indexOfFirst { it.uri == actual }
        Triple(elementos, indice.coerceAtLeast(0), if (indice >= 0) p.getLong("posicion", 0L) else 0L)
    }.getOrNull()

    /** Deja lista, en pausa, la canción y el minuto donde ibas. */
    private fun restaurarSesion() {
        runCatching {
            val p = preferencias()
            val cola = JSONArray(p.getString("cola", "[]"))
            val porUri = biblioteca.cargar().associateBy { it.uri }
            val actual = cola.optString(p.getInt("indice", 0))
            val canciones = List(cola.length()) { cola.getString(it) }.mapNotNull { porUri[it] }
            if (canciones.isEmpty()) return
            val elementos = canciones.map {
                MediaItem.Builder().setMediaId(it.uri).setUri(it.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.titulo).setArtist(it.artista).build())
                    .build()
            }
            val indice = canciones.indexOfFirst { it.uri == actual }
            player.setMediaItems(elementos, indice.coerceAtLeast(0), if (indice >= 0) p.getLong("posicion", 0L) else 0L)
            player.shuffleModeEnabled = p.getBoolean("aleatorio", false)
            player.repeatMode = p.getInt("repetir", Player.REPEAT_MODE_OFF)
            player.prepare()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        reloj.removeCallbacks(cadaSegundo)
        medidor.shutdownNow()
        guardarSesion()
        preferencias().edit().putBoolean("sonando", false).apply()
        MiWidget.actualizar(this)
        Temporizador.cancelar()
        session?.run { player.release(); release() }
        session = null
        Efectos.liberar()
        super.onDestroy()
    }
}

/** Pasa a la siguiente canción; si era la última, da la vuelta en vez de quedarse sin hacer nada. */
internal fun avanzar(p: Player) {
    if (p.hasNextMediaItem()) p.seekToNextMediaItem()
    else if (p.mediaItemCount > 0) p.seekTo(if (p.shuffleModeEnabled) (0 until p.mediaItemCount).random() else 0, 0L)
}

/** Hace que los botones de audífonos, casco y notificación siempre puedan siguiente / anterior. */
private class Botones(p: Player) : androidx.media3.common.ForwardingPlayer(p) {
    private val siempre = intArrayOf(
        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
    )

    override fun getAvailableCommands(): Player.Commands {
        val b = super.getAvailableCommands().buildUpon()
        siempre.forEach { b.add(it) }
        return b.build()
    }

    override fun isCommandAvailable(command: Int) = command in siempre || super.isCommandAvailable(command)
    override fun hasNextMediaItem() = wrappedPlayer.mediaItemCount > 0
    override fun seekToNext() = avanzar(wrappedPlayer)
    override fun seekToNextMediaItem() = avanzar(wrappedPlayer)
}
