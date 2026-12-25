package com.inktalk.ime.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandBufferTest {
    @Test
    fun sentDraftRejectsEveryMutationUntilExplicitlyUnlocked() {
        val buffer = CommandBuffer()
        buffer.setText("git s")
        val sent = buffer.snapshot()
        buffer.freeze()
        assertFalse(buffer.replaceWithSuggestion("git status"))
        assertFalse(buffer.appendRecognized("--help"))
        assertFalse(buffer.insert("x"))
        assertFalse(buffer.setText("other"))
        assertFalse(buffer.restore(CommandBufferSnapshot("other", 1)))
        assertFalse(buffer.backspace())
        assertFalse(buffer.moveLeft())
        assertFalse(buffer.moveRight())
        buffer.clear(); buffer.moveToStart(); buffer.moveToEnd()
        assertEquals(sent, buffer.snapshot())
        buffer.unlock()
        assertTrue(buffer.replaceWithSuggestion("git status"))
        assertEquals("git status", buffer.text)
    }

    @Test
    fun recognizedQuotedWhitespaceIsPreservedThroughCommitBuffer() {
        val buffer = CommandBuffer()
        assertTrue(buffer.appendRecognized("echo \"a  b|c\""))
        assertEquals("echo \"a  b|c\"", buffer.text)
    }

    @Test
    fun editsLocallyWithoutSplittingUnicodeCodePoint() {
        val buffer = CommandBuffer()
        assertTrue(buffer.setText("a😀b", cursor = 3))

        assertTrue(buffer.moveLeft())
        assertEquals(1, buffer.cursor)
        assertTrue(buffer.backspace())
        assertEquals("😀b", buffer.text)
    }

    @Test
    fun appendsRecognizedSegmentsWithOneSeparator() {
        val buffer = CommandBuffer()
        buffer.appendRecognized("codex")
        buffer.appendRecognized("resume --last")

        assertEquals("codex resume --last", buffer.text)
    }

    @Test
    fun previewsRealtimeRecognitionAtTheCursorWithoutMutatingDraft() {
        val buffer = CommandBuffer()
        buffer.setText("codex --help", cursor = 5)

        assertEquals(
            "codex resume▌ --help",
            buffer.displayTextWithRecognized("resume"),
        )
        assertEquals("codex --help", buffer.text)
        assertEquals(5, buffer.cursor)
    }

    @Test
    fun realtimePreviewNormalizesControlCharactersLikeFinalInsertion() {
        val buffer = CommandBuffer()
        buffer.setText("git")

        assertEquals(
            "git status --short▌",
            buffer.displayTextWithRecognized("status\n--short"),
        )
    }

    @Test
    fun appliesCompletionAgainstExistingPrefix() {
        val buffer = CommandBuffer()
        buffer.setText("codex res")

        assertTrue(buffer.replaceWithSuggestion("codex resume"))
        assertEquals("codex resume", buffer.text)
    }

    @Test
    fun rejectsTextBeyondCodePointLimitWithoutChangingDraft() {
        val buffer = CommandBuffer(maximumCodePoints = 3)
        assertTrue(buffer.insert("ab"))
        assertFalse(buffer.insert("cd"))
        assertEquals("ab", buffer.text)
    }

    @Test
    fun restoresTheExactPreNormalizationDraftAndCursor() {
        val buffer = CommandBuffer()
        buffer.setText("codex", cursor = 2)
        val before = buffer.snapshot()
        buffer.appendRecognized("resume --last")

        assertTrue(buffer.restore(before))
        assertEquals("codex", buffer.text)
        assertEquals(2, buffer.cursor)
    }

    @Test
    fun directNewlinesAreRejectedAndRecognizedNewlinesBecomeSpaces() {
        val buffer = CommandBuffer()

        assertFalse(buffer.insert("echo one\necho two"))
        assertFalse(buffer.insert("echo\u0007bell"))
        assertTrue(buffer.appendRecognized("review this\nthen run tests"))
        assertEquals("review this then run tests", buffer.text)
    }
}
