package app.waraqa.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import app.waraqa.Graph
import app.waraqa.diag.Diag
import app.waraqa.core.playback.Reciter
import app.waraqa.core.quran.AyahRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What reads the `waraqa://` āyāt and silences: the files on the phone, then the network through the stream cache. */
internal fun ayahSources(context: Context): DefaultMediaSourceFactory {
    val remote = CacheDataSource.Factory()
        .setCache(StreamCache.get(context))
        .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(Graph.http))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    val sources = ResolvingDataSource.Factory(
        RoutingDataSource.Factory(DefaultDataSource.Factory(context), SilenceDataSource.Factory(), remote),
        AyahResolver(Graph.audio, Graph.timings),
    )
    // Constant-bitrate seeking: an āya cut from a sūra file has no Xing header to say how long it is.
    return DefaultMediaSourceFactory(sources, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true))
}

/**
 * A reciter heard before being chosen (Settings): al-Fātiḥa's first four āyāt, in a player of its
 * own. What was playing is paused, and stays as it was: neither the bar nor the notification
 * takes the sample for something listened to.
 */
object Sample {
    private var player: ExoPlayer? = null
    private val _of = MutableStateFlow<String?>(null)

    /** The id of the reciter being heard. */
    val of: StateFlow<String?> = _of.asStateFlow()

    fun toggle(context: Context, reciter: Reciter) {
        val again = _of.value == reciter.id
        stop()
        if (again) return
        Graph.player.pause()
        _of.value = reciter.id
        player = ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(ayahSources(context.applicationContext))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) stop() }
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (!playWhenReady) stop() }
                    override fun onPlayerError(error: PlaybackException) {
                        Diag.log("sample.error", "reciter" to reciter.id, "code" to error.errorCodeName)
                        stop()
                    }
                })
                setMediaItems((1..4).map { MediaItem.Builder().setUri(Items.ayahUri(reciter, AyahRef(1, it))).setMimeType(MimeTypes.AUDIO_MPEG).build() })
                prepare()
                play()
            }
    }

    fun stop() {
        val was = player ?: return
        player = null
        _of.value = null
        was.release()
    }
}
