package io.github.chi20253032.bingo.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import io.github.chi20253032.bingo.core.Player
import io.github.chi20253032.bingo.core.Rules
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore("bingo")

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class Language { AUTO, JA, EN }
enum class VoiceStyle(val rate: Float, val pitch: Float) { NORMAL(1f, 1f), SLOW(.7f, 1f), HIGH(1.05f, 1.6f), LOW(.95f, .6f) }
enum class ThemeStyle { TONAL, VIBRANT, EXPRESSIVE }

data class Settings(
    val useWallpaperColor: Boolean = true,
    val seed: Long = 0xFF6750A4,
    val style: ThemeStyle = ThemeStyle.EXPRESSIVE,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val animation: Boolean = true,
    val sfx: Boolean = true,
    val voice: Boolean = false,
    val bgmVolume: Float = 0.5f,
    val bgmDuck: Boolean = true,
    val bgmLoop: Boolean = true,
    val name: String = "",
    val language: Language = Language.AUTO,
    val voiceStyle: VoiceStyle = VoiceStyle.NORMAL,
    val autoSec: Int = 10,
    val bigNumbers: Boolean = false,
    val marks: Boolean = false,
)

@Serializable data class HostState(
    val code: String, val drawn: List<Int> = emptyList(), val game: String? = null, val rules: Rules = Rules(), val prizes: List<String> = emptyList(),
    val players: List<Player> = emptyList(), val announced: List<String> = emptyList(), val banned: List<String> = emptyList(), val renamed: List<String> = emptyList(),
)
@Serializable data class PlayState(
    val card: List<Int> = emptyList(), val pid: String, val drawn: List<Int> = emptyList(), // `card`: written by 1.x
    val cards: List<List<Int>> = emptyList(), val game: String? = null, val rules: Rules = Rules(),
)
@Serializable data class PastWinner(val name: String, val at: Int, val prize: String? = null)
@Serializable data class PastGame(val at: Long, val online: Boolean, val rules: Rules, val drawn: List<Int>, val players: Int, val winners: List<PastWinner>)
@Serializable data class UserTrack(val uri: String, val name: String)

class Store(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object K {
        val wallpaper = booleanPreferencesKey("wallpaper")
        val seed = stringPreferencesKey("seed")
        val style = stringPreferencesKey("style")
        val mode = stringPreferencesKey("mode")
        val anim = booleanPreferencesKey("anim")
        val sfx = booleanPreferencesKey("sfx")
        val voice = booleanPreferencesKey("voice")
        val vol = floatPreferencesKey("bgmVol")
        val duck = booleanPreferencesKey("bgmDuck")
        val loop = booleanPreferencesKey("bgmLoop")
        val name = stringPreferencesKey("name")
        val tracks = stringPreferencesKey("tracks")
        val lang = stringPreferencesKey("lang")
        val voiceStyle = stringPreferencesKey("voiceStyle")
        val autoSec = stringPreferencesKey("autoSec")
        val big = booleanPreferencesKey("big")
        val marks = booleanPreferencesKey("marks")
        val history = stringPreferencesKey("history")
        fun host(online: Boolean) = stringPreferencesKey(if (online) "host.online" else "host.offline")
        fun play(code: String) = stringPreferencesKey("play.$code")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        val d = Settings()
        Settings(
            useWallpaperColor = p[K.wallpaper] ?: d.useWallpaperColor,
            seed = p[K.seed]?.toLongOrNull() ?: d.seed,
            style = p[K.style]?.let { runCatching { ThemeStyle.valueOf(it) }.getOrNull() } ?: d.style,
            mode = p[K.mode]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.mode,
            animation = p[K.anim] ?: d.animation,
            sfx = p[K.sfx] ?: d.sfx,
            voice = p[K.voice] ?: d.voice,
            bgmVolume = p[K.vol] ?: d.bgmVolume,
            bgmDuck = p[K.duck] ?: d.bgmDuck,
            bgmLoop = p[K.loop] ?: d.bgmLoop,
            name = p[K.name] ?: d.name,
            language = p[K.lang]?.let { runCatching { Language.valueOf(it) }.getOrNull() } ?: d.language,
            voiceStyle = p[K.voiceStyle]?.let { runCatching { VoiceStyle.valueOf(it) }.getOrNull() } ?: d.voiceStyle,
            autoSec = p[K.autoSec]?.toIntOrNull() ?: d.autoSec,
            bigNumbers = p[K.big] ?: d.bigNumbers,
            marks = p[K.marks] ?: d.marks,
        )
    }

    suspend fun update(transform: (Settings) -> Settings) {
        val s = transform(settings.first())
        context.dataStore.edit { p ->
            p[K.wallpaper] = s.useWallpaperColor; p[K.seed] = s.seed.toString(); p[K.style] = s.style.name; p[K.mode] = s.mode.name
            p[K.anim] = s.animation; p[K.sfx] = s.sfx; p[K.voice] = s.voice
            p[K.vol] = s.bgmVolume; p[K.duck] = s.bgmDuck; p[K.loop] = s.bgmLoop; p[K.name] = s.name
            p[K.lang] = s.language.name; p[K.voiceStyle] = s.voiceStyle.name; p[K.autoSec] = s.autoSec.toString(); p[K.big] = s.bigNumbers; p[K.marks] = s.marks
        }
    }

    suspend fun loadHost(online: Boolean): HostState? = read(K.host(online))
    suspend fun saveHost(online: Boolean, s: HostState) = write(K.host(online), s)
    suspend fun loadPlay(code: String): PlayState? = read(K.play(code))
    suspend fun savePlay(code: String, s: PlayState) = write(K.play(code), s)

    val tracks: Flow<List<UserTrack>> = context.dataStore.data.map { p ->
        p[K.tracks]?.let { runCatching { json.decodeFromString<List<UserTrack>>(it) }.getOrNull() } ?: emptyList()
    }
    suspend fun saveTracks(list: List<UserTrack>) = context.dataStore.edit { it[K.tracks] = json.encodeToString(list) }

    val history: Flow<List<PastGame>> = context.dataStore.data.map { p ->
        p[K.history]?.let { runCatching { json.decodeFromString<List<PastGame>>(it) }.getOrNull() } ?: emptyList()
    }
    suspend fun addHistory(g: PastGame) { write(K.history, (listOf(g) + history.first()).take(100)) }
    suspend fun clearHistory() { context.dataStore.edit { it.remove(K.history) } }

    private suspend inline fun <reified T> read(key: Preferences.Key<String>): T? =
        context.dataStore.data.first()[key]?.let { runCatching { json.decodeFromString<T>(it) }.getOrNull() }

    private suspend inline fun <reified T> write(key: Preferences.Key<String>, value: T) {
        context.dataStore.edit { it[key] = json.encodeToString(value) }
    }
}
