package com.magd.malarm.challenge

import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import kotlin.random.Random

enum class ChallengeLang { AR, EN }

/** Static display palette for the Stroop colour-clash challenge. */
data class StroopColor(val nameAr: String, val nameEn: String, val argb: Long)

/** Which of the three visible attributes of a Stroop card the player must pick. */
enum class StroopPrompt { INK, BACKGROUND, WORD }

sealed interface ChallengeSpec {
    /** No challenge: a regular alarm whose ringing screen only needs a Stop tap. */
    data object None : ChallengeSpec
    data class Hold(val holdMs: Long) : ChallengeSpec
    data class Math(val question: String, val answer: Int) : ChallengeSpec
    data class TextInput(val phrase: String) : ChallengeSpec
    data class SortNumbers(val numbers: List<Int>) : ChallengeSpec
    data class OddOneOut(val items: List<String>, val oddIndex: Int) : ChallengeSpec
    data class DrawPattern(val pattern: Set<Int>) : ChallengeSpec
    data class Walking(val targetSteps: Int) : ChallengeSpec
    data class ShakeCount(val targetShakes: Int) : ChallengeSpec
    data class Riddle(val question: String, val options: List<String>, val correctIndex: Int) : ChallengeSpec
    /**
     * Upgraded colour-clash challenge: every round shows a word ([wordIndices]) written in an ink
     * colour ([inkIndices]) over a background colour ([bgIndices]), and asks for one of the three
     * ([prompts]). Three distinct colours are used per round so ink is always legible on the
     * background while still clashing with the word's meaning.
     */
    data class Stroop(
        val wordIndices: List<Int>,
        val inkIndices: List<Int>,
        val bgIndices: List<Int> = emptyList(),
        val prompts: List<StroopPrompt> = emptyList()
    ) : ChallengeSpec {
        fun bgIndex(round: Int): Int = bgIndices.getOrElse(round) { -1 }
        fun prompt(round: Int): StroopPrompt = prompts.getOrElse(round) { StroopPrompt.INK }

        /** Expected colour index for [round] under its active prompt. */
        fun expectedIndex(round: Int): Int = when (prompt(round)) {
            StroopPrompt.INK -> inkIndices.getOrNull(round) ?: -1
            StroopPrompt.BACKGROUND -> bgIndices.getOrNull(round) ?: -1
            StroopPrompt.WORD -> wordIndices.getOrNull(round) ?: -1
        }
    }

    data class Memory(val code: String) : ChallengeSpec
    data class ReverseWord(val word: String) : ChallengeSpec
    data class TapCount(val targetTaps: Int) : ChallengeSpec
    data class GuessNumber(val secret: Int, val maxValue: Int) : ChallengeSpec
}

/**
 * Pure challenge generation + validation. No Android dependencies, so every rule is unit tested.
 */
object ChallengeEngine {
    val stroopColors: List<StroopColor> = listOf(
        StroopColor("أحمر", "Red", 0xFFE53935),
        StroopColor("أزرق", "Blue", 0xFF1E88E5),
        StroopColor("أخضر", "Green", 0xFF43A047),
        StroopColor("أصفر", "Yellow", 0xFFFDD835),
        StroopColor("بنفسجي", "Purple", 0xFF8E24AA),
        StroopColor("برتقالي", "Orange", 0xFFFB8C00)
    )

    fun colorName(index: Int, lang: ChallengeLang): String =
        stroopColors[index % stroopColors.size].let { if (lang == ChallengeLang.AR) it.nameAr else it.nameEn }

    fun colorNameAr(index: Int): String = stroopColors[index % stroopColors.size].nameAr
    fun colorNameEn(index: Int): String = stroopColors[index % stroopColors.size].nameEn

    fun holdDurationMs(difficulty: ChallengeDifficulty): Long = when (difficulty) {
        ChallengeDifficulty.EASY -> 2_000L
        ChallengeDifficulty.NORMAL -> 3_000L
        ChallengeDifficulty.HARD -> 4_500L
    }

    fun mathQuestion(question: String): String = question

