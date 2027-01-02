package com.sauravultra.ultramx.player

import android.os.SystemClock
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink

/**
 * The sound is the clock of the video. After every jump it needs a moment to come out of the speaker, over Bluetooth
 * about a quarter of a second, and until then the picture stood still. Here the clock starts right away at half
 * speed and the sound catches up with it, so the picture keeps moving and both are together again shortly after.
 */
class SoftStartAudioSink(
    sink: AudioSink,
    private val nowUs: () -> Long = { SystemClock.elapsedRealtimeNanos() / 1000L },
    private val onCaughtUp: (waitedMs: Long) -> Unit = {}
) : ForwardingAudioSink(sink) {

    private var playing = false
    private var starting = true
    private var startUs = NONE
    private var startPositionUs = 0L
    private var soundWaitUs = NONE
    private var speed = 1f

    private fun startAgain() {
        starting = true
        startUs = NONE
        soundWaitUs = NONE
    }

    override fun play() {
        super.play()
        if (!playing) startAgain()
        playing = true
    }

    override fun pause() {
        super.pause()
        playing = false
    }

    override fun flush() {
        super.flush()
        startAgain()
    }

    override fun reset() {
        super.reset()
        playing = false
        startAgain()
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        super.setPlaybackParameters(playbackParameters)
        speed = playbackParameters.speed
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val sound = super.getCurrentPositionUs(sourceEnded)
        if (!starting || !playing || sound == AudioSink.CURRENT_POSITION_NOT_SET) return sound
        val now = nowUs()
        if (startUs == NONE) {
            startUs = now
            startPositionUs = sound
            return sound
        }
        val waited = now - startUs
        if (soundWaitUs == NONE && sound > startPositionUs) soundWaitUs = waited
        val ahead = startPositionUs + (waited * speed * PACE).toLong()
        if (sound >= ahead && waited > 0L || sourceEnded || waited > GIVE_UP_US) {
            starting = false
            onCaughtUp((if (soundWaitUs == NONE) waited else soundWaitUs) / 1000L)
            return sound
        }
        // Never so far ahead of the sound that lips and voice come apart noticeably.
        return minOf(ahead, maxOf(sound, startPositionUs) + MAX_LEAD_US)
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        const val PACE = 0.5f
        const val MAX_LEAD_US = 180_000L
        const val GIVE_UP_US = 4_000_000L
    }
}
