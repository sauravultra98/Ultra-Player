package com.sauravultra.ultramx.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.view.KeyEvent
import android.view.Surface
import android.view.TextureView
import androidx.core.content.IntentCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.DecoderMode
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.VideoItem
import java.io.File

object PlayerHolder {

    var player: ExoPlayer? = null
        private set

    var playlist: List<VideoItem> = emptyList()
    var currentIndex: Int = 0
    var currentTitle: String = "UltraMx Player"
    var currentUriString: String = ""
    var decoderMode: DecoderMode = DecoderMode.HW_PLUS
    var isBackgroundServiceActive: Boolean = false

    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var mediaSession: MediaSession? = null

    var onNextTrack: (() -> Unit)? = null
    var onPrevTrack: (() -> Unit)? = null
    var onSeekDelta: ((Long) -> Unit)? = null

    val eqPresetNames = listOf("Flat", "Bass Boost", "Cinema", "Dialogue", "Night")

    fun getOrCreatePlayer(context: Context, mode: DecoderMode = decoderMode): ExoPlayer {
        val existing = player
        if (existing != null && mode == decoderMode) {
            if (mediaSession == null) {
                attachMediaSession(context.applicationContext, existing)
            }
            return existing
        }
        return rebuildPlayer(context.applicationContext, mode)
    }