    fun generate(
        type: ChallengeType,
        difficulty: ChallengeDifficulty,
        lang: ChallengeLang,
        random: Random = Random.Default
    ): ChallengeSpec = when (type) {
        ChallengeType.NO_CHALLENGE -> ChallengeSpec.None
        ChallengeType.HOLD -> ChallengeSpec.Hold(holdDurationMs(difficulty))
        ChallengeType.MATH -> generateMath(difficulty, random)
        ChallengeType.TEXT_INPUT -> ChallengeSpec.TextInput(textPhrases(difficulty, lang).random(random))
        ChallengeType.SORT_NUMBERS -> generateSort(difficulty, random)
        ChallengeType.ODD_ONE_OUT -> generateOdd(difficulty, random)
        ChallengeType.DRAW_PATTERN -> generatePattern(difficulty, random)
        ChallengeType.WALKING -> ChallengeSpec.Walking(
            when (difficulty) {
                ChallengeDifficulty.EASY -> 10
                ChallengeDifficulty.NORMAL -> 15
                ChallengeDifficulty.HARD -> 25
            }
        )
        ChallengeType.SHAKE_COUNT -> ChallengeSpec.ShakeCount(
            when (difficulty) {
                ChallengeDifficulty.EASY -> 6
                ChallengeDifficulty.NORMAL -> 10
                ChallengeDifficulty.HARD -> 15
            }
        )
        ChallengeType.RIDDLE -> generateRiddle(lang, random)
        ChallengeType.STROOP -> generateStroop(difficulty, random)
        ChallengeType.MEMORY -> generateMemory(difficulty, random)
        ChallengeType.REVERSE -> ChallengeSpec.ReverseWord(reversePool(difficulty, lang).random(random))
        ChallengeType.TAP_COUNT -> ChallengeSpec.TapCount(
            when (difficulty) {
                ChallengeDifficulty.EASY -> random.nextInt(8, 13)
                ChallengeDifficulty.NORMAL -> random.nextInt(18, 26)
                ChallengeDifficulty.HARD -> random.nextInt(30, 46)
            }
        )
        ChallengeType.GUESS_NUMBER -> {
            val max = when (difficulty) {
                ChallengeDifficulty.EASY -> 20
                ChallengeDifficulty.NORMAL -> 50
                ChallengeDifficulty.HARD -> 100
            }
            ChallengeSpec.GuessNumber(secret = random.nextInt(1, max + 1), maxValue = max)
        }
    }

    /** Several wake-up phrases per level/language so a wrong answer can rotate to a fresh prompt. */
    fun textPhrases(difficulty: ChallengeDifficulty, lang: ChallengeLang): List<String> = when (lang) {
        ChallengeLang.AR -> when (difficulty) {
            ChallengeDifficulty.EASY -> listOf(
                "أنا مستيقظ", "صباح الخير", "أنا نشيط", "بدأت يومي", "ودّعت النوم", "أنا جاهز"
            )
            ChallengeDifficulty.NORMAL -> listOf(
                "أنا مستيقظ الآن", "صباح الخير يا عالم", "سأبدأ يومي بنشاط", "النهار بدأ والهمة عالية", "أنا جاهز ليوم جديد"
            )
            ChallengeDifficulty.HARD -> listOf(
                "أنا مستيقظ الآن وسأبدأ يومي بنشاط",
                "صبحت بحمد الله جاهزًا لتحقيق أهدافي",
                "الاستيقاظ المبكر أول خطوة نحو النجاح",
                "سأستغل يومي جيدًا وأنجز مهامي"
            )
        }
        ChallengeLang.EN -> when (difficulty) {
            ChallengeDifficulty.EASY -> listOf(
                "I am awake", "Good morning", "I am ready", "Rise and shine", "Hello new day", "I feel great"
            )
            ChallengeDifficulty.NORMAL -> listOf(
                "I am awake now", "Good morning world", "Ready to start my day", "Today is a fresh start", "I am up and ready"
            )
            ChallengeDifficulty.HARD -> listOf(
                "I am awake now and ready for the day",
                "Every morning is a new chance to grow",
                "Early to bed and early to rise",
                "I will make today count"
            )
        }
    }

