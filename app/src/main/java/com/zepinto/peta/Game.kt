package com.zepinto.peta

import kotlin.random.Random

/** The packs of topics, from small talk to what is only told to close friends. */
enum class Deck(val key: String, val emoji: String) {
    LIGHT("light", "🌤️"),
    DEEPER("deeper", "💬"),
    SPICY("spicy", "🌶️"),
}

/** Something a player says a thing about themselves on ("My first job"), in every language of the game. */
data class Topic(val deck: Deck, val text: Map<Lang, String>) {
    val key: String get() = text.getValue(Lang.EN)
    fun say(lang: Lang) = text[lang] ?: text.getValue(Lang.EN)
}

object Topics {
    /** Blocks of three lines (en:, pt:, es:) separated by empty lines. A block missing a language is left out. */
    fun parse(deck: Deck, text: String): List<Topic> =
        text.replace("\r", "").split(Regex("\n\\s*\n")).mapNotNull { block ->
            val lines = block.lines().mapNotNull { line ->
                val lang = Lang.fromCode(line.substringBefore(':').trim()) ?: return@mapNotNull null
                val said = line.substringAfter(':').trim()
                if (said.isEmpty()) null else lang to said
            }.toMap()
            if (lines.size == Lang.entries.size) Topic(deck, lines) else null
        }
}

/** How the others say which statement they think is the fib. */
enum class Voting {
    /** The phone goes round and everybody votes without the others seeing. */
    SECRET,

    /** On the count of three everybody shows one, two or three fingers; the group then marks who was right. */
    FINGERS,
}

data class Settings(val decks: Set<Deck> = setOf(Deck.LIGHT, Deck.DEEPER), val voting: Voting = Voting.SECRET, val rounds: Int = 1) {
    companion object {
        val ROUND_OPTIONS = listOf(1, 2, 3)
    }
}

enum class Phase { PASS_TELLER, WRITE, READ, PASS_VOTER, VOTE, REVEAL, OVER }

data class Statement(val topic: Topic, val text: String, val lie: Boolean)

/** [caught] is how many fibs the player spotted, [fooled] how many guesses their own fibs got past. */
data class Player(val name: String, val score: Int = 0, val caught: Int = 0, val fooled: Int = 0)

data class Game(
    val players: List<Player>,
    val settings: Settings,
    /** The order the players tell in, the same in every round. */
    val order: List<Int>,
    /** Topics not dealt yet. */
    val stack: List<Topic>,
    /** The three topics of the teller. */
    val hand: List<Topic>,
    val turn: Int = 0,
    val phase: Phase = Phase.PASS_TELLER,
    /** What the teller wrote, already shuffled; empty until it is written. */
    val statements: List<Statement> = emptyList(),
    /** How many guessers have voted. */
    val guess: Int = 0,
    /** The statement each guesser chose, by player index. */
    val votes: Map<Int, Int> = emptyMap(),
    /** With fingers: the guessers the group marked as right. */
    val right: Set<Int> = emptySet(),
    /** What this turn was worth to each player, by player index. */
    val gains: Map<Int, Int> = emptyMap(),
) {
    val turns: Int get() = players.size * settings.rounds
    val round: Int get() = turn / players.size
    val teller: Int get() = order[turn % players.size]
    val last: Boolean get() = turn == turns - 1

    /** Everybody but the teller, starting with the player after them. */
    val guessers: List<Int>
        get() {
            val at = turn % players.size
            return (1 until players.size).map { order[(at + it) % players.size] }
        }
    val voter: Int get() = guessers[guess]
    val lie: Int get() = statements.indexOfFirst { it.lie }
}

object Engine {
    const val MIN_PLAYERS = 3
    const val MAX_PLAYERS = 12
    const val MAX_NAME = 14
    const val MAX_TEXT = 90
    const val HAND = 3

