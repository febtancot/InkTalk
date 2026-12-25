package com.inktalk.ime.cli

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CliModifierStateTest {
    @Test
    fun oneTapAppliesToOneKey() {
        val state = CliModifierState()
        state.tap(CliModifier.CONTROL, nowMs = 100)

        assertTrue(CliModifier.CONTROL in state.active)
        state.afterKey()
        assertFalse(CliModifier.CONTROL in state.active)
    }

    @Test
    fun doubleTapLocksUntilTheModifierIsTappedAgain() {
        val state = CliModifierState()
        state.tap(CliModifier.ALT, nowMs = 100)
        state.tap(CliModifier.ALT, nowMs = 300)

        assertTrue(CliModifier.ALT in state.locked)
        state.afterKey()
        assertTrue(CliModifier.ALT in state.active)
        state.tap(CliModifier.ALT, nowMs = 900)
        assertFalse(CliModifier.ALT in state.active)
    }

    @Test
    fun clearReleasesLockedModifiersAcrossEditorChanges() {
        val state = CliModifierState()
        state.tap(CliModifier.CONTROL, 10)
        state.tap(CliModifier.CONTROL, 20)

        state.clear()

        assertTrue(state.active.isEmpty())
        assertTrue(state.locked.isEmpty())
    }
}
