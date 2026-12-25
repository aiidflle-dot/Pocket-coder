package com.pocketcoder.app.domain

import com.pocketcoder.app.data.model.DiffLineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffEngineTest {

    @Test
    fun newFileMarksAllLinesAsAdded() {
        val result = DiffEngine.compute(oldText = null, newText = "line1\nline2\nline3")
        assertEquals(3, result.addedCount)
        assertEquals(0, result.removedCount)
        assertTrue(result.lines.all { it.type == DiffLineType.ADDED })
        assertEquals(listOf(1, 2, 3), result.lines.map { it.newLineNumber })
    }

    @Test
    fun identicalFilesProduceNoDiffHunks() {
        val content = "fun main() {\n    println(\"hi\")\n}"
        val result = DiffEngine.compute(oldText = content, newText = content, fullFile = false)
        assertEquals(0, result.addedCount)
        assertEquals(0, result.removedCount)
        assertTrue(result.lines.isEmpty())
    }

    @Test
    fun singleLineModificationComputesExpectedCountsAndHunkHeader() {
        val oldText = (1..12).joinToString("\n") { "line $it" }
        val newText = oldText.replace("line 6", "line 6 modified")
        val result = DiffEngine.compute(oldText = oldText, newText = newText, contextLines = 2)

        assertEquals(1, result.addedCount)
        assertEquals(1, result.removedCount)
        assertTrue(result.lines.first().type == DiffLineType.HUNK_HEADER)
        assertTrue(result.lines.any { it.type == DiffLineType.REMOVED && it.content == "line 6" })
        assertTrue(result.lines.any { it.type == DiffLineType.ADDED && it.content == "line 6 modified" })
    }

    @Test
    fun normalizesCrlfBeforeComparing() {
        val oldText = "a\r\nb\r\nc"
        val newText = "a\nb\nc"
        val result = DiffEngine.compute(oldText = oldText, newText = newText)
        assertEquals(0, result.addedCount)
        assertEquals(0, result.removedCount)
    }
}
