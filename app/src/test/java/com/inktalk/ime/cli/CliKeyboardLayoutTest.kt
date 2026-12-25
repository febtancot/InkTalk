package com.inktalk.ime.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CliKeyboardLayoutTest {
    @Test
    fun everyPageIncludesTerminalControlAndExecutionKeys() {
        CliKeyboardPage.entries.forEach { page ->
            val actions = CliKeyboardLayout.rows(page, uppercase = false).flatten()
                .map(CliKeyboardKey::action)

            assertTrue(CliKeyboardAction.Escape in actions)
            assertTrue(CliKeyboardAction.Tab in actions)
            assertTrue(CliKeyboardAction.Control in actions)
            assertTrue(CliKeyboardAction.Alt in actions)
            assertTrue(CliKeyboardAction.Enter in actions)
            assertTrue(CliKeyboardAction.Backspace in actions)
        }
    }

    @Test
    fun uppercaseAffectsLettersButNotSymbols() {
        val lowercase = CliKeyboardLayout.rows(CliKeyboardPage.LETTERS, false).flatten()
            .map(CliKeyboardKey::label)
        val uppercase = CliKeyboardLayout.rows(CliKeyboardPage.LETTERS, true).flatten()
            .map(CliKeyboardKey::label)

        assertTrue("q" in lowercase)
        assertTrue("Q" in uppercase)
        assertEquals(
            CliKeyboardLayout.rows(CliKeyboardPage.SYMBOLS, false),
            CliKeyboardLayout.rows(CliKeyboardPage.SYMBOLS, true),
        )
    }
}
