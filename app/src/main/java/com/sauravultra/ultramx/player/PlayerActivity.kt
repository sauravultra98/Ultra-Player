package com.sauravultra.ultramx.player

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Rational
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnPreDraw
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.AspectMode
import com.sauravultra.ultramx.data.DecoderMode
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.databinding.ActivityPlayerBinding
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import com.sauravultra.ultramx.ui.ToggleRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

class PlayerActivity : AppCompatActivity() {

    private lateinit var b: ActivityPlayerBinding
    private val clearLayout by lazy { ClearPlayerLayout(b, prefs) }

    /** Clear Lens has a larger centre button to fit its glass ring. */
    private fun playButtonPx() =
        ((if (prefs.clearLensEnabled) 86 else 68) * resources.displayMetrics.density * prefs.playerButtonSizeScalePct.coerceIn(70, 200) / 100f).toInt()

    /** In Clear Lens the two buttons beside Play are a step larger than the outer two, but never larger than Play. */
    private fun sideButtonPx(button: View): Int {
        val outer = (50 * resources.displayMetrics.density * prefs.playerSideBtnSizeScalePct.coerceIn(70, 200) / 100f).toInt()
        val besidePlay = if (prefs.playerSwapSkipSeek) listOf(b.btnPrevVideo, b.btnNextVideo) else listOf(b.btnRew10, b.btnFwd10)
        if (!prefs.clearLensEnabled || button !in besidePlay) return outer
        return (outer * 1.15f).toInt().coerceAtMost(maxOf(outer, playButtonPx()))
    }
    private val prefs get() = UltraMxApp.instance.prefs
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audioManager: AudioManager
    private lateinit var gestureHelper: GestureOverlayHelper
    private lateinit var palette: ThemePalette

    private var exoPlayer: ExoPlayer? = null
    private var videoUriString: String = ""
    private var videoPath: String = ""
    private var videoTitle: String = "UltraMx Player"
    private var forceStartOver: Boolean = false

    private var currentFilter = VideoFilterConfig()
    private var useGlShader = false
    private var glSurfaceReady: Surface? = null

    private var currentAspect = AspectMode.FIT
    private var currentZoom = 1.0f
    private var panX = 0.0f
    private var panY = 0.0f
    private var normalSpeed = 1.0f

    private var isControlsVisible = true
    private var isLocked = false
    private var isBackgroundPlayEnabled = false
    private var isUserSeeking = false
    private var isLoopSingle = false
    private var toolsExpanded = false
    private var cinemaBarsEnabled = false
    private var cinemaBarAnimator: android.animation.ValueAnimator? = null
    private var wasStopped = false
    private var pendingGlRebind = false
    private var userRotatedManually = false

    private var abPointAMs: Long = -1L
    private var abPointBMs: Long = -1L

    private var sleepTimerEndMs: Long = 0L
    private var sleepAtVideoEnd: Boolean = false
    private var subtitleDelayMs: Long = 0L
    private val extraSubtitleUris = mutableListOf<Uri>()

    private var windowBrightness = -1f
    private var seekBasePosMs = 0L
    private var scrubStartPosMs = 0L
    private var currentVideoSize = VideoSize(16, 9)
    private var subtitlesEnabledByUser = false
    private var scrubPreviewCard: LinearLayout? = null
    private var scrubPreviewThumb: android.widget.ImageView? = null
    private var scrubPreviewTime: TextView? = null
    private val scrubExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var scrubRetriever: android.media.MediaMetadataRetriever? = null
    private var scrubRetrieverUri: String? = null
    @Volatile private var isDecodingScrub = false
    @Volatile private var pendingScrubDecodeMs = -1L
    private var lastScrubDecodeMs = -10_000L