    /** Primary phrase for a level/language; kept stable for tests and callers. */
    fun textPhrase(difficulty: ChallengeDifficulty, lang: ChallengeLang): String =
        textPhrases(difficulty, lang).first()

    /**
     * Word pool for the reverse challenge, per language and difficulty (Phase 2, finding 11).
     * Arabic words are single BMP words without spaces so reversing them letter-by-letter is
     * well-defined and typeable; English keeps the original uppercase pool.
     */
    fun reversePool(difficulty: ChallengeDifficulty, lang: ChallengeLang): List<String> = when (lang) {
        ChallengeLang.AR -> when (difficulty) {
            ChallengeDifficulty.EASY -> listOf("فجر", "نور", "يوم", "نشط", "صبح", "حياة")
            ChallengeDifficulty.NORMAL -> listOf("صباح", "طاقة", "يقظة", "نشاط", "بداية", "نهار")
            ChallengeDifficulty.HARD -> listOf("الصباح", "اليقظة", "الانتباه", "التركيز", "الإشراق", "الاستيقاظ")
        }
        ChallengeLang.EN -> {
            val all = listOf("WAKE", "ALARM", "DREAM", "EARLY", "RISE", "FOCUS", "POWER", "SUNRISE", "BRIGHT", "ENERGY")
            if (difficulty == ChallengeDifficulty.EASY) all.take(5) else all
        }
    }

    /**
     * Stable identity of what the player is asked. Used to rotate questions after a wrong answer
     * so the same prompt is never shown twice in a row and recently shown prompts are skipped.
     */
    fun signature(spec: ChallengeSpec): String = when (spec) {
        ChallengeSpec.None -> "none"
        is ChallengeSpec.Hold -> "hold:${spec.holdMs}"
        is ChallengeSpec.Math -> "math:${spec.question}"
        is ChallengeSpec.TextInput -> "text:${spec.phrase}"
        is ChallengeSpec.SortNumbers -> "sort:${spec.numbers.sorted().joinToString(",")}"
        is ChallengeSpec.OddOneOut -> "odd:${spec.items.joinToString("")}:${spec.oddIndex}"
        is ChallengeSpec.DrawPattern -> "pattern:${spec.pattern.sorted().joinToString(",")}"
        is ChallengeSpec.Walking -> "walk:${spec.targetSteps}"
        is ChallengeSpec.ShakeCount -> "shake:${spec.targetShakes}"
        is ChallengeSpec.Riddle -> "riddle:${spec.question}"
        is ChallengeSpec.Stroop -> {
            // Full signature over every round and all three attributes + prompt (Phase 2, finding 12).
            val rounds = spec.wordIndices.indices.joinToString(",") { r ->
                "${spec.wordIndices[r]}-${spec.inkIndices.getOrElse(r) { -1 }}-${spec.bgIndices.getOrElse(r) { -1 }}-${spec.prompt(r)}"
            }
            "stroop:$rounds"
        }
        is ChallengeSpec.Memory -> "memory:${spec.code}"
        is ChallengeSpec.ReverseWord -> "reverse:${spec.word}"
        is ChallengeSpec.TapCount -> "tap:${spec.targetTaps}"
        is ChallengeSpec.GuessNumber -> "guess:${spec.secret}:${spec.maxValue}"
    }

    /** Active (non-plain) challenge types counted in statistics. */
    val activeChallengeTypes: List<ChallengeType> = ChallengeType.entries.filter { it != ChallengeType.NO_CHALLENGE }

    private val rotatableTypes = setOf(
        ChallengeType.MATH,
        ChallengeType.TEXT_INPUT,
        ChallengeType.SORT_NUMBERS,
        ChallengeType.ODD_ONE_OUT,
        ChallengeType.DRAW_PATTERN,
        ChallengeType.RIDDLE,
        ChallengeType.STROOP,
        ChallengeType.MEMORY,
        ChallengeType.REVERSE,
        ChallengeType.TAP_COUNT,
        ChallengeType.GUESS_NUMBER
    )