    fun rebuildPlayer(context: Context, mode: DecoderMode): ExoPlayer {
        val prev = player
        val prevItem = prev?.currentMediaItem
        val prevPos = prev?.currentPosition ?: 0L
        val prevPlay = prev?.playWhenReady ?: false
        val prevSpeed = prev?.playbackParameters?.speed ?: 1.0f

        mediaSession?.release()
        mediaSession = null
        releaseAudioEffects()
        prev?.release()

        decoderMode = mode
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.apply {
            setEnableDecoderFallback(true)
            setExtensionRendererMode(
                if (mode == DecoderMode.HW) {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                } else {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                }
            )
            setMediaCodecSelector(
                if (mode == DecoderMode.SW) {
                    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                        MediaCodecSelector.DEFAULT
                            .getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                            .sortedBy { if (it.hardwareAccelerated) 1 else 0 }
                    }
                } else {
                    MediaCodecSelector.DEFAULT
                }
            )
        }

        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTunnelingEnabled(false)
                .build()
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 800, 2_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val baseExtractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMp4ExtractorFlags(androidx.media3.extractor.mp4.Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            .setFragmentedMp4ExtractorFlags(androidx.media3.extractor.mp4.FragmentedMp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
        val extractorsFactory = object : androidx.media3.extractor.ExtractorsFactory {
            override fun createExtractors(): Array<androidx.media3.extractor.Extractor> =
                wrapExtractors(baseExtractorsFactory.createExtractors())

            override fun createExtractors(
                uri: Uri,
                responseHeaders: Map<String, List<String>>
            ): Array<androidx.media3.extractor.Extractor> =
                wrapExtractors(baseExtractorsFactory.createExtractors(uri, responseHeaders))

            private fun wrapExtractors(
                extractors: Array<androidx.media3.extractor.Extractor>
            ): Array<androidx.media3.extractor.Extractor> = extractors.map { ext ->
                object : androidx.media3.extractor.Extractor {
                    private var inputLen = -1L
                    override fun sniff(input: androidx.media3.extractor.ExtractorInput) = ext.sniff(input)
                    override fun init(output: androidx.media3.extractor.ExtractorOutput) {
                        ext.init(object : androidx.media3.extractor.ExtractorOutput {
                            override fun track(id: Int, type: Int) = output.track(id, type)
                            override fun endTracks() = output.endTracks()
                            override fun seekMap(seekMap: androidx.media3.extractor.SeekMap) {
                                if (!seekMap.isSeekable && seekMap.durationUs > 0L && inputLen > 0L) {
                                    val bitrate = ((inputLen * 8_000_000L) / seekMap.durationUs)
                                        .coerceIn(64_000L, 200_000_000L).toInt()
                                    output.seekMap(
                                        androidx.media3.extractor.ConstantBitrateSeekMap(
                                            inputLen, 0L, bitrate, 1, true
                                        )
                                    )
                                } else {
                                    output.seekMap(seekMap)
                                }
                            }
                        })
                    }
                    override fun read(input: androidx.media3.extractor.ExtractorInput, seekPosition: androidx.media3.extractor.PositionHolder): Int {
                        if (inputLen <= 0L && input.length > 0L) inputLen = input.length
                        return ext.read(input, seekPosition)
                    }
                    override fun seek(position: Long, timeUs: Long) = ext.seek(position, timeUs)
                    override fun release() = ext.release()
                    override fun getUnderlyingImplementation() = ext.underlyingImplementation
                }
            }.toTypedArray()
        }
        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context, extractorsFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val exo = ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        if (prevItem != null) {
            exo.setMediaItem(prevItem, prevPos)
            exo.playbackParameters = PlaybackParameters(prevSpeed)
            exo.playWhenReady = prevPlay
            exo.prepare()
        }

        player = exo
        attachMediaSession(context.applicationContext, exo)
        return exo
    }

    private fun attachMediaSession(appContext: Context, exo: ExoPlayer) {
        mediaSession?.release()
        mediaSession = MediaSession.Builder(appContext, exo)
            .setId("ultramx_session_${System.currentTimeMillis()}")
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val commands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailablePlayerCommands(commands)
                        .build()
                }

                override fun onMediaButtonEvent(
                    session: MediaSession,
                    controllerInfo: MediaSession.ControllerInfo,
                    intent: Intent
                ): Boolean {
                    val keyEvent = IntentCompat.getParcelableExtra(
                        intent,
                        Intent.EXTRA_KEY_EVENT,
                        KeyEvent::class.java
                    ) ?: return super.onMediaButtonEvent(session, controllerInfo, intent)
                    if (keyEvent.action != KeyEvent.ACTION_DOWN) {
                        return super.onMediaButtonEvent(session, controllerInfo, intent)
                    }
                    return when (keyEvent.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_NEXT -> {
                            onNextTrack?.invoke()
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                            onPrevTrack?.invoke()
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            onSeekDelta?.invoke(10_000L)
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            onSeekDelta?.invoke(-10_000L)
                            true
                        }
                        else -> super.onMediaButtonEvent(session, controllerInfo, intent)
                    }
                }
            })
            .build()
    }

    fun buildMediaItem(
        uri: Uri,
        videoPath: String = "",
        extraSubtitleUris: List<Uri> = emptyList()
    ): MediaItem {
        val subs = mutableListOf<MediaItem.SubtitleConfiguration>()

        if (videoPath.isNotBlank()) {
            MediaScanner.findSidecarSubtitles(videoPath).forEach { file ->
                subs.add(buildSubtitleConfig(Uri.fromFile(file), file.name))
            }
        }
        extraSubtitleUris.forEach { subUri ->
            subs.add(buildSubtitleConfig(subUri, subUri.lastPathSegment ?: "External"))
        }

        val playUri = if (videoPath.isNotBlank()) {
            val f = java.io.File(videoPath)
            if (f.exists() && f.canRead()) Uri.fromFile(f) else uri
        } else {
            uri
        }

        return MediaItem.Builder()
            .setUri(playUri)
            .setSubtitleConfigurations(subs)
            .build()
    }

    fun buildSubtitleConfig(uri: Uri, nameHint: String): MediaItem.SubtitleConfiguration {
        val lower = nameHint.lowercase()
        val mime = when {
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".ttml") || lower.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        return MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(mime)
            .setLanguage("en")
            .setLabel(File(nameHint).nameWithoutExtension)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    fun attachAudioEffects(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        if (audioSessionId == currentAudioSessionId) return

        releaseAudioEffects()
        currentAudioSessionId = audioSessionId
        val prefs = UltraMxApp.instance.prefs

        if (prefs.eqPresetIndex != 0) {
            applyEqPreset(prefs.eqPresetIndex)
        }
        if (prefs.loudnessBoostPercent > 0) {
            setLoudnessBoostPercent(prefs.loudnessBoostPercent)
        }
    }

    fun applyEqPreset(presetIndex: Int) {
        UltraMxApp.instance.prefs.eqPresetIndex = presetIndex
        if (presetIndex == 0) {
            try {
                equalizer?.enabled = false
                equalizer?.release()
            } catch (_: Exception) {
            }
            equalizer = null
            return
        }
        val session = currentAudioSessionId
        if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return
        try {
            val eq = equalizer ?: Equalizer(0, session).also { equalizer = it }
            eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            val minLevel = eq.bandLevelRange[0].toInt()
            val maxLevel = eq.bandLevelRange[1].toInt()
            val span = (maxLevel - minLevel) / 2
            val curve = when (presetIndex) {
                1 -> floatArrayOf(0.75f, 0.50f, 0.10f, 0.0f, 0.15f)
                2 -> floatArrayOf(0.50f, 0.25f, -0.10f, 0.25f, 0.45f)
                3 -> floatArrayOf(-0.35f, 0.10f, 0.65f, 0.55f, 0.15f)
                4 -> floatArrayOf(-0.45f, -0.15f, 0.20f, 0.10f, -0.35f)
                else -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
            }
            for (b in 0 until bands) {
                val factor = curve.getOrElse(b) { 0f }
                val level = (factor * span).toInt().coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(b.toShort(), level)
            }
        } catch (_: Exception) {
        }
    }

    fun setLoudnessBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        UltraMxApp.instance.prefs.loudnessBoostPercent = clamped
        if (clamped == 0) {
            try {
                loudnessEnhancer?.enabled = false
                loudnessEnhancer?.release()
            } catch (_: Exception) {
            }
            loudnessEnhancer = null
            return
        }
        val session = currentAudioSessionId
        if (session == C.AUDIO_SESSION_ID_UNSET || session == 0) return
        try {
            val le = loudnessEnhancer ?: LoudnessEnhancer(session).also { loudnessEnhancer = it }
            le.enabled = true
            le.setTargetGain(clamped * 15)
        } catch (_: Exception) {
        }
    }

    fun attachTextureView(textureView: TextureView?) {
        if (textureView != null) {
            player?.setVideoTextureView(textureView)
        }
    }

    fun attachSurface(surface: Surface?) {
        player?.setVideoSurface(surface)
    }

    fun clearSurface() {
        player?.clearVideoSurface()
    }

    fun releaseAudioEffects() {
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        equalizer = null
        try {
            loudnessEnhancer?.release()
        } catch (_: Exception) {
        }
        loudnessEnhancer = null
        currentAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    fun releaseAll() {
        mediaSession?.release()
        mediaSession = null
        onNextTrack = null
        onPrevTrack = null
        onSeekDelta = null
        releaseAudioEffects()
        player?.release()
        player = null
        playlist = emptyList()
        currentIndex = 0
        currentUriString = ""
    }
}
