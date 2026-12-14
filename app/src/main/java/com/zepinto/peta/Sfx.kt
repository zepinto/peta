package com.zepinto.peta

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

enum class Cue(val res: Int) {
    /** A button press. */
    TAP(R.raw.sfx_tap),
    /** A team joined the list. */
    POP(R.raw.sfx_pop),
    REMOVE(R.raw.sfx_remove),
    ERROR(R.raw.sfx_error),
    SELECT(R.raw.sfx_select),
    /** The game starts: the deck is shuffled. */
    DEAL(R.raw.sfx_deal),
    /** The card turns over and the clock starts. */
    FLIP(R.raw.sfx_flip),
    GO(R.raw.sfx_go),
    /** The team guessed the word. */
    CORRECT(R.raw.sfx_correct),
    /** The word was skipped: the next card slides in. */
    SLIDE(R.raw.sfx_slide),
    /** The card is laid face down (the turn is paused). */
    HIDE(R.raw.sfx_hide),
    /** One of the last ten seconds, and one line of the final ranking. */
    TICK(R.raw.sfx_tick),
    TIME_UP(R.raw.sfx_timeup),
    DRUMROLL(R.raw.sfx_drumroll),
    WIN(R.raw.sfx_win),
}

private val gameAudio: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_GAME)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

/** The game's sound effects (made with ElevenLabs, see tools/audio.json), loaded once and played from memory. */
class Sfx(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(gameAudio).build()
    private val ids = Cue.entries.associateWith { pool.load(context, it.res, 1) }

    /** [rate] changes the pitch: 1 is as recorded, 2 an octave up, 0.5 an octave down. */
    fun play(cue: Cue, rate: Float = 1f) {
        // a sound that fails to load or play must never break the game
        ids[cue]?.let { pool.play(it, 1f, 1f, 1, 0, rate.coerceIn(0.5f, 2f)) }
    }

    fun release() = pool.release()
}

/** The background music: one looping track at a time, faded in and out when it changes. */
class Music(private val context: Context) {
    enum class Track(val res: Int) { LOBBY(R.raw.music_lobby), PARTY(R.raw.music_party) }

    private var player: MediaPlayer? = null
    private var current: Track? = null
    private var wanted: Track? = null
    private var enabled = true
    private var paused = false
    private var tempo = 1f

    /**
     * How fast the track plays: 1 is as recorded. The turn's music speeds up (and rises a little in pitch) as the
     * clock runs down, so everybody hears how much time is left.
     */
    fun setTempo(speed: Float) {
        tempo = speed.coerceIn(0.5f, 2f)
        player?.let { applyTempo(it) }
    }

    private fun applyTempo(p: MediaPlayer) {
        // setting the speed of a player that is not playing would start it
        runCatching { if (p.isPlaying) p.playbackParams = p.playbackParams.setSpeed(tempo).setPitch(1f + (tempo - 1f) * 0.25f) }
    }

    /** The track for this moment of the game, or null for silence. */
    fun play(track: Track?) {
        wanted = track
        apply()
    }

    fun setEnabled(on: Boolean) {
        enabled = on
        apply()
    }

    /** The app went to the background. */
    fun pause() {
        paused = true
        player?.takeIf { it.isPlaying }?.pause()
    }

    fun resume() {
        paused = false
        val p = player
        if (p != null) { p.start(); applyTempo(p) } else apply()
    }

    fun release() {
        player?.release()
        player = null
        current = null
    }

    private fun apply() {
        val target = wanted.takeIf { enabled }
        if (target == current && (player != null || target == null)) return
        player?.let { fadeOut(it) }
        player = null
        current = target
        if (target == null || paused) return
        player = try {
            MediaPlayer.create(context, target.res, gameAudio, 0)?.apply {
                isLooping = true
                setVolume(0f, 0f)
                start()
            }
        } catch (_: Exception) {
            null
        }
        player?.let { applyTempo(it); fadeIn(it) }
    }

    private fun fade(p: MediaPlayer, from: Float, to: Float, ms: Long, end: (() -> Unit)? = null) {
        ValueAnimator.ofFloat(from, to).apply {
            duration = ms
            addUpdateListener { v -> runCatching { (v.animatedValue as Float).let { p.setVolume(it, it) } } }
            if (end != null) addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = end()
            })
            start()
        }
    }

    private fun fadeIn(p: MediaPlayer) = fade(p, 0f, VOLUME, 900)

    private fun fadeOut(p: MediaPlayer) = fade(p, VOLUME, 0f, 500) { runCatching { p.release() } }

    private companion object {
        const val VOLUME = 0.55f
    }
}