    /**
     * Generates a fresh prompt whose [signature] is not in [avoidSignatures] (the prompts already
     * shown in this session).
     *
     * Defined exhaustion behaviour (Phase 2, finding 10): when the finite pool is fully consumed
     * (every signature already in [avoidSignatures]), a new cycle begins — the next prompt is only
     * guaranteed to differ from the most recently shown one (the last entry of [avoidSignatures]),
     * never to repeat it immediately. Within a cycle no prompt repeats.
     * Non-question challenges (hold, walking, shaking) have no wrong answer and are generated normally.
     */
    fun generateDifferent(
        type: ChallengeType,
        difficulty: ChallengeDifficulty,
        lang: ChallengeLang,
        avoidSignatures: Collection<String>,
        random: Random = Random.Default,
        maxAttempts: Int = 128
    ): ChallengeSpec {
        if (type !in rotatableTypes) return generate(type, difficulty, lang, random)
        val avoid = avoidSignatures.toSet()
        var candidate = generate(type, difficulty, lang, random)
        var attempts = 0
        while (signature(candidate) in avoid && attempts < maxAttempts) {
            candidate = generate(type, difficulty, lang, random)
            attempts++
        }
        if (signature(candidate) in avoid) {
            val last = avoidSignatures.lastOrNull()
            var fallback = generate(type, difficulty, lang, random)
            var tries = 0
            while (signature(fallback) == last && tries < maxAttempts) {
                fallback = generate(type, difficulty, lang, random)
                tries++
            }
            candidate = fallback
        }
        return candidate
    }

    private fun generateMath(difficulty: ChallengeDifficulty, random: Random): ChallengeSpec.Math {
        var answer: Int
        val question: String
        when (difficulty) {
            ChallengeDifficulty.EASY -> {
                val a = random.nextInt(3, 16)
                val b = random.nextInt(2, 13)
                if (random.nextBoolean()) {
                    answer = a + b
                    question = "$a + $b"
                } else {
                    val hi = maxOf(a, b)
                    val lo = minOf(a, b)
                    answer = hi - lo
                    question = "$hi − $lo"
                }
            }
            ChallengeDifficulty.NORMAL -> {
                val a = random.nextInt(4, 20)
                val b = random.nextInt(3, 13)
                when (random.nextInt(3)) {
                    0 -> {
                        answer = a + b
                        question = "$a + $b"
                    }
                    1 -> {
                        val hi = maxOf(a, b)
                        val lo = minOf(a, b)
                        answer = hi - lo
                        question = "$hi − $lo"
                    }
                    else -> {
                        val x = random.nextInt(3, 13)
                        val y = random.nextInt(3, 10)
                        answer = x * y
                        question = "$x × $y"
                    }
                }
            }
            ChallengeDifficulty.HARD -> {
                val a = random.nextInt(4, 16)
                val b = random.nextInt(3, 12)
                val c = random.nextInt(2, 9)
                when (random.nextInt(3)) {
                    0 -> {
                        answer = a + b + c
                        question = "$a + $b + $c"
                    }
                    1 -> {
                        val x = random.nextInt(4, 13)
                        val y = random.nextInt(3, 10)
                        answer = x * y + c
                        question = "$x × $y + $c"
                    }
                    else -> {
                        val x = random.nextInt(4, 13)
                        val y = random.nextInt(3, 10)
                        val product = x * y
                        val sub = random.nextInt(2, minOf(30, product))
                        answer = product - sub
                        question = "$x × $y − $sub"
                    }
                }
            }
        }
        return ChallengeSpec.Math(question, answer)
    }

    private fun generateSort(difficulty: ChallengeDifficulty, random: Random): ChallengeSpec.SortNumbers {
        val count = when (difficulty) {
            ChallengeDifficulty.EASY -> 4
            ChallengeDifficulty.NORMAL -> 5
            ChallengeDifficulty.HARD -> 6
        }
        val pool = if (difficulty == ChallengeDifficulty.HARD) (10..99) else (1..60)
        val numbers = pool.shuffled(random).take(count)
        return ChallengeSpec.SortNumbers(numbers)
    }

