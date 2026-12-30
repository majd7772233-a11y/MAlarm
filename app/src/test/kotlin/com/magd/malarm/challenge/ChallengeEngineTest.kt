package com.magd.malarm.challenge

import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChallengeEngineTest {

    private val difficulties = ChallengeDifficulty.entries
    private val languages = ChallengeLang.entries

    @Test
    fun generatorProducesExpectedSpecForEveryTypeDifficultyAndLanguage() {
        for (type in ChallengeType.entries) {
            for (difficulty in difficulties) {
                for (lang in languages) {
                    val spec = ChallengeEngine.generate(type, difficulty, lang, Random(7))
                    when (type) {
                        ChallengeType.NO_CHALLENGE -> assertTrue(spec is ChallengeSpec.None)
                        ChallengeType.HOLD -> assertTrue(spec is ChallengeSpec.Hold)
                        ChallengeType.MATH -> assertTrue(spec is ChallengeSpec.Math)
                        ChallengeType.TEXT_INPUT -> assertTrue(spec is ChallengeSpec.TextInput)
                        ChallengeType.SORT_NUMBERS -> assertTrue(spec is ChallengeSpec.SortNumbers)
                        ChallengeType.ODD_ONE_OUT -> assertTrue(spec is ChallengeSpec.OddOneOut)
                        ChallengeType.DRAW_PATTERN -> assertTrue(spec is ChallengeSpec.DrawPattern)
                        ChallengeType.WALKING -> assertTrue(spec is ChallengeSpec.Walking)
                        ChallengeType.SHAKE_COUNT -> assertTrue(spec is ChallengeSpec.ShakeCount)
                        ChallengeType.RIDDLE -> assertTrue(spec is ChallengeSpec.Riddle)
                        ChallengeType.STROOP -> assertTrue(spec is ChallengeSpec.Stroop)
                        ChallengeType.MEMORY -> assertTrue(spec is ChallengeSpec.Memory)
                        ChallengeType.REVERSE -> assertTrue(spec is ChallengeSpec.ReverseWord)
                        ChallengeType.TAP_COUNT -> assertTrue(spec is ChallengeSpec.TapCount)
                        ChallengeType.GUESS_NUMBER -> assertTrue(spec is ChallengeSpec.GuessNumber)
                    }
                }
            }
        }
    }

    @Test
    fun seededGenerationIsDeterministic() {
        for (type in ChallengeType.entries) {
            val a = ChallengeEngine.generate(type, ChallengeDifficulty.NORMAL, ChallengeLang.AR, Random(1234))
            val b = ChallengeEngine.generate(type, ChallengeDifficulty.NORMAL, ChallengeLang.AR, Random(1234))
            assertEquals(a, b)
        }
    }

    // ---------- Hold ----------

    @Test
    fun holdDurationScalesWithDifficulty() {
        assertEquals(2_000L, ChallengeEngine.holdDurationMs(ChallengeDifficulty.EASY))
        assertEquals(3_000L, ChallengeEngine.holdDurationMs(ChallengeDifficulty.NORMAL))
        assertEquals(4_500L, ChallengeEngine.holdDurationMs(ChallengeDifficulty.HARD))
        assertEquals(ChallengeSpec.Hold(3_000L), ChallengeEngine.generate(ChallengeType.HOLD, ChallengeDifficulty.NORMAL, ChallengeLang.AR))
    }

    // ---------- Math ----------

    @Test
    fun mathValidationAcceptsOnlyExactAnswer() {
        val spec = ChallengeSpec.Math("12 + 7", 19)
        assertTrue(ChallengeEngine.isMathCorrect(spec, "19"))
        assertTrue(ChallengeEngine.isMathCorrect(spec, " 19 "))
        assertTrue(ChallengeEngine.isMathCorrect(ChallengeSpec.Math("8 − 3", 5), "5"))
        assertTrue(ChallengeEngine.isMathCorrect(ChallengeSpec.Math("3 × 4", 12), "12"))
        assertFalse(ChallengeEngine.isMathCorrect(spec, "20"))
        assertFalse(ChallengeEngine.isMathCorrect(spec, ""))
        assertFalse(ChallengeEngine.isMathCorrect(spec, "abc"))
        assertFalse(ChallengeEngine.isMathCorrect(spec, "19.0"))
    }

    @Test
    fun generatedMathAlwaysValidatesWithItsAnswerAndStaysInRange() {
        val random = Random(99)
        repeat(50) {
            for (difficulty in difficulties) {
                val spec = ChallengeEngine.generate(ChallengeType.MATH, difficulty, ChallengeLang.AR, random) as ChallengeSpec.Math
                assertTrue(spec.question.isNotBlank())
                assertTrue("answer should be non-negative for $spec", spec.answer >= 0)
                assertTrue(ChallengeEngine.isMathCorrect(spec, spec.answer.toString()))
                assertFalse(ChallengeEngine.isMathCorrect(spec, (spec.answer + 1).toString()))
            }
        }
    }

    // ---------- Text input ----------

    @Test
    fun textValidationNormalizesWhitespaceAndEnglishCase() {
        val en = ChallengeSpec.TextInput("I am awake now")
        assertTrue(ChallengeEngine.isTextCorrect(en, "i am awake now", arabic = false))
        assertTrue(ChallengeEngine.isTextCorrect(en, "  I   AM  awake   NOW ", arabic = false))
        assertFalse(ChallengeEngine.isTextCorrect(en, "I am awake", arabic = false))
        assertFalse(ChallengeEngine.isTextCorrect(en, "", arabic = false))

        val ar = ChallengeSpec.TextInput("أنا مستيقظ الآن")
        assertTrue(ChallengeEngine.isTextCorrect(ar, "  أنا   مستيقظ الآن ", arabic = true))
        assertFalse(ChallengeEngine.isTextCorrect(ar, "أنا مستيقظ", arabic = true))
    }

    @Test
    fun textPhrasesMatchDifficultyAndLanguage() {
        assertEquals("أنا مستيقظ", ChallengeEngine.textPhrase(ChallengeDifficulty.EASY, ChallengeLang.AR))
        assertEquals("أنا مستيقظ الآن", ChallengeEngine.textPhrase(ChallengeDifficulty.NORMAL, ChallengeLang.AR))
        assertTrue(ChallengeEngine.textPhrase(ChallengeDifficulty.HARD, ChallengeLang.AR).contains("وسأبدأ يومي"))
        assertEquals("I am awake", ChallengeEngine.textPhrase(ChallengeDifficulty.EASY, ChallengeLang.EN))
        assertEquals("I am awake now", ChallengeEngine.textPhrase(ChallengeDifficulty.NORMAL, ChallengeLang.EN))
        assertEquals("I am awake now and ready for the day", ChallengeEngine.textPhrase(ChallengeDifficulty.HARD, ChallengeLang.EN))
    }

    // ---------- Sort ----------

    @Test
    fun sortNumbersAreUniqueInRangeAndAscendingValidation() {
        val random = Random(5)
        val expectedCounts = mapOf(
            ChallengeDifficulty.EASY to 4,
            ChallengeDifficulty.NORMAL to 5,
            ChallengeDifficulty.HARD to 6
        )
        repeat(30) {
            for (difficulty in difficulties) {
                val spec = ChallengeEngine.generate(ChallengeType.SORT_NUMBERS, difficulty, ChallengeLang.AR, random) as ChallengeSpec.SortNumbers
                assertEquals(expectedCounts[difficulty], spec.numbers.size)
                assertEquals(spec.numbers.size, spec.numbers.toSet().size)
                val max = if (difficulty == ChallengeDifficulty.HARD) 99 else 60
                assertTrue(spec.numbers.all { it in 1..max })
                val ascending = spec.numbers.sorted()
                assertTrue(ChallengeEngine.isSortCorrect(spec, ascending))
                assertFalse(ChallengeEngine.isSortCorrect(spec, ascending.reversed()))
                assertFalse(ChallengeEngine.isSortCorrect(spec, ascending.dropLast(1)))
            }
        }
    }

    // ---------- Odd one out ----------

    @Test
    fun oddOneOutHasExactlyOneDifferentItem() {
        val random = Random(11)
        val expectedCounts = mapOf(
            ChallengeDifficulty.EASY to 6,
            ChallengeDifficulty.NORMAL to 9,
            ChallengeDifficulty.HARD to 12
        )
        repeat(30) {
            for (difficulty in difficulties) {
                val spec = ChallengeEngine.generate(ChallengeType.ODD_ONE_OUT, difficulty, ChallengeLang.AR, random) as ChallengeSpec.OddOneOut
                assertEquals(expectedCounts[difficulty], spec.items.size)
                assertTrue(spec.oddIndex in spec.items.indices)
                assertTrue(ChallengeEngine.isOddCorrect(spec, spec.oddIndex))
                val base = spec.items[(spec.oddIndex + 1) % spec.items.size]
                assertNotEquals(base, spec.items[spec.oddIndex])
                spec.items.forEachIndexed { i, symbol ->
                    if (i != spec.oddIndex) {
                        assertEquals(base, symbol)
                        assertFalse(ChallengeEngine.isOddCorrect(spec, i))
                    }
                }
                assertFalse(ChallengeEngine.isOddCorrect(spec, -1))
            }
        }
    }

    // ---------- Draw pattern ----------

    @Test
    fun patternHasExpectedLengthAndExactMatchValidation() {
        val random = Random(13)
        val expectedSizes = mapOf(
            ChallengeDifficulty.EASY to 3,
            ChallengeDifficulty.NORMAL to 4,
            ChallengeDifficulty.HARD to 5
        )
        repeat(30) {
            for (difficulty in difficulties) {
                val spec = ChallengeEngine.generate(ChallengeType.DRAW_PATTERN, difficulty, ChallengeLang.AR, random) as ChallengeSpec.DrawPattern
                assertEquals(expectedSizes[difficulty], spec.pattern.size)
                assertTrue(spec.pattern.all { it in 0..8 })
                assertTrue(ChallengeEngine.isPatternCorrect(spec, spec.pattern.toSet()))
                assertFalse(ChallengeEngine.isPatternCorrect(spec, spec.pattern.drop(1).toSet()))
                assertFalse(ChallengeEngine.isPatternCorrect(spec, spec.pattern + ((0..8).first { it !in spec.pattern })))
            }
        }
    }

    // ---------- Sensors ----------

    @Test
    fun sensorTargetsScaleWithDifficulty() {
        assertEquals(10, (ChallengeEngine.generate(ChallengeType.WALKING, ChallengeDifficulty.EASY, ChallengeLang.AR) as ChallengeSpec.Walking).targetSteps)
        assertEquals(15, (ChallengeEngine.generate(ChallengeType.WALKING, ChallengeDifficulty.NORMAL, ChallengeLang.AR) as ChallengeSpec.Walking).targetSteps)
        assertEquals(25, (ChallengeEngine.generate(ChallengeType.WALKING, ChallengeDifficulty.HARD, ChallengeLang.AR) as ChallengeSpec.Walking).targetSteps)
        assertEquals(6, (ChallengeEngine.generate(ChallengeType.SHAKE_COUNT, ChallengeDifficulty.EASY, ChallengeLang.AR) as ChallengeSpec.ShakeCount).targetShakes)
        assertEquals(10, (ChallengeEngine.generate(ChallengeType.SHAKE_COUNT, ChallengeDifficulty.NORMAL, ChallengeLang.AR) as ChallengeSpec.ShakeCount).targetShakes)
        assertEquals(15, (ChallengeEngine.generate(ChallengeType.SHAKE_COUNT, ChallengeDifficulty.HARD, ChallengeLang.AR) as ChallengeSpec.ShakeCount).targetShakes)
    }

    // ---------- Riddle ----------

    @Test
    fun riddleOptionsAreShuffledWithCorrectAnswerPreserved() {
        val random = Random(17)
        repeat(40) {
            for (lang in languages) {
                val spec = ChallengeEngine.generate(ChallengeType.RIDDLE, ChallengeDifficulty.NORMAL, lang, random) as ChallengeSpec.Riddle
                assertEquals(4, spec.options.size)
                assertEquals(4, spec.options.toSet().size)
                assertTrue(spec.correctIndex in 0..3)
                assertTrue(spec.question.isNotBlank())
                assertTrue(ChallengeEngine.isRiddleCorrect(spec, spec.correctIndex))
                for (i in 0..3) {
                    if (i != spec.correctIndex) assertFalse(ChallengeEngine.isRiddleCorrect(spec, i))
                }
                assertFalse(ChallengeEngine.isRiddleCorrect(spec, -1))
                assertFalse(ChallengeEngine.isRiddleCorrect(spec, 4))
            }
        }
    }

    // ---------- Stroop ----------

    @Test
    fun stroopUsesThreeDistinctColoursAndValidatesTheAskedAttribute() {
        val random = Random(23)
        val expectedRounds = mapOf(
            ChallengeDifficulty.EASY to 3,
            ChallengeDifficulty.NORMAL to 4,
            ChallengeDifficulty.HARD to 5
        )
        repeat(30) {
            for (difficulty in difficulties) {
                val spec = ChallengeEngine.generate(ChallengeType.STROOP, difficulty, ChallengeLang.AR, random) as ChallengeSpec.Stroop
                val rounds = expectedRounds.getValue(difficulty)
                assertEquals(rounds, spec.wordIndices.size)
                assertEquals(rounds, spec.inkIndices.size)
                assertEquals(rounds, spec.bgIndices.size)
                assertEquals(rounds, spec.prompts.size)
                // Every prompt type appears in each challenge.
                assertEquals(StroopPrompt.entries.toSet(), spec.prompts.toSet())
                for (round in 0 until rounds) {
                    val word = spec.wordIndices[round]
                    val ink = spec.inkIndices[round]
                    val bg = spec.bgIndices[round]
                    assertTrue(word in ChallengeEngine.stroopColors.indices)
                    assertTrue(ink in ChallengeEngine.stroopColors.indices)
                    assertTrue(bg in ChallengeEngine.stroopColors.indices)
                    assertEquals(3, setOf(word, ink, bg).size)
                    val expected = spec.expectedIndex(round)
                    assertTrue(expected in setOf(word, ink, bg))
                    assertTrue(ChallengeEngine.isStroopRoundCorrect(spec, round, expected))
                    for (other in ChallengeEngine.stroopColors.indices) {
                        if (other != expected) assertFalse(ChallengeEngine.isStroopRoundCorrect(spec, round, other))
                    }
                }
                assertFalse(ChallengeEngine.isStroopRoundCorrect(spec, -1, spec.expectedIndex(0)))
                assertFalse(ChallengeEngine.isStroopRoundCorrect(spec, rounds, spec.expectedIndex(0)))
            }
        }
    }

    @Test
    fun noChallengeIsPlainAndNotRotated() {
        val spec = ChallengeEngine.generate(ChallengeType.NO_CHALLENGE, ChallengeDifficulty.NORMAL, ChallengeLang.AR, Random(7))
        assertEquals(ChallengeSpec.None, spec)
        assertEquals("none", ChallengeEngine.signature(spec))
        assertEquals(
            spec,
            ChallengeEngine.generateDifferent(
                ChallengeType.NO_CHALLENGE, ChallengeDifficulty.HARD, ChallengeLang.EN,
                avoidSignatures = listOf("none"), random = Random(7)
            )
        )
    }

    @Test
    fun stroopPaletteAndNamesAreDistinct() {
        assertEquals(6, ChallengeEngine.stroopColors.size)
        assertEquals(6, ChallengeEngine.stroopColors.map { it.nameEn }.toSet().size)
        assertEquals(6, ChallengeEngine.stroopColors.map { it.nameAr }.toSet().size)
        assertEquals(6, ChallengeEngine.stroopColors.map { it.argb }.toSet().size)
        assertEquals("أحمر", ChallengeEngine.colorName(0, ChallengeLang.AR))
        assertEquals("Red", ChallengeEngine.colorName(0, ChallengeLang.EN))
        assertEquals("أحمر", ChallengeEngine.colorNameAr(0))
        assertEquals("Red", ChallengeEngine.colorNameEn(0))
        // wraps around safely
        assertEquals(ChallengeEngine.colorNameEn(1), ChallengeEngine.colorNameEn(7))
    }

    // ---------- Memory ----------

    @Test
    fun memoryCodeFormatAndValidation() {
        val random = Random(29)
        val expectedLengths = mapOf(
            ChallengeDifficulty.EASY to 4,
            ChallengeDifficulty.NORMAL to 5,
            ChallengeDifficulty.HARD to 6
        )
        repeat(30) {
            for (difficulty in difficulties) {
                val spec = ChallengeEngine.generate(ChallengeType.MEMORY, difficulty, ChallengeLang.EN, random) as ChallengeSpec.Memory
                assertEquals(expectedLengths[difficulty], spec.code.length)
                assertTrue(spec.code.all { it.isDigit() })
                assertTrue(spec.code.first() != '0')
                assertTrue(ChallengeEngine.isMemoryCorrect(spec, spec.code))
                assertTrue(ChallengeEngine.isMemoryCorrect(spec, "  ${spec.code}  "))
                assertFalse(ChallengeEngine.isMemoryCorrect(spec, spec.code.dropLast(1) + "x"))
                assertFalse(ChallengeEngine.isMemoryCorrect(spec, ""))
            }
        }
    }

    // ---------- Reverse word ----------

    @Test
    fun reverseWordValidationChecksExactReversalIgnoringCase() {
        val spec = ChallengeSpec.ReverseWord("ALARM")
        assertTrue(ChallengeEngine.isReverseCorrect(spec, "MRALA"))
        assertTrue(ChallengeEngine.isReverseCorrect(spec, " mrAlA "))
        assertFalse(ChallengeEngine.isReverseCorrect(spec, "ALARM"))
        assertFalse(ChallengeEngine.isReverseCorrect(spec, "MRAL"))
        assertFalse(ChallengeEngine.isReverseCorrect(spec, ""))
    }

    @Test
    fun generatedReverseWordsComeFromTheExpectedPool() {
        val easyPool = listOf("WAKE", "ALARM", "DREAM", "EARLY", "RISE")
        val hardPool = easyPool + listOf("FOCUS", "POWER", "SUNRISE", "BRIGHT", "ENERGY")
        val random = Random(31)
        repeat(40) {
            val easy = ChallengeEngine.generate(ChallengeType.REVERSE, ChallengeDifficulty.EASY, ChallengeLang.EN, random) as ChallengeSpec.ReverseWord
            assertTrue(easy.word in easyPool)
            assertTrue(ChallengeEngine.isReverseCorrect(easy, easy.word.reversed()))
            val normal = ChallengeEngine.generate(ChallengeType.REVERSE, ChallengeDifficulty.NORMAL, ChallengeLang.EN, random) as ChallengeSpec.ReverseWord
            assertTrue(normal.word in hardPool)
            val hard = ChallengeEngine.generate(ChallengeType.REVERSE, ChallengeDifficulty.HARD, ChallengeLang.EN, random) as ChallengeSpec.ReverseWord
            assertTrue(hard.word in hardPool)
        }
    }

    // ---------- Rotation after wrong answers ----------

    @Test
    fun rotatingPromptsNeverRepeatsWithinTheRecentWindow() {
        val random = Random(101)
        val rotatable = listOf(
            ChallengeType.MATH,
            ChallengeType.TEXT_INPUT,
            ChallengeType.SORT_NUMBERS,
            ChallengeType.ODD_ONE_OUT,
            ChallengeType.DRAW_PATTERN,
            ChallengeType.RIDDLE,
            ChallengeType.STROOP,
            ChallengeType.MEMORY,
            ChallengeType.REVERSE
        )
        for (type in rotatable) {
            for (difficulty in difficulties) {
                for (lang in languages) {
                    val seen = mutableListOf<String>()
                    repeat(3) {
                        val spec = ChallengeEngine.generateDifferent(type, difficulty, lang, seen, random)
                        val signature = ChallengeEngine.signature(spec)
                        assertFalse(
                            "Repeated $signature for $type/$difficulty/$lang",
                            signature in seen
                        )
                        seen.add(signature)
                    }
                }
            }
        }
    }

    @Test
    fun rotatingPromptStillChangesWhenThePoolIsExhausted() {
        val random = Random(103)
        val seen = ChallengeEngine.textPhrases(ChallengeDifficulty.EASY, ChallengeLang.AR)
            .map { ChallengeEngine.signature(ChallengeSpec.TextInput(it)) }
            .toMutableList()
        repeat(30) {
            val spec = ChallengeEngine.generateDifferent(
                ChallengeType.TEXT_INPUT,
                ChallengeDifficulty.EASY,
                ChallengeLang.AR,
                seen,
                random
            ) as ChallengeSpec.TextInput
            val signature = ChallengeEngine.signature(spec)
            assertNotEquals(seen.last(), signature)
            seen.add(signature)
        }
    }

    @Test
    fun reverseAndRiddlePoolsRotateOverTheirWholePool() {
        val random = Random(107)
        val seen = mutableListOf<String>()
        val easyWords = ChallengeEngine.generateDifferent(
            ChallengeType.REVERSE, ChallengeDifficulty.EASY, ChallengeLang.EN, seen, random
        ).also { seen.add(ChallengeEngine.signature(it)) }
        assertTrue(ChallengeEngine.signature(easyWords).startsWith("reverse:"))
        repeat(4) {
            val next = ChallengeEngine.generateDifferent(
                ChallengeType.REVERSE, ChallengeDifficulty.EASY, ChallengeLang.EN, seen, random
            )
            val signature = ChallengeEngine.signature(next)
            assertFalse(signature in seen)
            seen.add(signature)
        }
        val seenRiddles = mutableListOf<String>()
        repeat(6) {
            val next = ChallengeEngine.generateDifferent(
                ChallengeType.RIDDLE, ChallengeDifficulty.HARD, ChallengeLang.AR, seenRiddles, random
            )
            val signature = ChallengeEngine.signature(next)
            assertFalse(signature in seenRiddles)
            seenRiddles.add(signature)
        }
    }

    @Test
    fun nonQuestionChallengesKeepWorkingWithRotation() {
        val random = Random(109)
        for (type in listOf(ChallengeType.HOLD, ChallengeType.WALKING, ChallengeType.SHAKE_COUNT)) {
            val first = ChallengeEngine.generateDifferent(
                type, ChallengeDifficulty.NORMAL, ChallengeLang.AR, emptyList(), random
            )
            val second = ChallengeEngine.generateDifferent(
                type, ChallengeDifficulty.NORMAL, ChallengeLang.AR, listOf(ChallengeEngine.signature(first)), random
            )
            assertEquals(ChallengeEngine.signature(first), ChallengeEngine.signature(second))
        }
    }
}
