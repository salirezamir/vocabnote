package com.example

import com.example.data.model.DuplicateWordException
import com.example.data.model.Notebook
import com.example.data.model.VocabEntry
import com.example.data.model.VocabWordUniqueness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VocabWordUniquenessTest {

    @Test
    fun `normalizeKey collapses whitespace and ignores case`() {
        assertEquals("resilient", VocabWordUniqueness.normalizeKey("  Resilient "))
        assertEquals("act up", VocabWordUniqueness.normalizeKey("  Act   UP\t"))
        assertEquals("", VocabWordUniqueness.normalizeKey("   \n  "))
    }

    @Test
    fun `findDuplicate detects duplicates across different notebooks`() {
        val entries = listOf(
            VocabEntry(id = "e1", notebookId = "nb-1", word = "Opportunity"),
            VocabEntry(id = "e2", notebookId = "nb-2", word = "Take off")
        )

        val dupCase = VocabWordUniqueness.findDuplicate("opportunity", entries)
        assertNotNull(dupCase)
        assertEquals("e1", dupCase?.id)

        val dupSpacing = VocabWordUniqueness.findDuplicate("  TAKE   off ", entries)
        assertNotNull(dupSpacing)
        assertEquals("e2", dupSpacing?.id)

        assertNull(VocabWordUniqueness.findDuplicate("serendipity", entries))
    }

    @Test
    fun `findDuplicate excludes own entry id during edits while blocking collisions with other entries`() {
        val entries = listOf(
            VocabEntry(id = "e1", notebookId = "nb-1", word = "Mobile"),
            VocabEntry(id = "e2", notebookId = "nb-2", word = "Celebration")
        )

        // Keeping or recasing the same entry's word is allowed
        assertNull(VocabWordUniqueness.findDuplicate("MOBILE", entries, excludeEntryId = "e1"))

        // Renaming e1 to e2's word is blocked
        val collision = VocabWordUniqueness.findDuplicate("celebration", entries, excludeEntryId = "e1")
        assertNotNull(collision)
        assertEquals("e2", collision?.id)
    }

    @Test
    fun `filterUniqueAdditions removes existing and in-batch duplicates across notebooks`() {
        val existing = listOf(
            VocabEntry(id = "e1", notebookId = "nb-1", word = "Opportunity")
        )
        val batch1 = listOf(
            VocabEntry(id = "c1", notebookId = "nb-2", word = "opportunity"),
            VocabEntry(id = "c2", notebookId = "nb-2", word = "Resilient"),
            VocabEntry(id = "c3", notebookId = "nb-2", word = "  resilient  "),
            VocabEntry(id = "c4", notebookId = "nb-2", word = "   ")
        )
        val batch2 = listOf(
            VocabEntry(id = "c5", notebookId = "nb-3", word = "RESILIENT"),
            VocabEntry(id = "c6", notebookId = "nb-3", word = "Ubiquitous")
        )

        val sharedKeys = existing.mapNotNullTo(mutableSetOf()) {
            VocabWordUniqueness.normalizeKey(it.word).takeIf { k -> k.isNotEmpty() }
        }
        val (accepted1, skipped1) = VocabWordUniqueness.filterUniqueAdditions(batch1, sharedKeys)
        val (accepted2, skipped2) = VocabWordUniqueness.filterUniqueAdditions(batch2, sharedKeys)

        assertEquals(listOf("Resilient"), accepted1.map { it.word })
        assertEquals(2, skipped1)
        assertEquals(listOf("Ubiquitous"), accepted2.map { it.word })
        assertEquals(1, skipped2)
    }

    @Test
    fun `buildDuplicateIndex maps normalized keys to entry and notebook name`() {
        val notebooks = listOf(
            Notebook(id = "nb-1", name = "IELTS"),
            Notebook(id = "nb-2", name = "Daily Reading")
        )
        val entries = listOf(
            VocabEntry(id = "e1", notebookId = "nb-1", word = "Ephemeral"),
            VocabEntry(id = "e2", notebookId = "nb-2", word = "Candid")
        )

        val fullIndex = VocabWordUniqueness.buildDuplicateIndex(entries, notebooks)
        assertEquals("IELTS", fullIndex["ephemeral"]?.second)
        assertEquals("Daily Reading", fullIndex["candid"]?.second)

        val editIndex = VocabWordUniqueness.buildDuplicateIndex(entries, notebooks, excludeEntryId = "e1")
        assertNull(editIndex["ephemeral"])
        assertEquals("Daily Reading", editIndex["candid"]?.second)

        val ex = DuplicateWordException("Ephemeral", "IELTS")
        assertTrue(ex.message.orEmpty().contains("IELTS"))
    }
}
