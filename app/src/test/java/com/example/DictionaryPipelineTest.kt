package com.example

import com.example.data.export.NotebookExportPrintService
import com.example.data.model.MasteryStatus
import com.example.data.model.VocabEntry
import com.example.data.remote.DictionaryAndDatamuseService
import com.example.data.remote.VocabTextQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryPipelineTest {

    private val service = DictionaryAndDatamuseService()

    @Test
    fun `ipa falls back to phonetics text and audio prioritizes US and UK mp3`() {
        val rawJson = """
            [
              {
                "word": "present",
                "phonetic": "",
                "phonetics": [
                  { "text": "", "audio": "//api.dictionaryapi.dev/media/pronunciations/en/present-au.mp3" },
                  { "text": "/ˈprɛz.ənt/", "audio": "https://api.dictionaryapi.dev/media/pronunciations/en/present-uk.mp3" },
                  { "text": "/ˈprɛz.ənt/", "audio": "https://api.dictionaryapi.dev/media/pronunciations/en/present-us.mp3" }
                ],
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      { "definition": "A gift given to someone." }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = service.parseDictionaryJson("present", rawJson)
        assertEquals("/ˈprɛz.ənt/", parsed.pronunciation)
        assertEquals("https://api.dictionaryapi.dev/media/pronunciations/en/present-us.mp3", parsed.audioUrl)

        val ukFallback = service.selectBestAudioUrl(
            listOf(
                "https://example.com/audio.ogg",
                "https://example.com/word-au.mp3",
                "https://example.com/word-uk.mp3"
            )
        )
        assertEquals("https://example.com/word-uk.mp3", ukFallback)
    }

    @Test
    fun `meanings pull definitions across all distinct POS prioritizing verb and adjective`() {
        val rawJson = """
            [
              {
                "word": "present",
                "phonetic": "/ˈprɛz.ənt/",
                "phonetics": [],
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      { "definition": "A gift or donation." },
                      { "definition": "The current period of time." }
                    ]
                  },
                  {
                    "partOfSpeech": "adjective",
                    "definitions": [
                      { "definition": "In a particular place." }
                    ]
                  },
                  {
                    "partOfSpeech": "verb",
                    "definitions": [
                      { "definition": "To give or award formally." },
                      { "definition": "To introduce or show publicly." }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = service.parseDictionaryJson("present", rawJson)
        val lines = parsed.meaning.split("\n")

        assertTrue("Expected verb definition first, got: $lines", lines.first().startsWith("(v.)"))
        assertTrue("Expected adjective definition included, got: $lines", lines.any { it.startsWith("(adj.)") })
        assertTrue("Expected noun definition included, got: $lines", lines.any { it.startsWith("(n.)") })
        assertEquals(setOf("noun", "adjective", "verb"), parsed.partsOfSpeech)
    }

    @Test
    fun `examples trim NBSP, prefer full sentences over fragments, and separate by newline`() {
        val rawJson = """
            [
              {
                "word": "celebration",
                "phonetic": "/ˌsɛl.ɪˈbɹeɪ.ʃən/",
                "phonetics": [],
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      {
                        "definition": "A joyful gathering.",
                        "example": "in celebration of the victory"
                      },
                      {
                        "definition": "A formal observance.",
                        "example": "The\u00A0city held a grand celebration after the championship."
                      },
                      {
                        "definition": "Public praise.",
                        "example": "Her\u00A0promotion sparked a lively celebration at the office!"
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = service.parseDictionaryJson("celebration", rawJson)
        assertTrue(parsed.hasFullSentenceExample)
        val lines = parsed.example.split("\n")
        assertEquals(2, lines.size)
        assertEquals("The city held a grand celebration after the championship.", lines[0])
        assertEquals("Her promotion sparked a lively celebration at the office!", lines[1])
        assertFalse(parsed.example.contains('\u00A0'))
    }

    @Test
    fun `collocations filter stopwords and match part of speech`() {
        val nounCollocations = service.buildCollocationsForPos(
            word = "opportunity",
            detectedPartsOfSpeech = setOf("noun"),
            jjbWords = listOf("such", "mere", "golden", "other", "rare", "sexual", "equal"),
            jjaWords = listOf("ignored"),
            rcWords = listOf("ignored")
        )
        assertEquals(listOf("golden opportunity", "rare opportunity", "equal opportunity"), nounCollocations)

        val adjCollocations = service.buildCollocationsForPos(
            word = "mobile",
            detectedPartsOfSpeech = setOf("adjective"),
            jjbWords = listOf("ignored"),
            jjaWords = listOf("few", "phone", "non", "device", "self", "unit"),
            rcWords = listOf("ignored")
        )
        assertEquals(listOf("mobile phone", "mobile device", "mobile unit"), adjCollocations)

        val verbCollocations = service.buildCollocationsForPos(
            word = "seize",
            detectedPartsOfSpeech = setOf("verb"),
            jjbWords = listOf("ignored"),
            jjaWords = listOf("ignored"),
            rcWords = listOf("how", "does", "control", "power", "opportunity")
        )
        assertEquals(listOf("seize control", "seize power", "seize opportunity"), verbCollocations)
    }

    @Test
    fun `word family sanitizer rejects repeated base word and preserves real derivations`() {
        val fakeFamily = listOf("noun: mobile", "adj: mobile", "verb: mobile")
        assertTrue(VocabTextQuality.sanitizeWordFamily(fakeFamily, "mobile").isEmpty())
        assertTrue(VocabTextQuality.isWeakOrFakeWordFamily(fakeFamily, "mobile"))

        val realFamily = listOf("noun: mobility", "verb: mobilize", "adj: mobile", "adj: immobile")
        val sanitized = VocabTextQuality.sanitizeWordFamily(realFamily, "mobile")
        assertEquals(4, sanitized.size)
        assertFalse(VocabTextQuality.isWeakOrFakeWordFamily(sanitized, "mobile"))
    }

    @Test
    fun `word family strictly normalizes labels and excludes coined words`() {
        val rawHardwired = listOf(
            "adjective: hardwired",
            "v.: hardwire",
            "adverb: hardwiredly",
            "n.: hardwiring",
            "preposition: wired"
        )
        val sanitizedHardwired = VocabTextQuality.sanitizeWordFamily(rawHardwired, "hardwired")
        assertEquals(
            listOf("adj: hardwired", "verb: hardwire", "noun: hardwiring"),
            sanitizedHardwired
        )
        assertFalse(sanitizedHardwired.any { "hardwiredly" in it })

        val rawAlbatross = listOf(
            "n: albatross",
            "adj: albatrossine"
        )
        val sanitizedAlbatross = VocabTextQuality.sanitizeWordFamily(rawAlbatross, "albatross")
        assertTrue("Expected albatrossine coinage to be excluded, got: $sanitizedAlbatross", sanitizedAlbatross.isEmpty())

        // Genuine standard -edly adverbs should still be allowed
        val rawReport = listOf("verb: report", "noun: reporter", "adverb: reportedly")
        assertEquals(
            listOf("verb: report", "noun: reporter", "adv: reportedly"),
            VocabTextQuality.sanitizeWordFamily(rawReport, "report")
        )
    }

    @Test
    fun `collocation filter catches truncated compounds, singular-plural duplicates, and contradictory pairs`() {
        val albatrossFiltered = service.buildCollocationsForPos(
            word = "albatross",
            detectedPartsOfSpeech = setOf("noun"),
            jjbWords = listOf("footed", "wandering", "royal", "heavy", "giant", "white"),
            jjaWords = emptyList(),
            rcWords = emptyList()
        )
        assertFalse(albatrossFiltered.contains("footed albatross"))
        assertEquals(4, albatrossFiltered.size)

        val burglaryFiltered = service.buildCollocationsForPos(
            word = "burglary",
            detectedPartsOfSpeech = setOf("noun"),
            jjbWords = listOf("degree", "residential", "aggravated", "commercial", "armed"),
            jjaWords = emptyList(),
            rcWords = emptyList()
        )
        assertFalse(burglaryFiltered.contains("degree burglary"))
        assertEquals(4, burglaryFiltered.size)

        assertTrue(VocabTextQuality.containsNoisyCollocation(listOf("footed albatross", "giant albatross"), "albatross"))
        assertTrue(VocabTextQuality.containsNoisyCollocation(listOf("degree burglary", "armed burglary"), "burglary"))
        assertTrue(VocabTextQuality.containsNoisyCollocation(listOf("fragrant flower", "fragrant flowers"), "fragrant"))
        assertTrue(VocabTextQuality.containsNoisyCollocation(listOf("unconscious conscious", "fully conscious"), "conscious"))

        val deduplicated = VocabTextQuality.sanitizeCollocations(
            collocations = listOf(
                "fragrant flower",
                "fragrant flowers",
                "fragrant garden",
                "fragrant herbs",
                "fragrant tea",
                "fragrant breeze"
            ),
            targetWord = "fragrant",
            maxCount = 4
        )
        assertEquals(
            listOf("fragrant flower", "fragrant garden", "fragrant herbs", "fragrant tea"),
            deduplicated
        )

        val noContradiction = VocabTextQuality.sanitizeCollocations(
            collocations = listOf("unconscious conscious", "fully conscious", "socially conscious"),
            targetWord = "conscious",
            antonyms = listOf("unconscious"),
            maxCount = 4
        )
        assertEquals(listOf("fully conscious", "socially conscious"), noContradiction)
    }

    @Test
    fun `homograph synonyms stay scoped to primary sense and definitions strip trailing colons`() {
        val woundJson = """
            [
              {
                "word": "wound",
                "phonetic": "/wuːnd/",
                "phonetics": [],
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "synonyms": ["injury", "lesion", "cut"],
                    "definitions": [
                      { "definition": "An injury to living tissue:" }
                    ]
                  }
                ]
              },
              {
                "word": "wound",
                "phonetic": "/waʊnd/",
                "phonetics": [],
                "meanings": [
                  {
                    "partOfSpeech": "verb",
                    "synonyms": ["coiled", "twisted"],
                    "definitions": [
                      { "definition": "Past tense of wind:" }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = service.parseDictionaryJson("wound", woundJson)
        assertEquals("noun", parsed.primaryPartOfSpeech)
        assertTrue(parsed.synonyms.containsAll(listOf("injury", "lesion", "cut")))
        assertFalse("Homograph synonym 'coiled' should not leak", parsed.synonyms.contains("coiled"))
        assertFalse("Trailing colons should be stripped from definitions", parsed.meaning.contains(":"))
    }

    @Test
    fun `literal escaped newlines unescape cleanly, trailing colons strip, and multi-sentence examples split onto newlines`() {
        val rawMeaning = "(n.) A portable device:\\n(adj.) Able to move easily:  "
        val cleanMeaning = VocabTextQuality.cleanMultilineMeaning(rawMeaning)
        assertEquals("(n.) A portable device\n(adj.) Able to move easily", cleanMeaning)
        assertFalse(cleanMeaning.contains("\\n"))

        val rawExample = "Dr. Patel deployed a mobile clinic to the valley. The mobile team reached every village before dusk."
        val cleanExample = VocabTextQuality.cleanMultilineExample(rawExample)
        assertEquals(
            "Dr. Patel deployed a mobile clinic to the valley.\nThe mobile team reached every village before dusk.",
            cleanExample
        )

        val escapedExample = "First complete sentence about mobility.\\nSecond complete sentence about mobility."
        assertEquals(
            "First complete sentence about mobility.\nSecond complete sentence about mobility.",
            VocabTextQuality.cleanMultilineExample(escapedExample)
        )

        val entry = VocabEntry(
            word = "Mobile",
            pronunciation = "/ˈməʊ.baɪl/",
            wordFamily = listOf("adj: mobile", "noun: mobility"),
            meaning = "(adj.) Able to move freely:\\n(n.) A hanging sculpture:",
            synonyms = listOf("portable", "movable"),
            antonyms = listOf("stationary"),
            collocations = listOf("mobile clinic", "mobile workforce"),
            example = "A mobile unit arrived early.\\nResidents praised the mobile clinic."
        )
        val csv = NotebookExportPrintService.toCsv(listOf(entry))
        assertFalse("CSV should not contain literal backslash-n", csv.contains("\\n"))
        val roundTripped = NotebookExportPrintService.parseCsv(csv).single()
        assertEquals("(adj.) Able to move freely\n(n.) A hanging sculpture", roundTripped.meaning)
        assertEquals("A mobile unit arrived early.\nResidents praised the mobile clinic.", roundTripped.example)
    }

    @Test
    fun `printable pdf html includes per-word learning status badges and summary counts`() {
        val entries = listOf(
            VocabEntry(word = "Opportunity", masteryStatus = MasteryStatus.MASTERED.name),
            VocabEntry(word = "Resilient", masteryStatus = MasteryStatus.LEARNING.name),
            VocabEntry(word = "Ubiquitous", masteryStatus = MasteryStatus.NEW.name)
        )

        val html = NotebookExportPrintService.buildPrintableHtml("IELTS Prep", entries, exportedAtMillis = 0L)

        assertTrue(html.contains(">Status</th>"))
        assertTrue(html.contains("3 vocabulary entries · 1 Mastered · 1 Learning · 1 New"))
        assertTrue(html.contains("status-mastered") && html.contains("Mastered"))
        assertTrue(html.contains("status-learning") && html.contains("Learning"))
        assertTrue(html.contains("status-new") && html.contains("New"))
    }
}
