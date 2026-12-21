package io.github.chi20253032.bingo.audio

import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.github.chi20253032.bingo.Lang
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.data.VoiceStyle
import io.github.chi20253032.bingo.tr
import io.github.chi20253032.bingo.data.UserTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/** BGM (synth or user file), SFX and speech. Main-thread API. */
class AudioEngine(private val context: Context) {
    val synth = Synth()
    private var player: ExoPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    data class Now(val id: String? = null, val playing: Boolean = false)
    private val _now = MutableStateFlow(Now(id = BUILTIN_TRACKS.first().id))
    val now: StateFlow<Now> = _now

    var volume = 0.5f; private set
    var duckEnabled = true
    var loop = true
        set(v) { field = v; player?.repeatMode = if (v) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    var sfxEnabled = true
    private var ducked = false

    fun setVolume(v: Float) { volume = v; applyVolume() }

    private fun applyVolume() {
        val v = if (ducked && duckEnabled) volume * 0.25f else volume
        synth.bgmGain = v * v * 0.9f
        player?.volume = v
    }

    fun duck(on: Boolean) { ducked = on; applyVolume() }

    fun playBuiltin(id: String) {
        val t = BUILTIN_TRACKS.firstOrNull { it.id == id } ?: return
        player?.pause()
        applyVolume()
        synth.playTrack(t)
        _now.value = Now(id, true)
    }

    fun playUser(track: UserTrack) {
        synth.stopTrack()
        val p = player ?: ExoPlayer.Builder(context).build().also { player = it }
        p.setMediaItem(MediaItem.fromUri(Uri.parse(track.uri)))
        p.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        p.prepare(); applyVolume(); p.play()
        _now.value = Now(track.uri, true)
    }

    fun toggle(userTracks: List<UserTrack>) {
        val n = _now.value
        if (n.playing) stop() else play(n.id, userTracks)
    }

    fun play(id: String?, userTracks: List<UserTrack>) {
        val user = userTracks.firstOrNull { it.uri == id }
        if (user != null) playUser(user) else playBuiltin(id ?: BUILTIN_TRACKS.first().id)
    }

    fun stop() {
        synth.stopTrack(); player?.pause()
        _now.value = _now.value.copy(playing = false)
    }

    fun select(id: String) { _now.value = _now.value.copy(id = id) }

    // ---------------- sfx & voice ----------------
    fun roll(seconds: Double) { if (sfxEnabled) synth.sfxRoll(seconds) }
    fun hit() { if (sfxEnabled) synth.sfxHit() }
    fun open() { if (sfxEnabled) synth.sfxOpen() }
    fun reach() { if (sfxEnabled) synth.sfxReach() }
    fun bingo() { if (sfxEnabled) synth.sfxBingo() }

    var voice = VoiceStyle.NORMAL

    fun speak(n: Int, max: Int = Bingo.MAX) {
        val t = tts ?: TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) say(n, max)
        }.also { tts = it }
        if (ttsReady) say(n, max)
    }

    private fun say(n: Int, max: Int) {
        val t = tts ?: return
        t.language = if (Lang.en) Locale.US else Locale.JAPANESE
        t.setSpeechRate(voice.rate); t.setPitch(voice.pitch)
        val l = Bingo.letterOf(n, max)
        t.speak(tr("${l}の、$n", "$l, $n"), TextToSpeech.QUEUE_FLUSH, null, "n$n")
    }

    fun release() {
        synth.stopTrack()
        player?.release(); player = null
        tts?.shutdown(); tts = null
    }
}
