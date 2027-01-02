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

    /** False while only the sound is needed, so the picture is not decoded for nobody. */
    private var videoEnabled = true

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
                val sink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
                return SoftStartAudioSink(sink) { waitedMs ->
                    if (waitedMs >= 100L) PlaybackLogger.log(context, "sound started after ${waitedMs}ms")
                }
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
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !videoEnabled)
                .build()
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 500, 1_500)
            // Every jump outside the buffer fills it again. A smaller one keeps that short for big videos.
            .setTargetBufferBytes(64 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val baseExtractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMp4ExtractorFlags(androidx.media3.extractor.mp4.Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            .setFragmentedMp4ExtractorFlags(androidx.media3.extractor.mp4.FragmentedMp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
        val noCuesExtractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMatroskaExtractorFlags(androidx.media3.extractor.mkv.MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
            .setMp4ExtractorFlags(androidx.media3.extractor.mp4.Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            .setFragmentedMp4ExtractorFlags(androidx.media3.extractor.mp4.FragmentedMp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
        val extractorsFactory = object : androidx.media3.extractor.ExtractorsFactory {
            override fun createExtractors(): Array<androidx.media3.extractor.Extractor> =
                baseExtractorsFactory.createExtractors()

            override fun createExtractors(
                uri: Uri,
                responseHeaders: Map<String, List<String>>
            ): Array<androidx.media3.extractor.Extractor> {
                val localFile = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    java.io.File(uri.path!!).takeIf { f -> f.exists() && f.canRead() }
                } else null
                val ongoingDownload = localFile != null && isLikelyOngoingDownload(localFile)
                val factory = if (ongoingDownload) noCuesExtractorsFactory else baseExtractorsFactory
                val base = factory.createExtractors(uri, responseHeaders)

                return base.map { ext ->
                    object : androidx.media3.extractor.Extractor {
                        private var activeExt = ext
                        private var seekMapEmitted = false
                        private var wrappedOutput: androidx.media3.extractor.ExtractorOutput? = null

                        override fun sniff(input: androidx.media3.extractor.ExtractorInput) = activeExt.sniff(input)

                        override fun init(output: androidx.media3.extractor.ExtractorOutput) {
                            val out = object : androidx.media3.extractor.ExtractorOutput {
                                override fun track(id: Int, type: Int) = output.track(id, type)
                                override fun endTracks() = output.endTracks()
                                override fun seekMap(seekMap: androidx.media3.extractor.SeekMap) {
                                    seekMapEmitted = true
                                    val isMkv = localFile != null && (
                                        localFile.extension.equals("mkv", true) ||
                                            localFile.extension.equals("webm", true) ||
                                            activeExt.underlyingImplementation is androidx.media3.extractor.mkv.MatroskaExtractor
                                        )
                                    if (isMkv && !seekMap.isSeekable && seekMap.durationUs > 0L) {
                                        output.seekMap(MkvClusterSeekMap(localFile!!, seekMap.durationUs) { reqMs, resMs, off ->
                                            PlaybackLogger.log(context, "mkvSeek req=$reqMs res=$resMs off=$off")
                                        })
                                    } else {
                                        output.seekMap(seekMap)
                                    }
                                }
                            }
                            wrappedOutput = out
                            activeExt.init(out)
                        }

                        override fun read(
                            input: androidx.media3.extractor.ExtractorInput,
                            seekPosition: androidx.media3.extractor.PositionHolder
                        ): Int {
                            return try {
                                activeExt.read(input, seekPosition)
                            } catch (e: IllegalStateException) {
                                if (e.message?.contains("varint", ignoreCase = true) == true) {
                                    if (!seekMapEmitted &&
                                        activeExt.underlyingImplementation is androidx.media3.extractor.mkv.MatroskaExtractor
                                    ) {
                                        val fallback = noCuesExtractorsFactory.createExtractors(uri, responseHeaders)
                                            .firstOrNull { it.underlyingImplementation is androidx.media3.extractor.mkv.MatroskaExtractor }
                                        val out = wrappedOutput
                                        if (fallback != null && out != null) {
                                            activeExt.release()
                                            activeExt = fallback
                                            activeExt.init(out)
                                            seekPosition.position = 0L
                                            return androidx.media3.extractor.Extractor.RESULT_SEEK
                                        }
                                    }
                                    androidx.media3.extractor.Extractor.RESULT_END_OF_INPUT
                                } else {
                                    throw e
                                }
                            }
                        }

                        override fun seek(position: Long, timeUs: Long) = activeExt.seek(position, timeUs)
                        override fun release() = activeExt.release()
                        override fun getUnderlyingImplementation() = activeExt.underlyingImplementation
                    }
                }.toTypedArray()
            }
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
            .setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Tells in the log whether a stutter comes from the picture or from the sound.
        exo.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onDroppedVideoFrames(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long
            ) = PlaybackLogger.log(context, "dropped $droppedFrames frames in ${elapsedMs}ms")

            override fun onAudioUnderrun(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long
            ) = PlaybackLogger.log(context, "sound ran dry, last fed ${elapsedSinceLastFeedMs}ms ago")
        })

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

    /** Without this the player keeps decoding the picture even when it has nowhere to show it. */
    fun setVideoEnabled(enabled: Boolean) {
        videoEnabled = enabled
        val p = player ?: return
        if (C.TRACK_TYPE_VIDEO in p.trackSelectionParameters.disabledTrackTypes == !enabled) return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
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

    private fun isLikelyOngoingDownload(file: File): Boolean {
        if (com.sauravultra.ultramx.data.UnfinishedVideos.finalName(file.name) != null) return true
        val ext = file.extension.lowercase()
        if (ext in setOf("part", "tmp", "crdownload", "download", "!ut")) return true
        val len = file.length()
        if (len < 4096L) return false
        return try {
            val tail = ByteArray(256)
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(len - tail.size)
                raf.readFully(tail)
            }
            tail.all { it == 0.toByte() }
        } catch (_: Exception) {
            false
        }
    }
}
