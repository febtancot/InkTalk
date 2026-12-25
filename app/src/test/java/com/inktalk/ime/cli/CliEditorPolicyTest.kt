package com.inktalk.ime.cli

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Test

class CliEditorPolicyTest {
    @Test
    fun regularPasswordFieldRequiresSecureDirectMode() {
        val inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

        assertEquals(
            CliEditorSecurity.CONFIRMED_SENSITIVE,
            CliEditorPolicy.classify("com.example.notes", inputType),
        )
    }

    @Test
    fun knownTerminalRemainsAmbiguousEvenWithVisiblePasswordVariation() {
        val inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

        assertEquals(
            CliEditorSecurity.TERMINAL_AMBIGUOUS,
            CliEditorPolicy.classify("com.termux", inputType),
        )
    }
}
