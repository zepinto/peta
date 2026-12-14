package com.zepinto.peta

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val lang: Lang,
    val musicOn: Boolean = true,
    val names: List<String> = emptyList(),
    val settings: Settings = Settings(),
    /** How many topics each pack has. */
    val counts: Map<Deck, Int> = emptyMap(),
    val game: Game? = null,
)

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("peta", Context.MODE_PRIVATE)
    private val sfx = Sfx(app)
    private val music = Music(app)

    private val topics: Map<Deck, List<Topic>> = Deck.entries.associateWith { deck ->
        runCatching { app.assets.open("topics/${deck.key}.txt").bufferedReader().use { Topics.parse(deck, it.readText()) } }.getOrDefault(emptyList())
    }

    /** Topics already dealt, oldest first, so that a new game brings the ones not seen lately. */
    private val seen = (prefs.getString(KEY_SEEN, "") ?: "").split('\n').filter { it.isNotEmpty() }.toMutableList()

    private val _state = MutableStateFlow(
        UiState(
            lang = Lang.fromCode(prefs.getString(KEY_LANG, null)) ?: Lang.deviceDefault(),
            musicOn = prefs.getBoolean(KEY_MUSIC, true),
            names = (prefs.getString(KEY_NAMES, "") ?: "").split('\n').filter { it.isNotBlank() },
            settings = Settings(
                decks = (prefs.getString(KEY_DECKS, null)?.split(',')?.mapNotNull { k -> Deck.entries.firstOrNull { it.key == k } }?.toSet()) ?: Settings().decks,
                voting = Voting.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) } ?: Voting.SECRET,
                rounds = prefs.getInt(KEY_ROUNDS, 1).takeIf { it in Settings.ROUND_OPTIONS } ?: 1,
            ),
            counts = topics.mapValues { it.value.size },
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        music.setEnabled(_state.value.musicOn)
        viewModelScope.launch {
            _state.map { if (it.game == null) Music.Track.LOBBY else Music.Track.PARTY }.distinctUntilChanged().collect { music.play(it) }
        }
    }

    fun play(cue: Cue, rate: Float = 1f) = sfx.play(cue, rate)

    fun setMusic(on: Boolean) {
        _state.update { it.copy(musicOn = on) }
        music.setEnabled(on)
        prefs.edit().putBoolean(KEY_MUSIC, on).apply()
    }

    fun onPause() = music.pause()
    fun onResume() = music.resume()

    fun setLanguage(lang: Lang) {
        sfx.play(Cue.SELECT)
        _state.update { it.copy(lang = lang) }
        prefs.edit().putString(KEY_LANG, lang.code).apply()
    }

    // ---- setting up

    fun addPlayer(raw: String): Boolean {
        if (!Engine.canAdd(_state.value.names, raw)) {
            sfx.play(Cue.ERROR)
            return false
        }
        sfx.play(Cue.POP)
        setNames(_state.value.names + Engine.cleanName(raw))
        return true
    }

    fun removePlayer(index: Int) {
        sfx.play(Cue.REMOVE)
        setNames(_state.value.names.filterIndexed { i, _ -> i != index })
    }

    private fun setNames(names: List<String>) {
        _state.update { it.copy(names = names) }
        prefs.edit().putString(KEY_NAMES, names.joinToString("\n")).apply()
    }

    private fun setSettings(change: (Settings) -> Settings) {
        sfx.play(Cue.SELECT)
        _state.update { it.copy(settings = change(it.settings)) }
        val s = _state.value.settings
        prefs.edit().putString(KEY_DECKS, s.decks.joinToString(",") { it.key }).putString(KEY_MODE, s.voting.name).putInt(KEY_ROUNDS, s.rounds).apply()
    }

    fun toggleDeck(deck: Deck) = setSettings { it.copy(decks = if (deck in it.decks) it.decks - deck else it.decks + deck) }
    fun setVoting(voting: Voting) = setSettings { it.copy(voting = voting) }
    fun setRounds(n: Int) = setSettings { it.copy(rounds = n) }

    // ---- playing

    fun start() {
        val st = _state.value
        if (!Engine.canStart(st.names, st.settings)) return
        // topics never dealt come first (shuffled), then the ones dealt longest ago
        val all = st.settings.decks.flatMap { topics[it].orEmpty() }
        val fresh = all.filter { it.key !in seen }.shuffled()
        val old = all.filter { it.key in seen }.sortedBy { seen.indexOf(it.key) }
        sfx.play(Cue.DEAL)
        _state.update { it.copy(game = Engine.start(st.names, st.settings, fresh + old)) }
    }

    private fun change(cue: Cue? = null, step: (Game) -> Game) {
        val game = _state.value.game ?: return
        val next = step(game)
        if (next === game) return
        cue?.let { sfx.play(it) }
        _state.update { it.copy(game = next) }
    }

    fun ready() = change(Cue.FLIP, Engine::ready)

    fun swap(slot: Int) = change(Cue.SLIDE) { Engine.swap(it, slot) }

    fun write(texts: List<String>, lie: Int) {
        _state.value.game?.hand?.forEach(::remember)
        change(Cue.GO) { Engine.write(it, texts, lie) }
    }

    /** The statements have been read: the guessing starts. */
    fun guess() {
        change(Cue.HIDE, Engine::guess)
        if (_state.value.game?.phase == Phase.REVEAL) sfx.play(Cue.DRUMROLL)
    }

    fun vote(statement: Int) {
        change(Cue.SELECT) { Engine.vote(it, statement) }
        if (_state.value.game?.phase == Phase.REVEAL) sfx.play(Cue.DRUMROLL)
    }

    fun mark(player: Int) = change(Cue.SELECT) { Engine.mark(it, player) }

    fun next() {
        change(Cue.SLIDE, Engine::next)
        if (_state.value.game?.phase == Phase.OVER) sfx.play(Cue.WIN)
    }

    fun again() {
        _state.update { it.copy(game = null) }
        start()
    }

    fun quit() {
        _state.update { it.copy(game = null) }
    }

    private fun remember(topic: Topic) {
        seen.remove(topic.key)
        seen.add(topic.key)
        prefs.edit().putString(KEY_SEEN, seen.joinToString("\n")).apply()
    }

    override fun onCleared() {
        sfx.release()
        music.release()
    }

    private companion object {
        const val KEY_LANG = "lang"
        const val KEY_MUSIC = "music"
        const val KEY_NAMES = "names"
        const val KEY_DECKS = "decks"
        const val KEY_MODE = "mode"
        const val KEY_ROUNDS = "rounds"
        const val KEY_SEEN = "seen"
    }
}
