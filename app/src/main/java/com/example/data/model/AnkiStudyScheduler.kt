package com.example.data.model

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AnkiRating(val label: String) {
    AGAIN("Again"),
    HARD("Hard"),
    GOOD("Good"),
    EASY("Easy")
}

data class SrsState(
    val masteryStatus: MasteryStatus,
    val intervalDays: Double,
    val easeFactor: Double,
    val repetitions: Int,
    val lapses: Int,
    val dueAtMillis: Long,
    val lastReviewedAtMillis: Long
)

data class StudySessionPlan(
    val entryIds: List<String>,
    val learningCount: Int,
    val newCount: Int,
    val masteredCount: Int,
    val targetSize: Int,
    val isSmartSession: Boolean
)

/**
 * Pure-Kotlin Anki-style SM-2 Spaced Repetition scheduler and smart session deck builder.
 *
 * Session composition priority:
 * 1. Mostly LEARNING words (overdue / earliest due first)
 * 2. Automatic fallback to NEW words when LEARNING words are fewer than active slots
 * 3. A small slice of MASTERED words (user-configurable %, default 20%) for long-term retention
 * 4. Graceful backfill if any bucket has fewer words than requested, evenly interleaving Mastered reviews
 */
object AnkiStudyScheduler {

    const val DEFAULT_SESSION_SIZE = 10
    const val MIN_SESSION_SIZE = 3
    const val MAX_SESSION_SIZE = 50
    const val DEFAULT_MASTERED_PERCENT = 20
    const val MIN_MASTERED_PERCENT = 0
    const val MAX_MASTERED_PERCENT = 40

    const val DEFAULT_EASE_FACTOR = 2.5
    const val MIN_EASE_FACTOR = 1.3
    const val MAX_EASE_FACTOR = 3.0
    const val GRADUATION_INTERVAL_DAYS = 6.0

    private const val TEN_MINUTES_MILLIS = 10L * 60L * 1000L
    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun VocabEntry.toSrsState(): SrsState = SrsState(
        masteryStatus = parsedMastery,
        intervalDays = srsIntervalDays.coerceAtLeast(0.0),
        easeFactor = normalizedEase(srsEaseFactor),
        repetitions = srsRepetitions.coerceAtLeast(0),
        lapses = srsLapses.coerceAtLeast(0),
        dueAtMillis = srsDueAtMillis.coerceAtLeast(0L),
        lastReviewedAtMillis = srsLastReviewedAtMillis.coerceAtLeast(0L)
    )

