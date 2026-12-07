package com.roaringbear.shelfscan.audiobooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Everything the player UI needs to render the current LibriVox recording. */
data class PlaybackState(
    val bookId: String? = null,
    val bookTitle: String? = null,
    val tracks: List<AudioTrack> = emptyList(),
    val index: Int = 0,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
) {
    val current: AudioTrack? get() = tracks.getOrNull(index)
    val hasTrack: Boolean get() = current != null
    val hasNext: Boolean get() = index < tracks.lastIndex
    val hasPrevious: Boolean get() = index > 0
    val trackLabel: String get() = if (tracks.isEmpty()) "" else "Track ${index + 1} of ${tracks.size}"
    val progress: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Streams LibriVox chapters over https with the platform [MediaPlayer].
 *
 * Deliberately small: one book at a time, tracks played in order, playback keeps
 * going only while the app is in the foreground (no foreground service), and the
 * current track is released as soon as it is replaced so audio never overlaps.
 */
class AudioPlayer(context: Context) {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Starts a book from the first track (or keeps the given index). */
    fun play(bookId: String, bookTitle: String, tracks: List<AudioTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        releasePlayer()
        _state.value = PlaybackState(
            bookId = bookId,
            bookTitle = bookTitle,
            tracks = tracks,
            index = index,
            isPreparing = true
        )
        prepare(index, autoPlay = true)
    }

    fun toggle() {
        val current = _state.value
        if (current.isPreparing) return
        val media = player
        if (media != null && current.isPlaying) {
            media.pause()
            abandonFocus()
            _state.value = current.copy(isPlaying = false, positionMs = media.currentPosition.toLong())
            return
        }
        if (media != null) {
            if (!requestFocus()) return
            media.start()
            _state.value = current.copy(isPlaying = true, error = null)
            return
        }
        if (current.hasTrack) {
            _state.value = current.copy(isPreparing = true, error = null)
            prepare(current.index, autoPlay = true)
        }
    }

    fun next() {
        val current = _state.value
        if (!current.hasNext) return
        releasePlayer()
        _state.value = current.copy(index = current.index + 1, isPreparing = true, positionMs = 0, durationMs = 0, error = null)
        prepare(current.index + 1, autoPlay = true)
    }

    fun previous() {
        val current = _state.value
        val media = player
        // Restart the chapter first, like every other audiobook app.
        if (media != null && current.positionMs > 3_000L) {
            runCatching { media.seekTo(0) }
            _state.value = current.copy(positionMs = 0)
            return
        }
        if (!current.hasPrevious) {
            if (media != null) {
                runCatching { media.seekTo(0) }
                _state.value = current.copy(positionMs = 0)
            }
            return
        }
        releasePlayer()
        _state.value = current.copy(index = current.index - 1, isPreparing = true, positionMs = 0, durationMs = 0, error = null)
        prepare(current.index - 1, autoPlay = true)
    }

    fun seekTo(positionMs: Long) {
        val media = player ?: return
        val bounded = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { media.seekTo(bounded.toInt()) }
        _state.value = _state.value.copy(positionMs = bounded)
    }

    fun stop() {
        releasePlayer()
        abandonFocus()
        _state.value = PlaybackState()
    }

    fun release() {
        releasePlayer()
        abandonFocus()
    }

    /** Polled by the UI while playing so the seek bar tracks the stream. */
    fun syncPosition() {
        val media = player ?: return
        val current = _state.value
        if (!current.isPlaying) return
        val position = runCatching { media.currentPosition.toLong() }.getOrNull() ?: return
        val duration = runCatching { media.duration.toLong() }.getOrDefault(current.durationMs)
        _state.value = current.copy(
            positionMs = position,
            durationMs = if (duration > 0) duration else current.durationMs
        )
    }

    // ---------------------------------------------------------------- internals

    private fun prepare(index: Int, autoPlay: Boolean) {
        val track = _state.value.tracks.getOrNull(index) ?: return
        val media = MediaPlayer()
        player = media
        media.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        media.setOnPreparedListener { prepared ->
            if (player !== prepared) return@setOnPreparedListener
            _state.value = _state.value.copy(
                isPreparing = false,
                isPlaying = autoPlay,
                durationMs = prepared.duration.toLong(),
                positionMs = 0L,
                error = null
            )
            if (autoPlay && requestFocus()) {
                runCatching { prepared.start() }
            }
        }
        media.setOnCompletionListener {
            if (player !== it) return@setOnCompletionListener
            if (_state.value.hasNext) {
                next()
            } else {
                _state.value = _state.value.copy(isPlaying = false, positionMs = _state.value.durationMs)
                abandonFocus()
            }
        }
        media.setOnErrorListener { _, _, _ ->
            _state.value = _state.value.copy(
                isPlaying = false,
                isPreparing = false,
                error = "Could not stream this chapter. Check the connection and try again."
            )
            true
        }
        try {
            media.setDataSource(track.url)
            media.prepareAsync()
        } catch (error: Exception) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isPreparing = false,
                error = "Could not open this recording."
            )
            releasePlayer()
        }
    }

    private fun releasePlayer() {
        val media = player ?: return
        player = null
        runCatching { media.stop() }
        runCatching { media.reset() }
        runCatching { media.release() }
    }

    private fun requestFocus(): Boolean {
        val manager = audioManager ?: return true
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    val media = player ?: return@setOnAudioFocusChangeListener
                    runCatching { media.pause() }
                    _state.value = _state.value.copy(isPlaying = false)
                }
            }
            .build()
        focusRequest = request
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val manager = audioManager ?: return
        val request = focusRequest ?: return
        focusRequest = null
        runCatching { manager.abandonAudioFocusRequest(request) }
    }
}
