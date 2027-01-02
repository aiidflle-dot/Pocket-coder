package com.pocketcoder.app.domain

import com.pocketcoder.app.data.model.ChangeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiResponseParserTest {

    @Test
    fun parsesWriteDeleteReadAndCommitMessage() {
        val raw = """
            Updated the greeting helper and removed the unused note.

            <<<FILE path="src/main/kotlin/App.kt" action="write">>>
            fun main() {
                println("hello")
            }
            <<<END_FILE>>>

            <<<FILE path="docs/old.txt" action="delete">>>
            <<<END_FILE>>>

            <<<READ_FILE path="gradle.properties">>>
            <<<COMMIT_MSG>>>feat: update greeting and clean up old note<<<END_COMMIT_MSG>>>
        """.trimIndent()

        val parsed = AiResponseParser.parse(raw)

        assertTrue(parsed.prose.contains("Updated the greeting helper"))
        assertEquals(2, parsed.changes.size)
        assertEquals("src/main/kotlin/App.kt", parsed.changes[0].path)
        assertEquals(ChangeAction.WRITE, parsed.changes[0].action)
        assertEquals("fun main() {\n    println(\"hello\")\n}", parsed.changes[0].newContent)
        assertEquals("docs/old.txt", parsed.changes[1].path)
        assertEquals(ChangeAction.DELETE, parsed.changes[1].action)
        assertEquals(listOf("gradle.properties"), parsed.readRequests)
        assertEquals("feat: update greeting and clean up old note", parsed.suggestedCommitMessage)
    }

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        assertNull(AiResponseParser.sanitizeRepoPath("../secret.txt"))
        assertNull(AiResponseParser.sanitizeRepoPath("/etc/passwd"))
        assertNull(AiResponseParser.sanitizeRepoPath("a/../../b"))
        assertEquals("src/App.kt", AiResponseParser.sanitizeRepoPath("./src/App.kt"))
    }

    @Test
    fun unwrapsAccidentalMarkdownFenceInsideFileBlock() {
        val raw = """
            <<<FILE path="hello.py" action="write">>>
            ```python
            print("hi")
            ```
            <<<END_FILE>>>
        """.trimIndent()
        val parsed = AiResponseParser.parse(raw)
        assertEquals(1, parsed.changes.size)
        assertEquals("print(\"hi\")", parsed.changes[0].newContent)
    }

    @Test
    fun parsesSingleQuotedFileAndReadAttributes() {
        val raw = """
            <<<READ_FILE path='build.gradle.kts'>>>
            <<<FILE path='notes/todo.md' action='write'>>>
            - ship v2
            <<<END_FILE>>>
        """.trimIndent()
        val parsed = AiResponseParser.parse(raw)
        assertEquals(listOf("build.gradle.kts"), parsed.readRequests)
        assertEquals(1, parsed.changes.size)
        assertEquals("notes/todo.md", parsed.changes[0].path)
        assertEquals("- ship v2", parsed.changes[0].newContent)
    }
}
