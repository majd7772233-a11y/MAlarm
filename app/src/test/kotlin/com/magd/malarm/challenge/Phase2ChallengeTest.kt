package com.magd.malarm.challenge

import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Phase 2 challenge fixes: Arabic reverse words (11), full Stroop signature (12), pool exhaustion (10). */
class Phase2ChallengeTest {

    @Test
    fun reverseArabicPoolIsArabicPerDifficulty() {
        for (difficulty in ChallengeDifficulty.entries) {
            val pool = ChallengeEngine.reversePool(difficulty, ChallengeLang.AR)
            assertTrue(pool.isNotEmpty())
            assertTrue(pool.all { word -> word.all { it.code in 0x0600..0x06FF } })
            assertFalse(pool.any { it.any { ch -> ch in 'A'..'Z' } })
        }
    }

    @Test
    fun reverseArabicGenerationAndCheckingRoundTrip() {
        val random = Random(42)
        repeat(20) {
            val spec = ChallengeEngine.generate(
                ChallengeType.REVERSE, ChallengeDifficulty.NORMAL, ChallengeLang.AR, random
            ) as ChallengeSpec.ReverseWord
            assertTrue(ChallengeEngine.reversePool(ChallengeDifficulty.NORMAL, ChallengeLang.AR).contains(spec.word))
            assertTrue(ChallengeEngine.isReverseCorrect(spec, spec.word.reversed()))
            assertFalse(ChallengeEngine.isReverseCorrect(spec, spec.word))
        }
    }

    @Test
    fun reverseEnglishPoolUnchanged() {
        val easy = ChallengeEngine.reversePool(ChallengeDifficulty.EASY, ChallengeLang.EN)
        assertEquals(5, easy.size)
        assertTrue(ChallengeEngine.reversePool(ChallengeDifficulty.HARD, ChallengeLang.EN).contains("SUNRISE"))
    }

    @Test
    fun stroopSignatureCoversEveryRound() {
        val a = ChallengeSpec.Stroop(wordIndices = listOf(0, 1, 2), inkIndices = listOf(3, 3, 3))
        val b = ChallengeSpec.Stroop(wordIndices = listOf(0, 9, 2), inkIndices = listOf(3, 3, 3))
        val c = ChallengeSpec.Stroop(wordIndices = listOf(0, 1, 2), inkIndices = listOf(3, 4, 3))
        assertNotEquals(ChallengeEngine.signature(a), ChallengeEngine.signature(b))
        assertNotEquals(ChallengeEngine.signature(a), ChallengeEngine.signature(c))
        assertEquals(ChallengeEngine.signature(a), ChallengeEngine.signature(a.copy()))
    }

    @Test
    fun generateDifferentStartsNewCycleWithoutRepeatingLastPrompt() {
        // Exhaust the whole English EASY reverse pool (5 words), then request one more:
        // a new cycle begins, but the result must differ from the most recent prompt.
        val random = Random(7)
        val seen = mutableListOf<String>()
        repeat(5) {
            val spec = ChallengeEngine.generateDifferent(
                ChallengeType.REVERSE, ChallengeDifficulty.EASY, ChallengeLang.EN, seen, random
            )
            seen += ChallengeEngine.signature(spec)
        }
        assertEquals(5, seen.toSet().size)
        val next = ChallengeEngine.generateDifferent(
            ChallengeType.REVERSE, ChallengeDifficulty.EASY, ChallengeLang.EN, seen, random
        )
        assertNotEquals(seen.last(), ChallengeEngine.signature(next))
    }

    @Test
    fun arabicReverseSignaturesAreDistinctWithinPool() {
        val pool = ChallengeEngine.reversePool(ChallengeDifficulty.NORMAL, ChallengeLang.AR)
        val signatures = pool.map { ChallengeEngine.signature(ChallengeSpec.ReverseWord(it)) }
        assertEquals(pool.size, signatures.toSet().size)
    }
}