    private var pendingCustomIconKey: String? = null
    private val pickCustomIconLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val key = pendingCustomIconKey
        pendingCustomIconKey = null
        if (uri != null && key != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            prefs.setPlayerCustomIconUri(key, uri.toString())
            applyPlayerTheme()
        }
    }

    private val customIcons = mutableMapOf<String, Pair<String, android.graphics.Bitmap>>()

    private fun loadCustomIconDrawable(key: String): android.graphics.drawable.Drawable? {
        val uriStr = prefs.getPlayerCustomIconUri(key) ?: return null
        val bitmap = customIcons[key]?.takeIf { it.first == uriStr }?.second ?: runCatching {
            val uri = Uri.parse(uriStr)
            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / (options.inSampleSize * 2) >= 384) options.inSampleSize *= 2
            options.inJustDecodeBounds = false
            contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull()?.also { customIcons[key] = uriStr to it } ?: return null
        return android.graphics.drawable.BitmapDrawable(resources, bitmap)
    }

    /** The icons to the right of the title, which can have a pack of their own. */
    private val titleRightKeys = listOf("decoder", "pip_window", "filters", "audio", "subtitles", "pip")

    /** The icon's own pack, else that of its group, else the one for all icons. */
    private fun iconPackFor(key: String): Int {
        val own = prefs.getPlayerIconPackOverride(key)
        if (own >= 0) return own
        val group = if (key in titleRightKeys) prefs.playerTitleRightPack else -1
        return if (group >= 0) group else prefs.playerIconPack
    }

    private val showSpinnerRunnable = Runnable { b.bufferingSpinner.visibility = View.VISIBLE }

    /** What the play button says. Loading after a jump still counts as playing. */
    private fun showsPlaying(p: Player? = exoPlayer): Boolean =
        p != null && !androidx.media3.common.util.Util.shouldShowPlayButton(p)

    private var shownPlaying: Boolean? = null

    /** Redraws the play button and what depends on it only when it really changed, not on every jump. */
    private fun refreshPlayState() {
        val playing = showsPlaying()
        if (playing == shownPlaying) return
        showPlayIcon(playing)
        applyPlayerIconPadding()
        updateSmooth60()
        if (isInPictureInPictureMode) updatePipParams()
    }

    private fun togglePlay(p: Player) {
        if (showsPlaying(p)) p.pause() else p.play()
    }

    private fun showPlayIcon(playing: Boolean) {
        shownPlaying = playing
        val custom = loadCustomIconDrawable("play_pause")
        val pack = iconPackFor("play_pause")
        b.btnPlayPause.setImageDrawable(
            custom ?: PlayerIconPack.getDrawable(
                this,
                if (playing) PlayerIconPack.IconType.PAUSE else PlayerIconPack.IconType.PLAY,
                pack,
                palette.primary,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play
            )
        )
        if (custom == null && pack == 0) b.btnPlayPause.setColorFilter(Color.WHITE) else b.btnPlayPause.clearColorFilter()
    }

    private val externalSubLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            subtitlesEnabledByUser = true
            extraSubtitleUris.add(uri)
            reloadMediaWithSubtitles()
            Toast.makeText(this, "Subtitle loaded", Toast.LENGTH_SHORT).show()
        }
    }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val p = exoPlayer ?: return
            when (intent?.action) {
                ACTION_PIP_TOGGLE -> togglePlay(p)
                ACTION_PIP_REW -> p.seekTo((p.currentPosition - prefs.doubleTapSeekSec * 1000L).coerceAtLeast(0L))
                ACTION_PIP_FWD -> p.seekTo((p.currentPosition + prefs.doubleTapSeekSec * 1000L).coerceAtMost(p.duration.coerceAtLeast(0L)))
            }
            updatePipParams()
        }
    }

    private val hideControlsRunnable = Runnable {
        if (isControlsVisible && !isUserSeeking &&
            b.filterStudioSheet.visibility != View.VISIBLE &&
            b.playerToolsSheet.visibility != View.VISIBLE &&
            b.playerSelectorSheet.visibility != View.VISIBLE
        ) {
            setControlsVisible(false)
        }
    }

    private val hideOsdRunnable = Runnable {
        b.osdVerticalCard.visibility = View.GONE
        b.osdCenterCard.visibility = View.GONE
        updateHudBlurRegions()
    }

    private var lastRenderedDurMs = -1L
    private var lastRenderedPosSec = -1L

    /** True after a video could not be played with the chosen decoder and the software one took over. */
    private var autoSwFallbackUsed = false

    private val progressTicker = object : Runnable {
        override fun run() {
            val p = exoPlayer
            var nextDelay = 1000L
            if (p != null) {
                val isPlaying = p.isPlaying
                val controlsShown = b.controlsOverlay.visibility == View.VISIBLE
                val hasAbLoop = abPointAMs >= 0L && abPointBMs > abPointAMs
                val pos = p.currentPosition.coerceAtLeast(0L)
                val dur = p.duration.coerceAtLeast(0L)

                if (controlsShown && !isUserSeeking && dur > 0L) {
                    val prog = ((pos * 1000L) / dur).toInt().coerceIn(0, 1000)
                    if (b.seekBar.progress != prog) b.seekBar.progress = prog
                    val posSec = pos / 1000L
                    if (posSec != lastRenderedPosSec) {
                        lastRenderedPosSec = posSec
                        b.tvCurrentTime.text = MediaScanner.formatDuration(pos)
                    }
                    if (dur != lastRenderedDurMs) {
                        lastRenderedDurMs = dur
                        b.tvTotalTime.text = MediaScanner.formatDuration(dur)
                    }
                }

                if (hasAbLoop && pos >= abPointBMs) {
                    p.seekTo(abPointAMs)
                }

                if (sleepTimerEndMs > 0L) {
                    val rem = sleepTimerEndMs - System.currentTimeMillis()
                    if (rem <= 0L) {
                        sleepTimerEndMs = 0L
                        p.pause()
                        Toast.makeText(this@PlayerActivity, "Sleep timer paused playback", Toast.LENGTH_SHORT).show()
                    }
                }

                nextDelay = when {
                    hasAbLoop && isPlaying -> 250L
                    isPlaying && controlsShown -> 500L
                    else -> 1000L
                }
            }
            handler.postDelayed(this, nextDelay)
        }
    }

    private val playerListener: Player.Listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                currentVideoSize = videoSize
                b.glSurfaceView.setVideoSize(
                    videoSize.width,
                    videoSize.height,
                    videoSize.pixelWidthHeightRatio
                )
                applyAspectAndZoom()
                updatePipParams()
                updateDisplayRate()
                if (!userRotatedManually) {
                    val effW = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
                    val effH = videoSize.height.coerceAtLeast(1)
                    val targetOrient = if (effH > effW) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                    if (requestedOrientation != targetOrient) {
                        requestedOrientation = targetOrient
                    }
                }
            }
        }

        private var lastLoggedTrackUri: String = ""

        override fun onPlaybackStateChanged(playbackState: Int) {
            PlaybackLogger.log(this@PlayerActivity, "onPlaybackStateChanged state=$playbackState pos=${exoPlayer?.currentPosition}")
            updateScreenOn()
            if (playbackState == Player.STATE_READY) {
                updateDisplayRate()
                if (useGlShader) b.glSurfaceView.requestRender()
                if (currentChapters.isNotEmpty()) applySeekBarStyle()
                if (lastLoggedTrackUri != videoUriString) {
                    lastLoggedTrackUri = videoUriString
                    exoPlayer?.let { p ->
                        val vFmt = p.currentTracks.groups
                            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
                            ?.getTrackFormat(0)
                        val ext = videoPath.substringAfterLast('.', videoUriString.substringAfterLast('.', "?")).lowercase()
                        PlaybackLogger.log(
                            this@PlayerActivity,
                            "trackInfo mime=${vFmt?.sampleMimeType} container=${vFmt?.containerMimeType} ext=$ext dur=${p.duration} seekable=${p.isCurrentMediaItemSeekable}"
                        )
                    }
                }
            }
            // Most jumps are over in a moment, so the spinner only shows when it takes longer.
            handler.removeCallbacks(showSpinnerRunnable)
            if (playbackState == Player.STATE_BUFFERING) {
                handler.postDelayed(showSpinnerRunnable, 350L)
            } else {
                b.bufferingSpinner.visibility = View.GONE
                if (jumpRunning) finishJump()
            }
            refreshPlayState()

            if (playbackState == Player.STATE_ENDED) {
                if (sleepAtVideoEnd) {
                    sleepAtVideoEnd = false
                    return
                }
                if (!isLoopSingle && prefs.autoPlayNext && playNextVideo(1)) {
                    return
                }
            }
        }

        override fun onRenderedFirstFrame() {
            if (useGlShader) b.glSurfaceView.requestRender()
            PlaybackLogger.log(this@PlayerActivity, "onRenderedFirstFrame mode=${PlayerHolder.decoderMode} useGl=$useGlShader")
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            PlaybackLogger.log(this@PlayerActivity, "onIsPlayingChanged isPlaying=$isPlaying pos=${exoPlayer?.currentPosition}")
            refreshPlayState()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            updateScreenOn()
            refreshPlayState()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) checkSkipLanding(newPosition.positionMs)
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            PlayerHolder.attachAudioEffects(audioSessionId)
        }

        override fun onCues(cueGroup: CueGroup) {
            lastRawCues = cueGroup.cues
            val processed = processCues(cueGroup.cues)
            if (subtitleDelayMs <= 0L) {
                b.subtitleView.setCues(processed)
            } else {
                handler.postDelayed({
                    if (!isDestroyed) b.subtitleView.setCues(processCues(lastRawCues))
                }, subtitleDelayMs)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            PlaybackLogger.log(
                this@PlayerActivity,
                "onPlayerError code=${error.errorCodeName} msg=${error.message} cause=${error.cause?.javaClass?.simpleName}:${error.cause?.message}"
            )
            if (!autoSwFallbackUsed && PlayerHolder.decoderMode != DecoderMode.SW) {
                autoSwFallbackUsed = true
                exoPlayer?.removeListener(playerListener)
                val swPlayer = PlayerHolder.rebuildPlayer(applicationContext, DecoderMode.SW)
                exoPlayer = swPlayer
                swPlayer.addListener(playerListener)
                syncRenderSurfaceMode()
                b.btnDecoder.text = DecoderMode.SW.badge
                applyDecoderButtonStyle()
                showCenterOsd("SW Fallback", "Switched to Software Decoder")
                return
            }
            Toast.makeText(
                this@PlayerActivity,
                "Playback error: ${error.localizedMessage ?: error.errorCodeName}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val prefs = UltraMxApp.instance.prefs
        val fontScale = prefs.appDpiScale.coerceIn(0.30f, 1.35f)
        val densityScale = prefs.appDisplayDensityScale.coerceIn(0.50f, 1.35f)
        val config = Configuration(newBase.resources.configuration)
        config.fontScale = fontScale
        if (kotlin.math.abs(densityScale - 1.0f) > 0.01f) {
            config.densityDpi = (newBase.resources.displayMetrics.densityDpi * densityScale).toInt().coerceAtLeast(120)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        b = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(b.root)

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        if (prefs.lastPlayerBrightness >= 0f) {
            windowBrightness = prefs.lastPlayerBrightness.coerceIn(0.01f, 1.0f)
            window.attributes = window.attributes.apply { screenBrightness = windowBrightness }
        }
        val savedVol = prefs.lastPlayerVolumePct
        if (savedVol >= 0) {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            if (savedVol <= 100) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, ((savedVol / 100f) * maxVol).roundToInt(), 0)
                PlayerHolder.setLoudnessBoostPercent(0)
            } else {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)
                PlayerHolder.setLoudnessBoostPercent((savedVol - 100).coerceIn(0, 100))
            }
        }
        palette = ThemeEngine.resolvePalette(this, prefs, forceDark = prefs.clearLensEnabled)
        isBackgroundPlayEnabled = prefs.backgroundPlay
        currentFilter = prefs.defaultFilterConfig
        currentAspect = prefs.savedAspectMode
        currentZoom = prefs.savedVideoZoom
        useGlShader = !currentFilter.isDefault()

        enterImmersiveMode()
        readIntent(intent)
        setupSurface()
        setupPlayer()
        setupControls()
        setupGestures()
        setupFilterStudio()
        applyPlayerTheme()
        applySubtitleStyle()
        apply60FpsMode(prefs.force60FpsEnabled)

        cinemaBarsEnabled = prefs.cinemaBarsEnabled
        b.videoContainer.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            val w = right - left
            val h = bottom - top
            val oldW = oldRight - oldLeft
            val oldH = oldBottom - oldTop
            if ((w != oldW || h != oldH) && !isInPictureInPictureMode) {
                applyCinemaBars(cinemaBarsEnabled, animate = false)
            }
        }
        b.videoContainer.post { applyCinemaBars(cinemaBarsEnabled, animate = false) }

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter().apply {
                addAction(ACTION_PIP_TOGGLE)
                addAction(ACTION_PIP_REW)
                addAction(ACTION_PIP_FWD)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            noisyAudioReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_EXPORTED
        )

        PlayerHolder.onNextTrack = { runOnUiThread { playNextVideo(1) } }
        PlayerHolder.onPrevTrack = { runOnUiThread { playNextVideo(-1) } }
        PlayerHolder.onSeekDelta = { deltaMs -> runOnUiThread { seekBy(deltaMs) } }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    b.filterStudioSheet.visibility == View.VISIBLE -> b.filterStudioSheet.visibility = View.GONE
                    b.playerToolsSheet.visibility == View.VISIBLE -> b.playerToolsSheet.visibility = View.GONE
                    b.playerSelectorSheet.visibility == View.VISIBLE -> b.playerSelectorSheet.visibility = View.GONE
                    else -> finish()
                }
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
        loadCurrentMedia()
    }

    private fun readIntent(intent: Intent?) {
        if (intent == null) return
        val extraUri = intent.getStringExtra(EXTRA_URI)
        val dataUri = intent.data?.toString()
        val resolved = extraUri ?: dataUri
        if (!resolved.isNullOrBlank()) {
            videoUriString = resolved
            videoPath = intent.getStringExtra(EXTRA_PATH).orEmpty()
            videoTitle = intent.getStringExtra(EXTRA_TITLE)
                ?: Uri.parse(resolved).lastPathSegment
                ?: "Video"
            forceStartOver = intent.getBooleanExtra(EXTRA_START_OVER, false)
        } else if (PlayerHolder.currentUriString.isNotBlank()) {
            videoUriString = PlayerHolder.currentUriString
            videoTitle = PlayerHolder.currentTitle
        }
        b.tvVideoTitle.text = videoTitle
    }

    private fun setupSurface() {
        b.glSurfaceView.setFilterConfig(currentFilter)
        b.glSurfaceView.setAspectMode(currentAspect)
        b.glSurfaceView.onSurfaceReady = { surface ->
            glSurfaceReady = surface
            PlaybackLogger.log(this, "glSurface.onSurfaceReady valid=${surface.isValid} useGl=$useGlShader pendingRebind=$pendingGlRebind")
            if (useGlShader) {
                if (pendingGlRebind) {
                    pendingGlRebind = false
                    rebindPlayerAfterBackground()
                } else {
                    PlayerHolder.attachSurface(surface)
                }
            }
        }
        b.glSurfaceView.onSurfaceDestroyedCallback = {
            glSurfaceReady = null
            PlaybackLogger.log(this, "glSurface.destroyed useGl=$useGlShader")
            if (useGlShader) {
                PlayerHolder.clearSurface()
            }
        }
        syncRenderSurfaceMode()
    }

    private fun syncRenderSurfaceMode() {
        val shouldUseGl = prefs.playerLiquidGlassActive || prefs.playerBarBlurPct > 0 || prefs.popupMenuBlur > 0 || !currentFilter.isDefault()
        useGlShader = shouldUseGl
        PlaybackLogger.log(
            this,
            "syncRenderSurfaceMode useGl=$shouldUseGl texAvail=${b.directSurfaceView.isAvailable} glReady=${glSurfaceReady != null} mode=${PlayerHolder.decoderMode}"
        )
        if (shouldUseGl) {
            b.aspectFrame.visibility = View.GONE
            b.glSurfaceView.visibility = View.VISIBLE
            b.glSurfaceView.onResume()
            glSurfaceReady?.let { PlayerHolder.attachSurface(it) }
        } else {
            b.glSurfaceView.visibility = View.GONE
            b.aspectFrame.visibility = View.VISIBLE
            PlayerHolder.attachTextureView(b.directSurfaceView)
        }
        applyAspectAndZoom()
        // Also runs after every switch to a new player, which starts out without having told its state.
        updateSmooth60()
        updateScreenOn()
    }

    private fun applyAspectAndZoom() {
        if (useGlShader) {
            b.glSurfaceView.setAspectMode(currentAspect)
            b.glSurfaceView.setZoomAndPan(currentZoom, panX, panY)
        } else {
            val videoAspect = if (currentVideoSize.height > 0) {
                (currentVideoSize.width * currentVideoSize.pixelWidthHeightRatio) / currentVideoSize.height.toFloat()
            } else 16f / 9f

            when (currentAspect) {
                AspectMode.FIT -> {
                    b.aspectFrame.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    b.aspectFrame.setAspectRatio(videoAspect)
                }
                AspectMode.FILL -> {
                    b.aspectFrame.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    b.aspectFrame.setAspectRatio(videoAspect)
                }
                AspectMode.STRETCH -> {
                    b.aspectFrame.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    b.aspectFrame.setAspectRatio(videoAspect)
                }
                AspectMode.RATIO_16_9 -> {
                    b.aspectFrame.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    b.aspectFrame.setAspectRatio(16f / 9f)
                }
                AspectMode.RATIO_4_3 -> {
                    b.aspectFrame.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                    b.aspectFrame.setAspectRatio(4f / 3f)
                }
                AspectMode.ORIGINAL -> {
                    b.aspectFrame.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    b.aspectFrame.setAspectRatio(videoAspect)
                }
            }
            b.aspectFrame.scaleX = currentZoom
            b.aspectFrame.scaleY = currentZoom
            b.aspectFrame.translationX = panX * b.aspectFrame.width * 0.5f
            b.aspectFrame.translationY = -panY * b.aspectFrame.height * 0.5f
        }
    }

    private fun computeCinemaBarHeight(containerW: Int, containerH: Int): Int {
        if (containerW <= 0 || containerH <= 0) return 0
        val targetVisibleHeight = (containerW / 2.35f).toInt()
        return ((containerH - targetVisibleHeight) / 2f).toInt().coerceAtLeast(0)
    }

    private fun applyTitleBarIconsVisibility() {
        val hidden = prefs.playerTitleBarIconsHidden
        b.btnPipWindow.visibility = if (!hidden && prefs.isTitleIconVisible("pip_window")) View.VISIBLE else View.GONE
        b.btnFilters.visibility = if (!hidden && prefs.isTitleIconVisible("filters")) View.VISIBLE else View.GONE
        b.btnAudio.visibility = if (!hidden && prefs.isTitleIconVisible("audio")) View.VISIBLE else View.GONE
        b.btnSubtitles.visibility = if (!hidden && prefs.isTitleIconVisible("subtitles")) View.VISIBLE else View.GONE
        b.btnPip.visibility = if (!hidden && prefs.isTitleIconVisible("pip")) View.VISIBLE else View.GONE
        b.btnDecoder.visibility = if (!hidden && prefs.isTitleIconVisible("decoder")) View.VISIBLE else View.GONE
        clearLayout.actionsChanged()
    }

    private var lastCinemaOffsetPx: Int = 0

    private fun applyCinemaControlInsets(offsetPx: Int) {
        lastCinemaOffsetPx = offsetPx
        val d = resources.displayMetrics.density
        val targetTop = offsetPx + clearLayout.edgeInset(true) + (prefs.playerTopBarOffsetDp.coerceIn(0, 120) * d).toInt()
        val targetBot = offsetPx + clearLayout.edgeInset(false) + (prefs.playerBottomBarOffsetDp.coerceIn(0, 120) * d).toInt()
        val topLp = b.playerTopBar.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        if (topLp != null && topLp.topMargin != targetTop) {
            topLp.topMargin = targetTop
            b.playerTopBar.layoutParams = topLp
        }
        val botLp = b.playerBottomBar.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        if (botLp != null && botLp.bottomMargin != targetBot) {
            botLp.bottomMargin = targetBot
            b.playerBottomBar.layoutParams = botLp
        }
        b.controlsOverlay.post { updateHudBlurRegions() }
    }

    private fun applyCinemaBars(enabled: Boolean, animate: Boolean) {
        cinemaBarAnimator?.cancel()
        val w = b.videoContainer.width
        val h = b.videoContainer.height
        if (w <= 0 || h <= 0) return

        val targetHeight = if (enabled) computeCinemaBarHeight(w, h) else 0
        val startHeight = b.cinemaBarTop.layoutParams?.height?.coerceAtLeast(0) ?: 0
        val targetOffset = if (enabled) (h * 0.04f).toInt() else 0
        val startOffset = lastCinemaOffsetPx

        if (!animate || (startHeight == targetHeight && startOffset == targetOffset)) {
            b.cinemaBarTop.layoutParams = b.cinemaBarTop.layoutParams.apply { height = targetHeight }
            b.cinemaBarBottom.layoutParams = b.cinemaBarBottom.layoutParams.apply { height = targetHeight }
            val vis = if (targetHeight > 0) View.VISIBLE else View.GONE
            b.cinemaBarTop.visibility = vis
            b.cinemaBarBottom.visibility = vis
            applyCinemaControlInsets(targetOffset)
            return
        }

        if (targetHeight > 0) {
            b.cinemaBarTop.visibility = View.VISIBLE
            b.cinemaBarBottom.visibility = View.VISIBLE
        }

        cinemaBarAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val cur = (startHeight + (targetHeight - startHeight) * f).toInt()
                val curOffset = (startOffset + (targetOffset - startOffset) * f).toInt()
                b.cinemaBarTop.layoutParams = b.cinemaBarTop.layoutParams.apply { height = cur }
                b.cinemaBarBottom.layoutParams = b.cinemaBarBottom.layoutParams.apply { height = cur }
                applyCinemaControlInsets(curOffset)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (targetHeight == 0) {
                        b.cinemaBarTop.visibility = View.GONE
                        b.cinemaBarBottom.visibility = View.GONE
                    }
                    b.controlsOverlay.post { updateHudBlurRegions() }
                }
            })
            start()
        }
    }

    private fun setupPlayer() {
        val existing = PlayerHolder.player
        val sameVideo = existing != null &&
            PlayerHolder.currentUriString == videoUriString &&
            videoUriString.isNotBlank()

        PlayerHolder.setVideoEnabled(true)
        val p = PlayerHolder.getOrCreatePlayer(this, prefs.decoderMode)
        exoPlayer = p
        p.addListener(playerListener)
        applySubtitleGate(p)
        b.btnDecoder.text = PlayerHolder.decoderMode.badge
        applyDecoderButtonStyle()

        syncRenderSurfaceMode()

        if (!sameVideo) {
            loadCurrentMedia()
        } else {
            showPlayIcon(showsPlaying(p))
            applyPlayerIconPadding()
        }
        updateScreenOn()
    }

    /** Keeps the screen on while a video runs. When it is paused or over, the phone's own time limit applies. */
    private fun updateScreenOn() {
        val p = exoPlayer
        b.root.keepScreenOn = p != null && p.playWhenReady &&
            (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)
    }

    /** One video that needs the slower software decoder should not leave all the following ones on it. */
    private fun restoreDecoderAfterFallback() {
        if (!autoSwFallbackUsed) return
        autoSwFallbackUsed = false
        if (PlayerHolder.decoderMode == prefs.decoderMode) return
        exoPlayer?.let {
            it.removeListener(playerListener)
            it.clearMediaItems()
        }
        val fresh = PlayerHolder.rebuildPlayer(applicationContext, prefs.decoderMode)
        exoPlayer = fresh
        fresh.addListener(playerListener)
        syncRenderSurfaceMode()
        b.btnDecoder.text = prefs.decoderMode.badge
        applyDecoderButtonStyle()
    }

    private fun applySubtitleGate(p: ExoPlayer) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabledByUser)
            .build()
        if (!subtitlesEnabledByUser) {
            b.subtitleView.setCues(emptyList())
        }
    }

    @Volatile private var currentChapters: List<VideoChapter> = emptyList()
    @Volatile private var chaptersLoadedUri: String = ""

    private fun loadChaptersAsync(uriStr: String, path: String) {
        if (uriStr.isBlank() || uriStr == chaptersLoadedUri) return
        chaptersLoadedUri = uriStr
        currentChapters = emptyList()
        Thread {
            val found = VideoChapterExtractor.extract(applicationContext, uriStr, path)
            runOnUiThread {
                if (!isFinishing && !isDestroyed && videoUriString == uriStr) {
                    currentChapters = found
                    if (found.isNotEmpty()) {
                        PlaybackLogger.log(this, "chaptersLoaded count=${found.size}")
                        applySeekBarStyle()
                    }
                }
            }
        }.start()
    }

    private fun loadCurrentMedia() {
        if (videoUriString.isBlank()) return
        forgetJump()
        restoreDecoderAfterFallback()
        val p = exoPlayer ?: return

        PlayerHolder.currentUriString = videoUriString
        PlayerHolder.currentTitle = videoTitle
        prefs.setLastPlayedMeta(videoUriString, videoTitle)
        loadChaptersAsync(videoUriString, videoPath)

        extraSubtitleUris.clear()
        abPointAMs = -1L
        abPointBMs = -1L

        val startPos = if (!forceStartOver && prefs.autoResume) {
            prefs.getSavedPosition(videoUriString)
        } else {
            0L
        }
        forceStartOver = false

        val item = PlayerHolder.buildMediaItem(Uri.parse(videoUriString), videoPath, extraSubtitleUris)
        applySubtitleGate(p)
        p.setMediaItem(item, startPos)
        p.repeatMode = if (isLoopSingle) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        p.prepare()
        p.playWhenReady = true
        b.tvVideoTitle.text = videoTitle
        applyAspectAndZoom()
        scheduleHideControls()
    }

    private fun reloadMediaWithSubtitles() {
        val p = exoPlayer ?: return
        val pos = p.currentPosition
        val wasPlaying = p.playWhenReady
        val item = PlayerHolder.buildMediaItem(Uri.parse(videoUriString), videoPath, extraSubtitleUris)
        applySubtitleGate(p)
        p.setMediaItem(item, pos)
        p.prepare()
        p.playWhenReady = wasPlaying
    }

    private fun setupControls() {
        b.btnBack.setOnClickListener { finish() }
        b.btnCloseSelector.setOnClickListener { b.playerSelectorSheet.visibility = View.GONE }

        b.btnPlayPause.setOnClickListener {
            val p = exoPlayer ?: return@setOnClickListener
            togglePlay(p)
            scheduleHideControls()
        }

        b.btnRew10.setOnClickListener {
            skip(-1)
            scheduleHideControls()
        }

        b.btnFwd10.setOnClickListener {
            skip(1)
            scheduleHideControls()
        }

        b.btnPrevVideo.setOnClickListener {
            if (!playNextVideo(-1)) {
                Toast.makeText(this, "First video in folder", Toast.LENGTH_SHORT).show()
            }
            scheduleHideControls()
        }

        b.btnNextVideo.setOnClickListener {
            if (!playNextVideo(1)) {
                Toast.makeText(this, "Last video in folder", Toast.LENGTH_SHORT).show()
            }
            scheduleHideControls()
        }

        b.btnDecoder.setOnClickListener { showDecoderDialog() }
        b.btnPipWindow.setOnClickListener { enterPipMode() }

        b.btnFilters.setOnClickListener { toggleFilterStudio() }
        b.btnFloatColor.setOnClickListener { toggleFilterStudio() }
        b.btnFloatRotate.setOnClickListener {
            val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            requestedOrientation = if (isLand) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            scheduleHideControls()
        }
        b.btnAudio.setOnClickListener { showAudioAndEqDialog() }
        b.btnSubtitles.setOnClickListener { showSubtitleDialog() }
        b.btnPip.setOnClickListener { cycleAspectMode() }

        b.btnPlayerTools.setOnClickListener { toggleToolsSheet() }
        b.btnCloseTools.setOnClickListener { b.playerToolsSheet.visibility = View.GONE }
        b.btnUnlockCorner.setOnClickListener { setLockedState(false) }

        b.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val dur = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
                    val target = (dur * progress) / 1000L
                    b.tvCurrentTime.text = MediaScanner.formatDuration(target)
                    updateScrubPreview(target, progress)
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                isUserSeeking = true
                scrubStartPosMs = exoPlayer?.currentPosition ?: 0L
                handler.removeCallbacks(hideControlsRunnable)
                val dur = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
                val prog = sb?.progress ?: 0
                val target = (dur * prog) / 1000L
                if (scrubRetrieverUri != videoUriString) {
                    scrubPreviewThumb?.setImageDrawable(null)
                    lastScrubDecodeMs = -10_000L
                }
                updateScrubPreview(target, prog)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                isUserSeeking = false
                pendingScrubDecodeMs = -1L
                scrubPreviewCard?.visibility = View.GONE
                val p = exoPlayer
                val dur = p?.duration?.coerceAtLeast(0L) ?: 0L
                val target = (dur * (sb?.progress ?: 0)) / 1000L
                jumpTo(target)
                if (useGlShader) b.glSurfaceView.requestRender()
                // Some phones show the new picture only after one more draw.
                handler.postDelayed({
                    if (!isFinishing && !isDestroyed && useGlShader) b.glSurfaceView.requestRender()
                }, 450L)
                scheduleHideControls()
            }
        })
    }

    private fun ensureScrubPreviewCard(): LinearLayout {
        scrubPreviewCard?.let { return it }
        val d = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, 46),
                    ColorUtils.setAlphaComponent(Color.BLACK, 64)
                )
            ).apply {
                cornerRadius = 16f * d
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 82))
            }
            elevation = 0f
            visibility = View.GONE
        }
        val thumbW = (156 * d).toInt()
        val thumbH = (88 * d).toInt()
        val thumbRad = 10f * d
        val thumb = android.widget.ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(thumbW, thumbH)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = thumbRad
                setColor(Color.parseColor("#22FFFFFF"))
            }
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, thumbRad)
                }
            }
        }
        val timeTv = TextView(this).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding((4 * d).toInt(), (5 * d).toInt(), (4 * d).toInt(), (1 * d).toInt())
        }
        card.addView(thumb)
        card.addView(timeTv)
        val rootLp = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply {
            bottomMargin = (116 * d).toInt()
        }
        (b.root as android.view.ViewGroup).addView(card, rootLp)
        scrubPreviewCard = card
        scrubPreviewThumb = thumb
        scrubPreviewTime = timeTv
        return card
    }

    private fun updateScrubPreview(targetMs: Long, progress: Int, centered: Boolean = false) {
        val card = ensureScrubPreviewCard()
        val d = resources.displayMetrics.density
        val deltaSec = ((targetMs - scrubStartPosMs) / 1000L).toInt()
        val deltaStr = when {
            deltaSec > 0 -> "  (+${deltaSec}s)"
            deltaSec < 0 -> "  (${deltaSec}s)"
            else -> ""
        }
        val chapterTitle = if (prefs.playerShowChapters && currentChapters.isNotEmpty()) {
            currentChapters.lastOrNull { it.startMs <= targetMs }?.title
        } else {
            null
        }
        scrubPreviewTime?.text = if (!chapterTitle.isNullOrBlank()) {
            "${MediaScanner.formatDuration(targetMs)}$deltaStr\n$chapterTitle"
        } else {
            "${MediaScanner.formatDuration(targetMs)}$deltaStr"
        }
        card.visibility = View.VISIBLE

        val rootView = b.root
        val cardW = if (card.width > 0) card.width else (168 * d).toInt()
        if (centered || b.seekBar.width <= 0) {
            card.translationX = ((rootView.width - cardW) * 0.5f).coerceAtLeast(14 * d)
        } else {
            val sb = b.seekBar
            val loc = IntArray(2)
            sb.getLocationInWindow(loc)
            val rootLoc = IntArray(2)
            rootView.getLocationInWindow(rootLoc)
            val usableW = (sb.width - sb.paddingLeft - sb.paddingRight).coerceAtLeast(1)
            val thumbX = (loc[0] - rootLoc[0]) + sb.paddingLeft + (usableW * (progress.coerceIn(0, 1000) / 1000f))
            val minX = (14 * d)
            val maxX = (rootView.width - cardW - 14 * d).coerceAtLeast(minX)
            card.translationX = (thumbX - cardW * 0.5f).coerceIn(minX, maxX)
        }

        requestScrubFrame(targetMs)
    }

    private fun requestScrubFrame(targetMs: Long) {
        if (kotlin.math.abs(targetMs - lastScrubDecodeMs) < 1000L && scrubPreviewThumb?.drawable != null) {
            return
        }
        pendingScrubDecodeMs = targetMs
        if (isDecodingScrub) return
        val uriStr = videoUriString.takeIf { it.isNotBlank() } ?: return
        isDecodingScrub = true
        scrubExecutor.execute {
            try {
                while (true) {
                    val msToDecode = pendingScrubDecodeMs
                    if (msToDecode < 0L || !isUserSeeking) break
                    pendingScrubDecodeMs = -1L
                    if (scrubRetrieverUri != uriStr || scrubRetriever == null) {
                        runCatching { scrubRetriever?.release() }
                        val r = android.media.MediaMetadataRetriever()
                        val uri = Uri.parse(uriStr)
                        var opened = runCatching {
                            r.setDataSource(this@PlayerActivity, uri)
                            true
                        }.getOrDefault(false)
                        if (!opened) {
                            val resolvedPath = runCatching {
                                if (uri.scheme == "file") uri.path
                                else contentResolver.query(uri, arrayOf(android.provider.MediaStore.Video.Media.DATA), null, null, null)?.use { c ->
                                    if (c.moveToFirst()) c.getString(0) else null
                                }
                            }.getOrNull()
                            if (!resolvedPath.isNullOrBlank()) {
                                opened = runCatching {
                                    r.setDataSource(resolvedPath)
                                    true
                                }.getOrDefault(false)
                            }
                        }
                        if (opened) {
                            scrubRetriever = r
                            scrubRetrieverUri = uriStr
                        } else {
                            runCatching { r.release() }
                        }
                    }
                    val retriever = scrubRetriever
                    val timeUs = msToDecode * 1000L
                    val bmp = if (retriever != null) {
                        val tryOption = { opt: Int ->
                            runCatching {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                                    retriever.getScaledFrameAtTime(timeUs, opt, 320, 180)
                                } else {
                                    retriever.getFrameAtTime(timeUs, opt)
                                }
                            }.getOrNull()
                        }
                        tryOption(android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: tryOption(android.media.MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
                    } else null
                    lastScrubDecodeMs = msToDecode
                    if (bmp != null && isUserSeeking) {
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed && isUserSeeking) {
                                scrubPreviewThumb?.setImageBitmap(bmp)
                            }
                        }
                    } else {
                        bmp?.recycle()
                    }
                    if (!isUserSeeking) break
                    // The running video needs the decoder too, so the preview leaves it some room.
                    Thread.sleep(90L)
                    if (pendingScrubDecodeMs < 0L) break
                }
            } catch (_: Exception) {
            } finally {
                isDecodingScrub = false
            }
        }
    }

    private fun toggleToolsSheet() {
        val show = b.playerToolsSheet.visibility != View.VISIBLE
        if (show) {
            b.filterStudioSheet.visibility = View.GONE
            b.playerSelectorSheet.visibility = View.GONE
            setControlsVisible(false)
            rebuildToolsGrid()
            b.playerToolsSheet.visibility = View.VISIBLE
        } else {
            b.playerToolsSheet.visibility = View.GONE
        }
    }

    private fun rebuildToolsGrid() {
        b.toolsGrid.removeAllViews()
        val d = resources.displayMetrics.density

        val abLabel = when {
            abPointAMs >= 0L && abPointBMs > abPointAMs -> "A↔B Active"
            abPointAMs >= 0L -> "Set B (${MediaScanner.formatDuration(abPointAMs)})"
            else -> "A-B Loop"
        }
        val sleepLabel = when {
            sleepAtVideoEnd -> "Sleep: End"
            sleepTimerEndMs > 0L -> "Sleep: ${((sleepTimerEndMs - System.currentTimeMillis() + 59999L) / 60000L).coerceAtLeast(1)}m"
            else -> "Sleep Timer"
        }

        val actions = listOf(
            ToolItem("Lock Screen", false) {
                b.playerToolsSheet.visibility = View.GONE
                setLockedState(true)
            },
            ToolItem(if (prefs.screenMoveEnabled) "Move Screen: ON" else "Move Screen: OFF", !prefs.screenMoveEnabled) {
                prefs.screenMoveEnabled = !prefs.screenMoveEnabled
                if (!prefs.screenMoveEnabled) {
                    panX = 0f
                    panY = 0f
                    applyAspectAndZoom()
                }
                showCenterOsd(if (prefs.screenMoveEnabled) "Move Screen ON" else "Move Screen OFF", "")
                rebuildToolsGrid()
            },
            ToolItem("Fit: ${currentAspect.label}", false) {
                cycleAspectMode()
            },
            ToolItem(if (cinemaBarsEnabled) "Cinema Bars: ON" else "Cinema Bars: OFF", cinemaBarsEnabled) {
                cinemaBarsEnabled = !cinemaBarsEnabled
                prefs.cinemaBarsEnabled = cinemaBarsEnabled
                applyCinemaBars(cinemaBarsEnabled, animate = true)
                showCenterOsd(
                    if (cinemaBarsEnabled) "Cinema Bars ON" else "Cinema Bars OFF",
                    if (cinemaBarsEnabled) "2.35:1 Letterbox" else "Default Fit"
                )
                rebuildToolsGrid()
            },
            ToolItem("Floating Window", false) {
                b.playerToolsSheet.visibility = View.GONE
                enterPipMode()
            },
            ToolItem("Rotate Screen", false) {
                userRotatedManually = true
                b.playerToolsSheet.visibility = View.GONE
                val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                requestedOrientation = if (isLand) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            },
            ToolItem(if (prefs.force60FpsEnabled) "60 FPS: ON" else "60 FPS: OFF", prefs.force60FpsEnabled) {
                val next = !prefs.force60FpsEnabled
                prefs.force60FpsEnabled = next
                apply60FpsMode(next)
                showCenterOsd(if (next) "60 FPS Mode ON" else "60 FPS Mode OFF", if (next) "Smooth 60Hz Playback" else "Native FPS")
                rebuildToolsGrid()
            },
            ToolItem("Speed: ${normalSpeed}x", normalSpeed != 1.0f) {
                b.playerToolsSheet.visibility = View.GONE
                showSpeedDialog()
            },
            ToolItem("Filters & Sat", !currentFilter.isDefault()) {
                b.playerToolsSheet.visibility = View.GONE
                toggleFilterStudio()
            },
            ToolItem("Screenshot", false) {
                b.playerToolsSheet.visibility = View.GONE
                captureScreenshot()
            },
            ToolItem(abLabel, abPointAMs >= 0L) {
                handleAbRepeatTap()
                rebuildToolsGrid()
            },
            ToolItem(if (isBackgroundPlayEnabled) "BG Play: ON" else "BG Play: OFF", isBackgroundPlayEnabled) {
                isBackgroundPlayEnabled = !isBackgroundPlayEnabled
                prefs.backgroundPlay = isBackgroundPlayEnabled
                rebuildToolsGrid()
            },
            ToolItem(sleepLabel, sleepTimerEndMs > 0L || sleepAtVideoEnd) {
                b.playerToolsSheet.visibility = View.GONE
                showSleepTimerDialog()
            },
            ToolItem(if (isLoopSingle) "Loop One: ON" else "Loop One: OFF", isLoopSingle) {
                isLoopSingle = !isLoopSingle
                exoPlayer?.repeatMode = if (isLoopSingle) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                rebuildToolsGrid()
            },
            ToolItem("Subtitles", false) {
                b.playerToolsSheet.visibility = View.GONE
                showSubtitleDialog()
            },
            ToolItem("Media Info", false) {
                b.playerToolsSheet.visibility = View.GONE
                showMediaInfoDialog()
            },
            ToolItem("Playback Logs", false) {
                b.playerToolsSheet.visibility = View.GONE
                showPlaybackLogsDialog()
            }
        )

        val visibleActions = if (!toolsExpanded && actions.size > 12) {
            actions.take(11) + ToolItem("More ▾", true) {
                toolsExpanded = true
                rebuildToolsGrid()
            }
        } else if (actions.size > 12) {
            actions + ToolItem("Less ▴", true) {
                toolsExpanded = false
                rebuildToolsGrid()
            }
        } else {
            actions
        }

        visibleActions.forEach { item ->
            val btn = TextView(this).apply {
                text = item.label
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (item.active) Color.WHITE else palette.textPrimary)
                setPadding((8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt())
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                }
                val lgOn = prefs.playerLiquidGlassActive
                val lgAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
                val lgBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
                if (item.active) {
                    ThemeEngine.applyPillSurface(this, palette.primary, palette.primary, 999f, palette.primary)
                } else if (lgOn) {
                    val strokeA = (lgBorder * 195f).toInt().coerceIn(0, 225)
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(Color.WHITE, (24 + (10 * lgAmt.coerceAtMost(1.5f))).toInt().coerceIn(14, 48)),
                            ColorUtils.setAlphaComponent(Color.WHITE, 4),
                            ColorUtils.setAlphaComponent(Color.WHITE, (10 + (6 * lgAmt.coerceAtMost(1.5f))).toInt().coerceIn(6, 24))
                        )
                    ).apply {
                        cornerRadius = 999f * d
                        setStroke(if (strokeA > 0) (1f * d).toInt().coerceAtLeast(1) else 0, ColorUtils.setAlphaComponent(Color.WHITE, strokeA))
                    }
                    ThemeEngine.attachSpringTouch(this, palette.isFluid)
                } else {
                    val fill = ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, if (palette.isDark) 28 else 16)
                    val stroke = ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, if (palette.isDark) 85 else 34)
                    ThemeEngine.applyPillSurface(this, fill, stroke, 999f, palette.primary)
                }
                setOnClickListener { item.onClick() }
            }
            b.toolsGrid.addView(btn)
        }
        b.toolsGrid.post { updateHudBlurRegions() }
    }

    private fun cycleAspectMode() {
        val modes = AspectMode.entries
        currentAspect = modes[(currentAspect.ordinal + 1) % modes.size]
        currentZoom = 1.0f
        panX = 0f
        panY = 0f
        prefs.savedAspectMode = currentAspect
        prefs.savedVideoZoom = currentZoom
        applyAspectAndZoom()
        showCenterOsd("Aspect: ${currentAspect.label}", "100% Scale")
        if (b.playerToolsSheet.visibility == View.VISIBLE) {
            rebuildToolsGrid()
        }
    }

    private fun handleAbRepeatTap() {
        val pos = exoPlayer?.currentPosition ?: 0L
        when {
            abPointAMs < 0L -> {
                abPointAMs = pos
                abPointBMs = -1L
                showCenterOsd("Loop A Set", MediaScanner.formatDuration(pos))
            }
            abPointBMs < 0L -> {
                if (pos > abPointAMs + 500L) {
                    abPointBMs = pos
                    showCenterOsd("A-B Loop Active", "${MediaScanner.formatDuration(abPointAMs)} – ${MediaScanner.formatDuration(abPointBMs)}")
                } else {
                    Toast.makeText(this, "Point B must be after Point A", Toast.LENGTH_SHORT).show()
                }
            }
            else -> {
                abPointAMs = -1L
                abPointBMs = -1L
                showCenterOsd("A-B Cleared", "")
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupGestures() {
        gestureHelper = GestureOverlayHelper(
            this,
            b.gestureLayer,
            object : GestureOverlayHelper.Listener {
                override fun isLocked(): Boolean = isLocked
                override fun areGesturesEnabled(): Boolean = prefs.gesturesEnabled
                override fun isZoomed(): Boolean = currentZoom > 1.05f
                override fun isScreenMoveEnabled(): Boolean = prefs.screenMoveEnabled

                override fun onSingleTap() {
                    if (b.filterStudioSheet.visibility == View.VISIBLE) {
                        b.filterStudioSheet.visibility = View.GONE
                        return
                    }
                    if (b.playerToolsSheet.visibility == View.VISIBLE) {
                        b.playerToolsSheet.visibility = View.GONE
                        return
                    }
                    if (isLocked) {
                        b.btnUnlockCorner.visibility =
                            if (b.btnUnlockCorner.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    } else {
                        setControlsVisible(!isControlsVisible)
                    }
                }

                override fun onDoubleTapLeft() {
                    skip(-1)
                }

                override fun isSkipping(): Boolean = SystemClock.uptimeMillis() < skipChainEnd

                override fun onDoubleTapRight() {
                    skip(1)
                }

                override fun onDoubleTapCenter() {
                    val p = exoPlayer ?: return
                    if (showsPlaying(p)) {
                        p.pause()
                        showCenterOsd("Paused", "")
                    } else {
                        p.play()
                        showCenterOsd("Playing", "")
                    }
                }

                override fun onLongPressSpeed(active: Boolean) {
                    val p = exoPlayer ?: return
                    if (active) {
                        p.playbackParameters = PlaybackParameters(2.0f)
                        b.pill2xSpeed.visibility = View.VISIBLE
                    } else {
                        p.playbackParameters = PlaybackParameters(normalSpeed)
                        b.pill2xSpeed.visibility = View.GONE
                    }
                }

                override fun onBrightnessStart(): Float {
                    if (windowBrightness < 0f) {
                        val lp = window.attributes.screenBrightness
                        windowBrightness = if (lp in 0f..1f) {
                            lp
                        } else {
                            runCatching {
                                android.provider.Settings.System.getInt(
                                    contentResolver,
                                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                                    128
                                ) / 255f
                            }.getOrDefault(0.5f).coerceIn(0.05f, 1.0f)
                        }
                    }
                    return windowBrightness
                }

                override fun onBrightnessDelta(startValue: Float, deltaFraction: Float) {
                    val next = (startValue + deltaFraction).coerceIn(0.01f, 1.0f)
                    windowBrightness = next
                    prefs.lastPlayerBrightness = next
                    val lp = window.attributes
                    lp.screenBrightness = next
                    window.attributes = lp
                    showVerticalOsd(R.drawable.ic_brightness, "${(next * 100).roundToInt()}%", (next * 100).roundToInt())
                }

                override fun onVolumeStart(): Float {
                    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                }

                override fun onVolumeDelta(startValue: Float, deltaFraction: Float) {
                    val sysFrac = (startValue + deltaFraction * 0.8f).coerceIn(0f, 1f)
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (sysFrac * maxVol).roundToInt(), 0)
                    PlayerHolder.setLoudnessBoostPercent(0)
                    val pct = (sysFrac * 100).roundToInt()
                    prefs.lastPlayerVolumePct = pct
                    showVerticalOsd(R.drawable.ic_volume, "$pct%", pct)
                }

                override fun onSeekStart() {
                    seekBasePosMs = exoPlayer?.currentPosition ?: 0L
                    scrubStartPosMs = seekBasePosMs
                    isUserSeeking = true
                    if (scrubRetrieverUri != videoUriString) {
                        scrubPreviewThumb?.setImageDrawable(null)
                        lastScrubDecodeMs = -10_000L
                    }
                }

                override fun onSeekDelta(deltaMs: Long) {
                    val dur = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
                    val target = (seekBasePosMs + deltaMs).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
                    val permille = if (dur > 0L) ((target * 1000L) / dur).toInt().coerceIn(0, 1000) else null
                    if (permille != null) {
                        b.seekBar.progress = permille
                        b.tvCurrentTime.text = MediaScanner.formatDuration(target)
                        b.osdCenterCard.visibility = View.GONE
                        updateScrubPreview(target, permille, centered = true)
                    } else {
                        val sign = if (deltaMs >= 0) "+" else "-"
                        val deltaStr = "$sign${MediaScanner.formatDuration(kotlin.math.abs(deltaMs))}"
                        showCenterOsd(MediaScanner.formatDuration(target), deltaStr, null)
                    }
                }

                override fun onSeekCommit(deltaMs: Long) {
                    isUserSeeking = false
                    pendingScrubDecodeMs = -1L
                    scrubPreviewCard?.visibility = View.GONE
                    val p = exoPlayer ?: return
                    val dur = p.duration.coerceAtLeast(0L)
                    val target = (seekBasePosMs + deltaMs).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
                    jumpTo(target)
                }

                override fun onPinchZoom(scaleFactor: Float) {
                    currentZoom = (currentZoom * scaleFactor).coerceIn(0.5f, 4.0f)
                    prefs.savedVideoZoom = currentZoom
                    applyAspectAndZoom()
                    showCenterOsd("Zoom ${(currentZoom * 100).roundToInt()}%", currentAspect.label)
                }

                override fun onZoomPan(dxNorm: Float, dyNorm: Float) {
                    if (prefs.screenMoveEnabled && currentZoom > 1.02f) {
                        panX = (panX + dxNorm).coerceIn(-1.2f, 1.2f)
                        panY = (panY + dyNorm).coerceIn(-1.2f, 1.2f)
                        applyAspectAndZoom()
                    }
                }

                override fun onGestureEnded() {
                    handler.removeCallbacks(hideOsdRunnable)
                    handler.postDelayed(hideOsdRunnable, 650L)
                }
            }
        )

        b.gestureLayer.setOnTouchListener { _, event ->
            gestureHelper.onTouchEvent(event)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFilterStudio() {
        b.btnCloseFilters.setOnClickListener { b.filterStudioSheet.visibility = View.GONE }

        b.btnResetFilters.setOnClickListener {
            currentFilter = VideoFilterConfig()
            b.glSurfaceView.setFilterConfig(currentFilter)
            syncRenderSurfaceMode()
            rebuildFilterSliders()
        }

        b.btnSaveDefaultFilter.setOnClickListener {
            prefs.defaultFilterConfig = currentFilter
            Toast.makeText(this, "Filter preset saved as default for all videos", Toast.LENGTH_SHORT).show()
        }

        b.btnCompareOriginal.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> b.glSurfaceView.setBypassFilter(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> b.glSurfaceView.setBypassFilter(false)
            }
            true
        }

        rebuildPresetChips()
        rebuildFilterSliders()
    }

    private fun toggleFilterStudio() {
        val show = b.filterStudioSheet.visibility != View.VISIBLE
        b.filterStudioSheet.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            b.playerToolsSheet.visibility = View.GONE
            b.playerSelectorSheet.visibility = View.GONE
            setControlsVisible(false)
            rebuildFilterSliders()
        }
    }

    private fun updateFilter(newConfig: VideoFilterConfig) {
        val wasGl = useGlShader
        currentFilter = newConfig
        b.glSurfaceView.setFilterConfig(currentFilter)
        val needGl = !currentFilter.isDefault()
        if (wasGl != needGl) {
            syncRenderSurfaceMode()
        }
    }

    private fun rebuildPresetChips() {
        b.filterPresetsRow.removeAllViews()
        val d = resources.displayMetrics.density
        VideoFilterPreset.entries.forEach { preset ->
            val selected = currentFilter == preset.config
            val chip = TextView(this).apply {
                text = preset.label
                textSize = 11.5f
                setTextColor(if (selected) Color.WHITE else palette.textPrimary)
                gravity = Gravity.CENTER
                setPadding((11 * d).toInt(), (5 * d).toInt(), (11 * d).toInt(), (5 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (30 * d).toInt()
                ).apply { marginEnd = (6 * d).toInt() }
                val lgOn = prefs.playerLiquidGlassActive
                val lgAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
                val lgBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
                if (selected) {
                    ThemeEngine.applyPillSurface(this, palette.primary, palette.primary, 999f, palette.primary)
                } else if (lgOn) {
                    val strokeA = (lgBorder * 195f).toInt().coerceIn(0, 225)
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(Color.WHITE, (24 + (10 * lgAmt.coerceAtMost(1.5f))).toInt().coerceIn(14, 48)),
                            ColorUtils.setAlphaComponent(Color.WHITE, 4),
                            ColorUtils.setAlphaComponent(Color.WHITE, (10 + (6 * lgAmt.coerceAtMost(1.5f))).toInt().coerceIn(6, 24))
                        )
                    ).apply {
                        cornerRadius = 999f * d
                        setStroke(if (strokeA > 0) (1f * d).toInt().coerceAtLeast(1) else 0, ColorUtils.setAlphaComponent(Color.WHITE, strokeA))
                    }
                    ThemeEngine.attachSpringTouch(this, palette.isFluid)
                } else {
                    ThemeEngine.applyPillSurface(
                        this,
                        ColorUtils.setAlphaComponent(palette.textPrimary, if (palette.isDark) 24 else 14),
                        palette.strokeColor,
                        999f,
                        palette.primary
                    )
                }
                setOnClickListener {
                    updateFilter(preset.config)
                    rebuildPresetChips()
                    rebuildFilterSliders()
                }
            }
            b.filterPresetsRow.addView(chip)
        }
        b.filterPresetsRow.post { updateHudBlurRegions() }
    }

    private fun rebuildFilterSliders() {
        val pageTitles = listOf(
            "Page 1/3 • Tone & Color (Swipe →)",
            "Page 2/3 • Cinema & Balance (← Swipe →)",
            "Page 3/3 • Detail & Optics (← Swipe)"
        )

        val pages: List<List<FilterSliderSpec>> = listOf(
            listOf(
                FilterSliderSpec("Saturation", 0, 200, (currentFilter.saturation * 100).roundToInt(), { "${it}%" }) {
                    updateFilter(currentFilter.copy(saturation = it / 100f))
                },
                FilterSliderSpec("Brightness", -50, 50, (currentFilter.brightness * 100).roundToInt(), { if (it > 0) "+${it}%" else "${it}%" }) {
                    updateFilter(currentFilter.copy(brightness = it / 100f))
                },
                FilterSliderSpec("Contrast", 50, 150, (currentFilter.contrast * 100).roundToInt(), { "${it}%" }) {
                    updateFilter(currentFilter.copy(contrast = it / 100f))
                }
            ),
            listOf(
                FilterSliderSpec("Vibrance", -50, 100, (currentFilter.vibrance * 100).roundToInt(), { if (it > 0) "+${it}%" else "${it}%" }) {
                    updateFilter(currentFilter.copy(vibrance = it / 100f))
                },
                FilterSliderSpec("Warmth", -100, 100, (currentFilter.warmth * 100).roundToInt(), { if (it > 0) "+$it" else "$it" }) {
                    updateFilter(currentFilter.copy(warmth = it / 100f))
                },
                FilterSliderSpec("Tint", -100, 100, (currentFilter.tint * 100).roundToInt(), { if (it > 0) "+$it" else "$it" }) {
                    updateFilter(currentFilter.copy(tint = it / 100f))
                }
            ),
            listOf(
                FilterSliderSpec("Gamma", 50, 180, (currentFilter.gamma * 100).roundToInt(), { String.format(Locale.US, "%.2f", it / 100f) }) {
                    updateFilter(currentFilter.copy(gamma = it / 100f))
                },
                FilterSliderSpec("Sharpness", 0, 100, (currentFilter.sharpness * 100).roundToInt(), { "${it}%" }) {
                    updateFilter(currentFilter.copy(sharpness = it / 100f))
                },
                FilterSliderSpec("Vignette", 0, 100, (currentFilter.vignette * 100).roundToInt(), { "${it}%" }) {
                    updateFilter(currentFilter.copy(vignette = it / 100f))
                }
            )
        )

        val currentPage = b.filterPager.currentItem.coerceIn(0, 2)
        b.filterPager.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = pages.size

            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): androidx.recyclerview.widget.RecyclerView.ViewHolder {
                val container = LinearLayout(parent.context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
                return object : androidx.recyclerview.widget.RecyclerView.ViewHolder(container) {}
            }

            override fun onBindViewHolder(holder: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) {
                val container = holder.itemView as LinearLayout
                container.removeAllViews()
                pages[position].forEach { spec ->
                    addFilterSlider(container, spec.name, spec.minVal, spec.maxVal, spec.initialVal, spec.formatter, spec.onChange)
                }
            }
        }
        b.filterPager.setCurrentItem(currentPage, false)
        b.filterPageIndicator.text = pageTitles[currentPage]
        b.filterPager.registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                b.filterPageIndicator.text = pageTitles.getOrElse(position) { "" }
            }
        })
    }

    private data class FilterSliderSpec(
        val name: String,
        val minVal: Int,
        val maxVal: Int,
        val initialVal: Int,
        val formatter: (Int) -> String,
        val onChange: (Int) -> Unit
    )

    private fun addFilterSlider(
        target: LinearLayout,
        name: String,
        minVal: Int,
        maxVal: Int,
        initialVal: Int,
        formatter: (Int) -> String,
        onChange: (Int) -> Unit
    ) {
        val d = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
        }
        val tvLabel = TextView(this).apply {
            text = name
            textSize = 12f
            setTextColor(palette.textPrimary)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams((82 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val tvValue = TextView(this).apply {
            text = formatter(initialVal)
            textSize = 12f
            gravity = Gravity.END
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (prefs.clearLensEnabled) palette.textPrimary else palette.secondary)
            layoutParams = LinearLayout.LayoutParams((50 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val seek = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (initialVal - minVal).coerceIn(0, max)
            ThemeEngine.styleThemedSeekBar(this, palette, prefs.progressThicknessDp)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = minVal + p
                    tvValue.text = formatter(v)
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        row.addView(tvLabel)
        row.addView(seek)
        row.addView(tvValue)
        target.addView(row)
    }

    private fun applyPlayerTheme() {
        // In Clear Lens every popup is dark glass like the controls. Black writing got lost over the video.
        palette = ThemeEngine.resolvePalette(this, prefs, forceDark = prefs.clearLensEnabled)
        clearLayout.setActive(prefs.clearLensEnabled)
        val glassFill = palette.surfaceGlass
        val stroke = palette.strokeColor
        val d = resources.displayMetrics.density

        val liquidGlass = prefs.playerLiquidGlassActive
        val ribbonColors = if (liquidGlass) {
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 10 else 38),
                ColorUtils.setAlphaComponent(Color.BLACK, if (prefs.clearLensEnabled) 18 else 44)
            )
        } else {
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, 46),
                ColorUtils.setAlphaComponent(Color.BLACK, 52)
            )
        }
        val edgeBlend = prefs.playerBarEdgeBlendPct.coerceIn(0, 100) / 100f
        val barCornerPx = prefs.playerBarCornerRadiusDp.coerceIn(0, 48) * d
        val mH = ((20 * (1f - edgeBlend)) * d).toInt()
        b.playerTopBar.background = buildPlayerBarBackground(d, ribbonColors, edgeBlend, prefs.playerBarBorderAlpha, barCornerPx)
        (b.playerTopBar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.apply {
            val mVTop = lastCinemaOffsetPx + clearLayout.edgeInset(true) + (prefs.playerTopBarOffsetDp.coerceIn(0, 120) * d).toInt()
            setMargins(mH, mVTop, mH, 0)
            b.playerTopBar.layoutParams = this
        }
        b.playerBottomBar.background = buildPlayerBarBackground(d, ribbonColors, edgeBlend, prefs.playerBarBorderAlpha, barCornerPx)
        (b.playerBottomBar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.apply {
            val mVBot = lastCinemaOffsetPx + clearLayout.edgeInset(false) + (prefs.playerBottomBarOffsetDp.coerceIn(0, 120) * d).toInt()
            setMargins(mH, 0, mH, mVBot)
            b.playerBottomBar.layoutParams = this
        }

        val iconPillFill = ColorUtils.setAlphaComponent(Color.WHITE, 38)
        val iconGlassStroke = ColorUtils.setAlphaComponent(Color.WHITE, 55)
        listOf(b.btnFloatRotate, b.btnFloatColor, b.btnUnlockCorner).forEach { pillBtn ->
            pillBtn.backgroundTintList = null
            pillBtn.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 999f * d
                setColor(iconPillFill)
                setStroke(1, iconGlassStroke)
            }
            pillBtn.elevation = 0f
        }

        val transportButtons = setOf(b.btnPrevVideo, b.btnRew10, b.btnFwd10, b.btnNextVideo)
        val lgAmtBtn = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
        val lgBorderBtn = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
        val lgStrokeABtn = if (liquidGlass) (lgBorderBtn * 195f).toInt().coerceIn(0, 225) else 64
        val lgStrokeWBtn = if (lgStrokeABtn > 0) (1f * d).toInt().coerceAtLeast(1) else 0
        listOf(
            b.btnBack, b.btnPipWindow, b.btnAudio, b.btnPip,
            b.btnPrevVideo, b.btnRew10, b.btnFwd10, b.btnNextVideo, b.btnFilters, b.btnSubtitles
        ).forEach {
            val isTransport = it in transportButtons
            it.backgroundTintList = null
            it.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                if (liquidGlass) {
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, if (isTransport) 34 else 28),
                        ColorUtils.setAlphaComponent(Color.WHITE, 4),
                        ColorUtils.setAlphaComponent(Color.WHITE, if (isTransport) 16 else 12)
                    )
                } else {
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, 48),
                        ColorUtils.setAlphaComponent(Color.WHITE, 14)
                    )
                }
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(lgStrokeWBtn, ColorUtils.setAlphaComponent(Color.WHITE, lgStrokeABtn))
            }
            if (liquidGlass && it in transportButtons) {
                val sz = (50 * d).toInt()
                it.layoutParams = it.layoutParams.apply {
                    width = sz
                    height = sz
                }
            }
            if (prefs.playerIconPack == 0) it.setColorFilter(Color.WHITE) else it.clearColorFilter()
            it.scaleX = 1.0f
            it.scaleY = 1.0f
            it.elevation = 0f
        }
        applyPlayerIconPack()

        if (liquidGlass) {
            val lgAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
            val lgBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
            val lgStrokeA = (lgBorder * 190f).toInt().coerceIn(0, 220)
            val lgStrokeW = if (lgStrokeA > 0) (1f * d).toInt().coerceAtLeast(1) else 0
            val lgTopA = (32 + (22 * lgAmt)).toInt().coerceIn(20, 96)
            val lgBotA = (44 + (14 * lgAmt.coerceAtMost(1.5f))).toInt().coerceIn(32, 92)
            b.osdVerticalCard.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, lgTopA),
                    ColorUtils.setAlphaComponent(Color.BLACK, lgBotA)
                )
            ).apply {
                cornerRadius = 999f * d
                setStroke(lgStrokeW, ColorUtils.setAlphaComponent(Color.WHITE, lgStrokeA))
            }
            b.osdCenterCard.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, lgTopA),
                    ColorUtils.setAlphaComponent(Color.parseColor("#181C24"), (72 + (18 * lgAmt.coerceAtMost(1.5f))).toInt().coerceIn(58, 128))
                )
            ).apply {
                cornerRadius = 999f * d
                setStroke(lgStrokeW, ColorUtils.setAlphaComponent(Color.WHITE, lgStrokeA))
            }
            b.osdCenterCard.setPadding((22 * d).toInt(), (10 * d).toInt(), (22 * d).toInt(), (10 * d).toInt())
            b.osdCenterCard.elevation = 6f * d
            b.osdVerticalLabel.setTextColor(Color.WHITE)
            b.osdVerticalIcon.setColorFilter(Color.WHITE)
            val osdIconSize = (34 * d).toInt()
            val osdIconPad = (7 * d).toInt()
            b.osdVerticalIcon.layoutParams = b.osdVerticalIcon.layoutParams.apply {
                width = osdIconSize
                height = osdIconSize
            }
            b.osdVerticalIcon.setPadding(osdIconPad, osdIconPad, osdIconPad, osdIconPad)
            b.osdVerticalIcon.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, (38 + (24 * lgAmt)).toInt().coerceIn(24, 110)),
                    ColorUtils.setAlphaComponent(Color.WHITE, (16 + (10 * lgAmt)).toInt().coerceIn(10, 48))
                )
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(lgStrokeW, ColorUtils.setAlphaComponent(Color.WHITE, lgStrokeA))
            }
            b.osdVerticalIcon.elevation = 3f * d
            b.osdCenterTitle.setTextColor(Color.WHITE)
            b.osdCenterSubtitle.setTextColor(ColorUtils.setAlphaComponent(Color.WHITE, 210))
        } else {
            b.osdVerticalCard.background = ThemeEngine.frostedGradientDrawable(this, palette, 999f, elevated = true, opacityPct = prefs.popupMenuOpacity)
            b.osdCenterCard.background = ThemeEngine.frostedGradientDrawable(this, palette, 20f, elevated = true, opacityPct = prefs.popupMenuOpacity)
            b.osdVerticalLabel.setTextColor(palette.textPrimary)
            b.osdVerticalIcon.setColorFilter(palette.textPrimary)
            b.osdCenterTitle.setTextColor(palette.textPrimary)
            b.osdCenterSubtitle.setTextColor(palette.textSecondary)
        }

        b.pill2xSpeed.backgroundTintList = null
        b.pill2xSpeed.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 999f * d
            setColor(palette.primary)
            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 75))
        }
        b.btnPlayPause.backgroundTintList = null
        val outerHalo = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 28 else 36))
            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 82))
        }
        val accentLight = ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.20f)
        val accentDark = ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.15f)
        val innerCore = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(accentLight, palette.primary, accentDark)
        ).apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 60))
        }
        if (liquidGlass) {
            val haloSize = (86 * d).toInt()
            val pad = (27 * d).toInt()
            b.btnPlayPause.layoutParams = b.btnPlayPause.layoutParams.apply {
                width = haloSize
                height = haloSize
            }
            b.btnPlayPause.setPadding(pad, pad, pad, pad)
        } else {
            val defSize = (68 * d).toInt()
            val pad = (18 * d).toInt()
            b.btnPlayPause.layoutParams = b.btnPlayPause.layoutParams.apply {
                width = defSize
                height = defSize
            }
            b.btnPlayPause.setPadding(pad, pad, pad, pad)
        }
        val haloInset = if (liquidGlass) (11 * d).toInt() else (12 * d).toInt()
        val isColoredPack = iconPackFor("play_pause") in 2..3
        b.btnPlayPause.background = if (isColoredPack) {
            android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 46 else 38),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 20 else 16)
                )
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 88 else 72))
            }
        } else {
            android.graphics.drawable.LayerDrawable(arrayOf(outerHalo, innerCore)).apply {
                setLayerInset(1, haloInset, haloInset, haloInset, haloInset)
            }
        }
        if (iconPackFor("play_pause") == 0 && prefs.getPlayerCustomIconUri("play_pause") == null) b.btnPlayPause.setColorFilter(Color.WHITE)
        else b.btnPlayPause.clearColorFilter()
        b.btnPlayPause.elevation = if (isColoredPack) 0f else 2f * d

        applyDecoderButtonStyle()
        b.btnPlayerTools.backgroundTintList = null
        val toolsGlassAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
        val toolsGlassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
        val toolsStrokeA = if (liquidGlass) (toolsGlassBorder * 190f).toInt().coerceIn(0, 220) else 64
        b.btnPlayerTools.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 14 else if (liquidGlass) (34 + (24 * toolsGlassAmt)).toInt().coerceIn(22, 96) else 42),
                ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 4 else if (liquidGlass) (14 + (10 * toolsGlassAmt)).toInt().coerceIn(8, 44) else 18)
            )
        ).apply {
            cornerRadius = 999f * d
            setStroke(if (toolsStrokeA > 0) (1f * d).toInt().coerceAtLeast(1) else 0, ColorUtils.setAlphaComponent(Color.WHITE, toolsStrokeA))
        }
        b.btnPlayerTools.setTextColor(Color.WHITE)
        b.btnPlayerTools.elevation = 0f

        val popupBgColorTop = ColorUtils.setAlphaComponent(
            if (palette.isDark) Color.parseColor("#181818") else Color.parseColor("#FFFFFF"),
            if (liquidGlass) {
                if (palette.isDark) 188 else 204
            } else {
                if (palette.isDark) 208 else 234
            }
        )
        val glassBorderPct = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
        val popupBgColorBot = ColorUtils.setAlphaComponent(
            if (palette.isDark) Color.parseColor("#101010") else Color.parseColor("#F5F5F5"),
            if (liquidGlass) {
                if (palette.isDark) 96 else 124
            } else {
                if (palette.isDark) 190 else 220
            }
        )
        val popupRimAlpha = if (liquidGlass) (glassBorderPct * 165f).toInt().coerceIn(0, 200) else (if (palette.isDark) 58 else 110)
        val popupRim = ColorUtils.setAlphaComponent(Color.WHITE, popupRimAlpha)
        val popupStrokeW = if (popupRimAlpha > 0) (1f * d).toInt().coerceAtLeast(1) else 0
        listOf(b.playerToolsSheet, b.filterStudioSheet, b.playerSelectorSheet).forEach { sheet ->
            sheet.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    if (liquidGlass) ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 16 else if (palette.isDark) 34 else 118) else popupBgColorTop,
                    popupBgColorBot
                )
            ).apply {
                cornerRadius = 24f * d
                setStroke(popupStrokeW, popupRim)
            }
            sheet.clipToOutline = true
            sheet.elevation = 6f * d
        }
        val uiAlpha = if (liquidGlass) 1f else (prefs.playerUiOpacity / 100f).coerceIn(0.1f, 1f)
        b.playerTopBar.alpha = uiAlpha
        b.playerBottomBar.alpha = uiAlpha

        ThemeEngine.applyPillSurface(b.btnCompareOriginal, ColorUtils.setAlphaComponent(palette.primary, 225), Color.WHITE, 999f)
        ThemeEngine.applyPillSurface(
            b.btnResetFilters,
            ColorUtils.setAlphaComponent(palette.textPrimary, if (palette.isDark) 28 else 18),
            stroke,
            999f
        )
        b.btnResetFilters.setTextColor(palette.textPrimary)
        b.btnSaveDefaultFilter.setBackgroundColor(palette.primary)
        b.btnSaveDefaultFilter.setTextColor(Color.WHITE)

        listOf(b.tvVideoTitle, b.tvCurrentTime, b.tvTotalTime).forEach { tv ->
            tv.setTextColor(Color.WHITE)
            tv.setShadowLayer(6f, 0f, 1f, Color.argb(140, 0, 0, 0))
        }
        listOf(b.tvSelectorTitle, b.tvToolsTitle, b.tvFilterTitle).forEach { tv ->
            tv.setTextColor(palette.textPrimary)
            tv.setShadowLayer(0f, 0f, 0f, 0)
        }
        b.filterPageIndicator.setTextColor(palette.textSecondary)
        b.filterPageIndicator.setShadowLayer(0f, 0f, 0f, 0)
        b.btnCloseSelector.setColorFilter(palette.textPrimary)
        b.btnCloseTools.setColorFilter(palette.textPrimary)
        b.btnCloseFilters.setColorFilter(palette.textPrimary)

        val unifiedBarW = (prefs.playerSeekWidthPct.coerceIn(50, 100) / 100f)
        val unifiedBarH = (prefs.playerBottomBarHeightDp.coerceIn(40, 120) * d).toInt()
        b.playerTopBar.layoutParams = (b.playerTopBar.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams).apply {
            matchConstraintDefaultWidth = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.MATCH_CONSTRAINT_PERCENT
            matchConstraintPercentWidth = unifiedBarW
            height = unifiedBarH
            topMargin = lastCinemaOffsetPx + clearLayout.edgeInset(true) + (prefs.playerTopBarOffsetDp.coerceIn(0, 120) * d).toInt()
        }
        b.playerBottomBar.layoutParams = (b.playerBottomBar.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams).apply {
            matchConstraintDefaultWidth = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.MATCH_CONSTRAINT_PERCENT
            matchConstraintPercentWidth = unifiedBarW
            height = unifiedBarH
            bottomMargin = lastCinemaOffsetPx + clearLayout.edgeInset(false) + (prefs.playerBottomBarOffsetDp.coerceIn(0, 120) * d).toInt()
        }
        val titleIconSz = (prefs.playerTitleIconSizeDp.coerceIn(28, 72) * d).toInt()
        b.playerTopBar.clipChildren = false
        b.playerTopBar.clipToPadding = false
        b.centerControls.clipChildren = false
        b.centerControls.clipToPadding = false
        listOf(b.btnBack, b.btnPipWindow, b.btnAudio, b.btnPip, b.btnFilters, b.btnSubtitles).forEach { ic ->
            ic.layoutParams = ic.layoutParams.apply {
                width = titleIconSz
                height = titleIconSz
            }
        }
        b.btnDecoder.layoutParams = b.btnDecoder.layoutParams.apply {
            width = titleIconSz
            height = titleIconSz
        }
        applyDecoderButtonStyle()
        val topBarTapDetector = android.view.GestureDetector(
            this,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                    prefs.playerTitleBarIconsHidden = !prefs.playerTitleBarIconsHidden
                    b.playerTopBar.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    applyTitleBarIconsVisibility()
                    scheduleHideControls()
                    return true
                }
            }
        )
        b.playerTopBar.setOnTouchListener { _, ev ->
            topBarTapDetector.onTouchEvent(ev)
            false
        }
        b.playerTopBar.setOnLongClickListener {
            showBarCustomizeDialog(isTopBar = true)
            true
        }
        b.playerBottomBar.setOnLongClickListener {
            showBarCustomizeDialog(isTopBar = false)
            true
        }
        val playSz = playButtonPx()
        b.btnPlayPause.layoutParams = b.btnPlayPause.layoutParams.apply { width = playSz; height = playSz }
        listOf(b.btnPrevVideo, b.btnRew10, b.btnFwd10, b.btnNextVideo).forEach { tb ->
            tb.layoutParams = tb.layoutParams.apply { width = sideButtonPx(tb); height = width }
        }
        applyPlayerIconPadding()
        applySwapSkipSeek()
        clearLayout.style { buildPlayerBarBackground(d, ribbonColors, edgeBlend, prefs.playerBarBorderAlpha, barCornerPx) }
        clearLayout.spaceCenterButtons()
        b.playerTopBar.requestLayout()
        b.playerBottomBar.requestLayout()
        b.centerControls.requestLayout()
        b.controlsOverlay.post { updateHudBlurRegions() }

        val thicknessDp = prefs.progressThicknessDp
        val trackInactive = ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 72 else 68)
        applySeekBarStyle()
        b.osdVerticalProgress.progressDrawable = ThemeEngine.createProgressDrawable(
            d,
            thicknessDp,
            palette.primary,
            trackInactive
        )
        b.osdCenterProgress.progressDrawable = ThemeEngine.createProgressDrawable(
            d,
            thicknessDp,
            palette.primary,
            trackInactive
        )
        ThemeEngine.applyFontRecursively(b.playerRoot, prefs.appFontStyle)

        if (b.playerRoot.tag != "blur_hooked") {
            b.playerRoot.tag = "blur_hooked"
            var lastPopupOpen = false
            b.playerRoot.viewTreeObserver.addOnGlobalLayoutListener {
                val popupOpen = b.filterStudioSheet.visibility == View.VISIBLE ||
                    b.playerToolsSheet.visibility == View.VISIBLE ||
                    b.playerSelectorSheet.visibility == View.VISIBLE
                if (popupOpen != lastPopupOpen) {
                    lastPopupOpen = popupOpen
                    val targetAlpha = if (popupOpen) 0.22f else (if (prefs.playerLiquidGlassActive) 1f else (prefs.playerUiOpacity / 100f).coerceIn(0.1f, 1f))
                    b.playerTopBar.alpha = targetAlpha
                    b.playerBottomBar.alpha = targetAlpha
                    b.glSurfaceView.setPopupBlur(0f)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        b.directSurfaceView.setRenderEffect(null)
                        b.aspectFrame.setRenderEffect(null)
                        b.subtitleView.setRenderEffect(null)
                    }
                }
                updateHudBlurRegions()
            }
        }
        b.controlsOverlay.post { updateHudBlurRegions() }
    }

    private fun buildPlayerBarBackground(
        d: Float,
        ribbonColors: IntArray,
        edgeBlend: Float,
        borderAlpha: Int,
        barCornerPx: Float
    ): android.graphics.drawable.Drawable {
        val blend = edgeBlend.coerceIn(0f, 1f)
        val effCorner = barCornerPx * (1f - blend * 0.85f)
        val effBorderAlpha = if (blend >= 0.90f) 0 else (borderAlpha.coerceIn(0, 200) * (1f - blend) * (1f - blend)).toInt()
        val strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, effBorderAlpha)
        val strokeW = if (effBorderAlpha > 0) (1f * d).toInt().coerceAtLeast(1) else 0
        if (blend <= 0.01f) {
            return android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                ribbonColors
            ).apply {
                cornerRadius = effCorner
                setStroke(strokeW, strokeColor)
            }
        }
        val blendedFill = ColorUtils.blendARGB(ribbonColors[0], ribbonColors[1], 0.55f)
        val baseAlpha = ((Color.alpha(ribbonColors[0]) + Color.alpha(ribbonColors[1])) * 0.5f).toInt().coerceIn(24, 160)
        val edgeAlpha = (baseAlpha * (1f - blend)).toInt().coerceIn(0, 255)
        val midAlpha = (baseAlpha * (1f - blend * 0.15f)).toInt().coerceIn(0, 255)
        val edgeCol = ColorUtils.setAlphaComponent(blendedFill, edgeAlpha)
        val midCol = ColorUtils.setAlphaComponent(blendedFill, midAlpha)
        val horizontalFade = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(edgeCol, midCol, midCol, edgeCol)
        ).apply {
            cornerRadius = effCorner
            setStroke(strokeW, strokeColor)
        }
        val sheenScale = (1f - blend * 0.72f).coerceIn(0f, 1f)
        val verticalSheen = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(ribbonColors[0], (Color.alpha(ribbonColors[0]) * sheenScale).toInt()),
                ColorUtils.setAlphaComponent(ribbonColors[1], (Color.alpha(ribbonColors[1]) * sheenScale).toInt())
            )
        ).apply {
            cornerRadius = effCorner
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(horizontalFade, verticalSheen))
    }

    private fun updateHudBlurRegions() {
        val openSheet = when {
            b.filterStudioSheet.visibility == View.VISIBLE -> b.filterStudioSheet
            b.playerToolsSheet.visibility == View.VISIBLE -> b.playerToolsSheet
            b.playerSelectorSheet.visibility == View.VISIBLE -> b.playerSelectorSheet
            else -> null
        }
        val osdVisible = b.osdVerticalCard.visibility == View.VISIBLE || b.osdCenterCard.visibility == View.VISIBLE
        val blurActive = prefs.playerLiquidGlassActive || prefs.playerBarBlurPct > 0 || prefs.popupMenuBlur > 0
        if (!blurActive || (!isControlsVisible && !seekBarOnly && !osdVisible && openSheet == null) || b.glSurfaceView.visibility != View.VISIBLE) {
            b.glSurfaceView.setHudBlurRegions(FloatArray(0), FloatArray(0), 0, 0f)
            return
        }
        val d = resources.displayMetrics.density
        val glLoc = IntArray(2)
        val vLoc = IntArray(2)
        b.glSurfaceView.getLocationInWindow(glLoc)
        val targets = mutableListOf<Pair<View, Float>>()
        if (openSheet != null) {
            targets.add(openSheet to 24f * d)
            if (prefs.playerLiquidGlassActive) {
                when (openSheet) {
                    b.playerToolsSheet -> {
                        for (i in 0 until b.toolsGrid.childCount) {
                            val child = b.toolsGrid.getChildAt(i)
                            if (child.visibility == View.VISIBLE && child.width > 0 && child.height > 0) {
                                targets.add(child to minOf(child.width, child.height) * 0.5f)
                            }
                        }
                    }
                    b.filterStudioSheet -> {
                        for (i in 0 until b.filterPresetsRow.childCount) {
                            val child = b.filterPresetsRow.getChildAt(i)
                            if (child.visibility == View.VISIBLE && child.width > 0 && child.height > 0) {
                                targets.add(child to minOf(child.width, child.height) * 0.5f)
                            }
                        }
                    }
                }
            }
        } else if (isControlsVisible || seekBarOnly) {
            val edgeBlend = prefs.playerBarEdgeBlendPct.coerceIn(0, 100) / 100f
            if (clearLayout.active) {
                val corner = prefs.playerBarCornerRadiusDp.coerceIn(0, 48) * d
                clearLayout.glassPieces().forEach { v ->
                    val round = minOf(v.width, v.height) * 0.5f
                    targets.add(v to if (v === b.btnBack || v === b.btnPlayerTools) round else minOf(corner, round))
                }
            } else if (edgeBlend < 0.80f) {
                val barCornerPx = prefs.playerBarCornerRadiusDp.coerceIn(0, 48) * d * (1f - edgeBlend * 0.85f)
                listOf(b.playerTopBar, b.playerBottomBar).forEach { v ->
                    targets.add(v to minOf(barCornerPx, minOf(v.width, v.height) * 0.5f))
                }
            }
            val center = listOf(b.btnPrevVideo, b.btnRew10, b.btnPlayPause, b.btnFwd10, b.btnNextVideo)
            val titleIcons = when {
                !prefs.playerTitleIconCircles -> emptyList()
                clearLayout.active -> clearLayout.actionIcons()
                else -> listOf(b.btnBack, b.btnDecoder, b.btnPipWindow, b.btnFilters, b.btnAudio, b.btnSubtitles, b.btnPip)
            }
            val tools = if (clearLayout.active) emptyList() else listOf(b.btnPlayerTools)
            (center + titleIcons + tools).forEach { v -> targets.add(v to minOf(v.width, v.height) * 0.5f) }
            if (seekBarOnly) targets.retainAll { (v, _) -> v === b.playerBottomBar || v.parent === b.playerBottomBar }
        }
        if (b.osdVerticalCard.visibility == View.VISIBLE) {
            targets.add(b.osdVerticalCard to minOf(b.osdVerticalCard.width, b.osdVerticalCard.height) * 0.5f)
        }
        if (b.osdCenterCard.visibility == View.VISIBLE) {
            targets.add(b.osdCenterCard to minOf(b.osdCenterCard.width, b.osdCenterCard.height) * 0.5f)
        }
        val regions = FloatArray(24 * 4)
        val radii = FloatArray(24)
        var count = 0
        for ((v, radiusPx) in targets) {
            if (v.visibility == View.VISIBLE && v.width > 0 && v.height > 0 && count < 24) {
                v.getLocationInWindow(vLoc)
                val left = (vLoc[0] - glLoc[0]).toFloat()
                val top = (vLoc[1] - glLoc[1]).toFloat()
                val right = left + v.width.toFloat()
                val bottom = top + v.height.toFloat()
                val base = count * 4
                regions[base] = left
                regions[base + 1] = top
                regions[base + 2] = right
                regions[base + 3] = bottom
                radii[count] = radiusPx
                count++
            }
        }
        val barBlur = ((prefs.playerBarBlurPct.coerceIn(0, 200) / 100f) * 1.65f).coerceIn(0f, 3.3f)
        val blurStrength = if (openSheet != null) {
            maxOf(barBlur, (prefs.popupMenuBlur.coerceIn(25, 100) / 42f)).coerceIn(1.65f, 3.3f)
        } else {
            barBlur
        }
        val glassIntensity = if (prefs.playerLiquidGlassActive) {
            (prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f)
        } else {
            0f
        }
        val glassBorder = if (prefs.playerLiquidGlassActive) {
            (prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f)
        } else {
            0f
        }
        val clearLens = prefs.clearLensEnabled
        b.glSurfaceView.setClearLens(clearLens, d, if (openSheet != null) 1f else 0f)
        b.glSurfaceView.setHudBlurRegions(
            regions, radii, count,
            // Clear Lens reads scene brightness from the blur buffer, so keep it available at any bar blur.
            if (clearLens) blurStrength.coerceAtLeast(0.7f) else blurStrength,
            glassIntensity, glassBorder
        )
    }

    private fun apply60FpsMode(enabled: Boolean) {
        exoPlayer?.setVideoChangeFrameRateStrategy(
            if (enabled) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
        )
        updateSmooth60()
        updateDisplayRate()
    }

    private var smooth60Running = false
    private var phoneIsHot = false
    private val phoneHeat by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            PhoneHeat(this) { hot ->
                PlaybackLogger.log(this, "phoneHeat hot=$hot")
                phoneIsHot = hot
                updateSmooth60()
            }
        } else null
    }

    /** 60 FPS mode draws all the time, so it only runs while a video plays and the phone is not hot. */
    private fun updateSmooth60() {
        val run = prefs.force60FpsEnabled && !phoneIsHot && showsPlaying()
        if (run == smooth60Running) return
        smooth60Running = run
        b.glSurfaceView.setFrameBlendEnabled(run)
        b.glSurfaceView.renderMode = if (run) {
            android.opengl.GLSurfaceView.RENDERMODE_CONTINUOUSLY
        } else {
            android.opengl.GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }

    /** 90 or 120 Hz brings nothing for a video with up to 60 pictures a second, but costs battery. */
    private fun updateDisplayRate() {
        val rate = if (!prefs.force60FpsEnabled && (exoPlayer?.videoFormat?.frameRate ?: 0f) > 62f) 0f else 60f
        val lp = window.attributes
        if (lp.preferredRefreshRate == rate) return
        lp.preferredRefreshRate = rate
        window.attributes = lp
    }

    private fun openSelectorSheet(title: String): LinearLayout {
        b.filterStudioSheet.visibility = View.GONE
        b.playerToolsSheet.visibility = View.GONE
        setControlsVisible(false)
        b.tvSelectorTitle.text = title
        b.selectorContentContainer.removeAllViews()
        b.playerSelectorSheet.visibility = View.VISIBLE
        return b.selectorContentContainer
    }

    private fun makeRadioGroupRow(
        options: List<Pair<String, Boolean>>,
        onSelectIndex: (Int) -> Unit
    ): android.widget.LinearLayout {
        val d = resources.displayMetrics.density
        val list = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
        }
        var selectedIdx = options.indexOfFirst { it.second }.coerceAtLeast(0)
        val rows = mutableListOf<Triple<android.widget.LinearLayout, View, TextView>>()

        fun refreshRowStates() {
            rows.forEachIndexed { i, (row, dot, tv) ->
                val checked = i == selectedIdx
                row.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 14f * d
                    setColor(
                        if (checked) {
                            ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 52 else 28)
                        } else {
                            ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, if (palette.isDark) 18 else 10)
                        }
                    )
                    setStroke(
                        (1.1f * d).toInt().coerceAtLeast(1),
                        if (checked) {
                            palette.primary
                        } else {
                            ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, if (palette.isDark) 40 else 22)
                        }
                    )
                }
                dot.background = if (checked) {
                    val outer = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Color.TRANSPARENT)
                        setStroke((2f * d).toInt().coerceAtLeast(2), palette.primary)
                    }
                    val inner = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(palette.primary)
                    }
                    android.graphics.drawable.LayerDrawable(arrayOf(outer, inner)).apply {
                        val inset = (4 * d).toInt()
                        setLayerInset(1, inset, inset, inset, inset)
                    }
                } else {
                    android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Color.TRANSPARENT)
                        setStroke((1.5f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(palette.textPrimary, 95))
                    }
                }
                tv.setTextColor(if (checked && palette.isDark) Color.WHITE else palette.textPrimary)
            }
        }

        options.forEachIndexed { index, (label, _) ->
            val dot = View(this).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()).apply {
                    marginEnd = (12 * d).toInt()
                }
            }
            val tv = TextView(this).apply {
                text = label
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (6 * d).toInt() }
                addView(dot)
                addView(tv)
                setOnClickListener {
                    selectedIdx = index
                    refreshRowStates()
                    onSelectIndex(index)
                }
            }
            rows.add(Triple(row, dot, tv))
            list.addView(row)
        }
        refreshRowStates()
        return list
    }

    private fun showDecoderDialog() {
        val container = openSelectorSheet("Decoder Mode")
        val modes = DecoderMode.entries
        val rg = makeRadioGroupRow(
            modes.map { "${it.badge} — ${it.title}" to (PlayerHolder.decoderMode == it) }
        ) { idx ->
            val nextMode = modes[idx]
            prefs.decoderMode = nextMode
            exoPlayer?.removeListener(playerListener)
            val newP = PlayerHolder.rebuildPlayer(applicationContext, nextMode)
            exoPlayer = newP
            newP.addListener(playerListener)
            applySubtitleGate(newP)
            syncRenderSurfaceMode()
            b.btnDecoder.text = nextMode.badge
            applyDecoderButtonStyle()
            b.playerSelectorSheet.visibility = View.GONE
            showCenterOsd(nextMode.badge, nextMode.title)
        }
        container.addView(rg)
    }

    private fun showAudioAndEqDialog() {
        val p = exoPlayer ?: return
        val d = resources.displayMetrics.density
        val container = openSelectorSheet("Audio & Equalizer")

        val audioGroups = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        container.addView(TextView(this).apply {
            text = "Audio Track"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, (4 * d).toInt())
        })

        if (audioGroups.isEmpty()) {
            container.addView(makeRadioGroupRow(listOf("Default Audio Track" to true)) {
                b.playerSelectorSheet.visibility = View.GONE
            })
        } else {
            val trackItems = mutableListOf<Triple<String, Boolean, () -> Unit>>()
            audioGroups.forEachIndexed { gIdx, group ->
                for (tIdx in 0 until group.length) {
                    val fmt = group.getTrackFormat(tIdx)
                    val label = formatTrackLabel(fmt, "Track ${gIdx + 1}")
                    val selected = group.isTrackSelected(tIdx)
                    trackItems.add(Triple(label, selected) {
                        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, tIdx))
                            .build()
                        Toast.makeText(this@PlayerActivity, "Audio: $label", Toast.LENGTH_SHORT).show()
                        b.playerSelectorSheet.visibility = View.GONE
                    })
                }
            }
            container.addView(makeRadioGroupRow(trackItems.map { it.first to it.second }) { idx ->
                trackItems[idx].third.invoke()
            })
        }

        container.addView(TextView(this).apply {
            text = "Equalizer Preset"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, (10 * d).toInt(), 0, (6 * d).toInt())
        })

        val eqRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        PlayerHolder.eqPresetNames.forEachIndexed { idx, name ->
            val selected = prefs.eqPresetIndex == idx
            eqRow.addView(TextView(this).apply {
                text = name
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(if (selected) Color.WHITE else palette.textPrimary)
                setPadding((6 * d).toInt(), (7 * d).toInt(), (6 * d).toInt(), (7 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (4 * d).toInt()
                }
                ThemeEngine.applyPillSurface(
                    this,
                    if (selected) palette.primary else ColorUtils.setAlphaComponent(palette.textPrimary, if (palette.isDark) 22 else 12),
                    if (selected) palette.primary else palette.strokeColor,
                    12f,
                    palette.primary
                )
                setOnClickListener {
                    PlayerHolder.applyEqPreset(idx)
                    Toast.makeText(this@PlayerActivity, "EQ: $name", Toast.LENGTH_SHORT).show()
                    b.playerSelectorSheet.visibility = View.GONE
                }
            })
        }
        container.addView(eqRow)

        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curPct = ((audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f) / maxVol).roundToInt().coerceIn(0, 100)
        val volLabel = TextView(this).apply {
            text = "Audio Volume: $curPct%"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        }
        val volSeek = SeekBar(this).apply {
            max = 100
            progress = curPct
            ThemeEngine.styleThemedSeekBar(this, palette)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, prog: Int, fromUser: Boolean) {
                    volLabel.text = "Audio Volume: $prog%"
                    if (fromUser) {
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, ((prog / 100f) * maxVol).roundToInt(), 0)
                        PlayerHolder.setLoudnessBoostPercent(0)
                        prefs.lastPlayerVolumePct = prog
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        container.addView(volLabel)
        container.addView(volSeek)
    }

    private fun formatTrackLabel(fmt: androidx.media3.common.Format, fallback: String): String {
        val rawLang = fmt.language?.trim()?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
        val langName = rawLang?.let { code ->
            val fromTag = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
            fromTag ?: Locale(code).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
                ?: code.uppercase(Locale.US)
        }
        val cleanLabel = fmt.label?.trim()?.takeIf { it.isNotEmpty() }
        val chInfo = if (fmt.channelCount > 0) when (fmt.channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> "${fmt.channelCount}ch"
        } else null
        return when {
            langName != null && cleanLabel != null && !cleanLabel.contains(langName, ignoreCase = true) -> "$langName • $cleanLabel"
            langName != null && chInfo != null && cleanLabel == null -> "$langName • $chInfo"
            langName != null -> langName
            cleanLabel != null && chInfo != null && !cleanLabel.contains(chInfo, ignoreCase = true) -> "$cleanLabel • $chInfo"
            cleanLabel != null -> cleanLabel
            chInfo != null -> "$fallback • $chInfo"
            else -> fallback
        }
    }

    private fun showSubtitleDialog() {
        val p = exoPlayer ?: return
        val d = resources.displayMetrics.density
        val container = openSelectorSheet("Subtitles")

        val textGroups = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        val noneSelected = !subtitlesEnabledByUser ||
            textGroups.none { g -> (0 until g.length).any { g.isTrackSelected(it) } }

        val subOptions = mutableListOf<Triple<String, Boolean, () -> Unit>>()
        subOptions.add(Triple("Off (Disabled)", noneSelected) {
            subtitlesEnabledByUser = false
            applySubtitleGate(p)
            Toast.makeText(this@PlayerActivity, "Subtitles Off", Toast.LENGTH_SHORT).show()
            b.playerSelectorSheet.visibility = View.GONE
        })

        textGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                val label = formatTrackLabel(fmt, "Subtitle ${gIdx + 1}")
                val selected = subtitlesEnabledByUser && group.isTrackSelected(tIdx)
                subOptions.add(Triple(label, selected) {
                    subtitlesEnabledByUser = true
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, tIdx))
                        .build()
                    Toast.makeText(this@PlayerActivity, "Subtitle: $label", Toast.LENGTH_SHORT).show()
                    b.playerSelectorSheet.visibility = View.GONE
                })
            }
        }

        container.addView(makeRadioGroupRow(subOptions.map { it.first to it.second }) { idx ->
            subOptions[idx].third.invoke()
        })

        val subStyle = prefs.subtitleStyle
        val stylePreview = androidx.media3.ui.SubtitleView(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2A5B8C"), Color.parseColor("#4B3A6E"), Color.parseColor("#8A4B3A"))
            ).apply { cornerRadius = 16f * d }
            clipToOutline = true
            setCues(listOf(androidx.media3.common.text.Cue.Builder().setText("Your subtitles look like this").build()))
        }
        styleSubtitles(stylePreview)
        val sizeLabel = TextView(this).apply {
            text = "Subtitle Size: ${subStyle.fontSizeSp.roundToInt()}sp"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        }
        val sizeSeek = SeekBar(this).apply {
            max = 20
            progress = (subStyle.fontSizeSp.roundToInt() - 12).coerceIn(0, 20)
            ThemeEngine.styleThemedSeekBar(this, palette)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, prog: Int, fromUser: Boolean) {
                    val sp = (12 + prog).toFloat()
                    sizeLabel.text = "Subtitle Size: ${sp.roundToInt()}sp"
                    if (fromUser) {
                        prefs.subtitleStyle = prefs.subtitleStyle.copy(fontSizeSp = sp)
                        applySubtitleStyle()
                        styleSubtitles(stylePreview)
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val delayLabel = TextView(this).apply {
            text = "Subtitle Delay: +${String.format(Locale.US, "%.1f", subtitleDelayMs / 1000f)}s"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        }
        val delaySeek = SeekBar(this).apply {
            max = 50
            progress = (subtitleDelayMs / 100L).toInt().coerceIn(0, 50)
            ThemeEngine.styleThemedSeekBar(this, palette)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, prog: Int, fromUser: Boolean) {
                    subtitleDelayMs = prog * 100L
                    delayLabel.text = "Subtitle Delay: +${String.format(Locale.US, "%.1f", subtitleDelayMs / 1000f)}s"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val btnOpenExternal = TextView(this).apply {
            text = "Open External .SRT / .VTT"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
            ThemeEngine.applyPillSurface(this, palette.primary, palette.primary, 999f)
            setOnClickListener {
                b.playerSelectorSheet.visibility = View.GONE
                externalSubLauncher.launch(arrayOf("*/*"))
            }
        }

        val posLabel = TextView(this).apply {
            text = "Subtitle Position (Up / Down): ${subStyle.bottomPaddingPercent}%"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        }
        val posSeek = SeekBar(this).apply {
            max = 45
            progress = (subStyle.bottomPaddingPercent - 2).coerceIn(0, 45)
            ThemeEngine.styleThemedSeekBar(this, palette)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, prog: Int, fromUser: Boolean) {
                    val pct = (2 + prog).coerceIn(2, 47)
                    posLabel.text = "Subtitle Position (Up / Down): $pct%"
                    if (fromUser) {
                        prefs.subtitleStyle = prefs.subtitleStyle.copy(bottomPaddingPercent = pct)
                        applySubtitleStyle()
                        styleSubtitles(stylePreview)
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }

        val stripRow = ToggleRow(
            this, "Strip Embedded Styles & Position", palette, textSp = 12.5f, textColor = Color.WHITE,
            read = { prefs.stripEmbeddedSubtitles }
        ) { on ->
            prefs.stripEmbeddedSubtitles = on
            applySubtitleStyle()
        }

        container.addView(stylePreview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (112 * d).toInt()
        ).apply { topMargin = (8 * d).toInt() })
        container.addView(sizeLabel)
        container.addView(sizeSeek)
        container.addView(posLabel)
        container.addView(posSeek)
        container.addView(stripRow)
        container.addView(delayLabel)
        container.addView(delaySeek)
        container.addView(btnOpenExternal)
    }

    @Volatile private var lastRawCues: List<androidx.media3.common.text.Cue> = emptyList()

    private fun processCues(cues: List<androidx.media3.common.text.Cue>): List<androidx.media3.common.text.Cue> {
        if (!prefs.stripEmbeddedSubtitles || cues.isEmpty()) return cues
        return cues.map { cue ->
            val rawText = cue.text?.toString()
            if (rawText != null) {
                androidx.media3.common.text.Cue.Builder()
                    .setText(rawText)
                    .setTextAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
                    .setLine(androidx.media3.common.text.Cue.DIMEN_UNSET, androidx.media3.common.text.Cue.TYPE_UNSET)
                    .setLineAnchor(androidx.media3.common.text.Cue.TYPE_UNSET)
                    .setPosition(androidx.media3.common.text.Cue.DIMEN_UNSET)
                    .setPositionAnchor(androidx.media3.common.text.Cue.TYPE_UNSET)
                    .setSize(androidx.media3.common.text.Cue.DIMEN_UNSET)
                    .build()
            } else {
                cue.buildUpon()
                    .setLine(androidx.media3.common.text.Cue.DIMEN_UNSET, androidx.media3.common.text.Cue.TYPE_UNSET)
                    .setLineAnchor(androidx.media3.common.text.Cue.TYPE_UNSET)
                    .build()
            }
        }
    }

    private fun applySubtitleStyle() {
        styleSubtitles(b.subtitleView)
        b.subtitleView.setCues(processCues(lastRawCues))
    }

    private fun styleSubtitles(view: androidx.media3.ui.SubtitleView) {
        val cfg = prefs.subtitleStyle
        val strip = prefs.stripEmbeddedSubtitles
        val bgColor = ColorUtils.setAlphaComponent(Color.BLACK, (cfg.bgAlphaPercent * 255) / 100)
        val style = CaptionStyleCompat(
            cfg.textColorHex,
            bgColor,
            Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
            Color.BLACK,
            if (cfg.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        )
        view.setApplyEmbeddedStyles(!strip)
        view.setApplyEmbeddedFontSizes(!strip)
        view.setStyle(style)
        view.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, cfg.fontSizeSp)
        view.setBottomPaddingFraction(cfg.bottomPaddingPercent / 100f)
    }

    private fun showSpeedDialog() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var dialogRef: androidx.appcompat.app.AlertDialog

        speeds.forEach { sp ->
            val selected = kotlin.math.abs(normalSpeed - sp) < 0.01f
            container.addView(TextView(this).apply {
                text = if (selected) "✓  ${sp}x" else "${sp}x"
                textSize = 14f
                setTextColor(if (selected) Color.WHITE else palette.textPrimary)
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (6 * d).toInt() }
                ThemeEngine.applyPillSurface(
                    this,
                    if (selected) palette.primary else palette.surfaceElevated,
                    if (selected) palette.primary else palette.strokeColor,
                    14f,
                    palette.primary
                )
                setOnClickListener {
                    normalSpeed = sp
                    exoPlayer?.playbackParameters = PlaybackParameters(normalSpeed)
                    showCenterOsd("Speed ${normalSpeed}x", "")
                    dialogRef.dismiss()
                }
            })
        }
        dialogRef = ThemeEngine.showStyledDialog(this, palette, "Playback Speed", container, positiveText = "Close")
    }

    private fun showSleepTimerDialog() {
        val options = listOf("Off", "15 minutes", "30 minutes", "45 minutes", "60 minutes", "End of Current Video")
        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var dialogRef: androidx.appcompat.app.AlertDialog

        options.forEachIndexed { which, label ->
            container.addView(TextView(this).apply {
                text = label
                textSize = 14f
                setTextColor(palette.textPrimary)
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (6 * d).toInt() }
                ThemeEngine.applyPillSurface(this, palette.surfaceElevated, palette.strokeColor, 14f, palette.primary)
                setOnClickListener {
                    when (which) {
                        0 -> {
                            sleepTimerEndMs = 0L
                            sleepAtVideoEnd = false
                        }
                        in 1..4 -> {
                            val mins = listOf(15, 30, 45, 60)[which - 1]
                            sleepAtVideoEnd = false
                            sleepTimerEndMs = System.currentTimeMillis() + mins * 60_000L
                            Toast.makeText(this@PlayerActivity, "Sleep timer set for $mins min", Toast.LENGTH_SHORT).show()
                        }
                        5 -> {
                            sleepTimerEndMs = 0L
                            sleepAtVideoEnd = true
                            Toast.makeText(this@PlayerActivity, "Will pause at end of video", Toast.LENGTH_SHORT).show()
                        }
                    }
                    dialogRef.dismiss()
                }
            })
        }
        dialogRef = ThemeEngine.showStyledDialog(this, palette, "Sleep Timer", container, positiveText = "Close")
    }

    private fun showMediaInfoDialog() {
        val p = exoPlayer
        val vFmt = p?.videoFormat
        val aFmt = p?.audioFormat
        val info = """
            Title: $videoTitle
            Decoder: ${PlayerHolder.decoderMode.title}
            Pipeline: ${if (useGlShader) "GPU Filter Shader" else "Zero-Copy Hardware Surface"}
            Resolution: ${currentVideoSize.width} × ${currentVideoSize.height}
            Video Codec: ${vFmt?.codecs ?: vFmt?.sampleMimeType ?: "Unknown"}
            Frame Rate: ${if ((vFmt?.frameRate ?: -1f) > 0f) String.format(Locale.US, "%.2f fps", vFmt!!.frameRate) else "Auto"}
            Audio Codec: ${aFmt?.codecs ?: aFmt?.sampleMimeType ?: "Unknown"}
            Audio Channels: ${if ((aFmt?.channelCount ?: -1) > 0) "${aFmt!!.channelCount} ch" else "Auto"}
            Source: ${videoPath.ifBlank { videoUriString }}
        """.trimIndent()

        val tv = TextView(this).apply {
            text = info
            textSize = 13f
            setTextColor(palette.textPrimary)
        }
        ThemeEngine.showStyledDialog(this, palette, "Media Properties", tv, positiveText = "OK")
    }

    private fun showPlaybackLogsDialog() {
        val tv = TextView(this).apply {
            text = PlaybackLogger.readAll(this@PlayerActivity)
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(palette.textPrimary)
            setTextIsSelectable(true)
        }
        ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = "Playback Logs",
            bodyView = tv,
            positiveText = "Copy Logs",
            onPositive = { PlaybackLogger.copyToClipboard(this) },
            neutralText = "Clear",
            onNeutral = {
                PlaybackLogger.clear(this)
                Toast.makeText(this, "Playback logs cleared", Toast.LENGTH_SHORT).show()
            },
            negativeText = "Close"
        )
    }

    private fun captureScreenshot() {
        if (useGlShader) {
            b.glSurfaceView.captureFrame { bmp -> saveCapturedBitmap(bmp) }
        } else {
            val bmp = b.directSurfaceView.bitmap
            if (bmp != null) {
                saveCapturedBitmap(bmp)
            } else {
                Toast.makeText(this, "Video surface not ready", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun saveCapturedBitmap(bmp: Bitmap?) {
        if (bmp == null) {
            Toast.makeText(this, "Could not capture frame", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val saved = saveBitmapToPictures(bmp)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@PlayerActivity,
                    if (saved) "Screenshot saved to Pictures/UltraMx Player" else "Failed to save screenshot",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun saveBitmapToPictures(bmp: Bitmap): Boolean {
        return try {
            val fileName = "UltraMx_${System.currentTimeMillis()}.png"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/UltraMx Player")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                contentResolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                true
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "UltraMx Player"
                ).apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun playNextVideo(delta: Int): Boolean {
        val list = PlayerHolder.playlist
        if (list.isEmpty()) return false
        val nextIdx = PlayerHolder.currentIndex + delta
        if (nextIdx !in list.indices) return false
        PlayerHolder.currentIndex = nextIdx
        val nextItem = list[nextIdx]
        videoUriString = nextItem.uriString
        videoPath = nextItem.path
        videoTitle = nextItem.title
        forceStartOver = false
        loadCurrentMedia()
        return true
    }

    private fun seekBy(deltaMs: Long) {
        val p = exoPlayer ?: return
        val dur = p.duration.coerceAtLeast(0L)
        val target = (p.currentPosition + deltaMs).coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
        jumpTo(target)
    }

    private var jumpRunning = false
    private var nextJumpMs = -1L
    private var lastJumpMs = -1L
    private val finishJumpRunnable = Runnable { finishJump() }

    /**
     * Goes to a place in the video. While the player is still busy with the last jump, only the newest
     * target is kept, so quick taps on a heavy video don't pile up.
     */
    private fun jumpTo(targetMs: Long) {
        val p = exoPlayer ?: return
        if (jumpRunning && p.playbackState == Player.STATE_BUFFERING) {
            nextJumpMs = targetMs
            return
        }
        nextJumpMs = -1L
        jumpRunning = true
        handler.removeCallbacks(finishJumpRunnable)
        handler.postDelayed(finishJumpRunnable, 700L)
        lastJumpMs = targetMs
        p.seekTo(targetMs)
    }

    private fun finishJump() {
        handler.removeCallbacks(finishJumpRunnable)
        jumpRunning = false
        val next = nextJumpMs
        nextJumpMs = -1L
        if (next >= 0L && !isDestroyed) jumpTo(next)
    }

    private fun forgetJump() {
        handler.removeCallbacks(finishJumpRunnable)
        jumpRunning = false
        nextJumpMs = -1L
        skipChainEnd = 0L
    }

    /**
     * Jumps land on the nearest full picture, which is quick. In videos with few of those a skip could end
     * where it began, so it is then repeated to the exact place.
     */
    private fun checkSkipLanding(landedMs: Long) {
        val p = exoPlayer ?: return
        if (SystemClock.uptimeMillis() >= skipChainEnd || nextJumpMs >= 0L || lastJumpMs != skipTargetMs) return
        val wanted = kotlin.math.abs(skipTargetMs - skipFromMs)
        val moved = (landedMs - skipFromMs) * skipDirection
        // A file without an index always lands at its start. Going to the exact place would take far too long there.
        if (wanted < 1000L || moved >= wanted / 2 || kotlin.math.abs(skipTargetMs - landedMs) > 30_000L) return
        PlaybackLogger.log(this, "skip landed=$landedMs target=$skipTargetMs, going exact")
        p.setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)
        p.seekTo(skipTargetMs)
        p.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
    }

    private var skipDirection = 0
    private var skipFromMs = 0L
    private var skipTargetMs = 0L
    private var skipChainEnd = 0L
    private var skipBubble: TextView? = null

    /** True while a skip shows the progress bar without the other controls. */
    private var seekBarOnly = false

    private val endSkipRunnable = object : Runnable {
        override fun run() {
            if (seekBarOnly && isUserSeeking) handler.postDelayed(this, 600L)
            else if (seekBarOnly) setControlsVisible(false)
            else clearSkip()
        }
    }

    /** Skips one step. Skips that follow quickly in the same direction add up: 10, 20, 30 seconds. */
    private fun skip(direction: Int) {
        val p = exoPlayer ?: return
        val dur = p.duration.coerceAtLeast(0L)
        val now = SystemClock.uptimeMillis()
        if (now >= skipChainEnd || direction != skipDirection) {
            skipDirection = direction
            skipFromMs = p.currentPosition.coerceAtLeast(0L)
            skipTargetMs = skipFromMs
        }
        skipTargetMs = (skipTargetMs + direction * prefs.doubleTapSeekSec * 1000L).coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
        skipChainEnd = now + 900L
        jumpTo(skipTargetMs)

        val seconds = kotlin.math.abs(skipTargetMs - skipFromMs + direction * 500L) / 1000L
        val amount = "${if (direction < 0) "-" else "+"}${seconds}s"
        if (dur <= 0L) {
            showCenterOsd(amount, MediaScanner.formatDuration(skipTargetMs))
            return
        }
        b.osdCenterCard.visibility = View.GONE
        b.osdVerticalCard.visibility = View.GONE
        if (!isControlsVisible) showSeekBarOnly(true)
        b.seekBar.progress = ((skipTargetMs * 1000L) / dur).toInt().coerceIn(0, 1000)
        b.tvCurrentTime.text = MediaScanner.formatDuration(skipTargetMs)
        b.tvTotalTime.text = MediaScanner.formatDuration(dur)
        lastRenderedPosSec = -1L
        val bubble = skipBubble ?: makeSkipBubble().also { skipBubble = it }
        bubble.text = "$amount  ·  ${MediaScanner.formatDuration(skipTargetMs)}"
        bubble.visibility = View.VISIBLE
        bubble.bringToFront()
        placeSkip(dur)
        // The bar may only get its place on screen with the next frame.
        b.seekBar.doOnPreDraw { if (skipBubble?.visibility == View.VISIBLE) placeSkip(dur) }
        handler.removeCallbacks(endSkipRunnable)
        handler.postDelayed(endSkipRunnable, 1200L)
    }

    private fun makeSkipBubble(): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            textSize = 13f
            maxLines = 1
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding((14 * d).toInt(), (7 * d).toInt(), (14 * d).toInt(), (7 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f * d
                setColor(Color.argb(150, 12, 14, 20))
                setStroke(1, Color.argb(90, 255, 255, 255))
            }
            (b.root as android.view.ViewGroup).addView(this, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ))
        }
    }

    /** Puts the bubble above the new position and lights up the skipped part of the progress bar. */
    private fun placeSkip(dur: Long) {
        val bubble = skipBubble ?: return
        val bar = b.seekBar
        if (bar.width <= 0) return
        val d = resources.displayMetrics.density
        val usable = (bar.width - bar.paddingLeft - bar.paddingRight).coerceAtLeast(1)
        fun x(ms: Long) = bar.paddingLeft + usable * (ms.toFloat() / dur).coerceIn(0f, 1f)
        val half = (prefs.progressThicknessDp.coerceIn(2, 18) * d / 2f).coerceAtLeast(2f * d)
        bar.overlay.clear()
        bar.overlay.add(android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = half
            setColor(Color.argb(175, 255, 255, 255))
            val a = x(minOf(skipFromMs, skipTargetMs))
            val z = x(maxOf(skipFromMs, skipTargetMs))
            setBounds(a.toInt(), (bar.height / 2f - half).toInt(), maxOf(z, a + 2 * d).toInt(), (bar.height / 2f + half).toInt())
        })

        bubble.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val barAt = IntArray(2).also { bar.getLocationInWindow(it) }
        val panelAt = IntArray(2).also { b.playerBottomBar.getLocationInWindow(it) }
        val rootAt = IntArray(2).also { b.root.getLocationInWindow(it) }
        val edge = 12 * d
        bubble.translationX = (barAt[0] - rootAt[0] + x(skipTargetMs) - bubble.measuredWidth / 2f)
            .coerceIn(edge, (b.root.width - bubble.measuredWidth - edge).coerceAtLeast(edge))
        bubble.translationY = (panelAt[1] - rootAt[1] - bubble.measuredHeight - 8 * d).coerceAtLeast(edge)
    }

    private fun clearSkip() {
        handler.removeCallbacks(endSkipRunnable)
        skipBubble?.visibility = View.GONE
        b.seekBar.overlay.clear()
    }

    private fun showSeekBarOnly(only: Boolean) {
        if (seekBarOnly == only) return
        seekBarOnly = only
        listOf(b.playerTopBar, b.centerControls, b.floatingSideActions).forEach { it.visibility = if (only) View.INVISIBLE else View.VISIBLE }
        b.controlsOverlay.background?.mutate()?.alpha = if (only) 0 else 255
        if (only) {
            b.controlsOverlay.visibility = View.VISIBLE
            b.controlsOverlay.post { updateHudBlurRegions() }
        }
    }

    private fun setLockedState(locked: Boolean) {
        isLocked = locked
        if (locked) {
            b.controlsOverlay.visibility = View.GONE
            b.filterStudioSheet.visibility = View.GONE
            b.playerToolsSheet.visibility = View.GONE
            b.btnUnlockCorner.visibility = View.VISIBLE
            handler.removeCallbacks(hideControlsRunnable)
        } else {
            b.btnUnlockCorner.visibility = View.GONE
            setControlsVisible(true)
        }
    }

    private fun setControlsVisible(visible: Boolean) {
        isControlsVisible = visible
        showSeekBarOnly(false)
        if (!visible) clearSkip()
        b.controlsOverlay.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            b.controlsOverlay.post { updateHudBlurRegions() }
            scheduleHideControls()
        } else {
            updateHudBlurRegions()
            handler.removeCallbacks(hideControlsRunnable)
        }
    }

    private fun scheduleHideControls() {
        handler.removeCallbacks(hideControlsRunnable)
        handler.postDelayed(hideControlsRunnable, 4200L)
    }

    private fun showVerticalOsd(iconRes: Int, label: String, progress: Int) {
        b.osdCenterCard.visibility = View.GONE
        val lp = b.osdVerticalCard.layoutParams as? android.widget.FrameLayout.LayoutParams
        if (lp != null) {
            lp.gravity = android.view.Gravity.CENTER_VERTICAL or if (iconRes == R.drawable.ic_brightness) {
                android.view.Gravity.START
            } else {
                android.view.Gravity.END
            }
            b.osdVerticalCard.layoutParams = lp
        }
        b.osdVerticalCard.visibility = View.VISIBLE
        val d = resources.displayMetrics.density
        val osdScale = prefs.playerOsdSliderScalePct.coerceIn(70, 160) / 100f
        b.osdVerticalCard.scaleX = 1f
        b.osdVerticalCard.scaleY = 1f
        b.osdVerticalProgress.layoutParams = b.osdVerticalProgress.layoutParams.apply {
            height = (120 * d * osdScale).toInt()
        }
        val osdIconSz = (prefs.playerOsdIconSizeDp.coerceIn(14, 36) * d).toInt()
        b.osdVerticalIcon.layoutParams = b.osdVerticalIcon.layoutParams.apply {
            width = osdIconSz
            height = osdIconSz
        }
        val osdKey = if (iconRes == R.drawable.ic_brightness) "brightness" else "volume"
        val customOsd = loadCustomIconDrawable(osdKey)
        if (customOsd != null) {
            b.osdVerticalIcon.setImageDrawable(customOsd)
            b.osdVerticalIcon.clearColorFilter()
        } else {
            b.osdVerticalIcon.setImageResource(iconRes)
            val osdTint = when (iconPackFor(osdKey)) {
                2 -> if (osdKey == "brightness") Color.parseColor("#FBBF24") else Color.parseColor("#38BDF8")
                3 -> palette.primary
                else -> Color.WHITE
            }
            b.osdVerticalIcon.setColorFilter(osdTint, android.graphics.PorterDuff.Mode.SRC_IN)
        }
        b.osdVerticalLabel.text = label
        b.osdVerticalProgress.progress = progress.coerceIn(0, 100)
        b.osdVerticalCard.post { updateHudBlurRegions() }
        handler.removeCallbacks(hideOsdRunnable)
        handler.postDelayed(hideOsdRunnable, 900L)
    }

    private fun showCenterOsd(title: String, subtitle: String, progressPermille: Int? = null) {
        b.osdVerticalCard.visibility = View.GONE
        b.osdCenterCard.translationY = -92f * resources.displayMetrics.density
        b.osdCenterCard.visibility = View.VISIBLE
        b.osdCenterTitle.text = title
        b.osdCenterSubtitle.text = subtitle
        b.osdCenterSubtitle.visibility = if (subtitle.isBlank()) View.GONE else View.VISIBLE
        if (progressPermille != null) {
            b.osdCenterProgress.visibility = View.VISIBLE
            b.osdCenterProgress.progress = progressPermille.coerceIn(0, 1000)
        } else {
            b.osdCenterProgress.visibility = View.GONE
        }
        b.osdCenterCard.post { updateHudBlurRegions() }
        handler.removeCallbacks(hideOsdRunnable)
        handler.postDelayed(hideOsdRunnable, 900L)
    }

    private fun applyPlayerIconPack() {
        val accent = palette.primary
        val map = listOf(
            Triple(b.btnBack, Pair("back", PlayerIconPack.IconType.BACK), R.drawable.ic_back),
            Triple(b.btnPipWindow, Pair("pip_window", PlayerIconPack.IconType.PIP), R.drawable.ic_pip),
            Triple(b.btnFilters, Pair("filters", PlayerIconPack.IconType.FILTERS), R.drawable.ic_palette),
            Triple(b.btnAudio, Pair("audio", PlayerIconPack.IconType.AUDIO), R.drawable.ic_audio),
            Triple(b.btnSubtitles, Pair("subtitles", PlayerIconPack.IconType.SUBTITLES), R.drawable.ic_subtitles),
            Triple(b.btnPip, Pair("pip", PlayerIconPack.IconType.ASPECT), R.drawable.ic_aspect),
            Triple(b.btnPrevVideo, Pair("prev", PlayerIconPack.IconType.PREV), R.drawable.ic_skip_prev),
            Triple(b.btnRew10, Pair("rew10", PlayerIconPack.IconType.REW10), R.drawable.ic_replay_10),
            Triple(b.btnFwd10, Pair("fwd10", PlayerIconPack.IconType.FWD10), R.drawable.ic_forward_10),
            Triple(b.btnNextVideo, Pair("next", PlayerIconPack.IconType.NEXT), R.drawable.ic_skip_next)
        )
        map.forEach { (iv, keyType, stockRes) ->
            val (key, type) = keyType
            val customDr = loadCustomIconDrawable(key)
            if (customDr != null) {
                iv.setImageDrawable(customDr)
                iv.clearColorFilter()
            } else {
                val p = iconPackFor(key)
                iv.setImageDrawable(PlayerIconPack.getDrawable(this, type, p, accent, stockRes))
                if (p == 0) iv.setColorFilter(Color.WHITE) else iv.clearColorFilter()
            }
        }
        applyTitleBarIconsVisibility()
        showPlayIcon(showsPlaying())
        applyDecoderButtonStyle()
        applyPlayerIconPadding()
    }

    /** Circle behind an action icon in Clear Lens. It stays visible inside the glass pill at any border setting. */
    private fun actionCircle(d: Float) = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(ColorUtils.setAlphaComponent(Color.WHITE, 46), ColorUtils.setAlphaComponent(Color.WHITE, 18))
    ).apply {
        shape = android.graphics.drawable.GradientDrawable.OVAL
        setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 96))
    }

    private fun applyDecoderButtonStyle() {
        val d = resources.displayMetrics.density
        val liquidGlass = prefs.playerLiquidGlassActive
        val borderAlpha = prefs.playerBarBorderAlpha.coerceIn(0, 200)
        val titleIconSz = (prefs.playerTitleIconSizeDp.coerceIn(28, 72) * d).toInt()
        val innerScale = (prefs.playerIconInnerScalePct.coerceIn(50, 200) / 100f)
        val label = PlayerHolder.decoderMode.badge
        val glassAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 150) / 100f
        val glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
        val effStrokeAlpha = if (liquidGlass) (glassBorder * 190f).toInt().coerceIn(0, 220) else borderAlpha.coerceIn(0, 140)
        val frostCircle = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 14 else if (liquidGlass) (34 + (24 * glassAmt)).toInt().coerceIn(22, 92) else 36),
                ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 4 else if (liquidGlass) (14 + (10 * glassAmt)).toInt().coerceIn(8, 40) else 16)
            )
        ).apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setStroke(
                if (effStrokeAlpha > 0) (1f * d).toInt().coerceAtLeast(1) else 0,
                ColorUtils.setAlphaComponent(Color.WHITE, effStrokeAlpha)
            )
        }
        val custom = loadCustomIconDrawable("decoder")
        val chipDrawable = custom ?: PlayerIconPack.getDecoderIconDrawable(label, iconPackFor("decoder"), palette.primary, context = this)
        val topGlyphFrac = (0.58f * innerScale).coerceIn(0.32f, 1.35f)
        val inset = ((titleIconSz * (1f - topGlyphFrac)) * 0.5f).toInt()
        b.btnDecoder.backgroundTintList = null
        b.btnDecoder.elevation = 0f
        b.btnDecoder.setCompoundDrawablesRelative(null, null, null, null)
        b.btnDecoder.setPadding(0, 0, 0, 0)
        b.btnDecoder.setTextColor(Color.TRANSPARENT)
        b.btnDecoder.text = label
        val circle = when {
            !prefs.playerTitleIconCircles -> android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            prefs.clearLensEnabled -> actionCircle(d)
            else -> frostCircle
        }
        b.btnDecoder.background = android.graphics.drawable.LayerDrawable(arrayOf(circle, chipDrawable)).apply {
            // An own picture keeps its shape; the drawn chips are square.
            val w = custom?.intrinsicWidth?.coerceAtLeast(1) ?: 1
            val h = custom?.intrinsicHeight?.coerceAtLeast(1) ?: 1
            val room = titleIconSz - 2 * inset
            val x = inset + (room - room * w / maxOf(w, h)) / 2
            val y = inset + (room - room * h / maxOf(w, h)) / 2
            setLayerInset(1, x, y, x, y)
        }
    }

    private class ScaledGlyphDrawable(
        val inner: android.graphics.drawable.Drawable,
        private val scale: Float,
        private val opticalOffsetXFrac: Float = 0f
    ) : android.graphics.drawable.Drawable() {
        override fun draw(canvas: android.graphics.Canvas) {
            if (bounds.width() <= 0 || bounds.height() <= 0) return
            canvas.save()
            if (opticalOffsetXFrac != 0f) {
                canvas.translate(bounds.width() * opticalOffsetXFrac, 0f)
            }
            if (scale != 1f) {
                canvas.scale(scale, scale, bounds.exactCenterX(), bounds.exactCenterY())
            }
            inner.bounds = bounds
            inner.draw(canvas)
            canvas.restore()
        }
        override fun setAlpha(alpha: Int) { inner.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { inner.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun applyScaledGlyph(
        iv: android.widget.ImageButton,
        glyphScale: Float,
        baseSizePx: Int,
        baseGlyphFrac: Float,
        opticalOffsetXFrac: Float = 0f
    ) {
        val current = iv.drawable
        val raw = if (current is ScaledGlyphDrawable) current.inner else current
        if (raw != null) {
            if (glyphScale > 1.02f) {
                iv.setPadding(0, 0, 0, 0)
                val targetScale = (baseGlyphFrac * glyphScale).coerceIn(0.4f, 2.2f)
                iv.setImageDrawable(ScaledGlyphDrawable(raw, targetScale, opticalOffsetXFrac))
            } else {
                val frac = (baseGlyphFrac * glyphScale).coerceIn(0.24f, 0.96f)
                val pad = ((baseSizePx * (1f - frac)) * 0.5f).toInt().coerceAtLeast(0)
                iv.setPadding(pad, pad, pad, pad)
                if (opticalOffsetXFrac != 0f) {
                    iv.setImageDrawable(ScaledGlyphDrawable(raw, 1f, opticalOffsetXFrac))
                } else if (current is ScaledGlyphDrawable) {
                    iv.setImageDrawable(raw)
                }
            }
        }
    }

    private fun applyPlayerIconPadding() {
        val d = resources.displayMetrics.density
        val liquidGlass = prefs.playerLiquidGlassActive
        val borderAlpha = prefs.playerBarBorderAlpha.coerceIn(0, 200)
        val glassAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 150) / 100f
        val glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
        val effStrokeAlpha = if (liquidGlass) (glassBorder * 190f).toInt().coerceIn(0, 220) else borderAlpha.coerceIn(0, 140)
        fun makeFrostCircle(): android.graphics.drawable.Drawable =
            android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 14 else if (liquidGlass) (34 + (24 * glassAmt)).toInt().coerceIn(22, 92) else 36),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 4 else if (liquidGlass) (14 + (10 * glassAmt)).toInt().coerceIn(8, 40) else 16)
                )
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(
                    if (effStrokeAlpha > 0) (1f * d).toInt().coerceAtLeast(1) else 0,
                    ColorUtils.setAlphaComponent(Color.WHITE, effStrokeAlpha)
                )
            }
        val topScale = prefs.playerIconInnerScalePct.coerceIn(50, 200) / 100f
        val sideGlyphScale = prefs.playerSideIconInnerScalePct.coerceIn(50, 200) / 100f
        val centerGlyphScale = prefs.playerCenterIconInnerScalePct.coerceIn(50, 200) / 100f
        val titleIconSz = (prefs.playerTitleIconSizeDp.coerceIn(28, 72) * d).toInt()
        listOf(b.btnBack, b.btnPipWindow, b.btnAudio, b.btnPip, b.btnFilters, b.btnSubtitles).forEach { ic ->
            ic.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            ic.adjustViewBounds = false
            ic.background = when {
                // In Clear Lens the back button is a glass piece of its own, not part of the icon group.
                prefs.clearLensEnabled && ic === b.btnBack -> makeFrostCircle()
                !prefs.playerTitleIconCircles -> null
                prefs.clearLensEnabled -> actionCircle(d)
                else -> makeFrostCircle()
            }
            applyScaledGlyph(ic, topScale, titleIconSz, 0.58f)
        }
        listOf(b.btnPrevVideo, b.btnRew10, b.btnFwd10, b.btnNextVideo).forEach { tb ->
            tb.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            tb.background = makeFrostCircle()
            applyScaledGlyph(tb, sideGlyphScale, sideButtonPx(tb), 0.58f)
        }
        val playSz = playButtonPx()
        b.btnPlayPause.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        val playOpticalOffset = if (showsPlaying()) 0f else 0.045f
        val playPadPx = (prefs.playerPlayBtnPaddingDp.coerceIn(0, 24) * d).toInt()
        val rawPlay = (b.btnPlayPause.drawable as? ScaledGlyphDrawable)?.inner ?: b.btnPlayPause.drawable
        val showCore = prefs.playerPlayCoreEnabled
        val playPack = iconPackFor("play_pause")
        val effectivePlayPad = if (playPack == 0) (if (prefs.clearLensEnabled) (playSz * 0.28f).toInt() else (14 * d).toInt()) else if (playPack == 1) 0 else playPadPx
        if (rawPlay != null) {
            b.btnPlayPause.setPadding(effectivePlayPad, effectivePlayPad, effectivePlayPad, effectivePlayPad)
            val targetScale = centerGlyphScale.coerceIn(0.4f, 2.0f)
            if (targetScale != 1f || playOpticalOffset != 0f) {
                b.btnPlayPause.setImageDrawable(ScaledGlyphDrawable(rawPlay, targetScale, playOpticalOffset))
            } else if (b.btnPlayPause.drawable is ScaledGlyphDrawable) {
                b.btnPlayPause.setImageDrawable(rawPlay)
            }
        }
        if (!showCore) {
            if (playPack == 0 && !prefs.clearLensEnabled) {
                val topCol = ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.18f)
                val botCol = ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.12f)
                b.btnPlayPause.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(topCol, botCol)
                ).apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setStroke((1.2f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 125))
                }
                b.btnPlayPause.elevation = 6f * d
            } else if (playPack == 0) {
                b.btnPlayPause.background = com.sauravultra.ultramx.ui.ClearLensKit.accentPlay(makeFrostCircle(), palette.primary, (playSz * 0.095f).toInt())
                b.btnPlayPause.elevation = 0f
            } else {
                b.btnPlayPause.background = makeFrostCircle()
                b.btnPlayPause.elevation = 0f
            }
        } else {
            val coreAlpha = ((prefs.playerPlayCoreBlurPct.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(20, 255)
            val baseCoreColor = when (prefs.playerPlayCoreColorMode.coerceIn(0, 6)) {
                1 -> Color.WHITE
                2 -> Color.parseColor("#0F172A")
                3 -> Color.parseColor("#06B6D4")
                4 -> Color.parseColor("#9333EA")
                5 -> Color.parseColor("#EC4899")
                6 -> prefs.playerPlayCoreCustomColorHex
                else -> palette.primary
            }
            val coreTop = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(baseCoreColor, Color.WHITE, 0.16f), coreAlpha)
            val coreBot = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(baseCoreColor, Color.BLACK, 0.12f), coreAlpha)
            val outerHalo = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 52 else 46),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 22 else 20)
                )
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 92 else 80))
            }
            val innerCore = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(coreTop, coreBot)
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 78))
            }
            val haloInset = (prefs.playerPlayCoreInsetDp.coerceIn(2, 24) * d).toInt()
            b.btnPlayPause.background = android.graphics.drawable.LayerDrawable(arrayOf(outerHalo, innerCore)).apply {
                setLayerInset(1, haloInset, haloInset, haloInset, haloInset)
            }
            b.btnPlayPause.elevation = 2f * d
        }
    }

    private fun applySeekBarStyle() {
        val d = resources.displayMetrics.density
        val thicknessDp = prefs.progressThicknessDp.coerceIn(2, 18)
        val liquidGlass = prefs.playerLiquidGlassActive
        val trackInactive = ColorUtils.setAlphaComponent(Color.WHITE, if (liquidGlass) 72 else 68)
        b.seekBar.progressDrawable = when (prefs.playerSeekBarStyle) {
            6 -> {
                val glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
                val tubeStrokeAlpha = (glassBorder * 185f).toInt().coerceIn(28, 210)
                val liquidRedDrawable = object : android.graphics.drawable.Drawable() {
                    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                    private val clipPath = android.graphics.Path()
                    private val fillRect = android.graphics.RectF()
                    override fun onLevelChange(level: Int): Boolean {
                        invalidateSelf()
                        return true
                    }
                    override fun draw(canvas: android.graphics.Canvas) {
                        val hPx = (thicknessDp * d).coerceAtLeast(6f)
                        val cy = bounds.exactCenterY()
                        val top = cy - hPx / 2f
                        val bot = cy + hPx / 2f
                        val left = bounds.left.toFloat()
                        val right = bounds.right.toFloat()
                        val totalW = (right - left).coerceAtLeast(1f)
                        val r = hPx / 2f

                        // Soft unclipped outer accent glow around filled liquid
                        val fillW = totalW * (level / 10000f).coerceIn(0f, 1f)
                        val accentMain = palette.primary
                        val accentCore = ColorUtils.blendARGB(accentMain, Color.BLACK, 0.14f)
                        val accentRim = ColorUtils.blendARGB(accentMain, Color.WHITE, 0.42f)
                        if (fillW > 0f) {
                            val fx = left + fillW
                            paint.color = ColorUtils.setAlphaComponent(accentMain, 80)
                            fillRect.set(left - 1.5f * d, top - 3.5f * d, fx + 1.5f * d, bot + 3.5f * d)
                            canvas.drawRoundRect(fillRect, r + 3.5f * d, r + 3.5f * d, paint)

                            paint.color = ColorUtils.setAlphaComponent(accentMain, 145)
                            fillRect.set(left, top - 1.5f * d, fx + 0.5f * d, bot + 1.5f * d)
                            canvas.drawRoundRect(fillRect, r + 1.5f * d, r + 1.5f * d, paint)
                        }

                        clipPath.reset()
                        clipPath.addRoundRect(left, top, right, bot, r, r, android.graphics.Path.Direction.CW)
                        canvas.save()
                        canvas.clipPath(clipPath)

                        // Deep smoky frosted liquid glass tube track (like the M key)
                        paint.shader = android.graphics.LinearGradient(
                            0f, top, 0f, bot,
                            intArrayOf(
                                ColorUtils.setAlphaComponent(Color.WHITE, 68),
                                ColorUtils.setAlphaComponent(Color.parseColor("#1A1214"), 115),
                                ColorUtils.setAlphaComponent(Color.WHITE, 46)
                            ),
                            floatArrayOf(0f, 0.50f, 1f),
                            android.graphics.Shader.TileMode.CLAMP
                        )
                        canvas.drawRect(left, top, right, bot, paint)
                        paint.shader = null

                        // Tinted liquid glass fill matching reference keys: bright top/bottom lip + rich deep center
                        if (fillW > 0f) {
                            val fx = left + fillW
                            paint.shader = android.graphics.LinearGradient(
                                0f, top, 0f, bot,
                                intArrayOf(accentRim, accentMain, accentCore, accentMain, accentRim),
                                floatArrayOf(0f, 0.22f, 0.52f, 0.82f, 1f),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                            fillRect.set(left, top, fx, bot)
                            canvas.drawRoundRect(fillRect, r, r, paint)
                            paint.shader = null

                            // Crisp luminous inner bevel rim around the liquid pill
                            paint.style = android.graphics.Paint.Style.STROKE
                            paint.strokeWidth = (1.1f * d).coerceAtLeast(1f)
                            paint.shader = android.graphics.LinearGradient(
                                0f, top, 0f, bot,
                                intArrayOf(
                                    ColorUtils.setAlphaComponent(accentRim, 235),
                                    ColorUtils.setAlphaComponent(accentMain, 110),
                                    ColorUtils.setAlphaComponent(accentRim, 200)
                                ),
                                floatArrayOf(0f, 0.50f, 1f),
                                android.graphics.Shader.TileMode.CLAMP
                            )
                            canvas.drawRoundRect(left + 0.6f * d, top + 0.6f * d, (fx - 0.6f * d).coerceAtLeast(left + 1f), bot - 0.6f * d, r, r, paint)
                            paint.shader = null
                            paint.style = android.graphics.Paint.Style.FILL
                        }
                        canvas.restore()

                        // Outer glass rim with bright top & bottom catchlight (like reference keys)
                        paint.style = android.graphics.Paint.Style.STROKE
                        paint.strokeWidth = (1f * d).coerceAtLeast(1f)
                        paint.shader = android.graphics.LinearGradient(
                            0f, top, 0f, bot,
                            intArrayOf(
                                ColorUtils.setAlphaComponent(Color.WHITE, tubeStrokeAlpha),
                                ColorUtils.setAlphaComponent(Color.WHITE, (tubeStrokeAlpha * 0.35f).toInt()),
                                ColorUtils.setAlphaComponent(Color.WHITE, (tubeStrokeAlpha * 0.82f).toInt())
                            ),
                            floatArrayOf(0f, 0.50f, 1f),
                            android.graphics.Shader.TileMode.CLAMP
                        )
                        canvas.drawRoundRect(left + 0.5f, top + 0.5f, right - 0.5f, bot - 0.5f, r, r, paint)
                        paint.shader = null
                        paint.style = android.graphics.Paint.Style.FILL
                    }
                    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
                    override fun setColorFilter(cf: android.graphics.ColorFilter?) { paint.colorFilter = cf }
                    @Deprecated("Deprecated in Java")
                    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
                }
                android.graphics.drawable.LayerDrawable(arrayOf(liquidRedDrawable)).apply {
                    setId(0, android.R.id.progress)
                }
            }
            5 -> {
                val trackColor = trackInactive
                val segDrawable = object : android.graphics.drawable.Drawable() {
                    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                    private val clipPath = android.graphics.Path()
                    private val segs = listOf(
                        0.50f to Color.parseColor("#E11D48"),
                        0.27f to Color.parseColor("#00D4E6"),
                        0.08f to Color.parseColor("#9B38F5"),
                        0.07f to Color.parseColor("#FF6B1A"),
                        0.08f to Color.parseColor("#F4434A")
                    )
                    override fun onLevelChange(level: Int): Boolean {
                        invalidateSelf()
                        return true
                    }
                    override fun draw(canvas: android.graphics.Canvas) {
                        val hPx = (thicknessDp * d).coerceAtLeast(4f)
                        val cy = bounds.exactCenterY()
                        val top = cy - hPx / 2f
                        val bot = cy + hPx / 2f
                        val left = bounds.left.toFloat()
                        val right = bounds.right.toFloat()
                        val totalW = (right - left).coerceAtLeast(1f)
                        val r = hPx / 2f

                        clipPath.reset()
                        clipPath.addRoundRect(left, top, right, bot, r, r, android.graphics.Path.Direction.CW)
                        canvas.save()
                        canvas.clipPath(clipPath)

                        // Dark pill track
                        paint.color = trackColor
                        canvas.drawRect(left, top, right, bot, paint)

                        // Hard-edged color segments clipped to current progress level
                        val fillW = totalW * (level / 10000f).coerceIn(0f, 1f)
                        if (fillW > 0f) {
                            var x = left
                            for ((frac, col) in segs) {
                                val sw = fillW * frac
                                paint.color = col
                                canvas.drawRect(x, top, x + sw, bot, paint)
                                x += sw
                            }
                        }
                        canvas.restore()
                    }
                    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
                    override fun setColorFilter(cf: android.graphics.ColorFilter?) { paint.colorFilter = cf }
                    @Deprecated("Deprecated in Java")
                    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
                }
                android.graphics.drawable.LayerDrawable(arrayOf(segDrawable)).apply {
                    setId(0, android.R.id.progress)
                }
            }
            7 -> android.graphics.drawable.LayerDrawable(arrayOf(GlowSeekDrawable(d, thicknessDp, palette.primary))).apply {
                setId(0, android.R.id.progress)
            }
            else -> ThemeEngine.createProgressDrawable(d, thicknessDp, palette.primary, trackInactive)
        }
        // The glow reaches past the bar and would be cut off at the edge of a view that is only as tall as its thumb.
        val barHeight = if (prefs.playerSeekBarStyle == 7) ((thicknessDp + 2 * GlowSeekDrawable.SPREAD_DP) * d).toInt() else android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        if (b.seekBar.layoutParams.height != barHeight) b.seekBar.layoutParams = b.seekBar.layoutParams.apply { height = barHeight }
        val chDurMs = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
        val chList = currentChapters
        if (prefs.playerShowChapters && chList.isNotEmpty() && chDurMs > 0L) {
            val baseTrack = b.seekBar.progressDrawable
            val trackH = (thicknessDp * d).toInt().coerceAtLeast(2)
            val dividerDrawable = object : android.graphics.drawable.Drawable() {
                private val cutPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(235, 10, 12, 16)
                    style = android.graphics.Paint.Style.FILL
                }
                private val halfW = (1.15f * d).coerceAtLeast(1f)
                override fun draw(canvas: android.graphics.Canvas) {
                    val r = bounds
                    val w = r.width().toFloat()
                    if (w <= 2f) return
                    val cy = r.exactCenterY()
                    val halfH = (trackH * 0.58f).coerceAtLeast(2f)
                    val top = cy - halfH
                    val bot = cy + halfH
                    for (ch in chList) {
                        if (ch.startMs <= 500L || ch.startMs >= chDurMs - 500L) continue
                        val frac = (ch.startMs.toFloat() / chDurMs.toFloat()).coerceIn(0f, 1f)
                        val x = r.left + w * frac
                        canvas.drawRect(x - halfW, top, x + halfW, bot, cutPaint)
                    }
                }
                override fun setAlpha(alpha: Int) { cutPaint.alpha = alpha }
                override fun setColorFilter(cf: android.graphics.ColorFilter?) { cutPaint.colorFilter = cf }
                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
            }
            if (baseTrack is android.graphics.drawable.LayerDrawable) {
                val layers = Array<android.graphics.drawable.Drawable>(baseTrack.numberOfLayers + 1) { i ->
                    if (i < baseTrack.numberOfLayers) baseTrack.getDrawable(i) else dividerDrawable
                }
                b.seekBar.progressDrawable = android.graphics.drawable.LayerDrawable(layers).apply {
                    for (i in 0 until baseTrack.numberOfLayers) {
                        setId(i, baseTrack.getId(i))
                        setLayerHeight(i, baseTrack.getLayerHeight(i))
                        setLayerGravity(i, baseTrack.getLayerGravity(i))
                    }
                }
            } else if (baseTrack != null) {
                b.seekBar.progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(baseTrack, dividerDrawable))
            }
        }
        when (prefs.playerSeekThumbStyle.coerceIn(0, 5)) {
            0 -> if (prefs.playerSeekBarStyle == 7) {
                // The bright end of the bar shows the position, so there is no dot.
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setSize((10 * d).toInt(), (10 * d).toInt())
                }
                b.seekBar.thumbTintList = null
            } else if (prefs.clearLensEnabled) {
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.argb(190, 255, 255, 255), Color.argb(80, 255, 255, 255), Color.argb(150, 255, 255, 255))
                ).apply {
                    cornerRadius = 999f * d
                    setStroke((1.2f * d).toInt().coerceAtLeast(1), Color.argb(235, 255, 255, 255))
                    setSize((28 * d).toInt(), (18 * d).toInt())
                }
                b.seekBar.thumbTintList = null
            } else {
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(palette.primary)
                    setSize((16 * d).toInt(), (16 * d).toInt())
                }
                b.seekBar.thumbTintList = ColorStateList.valueOf(palette.primary)
            }
            1 -> {
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(palette.primary)
                    setStroke((1.5f * d).toInt().coerceAtLeast(1), Color.WHITE)
                    setSize((14 * d).toInt(), (14 * d).toInt())
                }
                b.seekBar.thumbTintList = null
            }
            2 -> {
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = 999f * d
                    setColor(palette.primary)
                    setStroke((1.5f * d).toInt().coerceAtLeast(1), Color.WHITE)
                    setSize((8 * d).toInt(), (18 * d).toInt())
                }
                b.seekBar.thumbTintList = null
            }
            3 -> {
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke((2.5f * d).toInt().coerceAtLeast(2), palette.primary)
                    setSize((16 * d).toInt(), (16 * d).toInt())
                }
                b.seekBar.thumbTintList = null
            }
            4 -> {
                val outerHalo = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(palette.primary, 95),
                        ColorUtils.setAlphaComponent(palette.primary, 55)
                    )
                ).apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setSize((26 * d).toInt(), (26 * d).toInt())
                }
                val midGlow = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(Color.WHITE, 140))
                }
                val coreDot = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.WHITE)
                    setStroke((2f * d).toInt().coerceAtLeast(1), palette.primary)
                }
                b.seekBar.thumb = android.graphics.drawable.LayerDrawable(arrayOf(outerHalo, midGlow, coreDot)).apply {
                    val m1 = (4 * d).toInt()
                    val m2 = (6 * d).toInt()
                    setLayerInset(1, m1, m1, m1, m1)
                    setLayerInset(2, m2, m2, m2, m2)
                }
                b.seekBar.thumbTintList = null
            }
            else -> {
                b.seekBar.thumb = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    setSize(1, 1)
                }
                b.seekBar.thumbTintList = null
            }
        }
    }

    private fun applySwapSkipSeek() {
        val row = b.btnPrevVideo.parent as? LinearLayout ?: return
        val desired = if (prefs.playerSwapSkipSeek) {
            listOf(b.btnRew10, b.btnPrevVideo, b.btnPlayPause, b.btnNextVideo, b.btnFwd10)
        } else {
            listOf(b.btnPrevVideo, b.btnRew10, b.btnPlayPause, b.btnFwd10, b.btnNextVideo)
        }
        val currentIds = (0 until row.childCount).map { row.getChildAt(it) }
        if (currentIds.size == desired.size && currentIds == desired) return
        val savedParams = desired.associateWith { it.layoutParams }
        row.removeAllViews()
        desired.forEach { v ->
            row.addView(v, savedParams[v])
        }
    }

    private fun showBarCustomizeDialog(isTopBar: Boolean) {
        val d = resources.displayMetrics.density
        val title = if (isTopBar) "Customize Title Bar" else "Customize Progress Bar"
        val resetters = mutableListOf<() -> Unit>()

        /** A caption and a row of icon packs to pick from. */
        fun packChooser(caption: String, options: List<Pair<Int, String>>, current: () -> Int, pick: (Int) -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (2 * d).toInt(), 0, (4 * d).toInt())
            addView(TextView(this@PlayerActivity).apply {
                text = caption
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, (4 * d).toInt())
            })
            val row = LinearLayout(this@PlayerActivity)
            val chips = options.map { (pack, label) ->
                TextView(this@PlayerActivity).apply {
                    text = label
                    contentDescription = "$caption: $label"
                    textSize = 10.5f
                    maxLines = 1
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    gravity = Gravity.CENTER
                    setPadding((6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
                    tag = pack
                }
            }
            fun style() = chips.forEach { tv ->
                val sel = tv.tag == current()
                tv.setTextColor(if (sel) Color.WHITE else palette.textPrimary)
                tv.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(if (sel) palette.primary else ColorUtils.setAlphaComponent(palette.textPrimary, 22))
                    setStroke(1, if (sel) ColorUtils.setAlphaComponent(Color.WHITE, 72) else ColorUtils.setAlphaComponent(palette.textPrimary, 40))
                }
            }
            chips.forEachIndexed { i, tv ->
                tv.setOnClickListener {
                    pick(tv.tag as Int)
                    style()
                    applyPlayerIconPack()
                }
                row.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (i < chips.lastIndex) marginEnd = (4 * d).toInt()
                })
            }
            style()
            addView(row)
        }

        fun makeSliderCell(
            label: String,
            min: Int,
            max: Int,
            current: Int,
            defaultVal: Int,
            suffix: String,
            onChange: (Int) -> Unit
        ): LinearLayout {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (5 * d).toInt(), 0, (1 * d).toInt())
            }
            val tvLabel = TextView(this).apply {
                text = label
                textSize = 11f
                maxLines = 1
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvVal = TextView(this).apply {
                text = "$current$suffix"
                textSize = 10.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(if (prefs.clearLensEnabled) palette.textPrimary else palette.primary)
            }
            val btnResetOne = TextView(this).apply {
                text = "↺"
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textSecondary)
                setPadding((5 * d).toInt(), 0, (2 * d).toInt(), 0)
            }
            headerRow.addView(tvLabel)
            headerRow.addView(tvVal)
            headerRow.addView(btnResetOne)
            cell.addView(headerRow)

            val trackFrame = android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (28 * d).toInt()
                )
            }
            val sb = SeekBar(this).apply {
                this.max = (max - min).coerceAtLeast(1)
                progress = (current - min).coerceIn(0, this.max)
                splitTrack = false
                thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setSize((18 * d).toInt(), (18 * d).toInt())
                    setColor(Color.WHITE)
                    setStroke((3 * d).toInt(), palette.primary)
                }
                progressDrawable = ThemeEngine.createProgressDrawable(
                    d, 7, palette.primary, ColorUtils.setAlphaComponent(palette.textPrimary, 56)
                )
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        val v = min + p
                        tvVal.text = "$v$suffix"
                        if (fromUser) onChange(v)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            val defFrac = ((defaultVal - min).toFloat() / (max - min).coerceAtLeast(1)).coerceIn(0f, 1f)
            val tick = View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 99f * d
                    setColor(ColorUtils.setAlphaComponent(palette.textPrimary, 175))
                }
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    (2.5f * d).toInt().coerceAtLeast(2),
                    (12 * d).toInt(),
                    Gravity.CENTER_VERTICAL or Gravity.START
                )
            }
            trackFrame.addView(sb)
            trackFrame.addView(tick)
            trackFrame.post {
                val usable = (sb.width - sb.paddingLeft - sb.paddingRight).coerceAtLeast(1)
                tick.translationX = sb.paddingLeft + (usable * defFrac) - tick.width * 0.5f
            }
            btnResetOne.setOnClickListener {
                sb.progress = (defaultVal - min).coerceIn(0, sb.max)
                tvVal.text = "$defaultVal$suffix"
                onChange(defaultVal)
            }
            resetters.add {
                sb.progress = (defaultVal - min).coerceIn(0, sb.max)
                tvVal.text = "$defaultVal$suffix"
            }
            cell.addView(trackFrame)
            return cell
        }

        fun applyLive() {
            clearLayout.setActive(prefs.clearLensEnabled)
            val unifiedW = prefs.playerSeekWidthPct.coerceIn(50, 100) / 100f
            val unifiedH = (prefs.playerBottomBarHeightDp.coerceIn(40, 120) * d).toInt()
            val lpTop = b.playerTopBar.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
            lpTop.matchConstraintPercentWidth = unifiedW
            lpTop.height = unifiedH
            lpTop.topMargin = lastCinemaOffsetPx + clearLayout.edgeInset(true) + (prefs.playerTopBarOffsetDp.coerceIn(0, 120) * d).toInt()
            b.playerTopBar.layoutParams = lpTop

            val lpBot = b.playerBottomBar.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
            lpBot.matchConstraintPercentWidth = unifiedW
            lpBot.height = unifiedH
            lpBot.bottomMargin = lastCinemaOffsetPx + clearLayout.edgeInset(false) + (prefs.playerBottomBarOffsetDp.coerceIn(0, 120) * d).toInt()
            b.playerBottomBar.layoutParams = lpBot

            val liquidGlass = prefs.playerLiquidGlassActive
            val ribbonColors = if (liquidGlass) {
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 10 else 42),
                    ColorUtils.setAlphaComponent(Color.BLACK, if (prefs.clearLensEnabled) 18 else 44)
                )
            } else {
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, 46),
                    ColorUtils.setAlphaComponent(Color.BLACK, 52)
                )
            }
            val edgeBlend = prefs.playerBarEdgeBlendPct.coerceIn(0, 100) / 100f
            val barCornerPx = prefs.playerBarCornerRadiusDp.coerceIn(0, 48) * d
            val mH = ((20 * (1f - edgeBlend)) * d).toInt()
            listOf(b.playerTopBar, b.playerBottomBar).forEach { bar ->
                bar.background = buildPlayerBarBackground(d, ribbonColors, edgeBlend, prefs.playerBarBorderAlpha, barCornerPx)
                (bar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = mH
                    marginEnd = mH
                    bar.layoutParams = this
                }
            }

            val titleIconSz = (prefs.playerTitleIconSizeDp.coerceIn(28, 72) * d).toInt()
            listOf(b.btnBack, b.btnPipWindow, b.btnAudio, b.btnPip, b.btnFilters, b.btnSubtitles).forEach { ic ->
                ic.layoutParams = ic.layoutParams.apply {
                    width = titleIconSz
                    height = titleIconSz
                }
            }
            b.btnDecoder.layoutParams = b.btnDecoder.layoutParams.apply {
                width = titleIconSz
                height = titleIconSz
            }
            applyDecoderButtonStyle()

            val lgOn = prefs.playerLiquidGlassActive
            val lgAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
            val lgBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
            val toolsStrokeA = if (lgOn) (lgBorder * 190f).toInt().coerceIn(0, 220) else 64
            b.btnPlayerTools.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 14 else if (lgOn) (34 + (24 * lgAmt)).toInt().coerceIn(22, 96) else 42),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (prefs.clearLensEnabled) 4 else if (lgOn) (14 + (10 * lgAmt)).toInt().coerceIn(8, 44) else 18)
                )
            ).apply {
                cornerRadius = 999f * d
                setStroke(if (toolsStrokeA > 0) (1f * d).toInt().coerceAtLeast(1) else 0, ColorUtils.setAlphaComponent(Color.WHITE, toolsStrokeA))
            }
            if (b.playerToolsSheet.visibility == View.VISIBLE) {
                rebuildToolsGrid()
            }

            applySeekBarStyle()

            val playSz = playButtonPx()
            b.btnPlayPause.layoutParams = b.btnPlayPause.layoutParams.apply {
                width = playSz
                height = playSz
            }
            listOf(b.btnPrevVideo, b.btnRew10, b.btnFwd10, b.btnNextVideo).forEach { tb ->
                tb.layoutParams = tb.layoutParams.apply {
                    width = sideButtonPx(tb)
                    height = width
                }
            }
            applyPlayerIconPadding()
            applySwapSkipSeek()
            clearLayout.style { buildPlayerBarBackground(d, ribbonColors, edgeBlend, prefs.playerBarBorderAlpha, barCornerPx) }
            clearLayout.spaceCenterButtons()
            b.controlsOverlay.post { updateHudBlurRegions() }
        }

        // Category tabs so only a compact set of controls shows at once (persisted across opens)
        val catNames = listOf("Bars", "Title", "Progress", "Seekbar", "Liquid", "Icons", "Play Core")
        var activeCat = prefs.playerCustomizeTab.coerceIn(0, 6)
        // Two short rows, so all names are visible without swiping and the popup can stay narrow.
        var restyle = {}
        val catTabs = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 18f * d
                setColor(ColorUtils.setAlphaComponent(palette.textSecondary, 30))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 48))
            }
        }
        val catContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val catViews = mutableListOf<TextView>()
        fun styleCatTabs(selIdx: Int) {
            catViews.forEachIndexed { idx, tv ->
                val sel = idx == selIdx
                tv.setTextColor(if (sel) Color.WHITE else palette.textSecondary)
                tv.background = if (sel) {
                    android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 999f * d
                        setColor(palette.primary)
                    }
                } else null
            }
        }
        fun addCatPair(left: View, right: View?) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            left.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = if (right != null) (8 * d).toInt() else 0
            }
            row.addView(left)
            if (right != null) {
                right.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (8 * d).toInt()
                }
                row.addView(right)
            }
            catContainer.addView(row)
        }
        fun circleToggle() = ToggleRow(this, "Circles Behind Title Icons", palette, textSp = 12f, read = { prefs.playerTitleIconCircles }) { on ->
            prefs.playerTitleIconCircles = on
            applyLive()
        }
        fun buildCat(idx: Int) {
            catContainer.removeAllViews()
            resetters.clear()
            when (idx) {
                0 -> {
                    addCatPair(
                        makeSliderCell("Both Bar Width", 50, 100, prefs.playerSeekWidthPct, 88, "%") {
                            prefs.playerSeekWidthPct = it; prefs.playerTopBarWidthPct = it; applyLive()
                        },
                        makeSliderCell("Both Bar Height", 40, 120, prefs.playerBottomBarHeightDp, 94, " dp") {
                            prefs.playerBottomBarHeightDp = it; prefs.playerTopBarHeightDp = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Bar Blur", 0, 200, prefs.playerBarBlurPct, 70, "%") {
                            prefs.playerBarBlurPct = it; applyLive()
                        },
                        makeSliderCell("Corner Radius", 0, 48, prefs.playerBarCornerRadiusDp, 48, " dp") {
                            prefs.playerBarCornerRadiusDp = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Bar Border", 0, 200, prefs.playerBarBorderAlpha, 55, "") {
                            prefs.playerBarBorderAlpha = it; applyLive()
                        },
                        makeSliderCell("Edge Blend", 0, 100, prefs.playerBarEdgeBlendPct, 0, "%") {
                            prefs.playerBarEdgeBlendPct = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Top Offset", 0, 120, prefs.playerTopBarOffsetDp, 0, " dp") {
                            prefs.playerTopBarOffsetDp = it; applyLive()
                        },
                        makeSliderCell("Bottom Offset", 0, 120, prefs.playerBottomBarOffsetDp, 0, " dp") {
                            prefs.playerBottomBarOffsetDp = it; applyLive()
                        }
                    )
                }
                1 -> {
                    addCatPair(
                        makeSliderCell("Title Icon Size", 28, 72, prefs.playerTitleIconSizeDp, 38, " dp") {
                            prefs.playerTitleIconSizeDp = it; applyLive()
                        },
                        makeSliderCell("Title Glyph", 50, 200, prefs.playerIconInnerScalePct, 100, "%") {
                            prefs.playerIconInnerScalePct = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Top Offset", 0, 120, prefs.playerTopBarOffsetDp, 0, " dp") {
                            prefs.playerTopBarOffsetDp = it; applyLive()
                        },
                        makeSliderCell("Bar Blur", 0, 200, prefs.playerBarBlurPct, 70, "%") {
                            prefs.playerBarBlurPct = it; applyLive()
                        }
                    )
                    val titleToggles = listOf(
                        "pip_window" to "PiP Win",
                        "audio" to "Audio",
                        "pip" to "Aspect",
                        "filters" to "Filters",
                        "subtitles" to "Subs",
                        "decoder" to "HW / SW"
                    )
                    val titleToggleRow = android.widget.HorizontalScrollView(this).apply {
                        isHorizontalScrollBarEnabled = false
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (6 * d).toInt() }
                    }
                    val titleToggleInner = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    titleToggles.forEach { (key, label) ->
                        val chip = TextView(this).apply {
                            textSize = 10.5f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { marginEnd = (6 * d).toInt() }
                            fun refresh() {
                                val vis = prefs.isTitleIconVisible(key)
                                text = if (vis) "✓ $label" else label
                                setTextColor(if (vis) Color.WHITE else palette.textSecondary)
                                background = android.graphics.drawable.GradientDrawable().apply {
                                    cornerRadius = 999f * d
                                    setColor(if (vis) palette.primary else ColorUtils.setAlphaComponent(palette.textSecondary, 34))
                                }
                            }
                            refresh()
                            setOnClickListener {
                                val show = !prefs.isTitleIconVisible(key)
                                prefs.setTitleIconVisible(key, show)
                                // All icons may be hidden by a double tap on the title; one that is switched on should show.
                                if (show) prefs.playerTitleBarIconsHidden = false
                                refresh()
                                applyTitleBarIconsVisibility()
                                applyLive()
                            }
                            resetters.add { refresh() }
                        }
                        titleToggleInner.addView(chip)
                    }
                    titleToggleRow.addView(titleToggleInner)
                    catContainer.addView(titleToggleRow)
                    catContainer.addView(circleToggle())
                }
                2 -> {
                    addCatPair(
                        makeSliderCell("Seek Thickness", 2, 16, prefs.progressThicknessDp, 6, " dp") {
                            prefs.progressThicknessDp = it; applyLive()
                        },
                        makeSliderCell("Bottom Offset", 0, 120, prefs.playerBottomBarOffsetDp, 0, " dp") {
                            prefs.playerBottomBarOffsetDp = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Bar Width", 50, 100, prefs.playerSeekWidthPct, 88, "%") {
                            prefs.playerSeekWidthPct = it; prefs.playerTopBarWidthPct = it; applyLive()
                        },
                        makeSliderCell("Edge Blend", 0, 100, prefs.playerBarEdgeBlendPct, 0, "%") {
                            prefs.playerBarEdgeBlendPct = it; applyLive()
                        }
                    )
                }
                3 -> {
                    fun captioned(caption: String, chips: View) = LinearLayout(this).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, (3 * d).toInt(), 0, (3 * d).toInt())
                        addView(TextView(this@PlayerActivity).apply {
                            text = caption
                            textSize = 11f
                            maxLines = 1
                            minWidth = (46 * d).toInt()
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(palette.textSecondary)
                            setPadding((2 * d).toInt(), 0, (6 * d).toInt(), 0)
                        })
                        addView(chips, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    }
                    val thumbNames = listOf("Stock", "Dot", "Pill", "Ring", "Glow", "None")
                    val thumbRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val thumbViews = mutableListOf<TextView>()
                    fun refreshThumbs(sel: Int) {
                        thumbViews.forEachIndexed { idx, tv ->
                            val s = idx == sel
                            tv.setTextColor(if (s) Color.WHITE else palette.textSecondary)
                            tv.background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(if (s) palette.primary else ColorUtils.setAlphaComponent(palette.textSecondary, 34))
                            }
                        }
                    }
                    thumbNames.forEachIndexed { idx, name ->
                        val chip = TextView(this).apply {
                            text = name
                            textSize = 10.5f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            gravity = Gravity.CENTER
                            maxLines = 1
                            setPadding((3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt(), (7 * d).toInt())
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (idx < thumbNames.lastIndex) marginEnd = (4 * d).toInt()
                            }
                            setOnClickListener {
                                prefs.playerSeekThumbStyle = idx
                                refreshThumbs(idx)
                                applyLive()
                            }
                        }
                        thumbViews.add(chip)
                        thumbRow.addView(chip)
                    }
                    refreshThumbs(prefs.playerSeekThumbStyle)
                    resetters.add { refreshThumbs(prefs.playerSeekThumbStyle) }
                    catContainer.addView(captioned("Thumb", thumbRow))

                    val barStyles = listOf(0 to "Classic", 5 to "Segments", 6 to "Liquid", 7 to "Color Glow")
                    val barScroll = android.widget.HorizontalScrollView(this).apply {
                        isHorizontalScrollBarEnabled = false
                        isFillViewport = true
                    }
                    val barRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val barViews = mutableListOf<TextView>()
                    fun refreshBars(sel: Int) {
                        barViews.forEachIndexed { idx, tv ->
                            val s = barStyles[idx].first == sel
                            tv.setTextColor(if (s) Color.WHITE else palette.textSecondary)
                            tv.background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(if (s) palette.primary else ColorUtils.setAlphaComponent(palette.textSecondary, 34))
                            }
                        }
                    }
                    barStyles.forEachIndexed { idx, (style, name) ->
                        val chip = TextView(this).apply {
                            text = name
                            textSize = 10.5f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            gravity = Gravity.CENTER
                            maxLines = 1
                            setPadding((8 * d).toInt(), (7 * d).toInt(), (8 * d).toInt(), (7 * d).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                            ).apply { if (idx < barStyles.lastIndex) marginEnd = (4 * d).toInt() }
                            setOnClickListener {
                                prefs.playerSeekBarStyle = style
                                refreshBars(style)
                                applyLive()
                            }
                        }
                        barViews.add(chip)
                        barRow.addView(chip)
                    }
                    barScroll.addView(barRow)
                    refreshBars(prefs.playerSeekBarStyle)
                    resetters.add { refreshBars(prefs.playerSeekBarStyle) }
                    catContainer.addView(captioned("Style", barScroll))

                    val chapterRow = ToggleRow(this, "Chapters on Seekbar", palette, textSp = 12f, read = { prefs.playerShowChapters }) { on ->
                        prefs.playerShowChapters = on
                        applySeekBarStyle()
                        applyLive()
                    }
                    resetters.add { chapterRow.refresh() }
                    catContainer.addView(chapterRow)
                }
                4 -> {
                    val glassToggleCell = ToggleRow(this, "Liquid Glass", palette, textSp = 12f, read = { prefs.playerLiquidGlassBlur }) { on ->
                        prefs.playerLiquidGlassBlur = on
                        syncRenderSurfaceMode()
                        applyLive()
                        b.controlsOverlay.post { updateHudBlurRegions() }
                    }
                    resetters.add { glassToggleCell.refresh() }
                    catContainer.addView(ToggleRow(this, "Clear Lens Glass", palette, textSp = 12f, read = { prefs.clearLensEnabled }) { on ->
                        prefs.clearLensEnabled = on
                        syncRenderSurfaceMode()
                        applyLive()
                        restyle()
                    })
                    addCatPair(
                        glassToggleCell,
                        makeSliderCell("Glass Effect", 0, 300, prefs.playerLiquidGlassIntensityPct, 75, "%") {
                            prefs.playerLiquidGlassIntensityPct = it
                            applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Glass Border", 0, 100, prefs.playerLiquidGlassBorderPct, 60, "%") {
                            prefs.playerLiquidGlassBorderPct = it
                            applyLive()
                        },
                        makeSliderCell("Bar Blur", 0, 200, prefs.playerBarBlurPct, 70, "%") {
                            prefs.playerBarBlurPct = it
                            applyLive()
                        }
                    )
                }
                5 -> {
                    var refreshPackBtn = {}
                    val packs = PlayerIconPack.PACK_LABELS.mapIndexed { i, label -> i to label }
                    catContainer.addView(packChooser("All icons", packs, { prefs.playerIconPack }) { prefs.playerIconPack = it })
                    catContainer.addView(packChooser("Icons right of the title", listOf(-1 to "Same") + packs, { prefs.playerTitleRightPack }) {
                        prefs.playerTitleRightPack = it
                        // The whole group changes, also icons that had a pack of their own.
                        titleRightKeys.forEach { key -> prefs.setPlayerIconPackOverride(key, -1) }
                        refreshPackBtn()
                    })
                    catContainer.addView(circleToggle())
                    addCatPair(
                        makeSliderCell("Title Icon Size", 28, 72, prefs.playerTitleIconSizeDp, 38, " dp") {
                            prefs.playerTitleIconSizeDp = it; applyLive()
                        },
                        makeSliderCell("Title Glyph", 50, 200, prefs.playerIconInnerScalePct, 100, "%") {
                            prefs.playerIconInnerScalePct = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Center Button", 70, 200, prefs.playerButtonSizeScalePct, 100, "%") {
                            prefs.playerButtonSizeScalePct = it; applyLive()
                        },
                        makeSliderCell("Center Glyph", 50, 200, prefs.playerCenterIconInnerScalePct, 100, "%") {
                            prefs.playerCenterIconInnerScalePct = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Other Buttons", 70, 200, prefs.playerSideBtnSizeScalePct, 100, "%") {
                            prefs.playerSideBtnSizeScalePct = it; applyLive()
                        },
                        makeSliderCell("Side Glyph", 50, 200, prefs.playerSideIconInnerScalePct, 100, "%") {
                            prefs.playerSideIconInnerScalePct = it; applyLive()
                        }
                    )
                    addCatPair(
                        makeSliderCell("Play Spacing", 0, 60, prefs.playerPlayGapDp, 14, " dp") {
                            prefs.playerPlayGapDp = it; applyLive()
                        },
                        makeSliderCell("Prev/Next Spacing", 0, 60, prefs.playerSideGapDp, 10, " dp") {
                            prefs.playerSideGapDp = it; applyLive()
                        }
                    )
                    val swapRow = ToggleRow(this, "Swap 10s ↔ Prev/Next", palette, textSp = 12f, read = { prefs.playerSwapSkipSeek }) { on ->
                        prefs.playerSwapSkipSeek = on
                        applyLive()
                    }
                    resetters.add { swapRow.refresh() }
                    catContainer.addView(swapRow)
                    addCatPair(
                        makeSliderCell("Vol/Bright Size", 70, 160, prefs.playerOsdSliderScalePct, 100, "%") {
                            prefs.playerOsdSliderScalePct = it
                        },
                        makeSliderCell("Vol/Bright Icon", 14, 36, prefs.playerOsdIconSizeDp, 22, " dp") {
                            prefs.playerOsdIconSizeDp = it
                        }
                    )
                    val perIcons = listOf(
                        "back" to "Back", "decoder" to "HW / SW", "pip_window" to "PiP Win", "audio" to "Audio",
                        "pip" to "Aspect", "filters" to "Filters", "subtitles" to "Subs",
                        "prev" to "Prev", "rew10" to "Rew10", "play_pause" to "Play",
                        "fwd10" to "Fwd10", "next" to "Next", "brightness" to "Bright", "volume" to "Vol"
                    )
                    val iconPickerRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (6 * d).toInt() }
                    }
                    val iconSpinner = android.widget.Spinner(this).apply {
                        adapter = android.widget.ArrayAdapter(
                            this@PlayerActivity,
                            android.R.layout.simple_spinner_dropdown_item,
                            perIcons.map { it.second }
                        )
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = (6 * d).toInt()
                        }
                    }
                    val btnPickFile = TextView(this).apply {
                        text = "Choose File"
                        textSize = 11f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        setPadding((12 * d).toInt(), (7 * d).toInt(), (12 * d).toInt(), (7 * d).toInt())
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(palette.primary)
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = (6 * d).toInt() }
                        setOnClickListener {
                            val key = perIcons[iconSpinner.selectedItemPosition.coerceIn(0, perIcons.lastIndex)].first
                            pendingCustomIconKey = key
                            pickCustomIconLauncher.launch(arrayOf("image/*"))
                        }
                    }
                    val btnResetIcon = TextView(this).apply {
                        text = "Clear"
                        textSize = 11f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(palette.textPrimary)
                        setPadding((10 * d).toInt(), (7 * d).toInt(), (10 * d).toInt(), (7 * d).toInt())
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(ColorUtils.setAlphaComponent(palette.textSecondary, 34))
                        }
                        setOnClickListener {
                            val key = perIcons[iconSpinner.selectedItemPosition.coerceIn(0, perIcons.lastIndex)].first
                            prefs.setPlayerCustomIconUri(key, null)
                            prefs.setPlayerIconPackOverride(key, -1)
                            refreshPackBtn()
                            applyPlayerIconPack()
                        }
                    }
                    val packShort = mapOf(-1 to "Auto", 0 to "Stock", 1 to "Plumpy", 2 to "Color", 3 to "Accent", 4 to "iOS")
                    val btnIconPackOv = TextView(this).apply {
                        textSize = 11f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(palette.textPrimary)
                        setPadding((10 * d).toInt(), (7 * d).toInt(), (10 * d).toInt(), (7 * d).toInt())
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(ColorUtils.setAlphaComponent(palette.textSecondary, 34))
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = (5 * d).toInt() }
                        refreshPackBtn = {
                            val key = perIcons[iconSpinner.selectedItemPosition.coerceIn(0, perIcons.lastIndex)].first
                            val ov = prefs.getPlayerIconPackOverride(key)
                            text = packShort[ov] ?: "Auto"
                        }
                        refreshPackBtn()
                        iconSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) { refreshPackBtn() }
                            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
                        }
                        setOnClickListener {
                            val key = perIcons[iconSpinner.selectedItemPosition.coerceIn(0, perIcons.lastIndex)].first
                            val cur = prefs.getPlayerIconPackOverride(key)
                            val next = if (cur >= 4) -1 else cur + 1
                            prefs.setPlayerCustomIconUri(key, null)
                            prefs.setPlayerIconPackOverride(key, next)
                            refreshPackBtn()
                            applyPlayerIconPack()
                        }
                        resetters.add { refreshPackBtn() }
                    }
                    iconPickerRow.addView(iconSpinner)
                    iconPickerRow.addView(btnIconPackOv)
                    iconPickerRow.addView(btnPickFile)
                    iconPickerRow.addView(btnResetIcon)
                    catContainer.addView(iconPickerRow)
                }
                else -> {
                    addCatPair(
                        makeSliderCell("Play Padding", 0, 24, prefs.playerPlayBtnPaddingDp, 0, " dp") {
                            prefs.playerPlayBtnPaddingDp = it; applyLive()
                        },
                        makeSliderCell("Core Size", 2, 24, prefs.playerPlayCoreInsetDp, 11, " dp") {
                            prefs.playerPlayCoreInsetDp = it; applyLive()
                        }
                    )
                    val coreRow = ToggleRow(this, "Color Circle Behind Play", palette, textSp = 12f, read = { prefs.playerPlayCoreEnabled }) { on ->
                        prefs.playerPlayCoreEnabled = on
                        applyLive()
                    }
                    resetters.add { coreRow.refresh() }
                    catContainer.addView(coreRow)
                    addCatPair(
                        makeSliderCell("Core Inset", 2, 24, prefs.playerPlayCoreInsetDp, 11, " dp") {
                            prefs.playerPlayCoreInsetDp = it; applyLive()
                        },
                        makeSliderCell("Core Opacity", 0, 100, prefs.playerPlayCoreBlurPct, 80, "%") {
                            prefs.playerPlayCoreBlurPct = it; applyLive()
                        }
                    )
                    val colorLabels = listOf("Accent", "Frost", "Glass", "Cyan", "Purple", "Pink", "Custom")
                    val colorRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (6 * d).toInt() }
                    }
                    val colorViews = mutableListOf<TextView>()
                    fun styleColors(sel: Int) {
                        colorViews.forEachIndexed { ci, tv ->
                            val active = ci == sel
                            val chipFill = if (active) {
                                if (ci == 6) prefs.playerPlayCoreCustomColorHex else palette.primary
                            } else ColorUtils.setAlphaComponent(palette.textSecondary, 28)
                            tv.setTextColor(if (active) Color.WHITE else palette.textSecondary)
                            tv.background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(chipFill)
                                setStroke(1, if (active) ColorUtils.setAlphaComponent(Color.WHITE, 120) else ColorUtils.setAlphaComponent(Color.WHITE, 48))
                            }
                        }
                    }
                    colorLabels.forEachIndexed { ci, cl ->
                        val tv = TextView(this).apply {
                            text = cl
                            textSize = 9.0f
                            maxLines = 1
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            gravity = Gravity.CENTER
                            setPadding((4 * d).toInt(), (7 * d).toInt(), (4 * d).toInt(), (7 * d).toInt())
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                if (ci < colorLabels.lastIndex) marginEnd = (3 * d).toInt()
                            }
                            setOnClickListener {
                                if (ci == 6) {
                                    val presetHexes = listOf(
                                        "#E11D48", "#F97316", "#EAB308", "#10B981", "#06B6D4",
                                        "#3B82F6", "#6366F1", "#9333EA", "#EC4899", "#FFFFFF", "#0F172A"
                                    )
                                    val colInput = android.widget.EditText(this@PlayerActivity).apply {
                                        setText(String.format("#%06X", 0xFFFFFF and prefs.playerPlayCoreCustomColorHex))
                                        setTextColor(palette.textPrimary)
                                        setHintTextColor(palette.textSecondary)
                                        hint = "#E11D48"
                                        isSingleLine = true
                                    }
                                    val swatchRow = LinearLayout(this@PlayerActivity).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        gravity = Gravity.CENTER
                                        setPadding(0, (6 * d).toInt(), 0, (10 * d).toInt())
                                    }
                                    presetHexes.take(7).forEach { hx ->
                                        val col = Color.parseColor(hx)
                                        swatchRow.addView(View(this@PlayerActivity).apply {
                                            val sz = (28 * d).toInt()
                                            layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (6 * d).toInt() }
                                            background = android.graphics.drawable.GradientDrawable().apply {
                                                shape = android.graphics.drawable.GradientDrawable.OVAL
                                                setColor(col)
                                                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 140))
                                            }
                                            setOnClickListener {
                                                colInput.setText(hx)
                                                prefs.playerPlayCoreCustomColorHex = col
                                                prefs.playerPlayCoreColorMode = 6
                                                prefs.playerPlayCoreEnabled = true
                                                styleColors(6)
                                                applyLive()
                                            }
                                        })
                                    }
                                    val pickBody = LinearLayout(this@PlayerActivity).apply {
                                        orientation = LinearLayout.VERTICAL
                                        addView(swatchRow)
                                        addView(colInput)
                                    }
                                    ThemeEngine.showStyledDialog(
                                        context = this@PlayerActivity,
                                        palette = palette,
                                        title = "Play Button Color",
                                        bodyView = pickBody,
                                        positiveText = "Apply",
                                        onPositive = {
                                            runCatching { Color.parseColor(colInput.text.toString().trim()) }
                                                .onSuccess { c ->
                                                    prefs.playerPlayCoreCustomColorHex = c
                                                    prefs.playerPlayCoreColorMode = 6
                                                    prefs.playerPlayCoreEnabled = true
                                                    styleColors(6)
                                                    applyLive()
                                                }
                                        },
                                        negativeText = "Cancel"
                                    )
                                } else {
                                    prefs.playerPlayCoreColorMode = ci
                                    styleColors(ci)
                                    applyLive()
                                }
                            }
                        }
                        colorViews.add(tv)
                        colorRow.addView(tv)
                    }
                    styleColors(prefs.playerPlayCoreColorMode)
                    resetters.add { styleColors(prefs.playerPlayCoreColorMode) }
                    catContainer.addView(colorRow)
                }
            }
        }
        val sideways = resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels
        // The popup covers part of the player, so a small live copy shows the part the open tab changes.
        val mirror = PlayerMirrorView(
            this, b.controlsOverlay,
            maxHeight = (110 * d).toInt(),
            video = { if (useGlShader) b.glSurfaceView else b.directSurfaceView },
            parts = {
                when (activeCat) {
                    1 -> listOf(b.playerTopBar)
                    2, 3 -> listOf(b.playerBottomBar)
                    5 -> listOf(b.playerTopBar, b.centerControls)
                    6 -> listOf(b.centerControls)
                    else -> listOf(b.playerTopBar, b.playerBottomBar)
                }
            }
        )
        // Long tabs scroll below the header, the preview and the tab names, which stay in place.
        val catScroll = object : android.widget.ScrollView(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val room = (resources.displayMetrics.heightPixels - 120 * d).toInt().coerceAtLeast((80 * d).toInt())
                val given = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) room else MeasureSpec.getSize(heightMeasureSpec)
                val mode = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(minOf(given, room), mode))
            }
        }.apply {
            isScrollbarFadingEnabled = false
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength((18 * d).toInt())
            scrollBarStyle = View.SCROLLBARS_OUTSIDE_INSET
            addView(catContainer)
        }
        val tabRows = List(2) {
            LinearLayout(this).also { row ->
                catTabs.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }
        catNames.forEachIndexed { idx, label ->
            val tv = TextView(this).apply {
                text = label
                textSize = 11.5f
                minHeight = (31 * d).toInt()
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    activeCat = idx
                    prefs.playerCustomizeTab = idx
                    styleCatTabs(idx)
                    buildCat(idx)
                    catScroll.scrollTo(0, 0)
                    mirror.refresh()
                }
            }
            catViews.add(tv)
            tabRows[idx / 4].addView(tv)
        }
        styleCatTabs(activeCat)
        buildCat(activeCat)

        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.setTitle(title)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        fun panel(): android.graphics.drawable.Drawable {
            val bgTop = ColorUtils.setAlphaComponent(
                if (palette.isDark) Color.parseColor("#181818") else Color.parseColor("#FFFFFF"),
                if (palette.isDark) 196 else 212
            )
            val bgBot = ColorUtils.setAlphaComponent(
                if (palette.isDark) Color.parseColor("#101010") else Color.parseColor("#F5F5F5"),
                if (palette.isDark) 180 else 196
            )
            return android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(bgTop, bgBot)
            ).apply {
                cornerRadius = 24f * d
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 58 else 110))
            }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            background = panel()
            elevation = 6f * d
        }

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // Top left, far from Done, so it is not hit by accident.
        val resetAll = TextView(this).apply {
            text = if (sideways) "↺  Reset" else "↺"
            contentDescription = "Reset all"
            textSize = if (sideways) 12f else 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            val sz = (31 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(if (sideways) LinearLayout.LayoutParams.WRAP_CONTENT else sz, sz)
            if (sideways) setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
            setOnClickListener {
                prefs.playerSeekWidthPct = 88
                prefs.playerTopBarWidthPct = 88
                prefs.playerBottomBarHeightDp = 94
                prefs.playerTopBarHeightDp = 94
                prefs.playerTopBarOffsetDp = 0
                prefs.playerBottomBarOffsetDp = 0
                prefs.playerBarBlurPct = 70
                prefs.playerLiquidGlassBlur = true
                prefs.playerLiquidGlassIntensityPct = 75
                prefs.playerLiquidGlassBorderPct = 60
                prefs.playerBarCornerRadiusDp = 48
                prefs.playerBarBorderAlpha = 55
                prefs.playerBarEdgeBlendPct = 0
                prefs.playerTitleIconSizeDp = 38
                prefs.progressThicknessDp = 6
                prefs.playerButtonSizeScalePct = 100
                prefs.playerSideBtnSizeScalePct = 100
                prefs.playerPlayGapDp = 14
                prefs.playerSideGapDp = 10
                prefs.playerIconInnerScalePct = 100
                prefs.playerCenterIconInnerScalePct = 100
                prefs.playerSideIconInnerScalePct = 100
                prefs.playerPlayCoreEnabled = false
                prefs.playerPlayCoreInsetDp = 11
                prefs.playerPlayCoreColorMode = 0
                prefs.playerPlayCoreBlurPct = 80
                prefs.playerSeekBarStyle = 0
                prefs.playerTitleIconCircles = true
                prefs.playerSwapSkipSeek = false
                buildCat(activeCat)
                applyLive()
            }
        }
        fun styleReset() {
            resetAll.setTextColor(palette.textPrimary)
            resetAll.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 99f * d
                setColor(ColorUtils.setAlphaComponent(palette.textPrimary, 26))
                setStroke(1, ColorUtils.setAlphaComponent(palette.textPrimary, 70))
            }
        }
        styleReset()
        buttons.addView(TextView(this).apply {
            text = "✓"
            contentDescription = "Done"
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            val sz = (31 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(palette.primary)
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 64))
            }
            setOnClickListener { dialog.dismiss() }
        })

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(catTabs, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (8 * d).toInt() })
            addView(buttons)
            if (!sideways) addView(resetAll, 0, LinearLayout.LayoutParams((31 * d).toInt(), (31 * d).toInt()).apply {
                gravity = Gravity.TOP
                marginEnd = (8 * d).toInt()
            })
        }

        fun addControls(to: LinearLayout) {
            to.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (4 * d).toInt()
            })
            // The weight lets it shrink to the space that is left.
            to.addView(catScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        if (sideways) {
            val controls = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addControls(this)
            }
            card.orientation = LinearLayout.HORIZONTAL
            card.gravity = Gravity.CENTER_VERTICAL
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(resetAll)
                addView(mirror, LinearLayout.LayoutParams((160 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (10 * d).toInt() })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.TOP
                marginEnd = (12 * d).toInt()
            })
            card.addView(controls, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            card.addView(mirror, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (8 * d).toInt()
            })
            addControls(card)
        }
        dialog.setContentView(card)
        setControlsVisible(true)
        handler.removeCallbacks(hideControlsRunnable)
        dialog.setOnDismissListener { if (isControlsVisible) scheduleHideControls() }
        dialog.window?.setDimAmount(0.16f)
        dialog.show()
        // Only the popup is frosted. The player around it stays sharp, so every change shows there too.
        fun frost() {
            val window = dialog.window ?: return
            if (ThemeEngine.frostWindow(this, window, palette, prefs)) {
                card.background = null
            } else {
                ThemeEngine.blurBehind(window, prefs)
                card.background = panel()
            }
        }
        frost()
        // Switching Clear Lens can swap dark and light writing, so the open popup follows.
        restyle = {
            val wasDark = palette.isDark
            applyPlayerTheme()
            if (palette.isDark != wasDark) {
                frost()
                styleReset()
                styleCatTabs(activeCat)
                handler.post { if (dialog.isShowing) buildCat(activeCat) }
            }
        }
        dialog.window?.setLayout(
            if (sideways) (resources.displayMetrics.widthPixels * 0.94f).toInt().coerceAtMost((580 * d).toInt())
            else (resources.displayMetrics.widthPixels * 0.92f).toInt().coerceAtMost((560 * d).toInt()),
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setControlsVisible(false)
            b.filterStudioSheet.visibility = View.GONE
            b.playerToolsSheet.visibility = View.GONE
            enterPictureInPictureMode(buildPipParams())
        } else {
            Toast.makeText(this, "PiP requires Android 8.0+", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) {
            setPictureInPictureParams(buildPipParams())
        }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val ratioFloat = if (cinemaBarsEnabled) {
            2.35f
        } else if (currentVideoSize.height > 0) {
            (currentVideoSize.width * currentVideoSize.pixelWidthHeightRatio) / currentVideoSize.height.toFloat()
        } else {
            16f / 9f
        }
        val clamped = ratioFloat.coerceIn(0.45f, 2.35f)
        val ratio = Rational((clamped * 1000f).roundToInt(), 1000)
        val isPlaying = showsPlaying()
        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_replay_10),
                "Rewind",
                "Rewind",
                PendingIntent.getBroadcast(this, 10, Intent(ACTION_PIP_REW).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
            ),
            RemoteAction(
                Icon.createWithResource(this, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                if (isPlaying) "Pause" else "Play",
                if (isPlaying) "Pause" else "Play",
                PendingIntent.getBroadcast(this, 11, Intent(ACTION_PIP_TOGGLE).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
            ),
            RemoteAction(
                Icon.createWithResource(this, R.drawable.ic_forward_10),
                "Forward",
                "Forward",
                PendingIntent.getBroadcast(this, 12, Intent(ACTION_PIP_FWD).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
            )
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            b.controlsOverlay.visibility = View.GONE
            b.filterStudioSheet.visibility = View.GONE
            b.playerToolsSheet.visibility = View.GONE
            b.btnUnlockCorner.visibility = View.GONE
            b.osdVerticalCard.visibility = View.GONE
            b.osdCenterCard.visibility = View.GONE
            b.pill2xSpeed.visibility = View.GONE
            scrubPreviewCard?.visibility = View.GONE
            b.cinemaBarTop.visibility = View.GONE
            b.cinemaBarBottom.visibility = View.GONE
            b.glSurfaceView.setPopupBlur(0f)
            b.glSurfaceView.setHudBlurRegions(FloatArray(0), FloatArray(0), 0, 0f)
            b.videoContainer.post { applyAspectAndZoom() }
        } else {
            b.videoContainer.post {
                applyAspectAndZoom()
                applyCinemaBars(cinemaBarsEnabled, animate = false)
                updateHudBlurRegions()
            }
            setControlsVisible(true)
        }
    }

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun rebindPlayerAfterBackground() {
        val oldP = exoPlayer ?: return
        if (oldP.currentMediaItem == null) return
        val wasPlaying = oldP.playWhenReady || PlayerHolder.isBackgroundServiceActive
        val pos = oldP.currentPosition.coerceAtLeast(0L)
        PlaybackLogger.log(
            this,
            "rebindPlayerAfterBackground: rebuilding ExoPlayer pos=$pos wasPlaying=$wasPlaying mode=${PlayerHolder.decoderMode} useGl=$useGlShader texAvail=${b.directSurfaceView.isAvailable}"
        )
        oldP.removeListener(playerListener)
        val newP = PlayerHolder.rebuildPlayer(applicationContext, PlayerHolder.decoderMode)
        exoPlayer = newP
        newP.addListener(playerListener)
        newP.playWhenReady = wasPlaying
        applySubtitleGate(newP)
        syncRenderSurfaceMode()
    }

    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) phoneHeat?.start()
    }

    override fun onResume() {
        super.onResume()
        PlayerHolder.setVideoEnabled(true)
        applyPlayerTheme()
        val returningFromStop = wasStopped
        wasStopped = false
        PlaybackLogger.log(
            this,
            "onResume: returningFromStop=$returningFromStop useGl=$useGlShader glReady=${glSurfaceReady != null} texAvail=${b.directSurfaceView.isAvailable}"
        )
        syncRenderSurfaceMode()
        if (returningFromStop) {
            if (useGlShader && glSurfaceReady == null) {
                pendingGlRebind = true
            } else {
                pendingGlRebind = false
                rebindPlayerAfterBackground()
            }
        }
        if (PlayerHolder.isBackgroundServiceActive) {
            stopService(Intent(this, BackgroundAudioService::class.java))
        }
        handler.post(progressTicker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(progressTicker)

        val p = exoPlayer
        PlaybackLogger.log(
            this,
            "onPause: pos=${p?.currentPosition} isPlaying=${p?.isPlaying} pip=$isInPictureInPictureMode bgPlay=$isBackgroundPlayEnabled finishing=$isFinishing"
        )
        if (p != null && videoUriString.isNotBlank()) {
            prefs.savePosition(videoUriString, p.currentPosition, p.duration)
        }

        if (isInPictureInPictureMode) {
            return
        }

        if (useGlShader) b.glSurfaceView.onPause()
        if (isBackgroundPlayEnabled && p?.isPlaying == true && !isFinishing) {
            PlayerHolder.clearSurface()
            PlayerHolder.setVideoEnabled(false)
            ContextCompat.startForegroundService(this, Intent(this, BackgroundAudioService::class.java))
        } else if (!isChangingConfigurations) {
            p?.pause()
        }
    }

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) phoneHeat?.stop()
        PlaybackLogger.log(this, "onStop: pip=$isInPictureInPictureMode cfgChange=$isChangingConfigurations")
        if (!isInPictureInPictureMode && !isChangingConfigurations) {
            wasStopped = true
        }
    }

    private val noisyAudioReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                exoPlayer?.pause()
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        val p = exoPlayer
        when (keyCode) {
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> {
                p?.play()
                return true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_PAUSE,
            android.view.KeyEvent.KEYCODE_MEDIA_STOP -> {
                p?.pause()
                return true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            android.view.KeyEvent.KEYCODE_HEADSETHOOK -> {
                if (p != null) {
                    togglePlay(p)
                }
                return true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> {
                playNextVideo(1)
                return true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                playNextVideo(-1)
                return true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                seekBy(prefs.doubleTapSeekSec * 1000L)
                return true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                seekBy(-prefs.doubleTapSeekSec * 1000L)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { scrubRetriever?.release() }
        scrubRetriever = null
        runCatching { scrubExecutor.shutdownNow() }
        try {
            unregisterReceiver(pipActionReceiver)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(noisyAudioReceiver)
        } catch (_: Exception) {
        }
        exoPlayer?.removeListener(playerListener)
        if (isFinishing) {
            PlayerHolder.onNextTrack = null
            PlayerHolder.onPrevTrack = null
            PlayerHolder.onSeekDelta = null
        }
        if (isFinishing && !isBackgroundPlayEnabled) {
            PlayerHolder.releaseAll()
        }
        super.onDestroy()
    }

    private data class ToolItem(
        val label: String,
        val active: Boolean,
        val onClick: () -> Unit
    )

    companion object {
        const val EXTRA_URI = "extra_uri"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PATH = "extra_path"
        const val EXTRA_START_OVER = "extra_start_over"

        private const val ACTION_PIP_TOGGLE = "com.sauravultra.ultramx.PIP_TOGGLE"
        private const val ACTION_PIP_REW = "com.sauravultra.ultramx.PIP_REW"
        private const val ACTION_PIP_FWD = "com.sauravultra.ultramx.PIP_FWD"
    }
}
