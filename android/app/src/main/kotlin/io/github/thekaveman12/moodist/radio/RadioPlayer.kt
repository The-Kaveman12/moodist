package io.github.thekaveman12.moodist.radio

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class RadioState(
    val stations: List<Station> = emptyList(),
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
    val selected: Station? = null,
    /** The listener wants the radio on, even if it's still connecting. */
    val wanted: Boolean = false,
    val connecting: Boolean = false,
    val playFailed: Boolean = false,
)

/** Plays live stations. Must be used from the main thread. */
@OptIn(UnstableApi::class)
class RadioPlayer(private val context: Context, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = mutableState.asStateFlow()

    private var player: ExoPlayer? = null
    private var loadJob: Job? = null
    private var volume = 1f
    private var fade = 1f
    private var suspended = false

    fun loadStations() {
        if (state.value.stations.isNotEmpty() || loadJob?.isActive == true) return
        mutableState.update { it.copy(loading = true, loadFailed = false) }
        loadJob = scope.launch {
            val stations = runCatching { RadioStations.load() }.getOrDefault(emptyList())
            mutableState.update {
                it.copy(
                    stations = stations,
                    selected = it.selected ?: stations.firstOrNull(),
                    loading = false,
                    loadFailed = stations.isEmpty(),
                )
            }
        }
    }

    fun select(station: Station) {
        if (station.id == state.value.selected?.id) return
        pause()
        mutableState.update { it.copy(selected = station, playFailed = false) }
    }

    fun play() {
        if (state.value.selected == null || state.value.wanted) return
        mutableState.update { it.copy(wanted = true, playFailed = false) }
        if (!suspended) connect()
    }

    fun pause() {
        release()
        mutableState.update { it.copy(wanted = false, connecting = false) }
    }

    /** Silences the radio while another app needs the speaker. */
    fun setSuspended(suspended: Boolean) {
        if (this.suspended == suspended) return
        this.suspended = suspended
        if (!state.value.wanted) return
        if (suspended) release() else connect()
    }

    fun setVolume(volume: Float) {
        this.volume = volume
        applyVolume()
    }

    /** Lowers the volume for a moment without changing the setting. */
    fun setFade(level: Float) {
        fade = level
        applyVolume()
    }

    private fun applyVolume() {
        player?.volume = volume * fade
    }

    private fun connect() {
        val station = state.value.selected ?: return
        release()
        mutableState.update { it.copy(connecting = true) }
        val http = DefaultHttpDataSource.Factory().setUserAgent(USER_AGENT)
        // Only MP3 streams are offered. Leaving out video and the other formats makes the app smaller and quicker to start playing.
        val renderers = RenderersFactory { handler, _, audioListener, _, _ ->
            arrayOf(MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, handler, audioListener))
        }
        val extractors = ExtractorsFactory { arrayOf(Mp3Extractor()) }
        player = ExoPlayer.Builder(context, renderers, ProgressiveMediaSource.Factory(http, extractors))
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                volume = this@RadioPlayer.volume * fade
                addListener(listener)
                setMediaItem(MediaItem.fromUri(station.stream))
                playWhenReady = true
                prepare()
            }
    }

    // A live stream can't be resumed where it was, so nothing is worth keeping while it's paused.
    private fun release() {
        player?.release()
        player = null
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> mutableState.update { it.copy(connecting = true) }
                Player.STATE_READY -> mutableState.update { it.copy(connecting = false) }
                Player.STATE_ENDED -> fail()
                else -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) = fail()
    }

    private fun fail() {
        pause()
        mutableState.update { it.copy(playFailed = true) }
    }
}
