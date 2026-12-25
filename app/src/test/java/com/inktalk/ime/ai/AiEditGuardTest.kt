package com.inktalk.ime.ai

import org.junit.Assert.*
import org.junit.Test

class AiEditGuardTest {
    private fun document(session: Long = 1, text: String = "hello", cursor: Int = text.length) =
        InstructionDocumentSnapshot.fromEditor(session, text, cursor, cursor)!!

    @Test fun delayedResultCannotWriteIntoAnotherEditorWithIdenticalText() {
        val guard = AiEditGuard()
        val id = guard.begin(document())
        assertFalse(guard.complete(id, document(session = 2)))
    }

    @Test fun cancelledResultCannotConsumeNewRequest() {
        val guard = AiEditGuard()
        val old = guard.begin(document())
        guard.cancel()
        val current = guard.begin(document(text = "new"))
        assertFalse(guard.complete(old, document()))
        assertTrue(guard.complete(current, document(text = "new")))
        assertFalse(guard.complete(current, document(text = "new")))
    }

    @Test fun cursorAndContentChangesInvalidateTheResult() {
        val guard = AiEditGuard()
        assertFalse(guard.complete(guard.begin(document()), document(cursor = 0)))
        assertFalse(guard.complete(guard.begin(document()), document(text = "world")))
        assertFalse(guard.complete(guard.begin(document()), null))
    }
}