    fun cleanName(raw: String) = raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)

    fun canAdd(names: List<String>, raw: String): Boolean {
        val name = cleanName(raw)
        return name.isNotEmpty() && names.size < MAX_PLAYERS && names.none { it.equals(name, ignoreCase = true) }
    }

    fun canStart(names: List<String>, settings: Settings) = names.size >= MIN_PLAYERS && settings.decks.isNotEmpty()

    /** [pool] is every topic of the chosen decks, the ones not seen lately first. */
    fun start(names: List<String>, settings: Settings, pool: List<Topic>, rng: Random = Random): Game = Game(
        players = names.map { Player(it) },
        settings = settings,
        order = names.indices.shuffled(rng),
        hand = pool.take(HAND),
        stack = pool.drop(HAND),
    )

    /** The teller, or the next guesser, has the phone. */
    fun ready(game: Game): Game = when (game.phase) {
        Phase.PASS_TELLER -> game.copy(phase = Phase.WRITE)
        Phase.PASS_VOTER -> game.copy(phase = Phase.VOTE)
        else -> game
    }

    /** Another topic in place of the one at [slot]. */
    fun swap(game: Game, slot: Int): Game {
        if (game.phase != Phase.WRITE || slot !in game.hand.indices || game.stack.isEmpty()) return game
        return game.copy(hand = game.hand.toMutableList().also { it[slot] = game.stack.first() }, stack = game.stack.drop(1))
    }

    fun canWrite(texts: List<String>, lie: Int?): Boolean =
        texts.size == HAND && lie != null && lie in texts.indices && texts.all { it.isNotBlank() } &&
            texts.map { it.trim().lowercase() }.toSet().size == HAND

    /** The teller's three statements; the one at [lie] is invented. They are shown in another order. */
    fun write(game: Game, texts: List<String>, lie: Int, rng: Random = Random): Game {
        if (game.phase != Phase.WRITE || !canWrite(texts, lie)) return game
        val statements = game.hand.mapIndexed { i, topic -> Statement(topic, texts[i].trim().take(MAX_TEXT), i == lie) }.shuffled(rng)
        return game.copy(phase = Phase.READ, statements = statements, guess = 0, votes = emptyMap(), right = emptySet(), gains = emptyMap())
    }

    /** The statements have been read and questioned: time to guess. */
    fun guess(game: Game): Game = when {
        game.phase != Phase.READ -> game
        game.settings.voting == Voting.FINGERS -> game.copy(phase = Phase.REVEAL)
        else -> game.copy(phase = Phase.PASS_VOTER, guess = 0)
    }

    fun vote(game: Game, statement: Int): Game {
        if (game.phase != Phase.VOTE || statement !in game.statements.indices) return game
        val votes = game.votes + (game.voter to statement)
        if (game.guess + 1 < game.guessers.size) return game.copy(votes = votes, guess = game.guess + 1, phase = Phase.PASS_VOTER)
        return score(game.copy(votes = votes, phase = Phase.REVEAL), votes.filterValues { it == game.lie }.keys)
    }

    /** With fingers: the group marks who spotted the fib (tap again to take it back). */
    fun mark(game: Game, player: Int): Game {
        if (game.phase != Phase.REVEAL || game.settings.voting != Voting.FINGERS || player !in game.guessers) return game
        return game.copy(right = if (player in game.right) game.right - player else game.right + player)
    }

    /** A point for whoever spotted the fib, and one to the teller for everyone who did not. */
    private fun score(game: Game, right: Set<Int>): Game {
        val fooled = game.guessers.size - right.size
        val gains = game.players.indices.associateWith { i -> if (i == game.teller) fooled else if (i in right) 1 else 0 }
        return game.copy(
            right = right,
            gains = gains,
            players = game.players.mapIndexed { i, p ->
                p.copy(
                    score = p.score + gains.getValue(i),
                    caught = p.caught + if (i in right) 1 else 0,
                    fooled = p.fooled + if (i == game.teller) fooled else 0,
                )
            },
        )
    }

    /** The next teller, or the end of the game. */
    fun next(game: Game): Game {
        if (game.phase != Phase.REVEAL) return game
        val counted = if (game.settings.voting == Voting.FINGERS) score(game, game.right) else game
        if (counted.last) return counted.copy(phase = Phase.OVER)
        return counted.copy(
            turn = counted.turn + 1, phase = Phase.PASS_TELLER,
            hand = counted.stack.take(HAND), stack = counted.stack.drop(HAND),
            statements = emptyList(), guess = 0, votes = emptyMap(), right = emptySet(), gains = emptyMap(),
        )
    }

    /** How many topics a game can use at most (three per turn, and some to swap). */
    fun topicsNeeded(players: Int, rounds: Int) = players * rounds * HAND

    /** Players by [value], best first, with their place: players level with each other share it. */
    fun standings(players: List<Player>, value: (Player) -> Int): List<Pair<Int, Player>> {
        val sorted = players.sortedByDescending(value)
        return sorted.map { p -> (sorted.indexOfFirst { value(it) == value(p) } + 1) to p }
    }
}
