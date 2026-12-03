package org.jellyfin.mobile.utils

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.getSystemService
import androidx.media3.common.Player

/**
 * Audio focus handled the way TikTok's feed player does it (TikTok 47.1.4, read with REA:
 * `SimAudioFocusManager` / its player callback):
 *
 * - Focus is requested with the plain legacy call: `requestAudioFocus(listener, STREAM_MUSIC, AUDIOFOCUS_GAIN)`.
 *   No special audio usage, no rerouting, no audio mode checks.
 * - Any focus change is reduced to one flag: gained (1..4) or lost (anything else).
 * - On a loss the player is **never paused**. Its own volume is saved and set to `saved * DUCK_FACTOR`;
 *   TikTok's factor defaults to 1.0, so during a phone call playback simply continues at full volume.
 * - When focus comes back the saved volume is restored.
 *
 * Only the player's own gain is touched; the system media volume is left to the volume keys (see MainActivity).
 */
class TikTokAudioFocus(
    context: Context,
    private val player: Player,
) : AudioManager.OnAudioFocusChangeListener, Player.Listener {
    private val audioManager: AudioManager = context.getSystemService()!!
    private val mainHandler = Handler(Looper.getMainLooper())

    private var holdsFocus = false

    /** The player volume saved at the last focus loss, or -1 when nothing is saved. */
    private var savedVolume = NO_VOLUME

    init {
        player.addListener(this)
        if (player.playWhenReady) requestFocus()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) requestFocus() else abandonFocus()
    }

    override fun onAudioFocusChange(focusChange: Int) {
        // Focus callbacks can arrive on a binder thread; the player lives on the main thread
        mainHandler.post { onFocus(gained = focusChange in AudioManager.AUDIOFOCUS_GAIN..AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE) }
    }

    private fun onFocus(gained: Boolean) {
        holdsFocus = gained
        if (gained) {
            if (savedVolume > 0f) player.volume = savedVolume
            savedVolume = NO_VOLUME
        } else if (savedVolume < 0f) {
            val current = player.volume
            savedVolume = current
            if (current > 0f) player.volume = current * DUCK_FACTOR
        }
    }

    private fun requestFocus() {
        if (holdsFocus) return
        @Suppress("DEPRECATION")
        val result = audioManager.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        // Refused (e.g. a call is active): keep playing anyway, exactly as on a loss
        onFocus(gained = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
    }

    private fun abandonFocus() {
        @Suppress("DEPRECATION")
        audioManager.abandonAudioFocus(this)
        holdsFocus = false
        if (savedVolume > 0f) player.volume = savedVolume
        savedVolume = NO_VOLUME
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        player.removeListener(this)
        abandonFocus()
    }

    private companion object {
        /** TikTok's default duck factor: playback keeps its full volume on a focus loss. */
        const val DUCK_FACTOR = 1.0f
        const val NO_VOLUME = -1f
    }
}

/**
 * The volume keys while the player is open, like TikTok's feed (`AudioControlView`): every press changes the media
 * volume by a fifteenth of its range, with no system volume panel, whether or not a call is active. Without this,
 * during a call the keys would change the call volume instead of what you hear from the video.
 *
 * @return the new media volume level
 */
fun AudioManager.stepMediaVolume(raise: Boolean): Int {
    val max = getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val step = (max / 15).coerceAtLeast(1)
    val current = getStreamVolume(AudioManager.STREAM_MUSIC)
    val target = (if (raise) current + step else current - step).coerceIn(0, max)
    setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE)
    return target
}
