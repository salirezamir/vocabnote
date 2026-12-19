package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.data.remote.VocabTextQuality
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MasteryStatus(val label: String) {
    NEW("New"),
    LEARNING("Learning"),
    MASTERED("Mastered");

    fun next(): MasteryStatus = when (this) {
        NEW -> LEARNING
        LEARNING -> MASTERED
        MASTERED -> NEW
    }

    companion object {
        fun fromRaw(raw: String?): MasteryStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

enum class TableColumn(val title: String, val key: String) {
    WORD("Word", "word"),
    PRONUNCIATION("Pronunciation", "pronunciation"),
    WORD_FAMILY("Word family", "wordFamily"),
    MEANING("Meaning", "meaning"),
    SYNONYMS_ANTONYMS("Synonyms / Antonyms", "synonymsAntonyms"),
    COLLOCATIONS("Collocations", "collocations"),
    EXAMPLE("Example", "example")
}

@Keep
@Immutable
@IgnoreExtraProperties
data class Notebook(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Vocabulary Notebook",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().take(80).ifEmpty { "Vocabulary Notebook" },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@Immutable
@IgnoreExtraProperties
data class VocabEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val notebookId: String = "",
    val word: String = "",
    val pronunciation: String = "",
    val audioUrl: String = "",
    val wordFamily: List<String> = emptyList(),
    val meaning: String = "",
    val synonyms: List<String> = emptyList(),
    val antonyms: List<String> = emptyList(),
    val collocations: List<String> = emptyList(),
    val example: String = "",
    val masteryStatus: String = MasteryStatus.NEW.name,
    val srsIntervalDays: Double = 0.0,
    val srsEaseFactor: Double = AnkiStudyScheduler.DEFAULT_EASE_FACTOR,
    val srsRepetitions: Int = 0,
    val srsLapses: Int = 0,
    val srsDueAtMillis: Long = 0L,
    val srsLastReviewedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMastery: MasteryStatus
        get() = MasteryStatus.fromRaw(masteryStatus)

    fun toCreateMap(ownerUid: String, targetNotebookId: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "notebookId" to targetNotebookId,
        "word" to VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(word)).take(120).ifEmpty { "Untitled" },
        "pronunciation" to VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(pronunciation)).take(160),
        "audioUrl" to audioUrl.trim().take(500),
        "wordFamily" to wordFamily.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "meaning" to VocabTextQuality.cleanMultilineMeaning(meaning).take(1000),
        "synonyms" to synonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "antonyms" to antonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "collocations" to collocations.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "example" to VocabTextQuality.cleanMultilineExample(example).take(1000),
        "masteryStatus" to MasteryStatus.fromRaw(masteryStatus).name,
        "srsIntervalDays" to srsIntervalDays.coerceIn(0.0, 36500.0),
        "srsEaseFactor" to (if (srsEaseFactor <= 0.0 || srsEaseFactor.isNaN()) AnkiStudyScheduler.DEFAULT_EASE_FACTOR else srsEaseFactor)
            .coerceIn(AnkiStudyScheduler.MIN_EASE_FACTOR, AnkiStudyScheduler.MAX_EASE_FACTOR),
        "srsRepetitions" to srsRepetitions.coerceAtLeast(0),
        "srsLapses" to srsLapses.coerceAtLeast(0),
        "srsDueAtMillis" to srsDueAtMillis.coerceAtLeast(0L),
        "srsLastReviewedAtMillis" to srsLastReviewedAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toFullUpdateMap(): Map<String, Any> = mapOf(
        "word" to VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(word)).take(120).ifEmpty { "Untitled" },
        "pronunciation" to VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(pronunciation)).take(160),
        "audioUrl" to audioUrl.trim().take(500),
        "wordFamily" to wordFamily.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "meaning" to VocabTextQuality.cleanMultilineMeaning(meaning).take(1000),
        "synonyms" to synonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "antonyms" to antonyms.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "collocations" to collocations.map { VocabTextQuality.cleanText(VocabTextQuality.unescapeNewlines(it)) }.filter { it.isNotEmpty() }.take(20),
        "example" to VocabTextQuality.cleanMultilineExample(example).take(1000),
        "masteryStatus" to MasteryStatus.fromRaw(masteryStatus).name,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

object SampleVocabFactory {
    fun createSampleEntries(userId: String, notebookId: String): List<VocabEntry> = listOf(
        VocabEntry(
            userId = userId,
            notebookId = notebookId,
            word = "Opportunity",
            pronunciation = "/ˌɒp.əˈtjuː.nə.ti/",
            audioUrl = "https://api.dictionaryapi.dev/media/pronunciations/en/opportunity-uk.mp3",
            wordFamily = listOf(
                "noun: opportunity",
                "noun: opportunism",
                "adj: opportune",
                "adv: opportunely"
            ),
            meaning = "(n.) A time or set of circumstances that makes it possible to do something worthwhile.",
            synonyms = listOf("chance", "opening", "prospect", "occasion"),
            antonyms = listOf("obstacle", "misfortune", "disadvantage"),
            collocations = listOf(
                "golden opportunity",
                "seize an opportunity",
                "equal opportunity",
                "missed opportunity"
            ),
            example = "The research fellowship offered her a golden opportunity to publish her findings internationally.",
            masteryStatus = MasteryStatus.LEARNING.name
        ),
        VocabEntry(
            userId = userId,
            notebookId = notebookId,
            word = "Mobile",
            pronunciation = "/ˈməʊ.baɪl/",
            audioUrl = "https://api.dictionaryapi.dev/media/pronunciations/en/mobile-uk.mp3",
            wordFamily = listOf(
                "adj: mobile",
                "noun: mobility",
                "verb: mobilize",
                "noun: mobilization"
            ),
            meaning = "(adj.) Able to move or be moved freely and easily; relating to portable devices.",
            synonyms = listOf("portable", "movable", "agile", "adaptable"),
            antonyms = listOf("stationary", "immobile", "fixed"),
            collocations = listOf(
                "upwardly mobile",
                "mobile clinic",
                "mobile workforce",
                "highly mobile"
            ),
            example = "A mobile medical unit traveled between remote villages throughout the winter.",
            masteryStatus = MasteryStatus.NEW.name
        ),
        VocabEntry(
            userId = userId,
            notebookId = notebookId,
            word = "Celebration",
            pronunciation = "/ˌsel.əˈbreɪ.ʃən/",
            audioUrl = "https://api.dictionaryapi.dev/media/pronunciations/en/celebration-uk.mp3",
            wordFamily = listOf(
                "noun: celebration",
                "verb: celebrate",
                "adj: celebratory",
                "adj: celebrated"
            ),
            meaning = "(n.) The action of marking an important day or event with enjoyable social activities.",
            synonyms = listOf("festivity", "commemoration", "jubilee", "revelry"),
            antonyms = listOf("mourning", "lamentation", "somberness"),
            collocations = listOf(
                "in celebration of",
                "lively celebration",
                "family celebration",
                "annual celebration"
            ),
            example = "The town square lit up with lanterns in celebration of the centennial harvest.",
            masteryStatus = MasteryStatus.MASTERED.name
        )
    )
}