    fun evaluateGrade(
        entry: VocabEntry,
        rating: AnkiRating,
        nowMillis: Long = System.currentTimeMillis()
    ): SrsState {
        val baseEase = normalizedEase(entry.srsEaseFactor)
        val prevInterval = entry.srsIntervalDays.coerceAtLeast(0.0)
        val prevReps = entry.srsRepetitions.coerceAtLeast(0)
        val prevLapses = entry.srsLapses.coerceAtLeast(0)
        val wasMastered = entry.parsedMastery == MasteryStatus.MASTERED

        return when (rating) {
            AnkiRating.AGAIN -> {
                val nextEase = (baseEase - 0.20).coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
                val nextLapses = if (wasMastered || prevReps > 0) prevLapses + 1 else prevLapses
                SrsState(
                    masteryStatus = MasteryStatus.LEARNING,
                    intervalDays = 0.0,
                    easeFactor = roundTwoDecimals(nextEase),
                    repetitions = 0,
                    lapses = nextLapses,
                    dueAtMillis = nowMillis + TEN_MINUTES_MILLIS,
                    lastReviewedAtMillis = nowMillis
                )
            }

            AnkiRating.HARD -> {
                val nextEase = (baseEase - 0.15).coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
                if (prevReps == 0 && !wasMastered) {
                    val interval = 0.5 // 12 hours
                    SrsState(
                        masteryStatus = MasteryStatus.LEARNING,
                        intervalDays = interval,
                        easeFactor = roundTwoDecimals(nextEase),
                        repetitions = 1,
                        lapses = prevLapses,
                        dueAtMillis = nowMillis + (interval * DAY_MILLIS).toLong(),
                        lastReviewedAtMillis = nowMillis
                    )
                } else {
                    val base = when {
                        prevInterval > 0.0 -> prevInterval
                        wasMastered -> 4.0
                        else -> 1.0
                    }
                    val interval = max(1.0, (base * 1.2).roundToInt().toDouble())
                    val mastery = if (wasMastered || interval >= GRADUATION_INTERVAL_DAYS) {
                        MasteryStatus.MASTERED
                    } else {
                        MasteryStatus.LEARNING
                    }
                    SrsState(
                        masteryStatus = mastery,
                        intervalDays = interval,
                        easeFactor = roundTwoDecimals(nextEase),
                        repetitions = prevReps + 1,
                        lapses = prevLapses,
                        dueAtMillis = nowMillis + (interval * DAY_MILLIS).toLong(),
                        lastReviewedAtMillis = nowMillis
                    )
                }
            }

            AnkiRating.GOOD -> {
                val nextReps = prevReps + 1
                val (interval, mastery) = when {
                    prevReps == 0 && !wasMastered -> 1.0 to MasteryStatus.LEARNING
                    prevReps == 1 && !wasMastered -> 3.0 to MasteryStatus.LEARNING
                    else -> {
                        val base = when {
                            prevInterval > 0.0 -> prevInterval
                            wasMastered -> GRADUATION_INTERVAL_DAYS
                            else -> 3.0
                        }
                        val grown = max(GRADUATION_INTERVAL_DAYS, (base * baseEase).roundToInt().toDouble())
                        grown to MasteryStatus.MASTERED
                    }
                }
                SrsState(
                    masteryStatus = mastery,
                    intervalDays = interval,
                    easeFactor = roundTwoDecimals(baseEase),
                    repetitions = nextReps,
                    lapses = prevLapses,
                    dueAtMillis = nowMillis + (interval * DAY_MILLIS).toLong(),
                    lastReviewedAtMillis = nowMillis
                )
            }

            AnkiRating.EASY -> {
                val nextEase = (baseEase + 0.15).coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)
                val interval = if (prevReps == 0 && !wasMastered) {
                    4.0
                } else {
                    val base = when {
                        prevInterval > 0.0 -> prevInterval
                        wasMastered -> GRADUATION_INTERVAL_DAYS
                        else -> 3.0
                    }
                    max(base + 1.0, (base * nextEase * 1.3).roundToInt().toDouble())
                }
                SrsState(
                    masteryStatus = MasteryStatus.MASTERED,
                    intervalDays = interval,
                    easeFactor = roundTwoDecimals(nextEase),
                    repetitions = prevReps + 1,
                    lapses = prevLapses,
                    dueAtMillis = nowMillis + (interval * DAY_MILLIS).toLong(),
                    lastReviewedAtMillis = nowMillis
                )
            }
        }
    }

    fun previewIntervalLabels(
        entry: VocabEntry,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<AnkiRating, String> = mapOf(
        AnkiRating.AGAIN to "Repeat",
        AnkiRating.HARD to formatIntervalDays(evaluateGrade(entry, AnkiRating.HARD, nowMillis).intervalDays),
        AnkiRating.GOOD to formatIntervalDays(evaluateGrade(entry, AnkiRating.GOOD, nowMillis).intervalDays),
        AnkiRating.EASY to formatIntervalDays(evaluateGrade(entry, AnkiRating.EASY, nowMillis).intervalDays)
    )

    fun formatIntervalDays(days: Double): String {
        if (days <= 0.0) return "Now"
        if (days < 1.0) {
            val hours = (days * 24.0).roundToInt().coerceAtLeast(1)
            return "${hours}h"
        }
        val roundedDays = days.roundToInt().coerceAtLeast(1)
        return when {
            roundedDays < 14 -> "${roundedDays}d"
            roundedDays < 60 -> "${(roundedDays / 7.0).roundToInt().coerceAtLeast(2)}w"
            roundedDays < 365 -> "${(roundedDays / 30.0).roundToInt().coerceAtLeast(2)}mo"
            else -> String.format(Locale.US, "%.1fy", roundedDays / 365.0)
        }
    }

    fun computeTargetMix(sessionSize: Int, masteredPercent: Int): Pair<Int, Int> {
        val safeSize = sessionSize.coerceIn(MIN_SESSION_SIZE, MAX_SESSION_SIZE)
        val safePct = masteredPercent.coerceIn(MIN_MASTERED_PERCENT, MAX_MASTERED_PERCENT)
        val masteredTarget = if (safePct == 0) {
            0
        } else {
            val raw = ((safeSize * safePct) / 100.0).roundToInt()
            if (raw == 0 && safeSize >= 4) 1 else raw
        }.coerceIn(0, safeSize)
        return (safeSize - masteredTarget) to masteredTarget
    }

    fun buildSessionDeck(
        entries: List<VocabEntry>,
        sessionSize: Int = DEFAULT_SESSION_SIZE,
        masteredPercent: Int = DEFAULT_MASTERED_PERCENT,
        isSmartSession: Boolean = true,
        shuffleWithinTier: Boolean = false,
        nowMillis: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): StudySessionPlan {
        if (entries.isEmpty()) {
            return StudySessionPlan(
                entryIds = emptyList(),
                learningCount = 0,
                newCount = 0,
                masteredCount = 0,
                targetSize = sessionSize.coerceIn(MIN_SESSION_SIZE, MAX_SESSION_SIZE),
                isSmartSession = isSmartSession
            )
        }

        val learningPool = rankReviewPool(
            entries.filter { it.parsedMastery == MasteryStatus.LEARNING },
            nowMillis = nowMillis,
            shuffle = shuffleWithinTier,
            random = random
        )
        val newPool = rankNewPool(
            entries.filter { it.parsedMastery == MasteryStatus.NEW },
            shuffle = shuffleWithinTier,
            random = random
        )
        val masteredPool = rankReviewPool(
            entries.filter { it.parsedMastery == MasteryStatus.MASTERED },
            nowMillis = nowMillis,
            shuffle = shuffleWithinTier,
            random = random
        )

        if (!isSmartSession) {
            val combined = learningPool + newPool + masteredPool
            return StudySessionPlan(
                entryIds = combined.map { it.id },
                learningCount = learningPool.size,
                newCount = newPool.size,
                masteredCount = masteredPool.size,
                targetSize = combined.size,
                isSmartSession = false
            )
        }

        val effectiveSize = sessionSize.coerceIn(MIN_SESSION_SIZE, MAX_SESSION_SIZE).coerceAtMost(entries.size)
        val rawMasteredTarget = if (effectiveSize <= 2) {
            0
        } else {
            computeTargetMix(effectiveSize, masteredPercent).second
        }
        val masteredTarget = rawMasteredTarget.coerceAtMost(masteredPool.size)
        val activeTarget = (effectiveSize - masteredTarget).coerceAtLeast(0)

        val selectedLearning = learningPool.take(activeTarget).toMutableList()
        val remainingActiveForNew = (activeTarget - selectedLearning.size).coerceAtLeast(0)
        val selectedNew = newPool.take(remainingActiveForNew).toMutableList()
        val selectedMastered = masteredPool.take(masteredTarget).toMutableList()

        // Graceful backfill if total selected is still below effectiveSize
        var remainingCapacity = effectiveSize - (selectedLearning.size + selectedNew.size + selectedMastered.size)
        if (remainingCapacity > 0) {
            val extraLearning = learningPool.drop(selectedLearning.size).take(remainingCapacity)
            selectedLearning.addAll(extraLearning)
            remainingCapacity -= extraLearning.size
        }
        if (remainingCapacity > 0) {
            val extraNew = newPool.drop(selectedNew.size).take(remainingCapacity)
            selectedNew.addAll(extraNew)
            remainingCapacity -= extraNew.size
        }
        if (remainingCapacity > 0) {
            val extraMastered = masteredPool.drop(selectedMastered.size).take(remainingCapacity)
            selectedMastered.addAll(extraMastered)
        }

        val activeOrdered = selectedLearning + selectedNew
        val interleaved = interleaveMastered(activeOrdered, selectedMastered)

        return StudySessionPlan(
            entryIds = interleaved.map { it.id },
            learningCount = selectedLearning.size,
            newCount = selectedNew.size,
            masteredCount = selectedMastered.size,
            targetSize = effectiveSize,
            isSmartSession = true
        )
    }

    /**
     * Reinserts a missed ("Again") card a few positions ahead of [currentIndex] so the learner
     * sees 2–3 other cards before retrying, or at the tail if fewer cards remain.
     */
    fun requeueAgainCard(
        queue: List<String>,
        currentIndex: Int,
        entryId: String,
        spacing: Int = 3
    ): List<String> {
        val mutable = queue.toMutableList()
        val insertAt = (currentIndex + 1 + spacing).coerceIn(currentIndex + 1, mutable.size)
        mutable.add(insertAt, entryId)
        return mutable
    }

    fun countDueEntries(entries: List<VocabEntry>, nowMillis: Long = System.currentTimeMillis()): Int =
        entries.count { entry ->
            when (entry.parsedMastery) {
                MasteryStatus.NEW -> true
                MasteryStatus.LEARNING -> entry.srsDueAtMillis <= nowMillis
                MasteryStatus.MASTERED -> entry.srsDueAtMillis in 1L..nowMillis
            }
        }

    private fun rankReviewPool(
        pool: List<VocabEntry>,
        nowMillis: Long,
        shuffle: Boolean,
        random: Random
    ): List<VocabEntry> {
        if (pool.size <= 1) return pool
        if (shuffle) {
            // Keep overdue/unscheduled cards prioritized ahead of future-scheduled cards even when shuffled
            val (dueNow, future) = pool.partition { it.srsDueAtMillis <= nowMillis }
            return dueNow.shuffled(random) + future.shuffled(random)
        }
        return pool.sortedWith(
            compareBy<VocabEntry>(
                { if (it.srsDueAtMillis <= nowMillis) 0 else 1 },
                { it.srsDueAtMillis },
                { it.srsLastReviewedAtMillis },
                { it.createdAt?.seconds ?: 0L }
            )
        )
    }

    private fun rankNewPool(
        pool: List<VocabEntry>,
        shuffle: Boolean,
        random: Random
    ): List<VocabEntry> {
        if (pool.size <= 1) return pool
        return if (shuffle) {
            pool.shuffled(random)
        } else {
            pool.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
    }

    private fun interleaveMastered(
        activeCards: List<VocabEntry>,
        masteredCards: List<VocabEntry>
    ): List<VocabEntry> {
        if (masteredCards.isEmpty()) return activeCards
        if (activeCards.isEmpty()) return masteredCards

        val result = ArrayList<VocabEntry>(activeCards.size + masteredCards.size)
        val stride = (activeCards.size.toDouble() / (masteredCards.size + 1)).coerceAtLeast(1.0)
        var nextMasteredIdx = 0
        var nextInsertAfter = stride.roundToInt().coerceAtLeast(1)

        activeCards.forEachIndexed { idx, card ->
            result.add(card)
            if (nextMasteredIdx < masteredCards.size && (idx + 1) >= nextInsertAfter) {
                result.add(masteredCards[nextMasteredIdx])
                nextMasteredIdx++
                nextInsertAfter = ((nextMasteredIdx + 1) * stride).roundToInt().coerceAtLeast(idx + 2)
            }
        }
        while (nextMasteredIdx < masteredCards.size) {
            result.add(masteredCards[nextMasteredIdx])
            nextMasteredIdx++
        }
        return result
    }

    private fun normalizedEase(rawEase: Double): Double =
        if (rawEase <= 0.0 || rawEase.isNaN()) DEFAULT_EASE_FACTOR
        else rawEase.coerceIn(MIN_EASE_FACTOR, MAX_EASE_FACTOR)

    private fun roundTwoDecimals(value: Double): Double =
        (value * 100.0).roundToInt() / 100.0
}
