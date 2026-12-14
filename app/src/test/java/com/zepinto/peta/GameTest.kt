package com.zepinto.peta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class GameTest {
    private fun pool(n: Int) = (1..n).map { i -> Topic(Deck.LIGHT, Lang.entries.associateWith { "topic $i" }) }
    private val names = listOf("Ana", "Rui", "Eva", "Tom")
    private val texts = listOf("a baker", "at ten", "in a tent")

    /** Takes the game to the statements, with the one at [lie] invented. */
    private fun told(game: Game, lie: Int = 1): Game = Engine.write(Engine.ready(game), texts, lie, Random(3))

    @Test
    fun everyDeckParsesFullyWithoutDuplicates() {
        val dir = File("src/main/assets/topics")
        val all = Deck.entries.flatMap { deck ->
            val text = File(dir, "${deck.key}.txt").readText()
            val topics = Topics.parse(deck, text)
            assertEquals("every block of ${deck.key} is a topic", text.trim().split(Regex("\n\\s*\n")).size, topics.size)
            assertTrue("${deck.key} has enough topics", topics.size >= 40)
            topics.forEach { topic -> Lang.entries.forEach { assertTrue(topic.key, topic.say(it).length in 3..60) } }
            topics
        }
        assertEquals("no topic twice", all.size, all.map { it.key.lowercase() }.toSet().size)
        // the smallest deck is enough for the longest game without repeating a topic too soon
        assertTrue(Deck.entries.minOf { d -> all.count { it.deck == d } } >= Engine.topicsNeeded(Engine.MAX_PLAYERS, 1))
    }

    @Test
    fun threeDifferentStatementsAndOneLieAreNeeded() {
        assertTrue(Engine.canWrite(texts, 0))
        assertFalse(Engine.canWrite(texts, null))
        assertFalse(Engine.canWrite(listOf("a", " ", "c"), 0))
        assertFalse(Engine.canWrite(listOf("same", "Same ", "c"), 0))
        assertFalse(Engine.canWrite(texts, 3))
    }

    @Test
    fun theStatementsAreShuffledAndOneIsTheLie() {
        val game = told(Engine.start(names, Settings(), pool(40), Random(1)), lie = 2)
        assertEquals(Phase.READ, game.phase)
        assertEquals(texts.toSet(), game.statements.map { it.text }.toSet())
        assertEquals(1, game.statements.count { it.lie })
        assertEquals("in a tent", game.statements[game.lie].text)
    }

    @Test
    fun swappingATopicKeepsTheOthers() {
        val game = Engine.ready(Engine.start(names, Settings(), pool(40), Random(1)))
        val swapped = Engine.swap(game, 1)
        assertEquals(game.hand[0], swapped.hand[0])
        assertEquals(game.hand[2], swapped.hand[2])
        assertFalse(game.hand[1] == swapped.hand[1])
        assertEquals(game.stack.size - 1, swapped.stack.size)
    }

    @Test
    fun spottingScoresAndFoolingScoresForTheTeller() {
        var g = Engine.guess(told(Engine.start(names, Settings(), pool(40), Random(1))))
        val teller = g.teller
        val guessers = g.guessers
        assertEquals(3, guessers.size)
        assertFalse(teller in guessers)
        val lie = g.lie
        val wrong = (lie + 1) % 3
        // the first guesser spots it, the other two do not
        listOf(lie, wrong, wrong).forEach { choice -> g = Engine.vote(Engine.ready(g), choice) }
        assertEquals(Phase.REVEAL, g.phase)
        assertEquals(2, g.players[teller].score)
        assertEquals(2, g.players[teller].fooled)
        assertEquals(1, g.players[guessers[0]].score)
        assertEquals(1, g.players[guessers[0]].caught)
        assertEquals(0, g.players[guessers[1]].score)
        assertEquals(3, g.players.sumOf { it.score })
    }

    @Test
    fun withFingersTheGroupMarksWhoWasRight() {
        var g = Engine.guess(told(Engine.start(names, Settings(voting = Voting.FINGERS), pool(40), Random(1))))
        assertEquals(Phase.REVEAL, g.phase)
        val teller = g.teller
        val (a, b, c) = g.guessers
        g = Engine.mark(Engine.mark(Engine.mark(Engine.mark(g, a), b), b), teller)
        assertEquals(setOf(a), g.right)
        g = Engine.next(g)
        assertEquals(1, g.players[a].score)
        assertEquals(0, g.players[b].score)
        assertEquals(0, g.players[c].score)
        assertEquals(2, g.players[teller].score)
    }

    @Test
    fun everybodyTellsOnceARoundWithNewTopics() {
        var g = Engine.start(names, Settings(rounds = 2), pool(40), Random(1))
        val tellers = mutableListOf<Int>()
        val dealt = mutableListOf<Topic>()
        repeat(g.turns) {
            tellers += g.teller
            dealt += g.hand
            g = Engine.guess(told(g))
            repeat(3) { g = Engine.vote(Engine.ready(g), 0) }
            g = Engine.next(g)
        }
        assertEquals(Phase.OVER, g.phase)
        assertEquals(8, tellers.size)
        assertEquals(tellers.take(4), tellers.drop(4))
        assertEquals(setOf(0, 1, 2, 3), tellers.take(4).toSet())
        assertEquals(24, dealt.toSet().size)
    }
}
