package com.example

import com.example.data.local.LocalCloudMergePlanner
import com.example.data.local.LocalCloudMergeSummary
import com.example.data.model.MasteryStatus
import com.example.data.model.Notebook
import com.example.data.model.SampleVocabFactory
import com.example.data.model.VocabEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCloudMergePlannerTest {

    @Test
    fun `skips untouched default starter samples when cloud account already has notebooks`() {
        val localNb = Notebook(id = "local-1", name = "Vocabulary Notebook")
        val localSamples = SampleVocabFactory.createSampleEntries("offline_local", localNb.id)
        val cloudNb = Notebook(id = "cloud-1", name = "Vocabulary Notebook")
        val cloudSamples = SampleVocabFactory.createSampleEntries("uid-123", cloudNb.id)

        val plan = LocalCloudMergePlanner.buildPlan(
            localNotebooks = listOf(localNb),
            localEntries = localSamples,
            cloudNotebooks = listOf(cloudNb),
            cloudEntries = cloudSamples
        )

        assertTrue(plan.skippedStarterSamplesOnly)
        assertFalse(plan.hasWork)
        assertEquals(0, plan.totalEntriesToUpload)
    }

    @Test
    fun `uploads entire local workspace when cloud account is brand new`() {
        val localNb = Notebook(id = "local-1", name = "Vocabulary Notebook")
        val localSamples = SampleVocabFactory.createSampleEntries("offline_local", localNb.id)

        val plan = LocalCloudMergePlanner.buildPlan(
            localNotebooks = listOf(localNb),
            localEntries = localSamples,
            cloudNotebooks = emptyList(),
            cloudEntries = emptyList()
        )

        assertFalse(plan.skippedStarterSamplesOnly)
        assertTrue(plan.hasWork)
        assertEquals(1, plan.newCloudNotebooks.size)
        assertEquals("Vocabulary Notebook", plan.newCloudNotebooks.first().first)
        assertEquals(3, plan.newCloudNotebooks.first().second.size)
    }

    @Test
    fun `merges unique words into matching cloud notebook and creates brand new local notebooks`() {
        val localNbMain = Notebook(id = "local-main", name = "  vocabulary notebook ")
        val localNbIelts = Notebook(id = "local-ielts", name = "IELTS Academic")
        val localEntries = listOf(
            VocabEntry(id = "l1", notebookId = localNbMain.id, word = "Opportunity", meaning = "Duplicate"),
            VocabEntry(id = "l2", notebookId = localNbMain.id, word = "Resilient", meaning = "Able to recover"),
            VocabEntry(id = "l3", notebookId = localNbIelts.id, word = "Ubiquitous", meaning = "Present everywhere"),
            VocabEntry(id = "l4", notebookId = localNbIelts.id, word = "ubiquitous", meaning = "Case duplicate")
        )

        val cloudNbMain = Notebook(id = "cloud-main", name = "Vocabulary Notebook")
        val cloudEntries = listOf(
            VocabEntry(id = "c1", notebookId = cloudNbMain.id, word = "opportunity", meaning = "Cloud copy")
        )

        val plan = LocalCloudMergePlanner.buildPlan(
            localNotebooks = listOf(localNbMain, localNbIelts),
            localEntries = localEntries,
            cloudNotebooks = listOf(cloudNbMain),
            cloudEntries = cloudEntries
        )

        assertFalse(plan.skippedStarterSamplesOnly)
        assertEquals(listOf("Resilient"), plan.entriesForExistingCloudNotebooks["cloud-main"]?.map { it.word })
        assertEquals(1, plan.newCloudNotebooks.size)
        assertEquals("IELTS Academic", plan.newCloudNotebooks.first().first)
        assertEquals(listOf("Ubiquitous"), plan.newCloudNotebooks.first().second.map { it.word })
        assertEquals(2, plan.totalNotebooksTouched)
        assertEquals(2, plan.totalEntriesToUpload)

        val summary = LocalCloudMergeSummary(
            mergedNotebookCount = plan.totalNotebooksTouched,
            mergedEntryCount = plan.totalEntriesToUpload,
            skippedStarterOnly = false
        )
        assertEquals("Signed in & merged 2 notebooks (2 words) into Google Cloud.", summary.toUserMessage())
    }

    @Test
    fun `detects user edits to starter sample mastery so local progress is not treated as untouched`() {
        val localNb = Notebook(id = "local-1", name = "Vocabulary Notebook")
        val editedSamples = SampleVocabFactory.createSampleEntries("offline_local", localNb.id).mapIndexed { i, e ->
            if (i == 0) e.copy(masteryStatus = MasteryStatus.MASTERED.name) else e
        }
        assertFalse(LocalCloudMergePlanner.isUntouchedDefaultStarterSet(listOf(localNb), editedSamples))
    }

    @Test
    fun `enforces global word uniqueness across different notebooks during cloud merge`() {
        val localNbIelts = Notebook(id = "local-ielts", name = "IELTS")
        val localEntries = listOf(
            VocabEntry(id = "l1", notebookId = localNbIelts.id, word = "Opportunity", meaning = "Already in main cloud notebook"),
            VocabEntry(id = "l2", notebookId = localNbIelts.id, word = "Pragmatic", meaning = "Practical and realistic")
        )
        val cloudNbMain = Notebook(id = "cloud-main", name = "Vocabulary Notebook")
        val cloudEntries = listOf(
            VocabEntry(id = "c1", notebookId = cloudNbMain.id, word = "opportunity", meaning = "Cloud main copy")
        )

        val plan = LocalCloudMergePlanner.buildPlan(
            localNotebooks = listOf(localNbIelts),
            localEntries = localEntries,
            cloudNotebooks = listOf(cloudNbMain),
            cloudEntries = cloudEntries
        )

        assertEquals(1, plan.newCloudNotebooks.size)
        assertEquals(listOf("Pragmatic"), plan.newCloudNotebooks.first().second.map { it.word })
        assertEquals(1, plan.totalEntriesToUpload)
    }
}