    private fun generateOdd(difficulty: ChallengeDifficulty, random: Random): ChallengeSpec.OddOneOut {
        val cells = when (difficulty) {
            ChallengeDifficulty.EASY -> 6
            ChallengeDifficulty.NORMAL -> 9
            ChallengeDifficulty.HARD -> 12
        }
        val symbols = listOf("◆", "●", "▲", "■", "★")
        val base = symbols.random(random)
        val odd = symbols.first { it != base }
        val oddIndex = random.nextInt(cells)
        val items = MutableList(cells) { base }
        items[oddIndex] = odd
        return ChallengeSpec.OddOneOut(items, oddIndex)
    }

    private fun generatePattern(difficulty: ChallengeDifficulty, random: Random): ChallengeSpec.DrawPattern {
        val length = when (difficulty) {
            ChallengeDifficulty.EASY -> 3
            ChallengeDifficulty.NORMAL -> 4
            ChallengeDifficulty.HARD -> 5
        }
        val pattern = (0 until 9).shuffled(random).take(length).toSet()
        return ChallengeSpec.DrawPattern(pattern)
    }

    private fun generateStroop(difficulty: ChallengeDifficulty, random: Random): ChallengeSpec.Stroop {
        val rounds = when (difficulty) {
            ChallengeDifficulty.EASY -> 3
            ChallengeDifficulty.NORMAL -> 4
            ChallengeDifficulty.HARD -> 5
        }
        // Every round observes all three prompts at least once across the challenge (rounds >= 3),
        // so a player always experiences background, ink and word-content questions.
        val shuffledPrompts = StroopPrompt.entries.shuffled(random)
        val promptList = MutableList(rounds) { index -> shuffledPrompts[index % shuffledPrompts.size] }
        promptList.shuffle(random)

        val words = mutableListOf<Int>()
        val inks = mutableListOf<Int>()
        val backgrounds = mutableListOf<Int>()
        repeat(rounds) {
            // Review 1.0.3 finding 9: among three distinct colours pick the (ink, background)
            // pair with the best WCAG contrast so the word is always legible; the remaining
            // colour becomes the word's meaning. Resample a few times to reach a readable pair.
            var best: List<Int>? = null
            var bestContrast = -1.0
            repeat(24) {
                val picked = stroopColors.indices.shuffled(random).take(3)
                for (ink in picked) for (bg in picked) {
                    if (ink == bg) continue
                    val ratio = contrastRatio(stroopColors[ink].argb, stroopColors[bg].argb)
                    if (ratio > bestContrast) {
                        bestContrast = ratio
                        best = listOf(picked.first { it != ink && it != bg }, ink, bg)
                    }
                }
                if (bestContrast >= 3.0) return@repeat
            }
            val chosen = best ?: stroopColors.indices.shuffled(random).take(3)
            words += chosen[0]
            inks += chosen[1]
            backgrounds += chosen[2]
        }
        return ChallengeSpec.Stroop(words, inks, backgrounds, promptList)
    }

