package com.example

import com.example.data.model.AnkiRating
import com.example.data.model.AnkiStudyScheduler
import com.example.data.model.MasteryStatus
import com.example.data.model.VocabEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiStudySchedulerTest {

    private val baseNow = 1_750_000_000_000L
    private val dayMs = 24L * 60L * 60L * 1000L

    private fun entry(
        id: String,
        mastery: MasteryStatus,
        intervalDays: Double = 0.0,
        easeFactor: Double = AnkiStudyScheduler.DEFAULT_EASE_FACTOR,
        reps: Int = 0,
        lapses: Int = 0,
        dueAtMillis: Long = 0L,
        lastReviewedAtMillis: Long = 0L
    ) = VocabEntry(
        id = id,
        word = "word_$id",
        masteryStatus = mastery.name,
        srsIntervalDays = intervalDays,
        srsEaseFactor = easeFactor,
        srsRepetitions = reps,
        srsLapses = lapses,
        srsDueAtMillis = dueAtMillis,
        srsLastReviewedAtMillis = lastReviewedAtMillis
    )

    @Test
    fun `default 10-card session mixes 8 Learning and 2 Mastered interleaved`() {
        val learning = (1..12).map { entry("L$it", MasteryStatus.LEARNING, dueAtMillis = baseNow - it * 1000L) }
        val newWords = (1..8).map { entry("N$it", MasteryStatus.NEW) }
        val mastered = (1..6).map { entry("M$it", MasteryStatus.MASTERED, dueAtMillis = baseNow - it * 1000L) }

        val plan = AnkiStudyScheduler.buildSessionDeck(
            entries = learning + newWords + mastered,
            sessionSize = 10,
            masteredPercent = 20,
            isSmartSession = true,
            nowMillis = baseNow
        )

        assertEquals(10, plan.entryIds.size)
        assertEquals(8, plan.learningCount)
        assertEquals(0, plan.newCount)
        assertEquals(2, plan.masteredCount)
        // Mastered cards should be interleaved, not clustered together at index 0..1 or 8..9
        val masteredIndices = plan.entryIds.mapIndexedNotNull { idx, id -> idx.takeIf { id.startsWith("M") } }
        assertEquals(2, masteredIndices.size)
        assertTrue("Mastered cards should be spaced apart: $masteredIndices", masteredIndices[1] - masteredIndices[0] >= 2)
    }

    @Test
    fun `falls back to New words when Learning pool is smaller than active target`() {
        val learning = (1..3).map { entry("L$it", MasteryStatus.LEARNING) }
        val newWords = (1..10).map { entry("N$it", MasteryStatus.NEW) }
        val mastered = (1..5).map { entry("M$it", MasteryStatus.MASTERED) }

        val plan = AnkiStudyScheduler.buildSessionDeck(
            entries = learning + newWords + mastered,
            sessionSize = 10,
            masteredPercent = 20,
            isSmartSession = true,
            nowMillis = baseNow
        )

        assertEquals(10, plan.entryIds.size)
        assertEquals(3, plan.learningCount)
        assertEquals(5, plan.newCount)
        assertEquals(2, plan.masteredCount)
    }

    @Test
    fun `gracefully backfills session when no Mastered words exist`() {
        val learning = (1..4).map { entry("L$it", MasteryStatus.LEARNING) }
        val newWords = (1..9).map { entry("N$it", MasteryStatus.NEW) }

        val plan = AnkiStudyScheduler.buildSessionDeck(
            entries = learning + newWords,
            sessionSize = 10,
            masteredPercent = 20,
            isSmartSession = true,
            nowMillis = baseNow
        )

        assertEquals(10, plan.entryIds.size)
        assertEquals(4, plan.learningCount)
        assertEquals(6, plan.newCount)
        assertEquals(0, plan.masteredCount)
    }

    @Test
    fun `respects custom user-defined session size and mastered ratio`() {
        val learning = (1..20).map { entry("L$it", MasteryStatus.LEARNING) }
        val mastered = (1..15).map { entry("M$it", MasteryStatus.MASTERED) }

        val zeroMasteredPlan = AnkiStudyScheduler.buildSessionDeck(
            entries = learning + mastered,
            sessionSize = 15,
            masteredPercent = 0,
            isSmartSession = true,
            nowMillis = baseNow
        )
        assertEquals(15, zeroMasteredPlan.entryIds.size)
        assertEquals(15, zeroMasteredPlan.learningCount)
        assertEquals(0, zeroMasteredPlan.masteredCount)

        val fortyMasteredPlan = AnkiStudyScheduler.buildSessionDeck(
            entries = learning + mastered,
            sessionSize = 20,
            masteredPercent = 40,
            isSmartSession = true,
            nowMillis = baseNow
        )
        assertEquals(20, fortyMasteredPlan.entryIds.size)
        assertEquals(12, fortyMasteredPlan.learningCount)
        assertEquals(8, fortyMasteredPlan.masteredCount)
    }

    @Test
    fun `prioritizes overdue Learning and Mastered cards ahead of future-due cards`() {
        val learning = listOf(
            entry("L_future", MasteryStatus.LEARNING, dueAtMillis = baseNow + 5 * dayMs),
            entry("L_overdue", MasteryStatus.LEARNING, dueAtMillis = baseNow - 3 * dayMs),
            entry("L_slightly_due", MasteryStatus.LEARNING, dueAtMillis = baseNow - 1 * dayMs)
        )
        val mastered = listOf(
            entry("M_future", MasteryStatus.MASTERED, dueAtMillis = baseNow + 10 * dayMs),
            entry("M_overdue", MasteryStatus.MASTERED, dueAtMillis = baseNow - 2 * dayMs)
        )

        val plan = AnkiStudyScheduler.buildSessionDeck(
            entries = learning + mastered,
            sessionSize = 3,
            masteredPercent = 30,
            isSmartSession = true,
            nowMillis = baseNow
        )

        assertEquals(3, plan.entryIds.size)
        assertTrue("Expected L_overdue to be selected", "L_overdue" in plan.entryIds)
        assertTrue("Expected L_slightly_due to be selected", "L_slightly_due" in plan.entryIds)
        assertTrue("Expected M_overdue to be selected", "M_overdue" in plan.entryIds)
    }

    @Test
    fun `SM-2 Good progression graduates card from New to Learning to Mastered`() {
        val card0 = entry("w1", MasteryStatus.NEW)

        val s1 = AnkiStudyScheduler.evaluateGrade(card0, AnkiRating.GOOD, baseNow)
        assertEquals(MasteryStatus.LEARNING, s1.masteryStatus)
        assertEquals(1.0, s1.intervalDays, 0.01)
        assertEquals(1, s1.repetitions)

        val card1 = card0.copy(
            masteryStatus = s1.masteryStatus.name,
            srsIntervalDays = s1.intervalDays,
            srsEaseFactor = s1.easeFactor,
            srsRepetitions = s1.repetitions,
            srsLapses = s1.lapses
        )
        val s2 = AnkiStudyScheduler.evaluateGrade(card1, AnkiRating.GOOD, baseNow + dayMs)
        assertEquals(MasteryStatus.LEARNING, s2.masteryStatus)
        assertEquals(3.0, s2.intervalDays, 0.01)
        assertEquals(2, s2.repetitions)

        val card2 = card1.copy(
            masteryStatus = s2.masteryStatus.name,
            srsIntervalDays = s2.intervalDays,
            srsEaseFactor = s2.easeFactor,
            srsRepetitions = s2.repetitions
        )
        val s3 = AnkiStudyScheduler.evaluateGrade(card2, AnkiRating.GOOD, baseNow + 4 * dayMs)
        assertEquals(MasteryStatus.MASTERED, s3.masteryStatus)
        assertTrue("Graduated interval should be >= 6 days", s3.intervalDays >= 6.0)
        assertEquals(3, s3.repetitions)
    }

    @Test
    fun `SM-2 Easy graduates immediately and boosts ease while Hard schedules 12h and lowers ease`() {
        val fresh = entry("w2", MasteryStatus.NEW)

        val easy = AnkiStudyScheduler.evaluateGrade(fresh, AnkiRating.EASY, baseNow)
        assertEquals(MasteryStatus.MASTERED, easy.masteryStatus)
        assertEquals(4.0, easy.intervalDays, 0.01)
        assertEquals(2.65, easy.easeFactor, 0.01)

        val hard = AnkiStudyScheduler.evaluateGrade(fresh, AnkiRating.HARD, baseNow)
        assertEquals(MasteryStatus.LEARNING, hard.masteryStatus)
        assertEquals(0.5, hard.intervalDays, 0.01)
        assertEquals(2.35, hard.easeFactor, 0.01)
    }

    @Test
    fun `SM-2 Again resets Mastered card to Learning increments lapses and clamps ease floor`() {
        val mastered = entry(
            id = "w3",
            mastery = MasteryStatus.MASTERED,
            intervalDays = 14.0,
            easeFactor = 1.4,
            reps = 5,
            lapses = 1
        )

        val lapsed = AnkiStudyScheduler.evaluateGrade(mastered, AnkiRating.AGAIN, baseNow)
        assertEquals(MasteryStatus.LEARNING, lapsed.masteryStatus)
        assertEquals(0.0, lapsed.intervalDays, 0.01)
        assertEquals(0, lapsed.repetitions)
        assertEquals(2, lapsed.lapses)
        assertEquals(AnkiStudyScheduler.MIN_EASE_FACTOR, lapsed.easeFactor, 0.01)
    }

    @Test
    fun `requeueAgainCard inserts card 3 positions ahead or at tail when near end`() {
        val queue = listOf("a", "b", "c", "d", "e", "f")
        val afterMissEarly = AnkiStudyScheduler.requeueAgainCard(queue, currentIndex = 0, entryId = "a", spacing = 3)
        assertEquals(listOf("a", "b", "c", "d", "a", "e", "f"), afterMissEarly)

        val afterMissNearEnd = AnkiStudyScheduler.requeueAgainCard(queue, currentIndex = 4, entryId = "e", spacing = 3)
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "e"), afterMissNearEnd)
    }

    @Test
    fun `formatIntervalDays renders crisp Anki interval labels`() {
        assertEquals("12h", AnkiStudyScheduler.formatIntervalDays(0.5))
        assertEquals("1d", AnkiStudyScheduler.formatIntervalDays(1.0))
        assertEquals("4d", AnkiStudyScheduler.formatIntervalDays(4.0))
        assertEquals("2w", AnkiStudyScheduler.formatIntervalDays(14.0))
        assertEquals("2mo", AnkiStudyScheduler.formatIntervalDays(65.0))
        assertEquals("1.2y", AnkiStudyScheduler.formatIntervalDays(438.0))
    }
}