    /** WCAG relative luminance of an ARGB colour (finding 9). */
    fun relativeLuminance(argb: Long): Double {
        fun channel(v: Long): Double {
            val c = v / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG contrast ratio (1.0..21.0) between two ARGB colours. */
    fun contrastRatio(firstArgb: Long, secondArgb: Long): Double {
        val l1 = relativeLuminance(firstArgb)
        val l2 = relativeLuminance(secondArgb)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun generateMemory(difficulty: ChallengeDifficulty, random: Random): ChallengeSpec.Memory {
        val length = when (difficulty) {
            ChallengeDifficulty.EASY -> 4
            ChallengeDifficulty.NORMAL -> 5
            ChallengeDifficulty.HARD -> 6
        }
        val code = buildString {
            append(random.nextInt(1, 10))
            repeat(length - 1) { append(random.nextInt(0, 10)) }
        }
        return ChallengeSpec.Memory(code)
    }

    private fun generateRiddle(lang: ChallengeLang, random: Random): ChallengeSpec.Riddle {
        data class Raw(val question: String, val options: List<String>, val correct: Int)
        val pool = if (lang == ChallengeLang.AR) listOf(
            Raw("ما الشيء الذي له أسنان ولا يعض؟", listOf("المشط", "الأسد", "المنشار", "القط"), 0),
            Raw("أي شهر فيه 28 يومًا؟", listOf("فبراير فقط", "كل الأشهر", "يناير", "ديسمبر"), 1),
            Raw("ما الشيء الذي يكتب ولا يقرأ؟", listOf("القلم", "الكتاب", "الممحاة", "الورقة"), 0),
            Raw("ما الشيء الذي يسمع بلا أذن ويتكلم بلا لسان؟", listOf("الهاتف", "المرآة", "الساعة", "الباب"), 0),
            Raw("ما الشيء الذي إذا وضعته في الثلاجة لا يبرد؟", listOf("الفلفل", "الماء", "الحليب", "العصير"), 0),
            Raw("ما الشيء الذي يمشي بلا أرجل؟", listOf("الساعة", "الكرسي", "الكتاب", "الجدار"), 0)
        ) else listOf(
            Raw("What has teeth but cannot bite?", listOf("A comb", "A lion", "A saw", "A cat"), 0),
            Raw("Which month has 28 days?", listOf("February only", "Every month", "January", "December"), 1),
            Raw("What has hands but cannot clap?", listOf("A clock", "A person", "A glove", "A tree"), 0),
            Raw("What gets wetter the more it dries?", listOf("A towel", "The sun", "A sponge", "Soap"), 0),
            Raw("What has keys but no locks?", listOf("A piano", "A house", "A car", "A box"), 0),
            Raw("What goes up but never comes down?", listOf("Age", "A balloon", "Smoke", "A price"), 0)
        )
        val raw = pool.random(random)
        val indexed = raw.options.mapIndexed { i, text -> text to i }.shuffled(random)
        val correctIndex = indexed.indexOfFirst { it.second == raw.correct }
        return ChallengeSpec.Riddle(raw.question, indexed.map { it.first }, correctIndex)
    }

    // ---- Validators ----

    fun isMathCorrect(spec: ChallengeSpec.Math, input: String): Boolean =
        input.trim().toIntOrNull() == spec.answer

    fun normalizeText(input: String, arabic: Boolean): String {
        val collapsed = input.trim().replace(Regex("\\s+"), " ")
        return if (arabic) collapsed else collapsed.lowercase()
    }

    fun isTextCorrect(spec: ChallengeSpec.TextInput, input: String, arabic: Boolean): Boolean =
        normalizeText(input, arabic) == normalizeText(spec.phrase, arabic)

    fun isReverseCorrect(spec: ChallengeSpec.ReverseWord, input: String): Boolean =
        input.trim().uppercase() == spec.word.reversed()

    fun isTapCountCorrect(spec: ChallengeSpec.TapCount, taps: Int): Boolean = taps >= spec.targetTaps

    /**
     * Compares a guess with the secret: null when [input] is not a number in range,
     * 0 when correct, -1 when the secret is higher, +1 when the secret is lower.
     */
    fun guessHint(spec: ChallengeSpec.GuessNumber, input: String): Int? {
        val guess = input.trim().toIntOrNull() ?: return null
        if (guess !in 1..spec.maxValue) return null
        return when {
            guess == spec.secret -> 0
            guess < spec.secret -> -1
            else -> 1
        }
    }

    fun isSortCorrect(spec: ChallengeSpec.SortNumbers, tapped: List<Int>): Boolean =
        tapped == spec.numbers.sorted()

    fun isOddCorrect(spec: ChallengeSpec.OddOneOut, index: Int): Boolean = index == spec.oddIndex

    fun isPatternCorrect(spec: ChallengeSpec.DrawPattern, selected: Set<Int>): Boolean =
        selected == spec.pattern

    fun isRiddleCorrect(spec: ChallengeSpec.Riddle, optionIndex: Int): Boolean =
        optionIndex == spec.correctIndex

    /** Validates the selected colour against the round's active prompt (ink / background / word). */
    fun isStroopRoundCorrect(spec: ChallengeSpec.Stroop, round: Int, selectedColorIndex: Int): Boolean =
        round in spec.inkIndices.indices && selectedColorIndex >= 0 &&
            selectedColorIndex == spec.expectedIndex(round)

    fun isMemoryCorrect(spec: ChallengeSpec.Memory, input: String): Boolean =
        input.trim() == spec.code
}
