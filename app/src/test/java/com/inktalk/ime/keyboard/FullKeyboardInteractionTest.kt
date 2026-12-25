package com.inktalk.ime.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullKeyboardInteractionTest {
    @Test
    fun candidateTouchTargetMeetsAndroidAccessibilityMinimum() {
        assertTrue(FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP >= 48)
    }

    @Test
    fun shiftReducerSupportsOneShotAndLockedUppercase() {
        assertEquals(
            FullKeyboardShiftState.ONCE,
            FullKeyboardShiftReducer.onTap(FullKeyboardShiftState.OFF),
        )
        assertEquals(
            FullKeyboardShiftState.OFF,
            FullKeyboardShiftReducer.afterCharacter(FullKeyboardShiftState.ONCE),
        )
        assertEquals(
            FullKeyboardShiftState.LOCKED,
            FullKeyboardShiftReducer.onLongPress(FullKeyboardShiftState.ONCE),
        )
        assertEquals(
            FullKeyboardShiftState.LOCKED,
            FullKeyboardShiftReducer.afterCharacter(FullKeyboardShiftState.LOCKED),
        )
        assertEquals(
            FullKeyboardShiftState.OFF,
            FullKeyboardShiftReducer.onTap(FullKeyboardShiftState.LOCKED),
        )
    }

    @Test
    fun shiftStateChangesLabelsActivationAndLetterCase() {
        val once = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.ENGLISH,
            page = FullKeyboardPage.LETTERS,
            shiftState = FullKeyboardShiftState.ONCE,
        ).flatten()
        val locked = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.ENGLISH,
            page = FullKeyboardPage.LETTERS,
            shiftState = FullKeyboardShiftState.LOCKED,
        ).flatten()

        assertTrue(once.any { it.action == FullKeyboardAction.Character("A") })
        assertTrue(once.single { it.action == FullKeyboardAction.Shift }.activated)
        assertEquals(
            FullKeyboardAction.ShiftLock,
            once.single { it.action == FullKeyboardAction.Shift }.longPressAction,
        )
        assertEquals("⇪", locked.single { it.action == FullKeyboardAction.Shift }.label)
    }

    @Test
    fun localCandidateStatePagesClampsAndExpands() {
        val initial = FullKeyboardCandidateState(
            candidates = (1..12).map { "c$it" },
            pageSize = 5,
        )

        assertEquals(3, initial.pageCount)
        assertEquals(listOf("c1", "c2", "c3", "c4", "c5"), initial.visibleCandidates())
        assertFalse(initial.canGoPrevious)
        assertTrue(initial.canGoNext)

        val second = initial.reduce(FullKeyboardCandidateCommand.NextPage)
        assertEquals(1, second.effectivePageIndex)
        assertEquals(listOf("c6", "c7", "c8", "c9", "c10"), second.visibleCandidates())
        assertTrue(second.canGoPrevious)

        val expanded = second.reduce(FullKeyboardCandidateCommand.SetExpanded(true))
        assertEquals(initial.candidates, expanded.visibleCandidates())
        assertFalse(expanded.canGoPrevious)
        assertFalse(expanded.canGoNext)

        val stalePage = FullKeyboardCandidateState(
            candidates = listOf("only"),
            pageIndex = 9,
            pageSize = 5,
        )
        assertEquals(0, stalePage.effectivePageIndex)
        assertEquals(listOf("only"), stalePage.visibleCandidates())
    }

    @Test
    fun compatibilityCandidateStateStaysInSingleRowUntilExplicitlyExpanded() {
        val state = FullKeyboardCandidateState.unpaged(listOf("你", "呢", "泥"))

        assertFalse(state.expanded)
        assertEquals(listOf("你", "呢", "泥"), state.visibleCandidates())
        assertFalse(state.canExpand)
    }

    @Test
    fun externalCandidateStateKeepsEnginePageAndNavigationFlags() {
        val enginePage = listOf("c13", "c14", "c15")
        val state = FullKeyboardCandidateState.externalPage(
            candidates = enginePage,
            pageIndex = 1,
            pageSize = 12,
            totalCandidateCount = 27,
            hasPreviousPage = true,
            hasNextPage = true,
        )

        assertTrue(state.usesExternalPaging)
        assertEquals(3, state.pageCount)
        assertEquals(enginePage, state.visibleCandidates())
        assertTrue(state.canGoPrevious)
        assertTrue(state.canGoNext)
        assertTrue(state.canExpand)

        val expandedSinglePage = FullKeyboardCandidateState.externalPage(
            candidates = enginePage,
            pageIndex = 0,
            pageSize = 48,
            totalCandidateCount = enginePage.size,
            hasPreviousPage = false,
            hasNextPage = false,
        ).copy(expanded = true)
        assertTrue(expandedSinglePage.canExpand)
    }

    @Test
    fun spaceGestureEmitsSignedCursorStepsAndSuppressesSpaceAfterMovement() {
        val gesture = FullKeyboardSpaceGesture(stepDistance = 20f)
        gesture.onDown(100f)

        assertEquals(0, gesture.onMove(119f))
        assertEquals(2, gesture.onMove(141f))
        assertEquals(-1, gesture.onMove(119f))
        assertFalse(gesture.onUp())

        gesture.onDown(50f)
        assertTrue(gesture.onUp())

        gesture.onDown(50f)
        gesture.cancel()
        assertFalse(gesture.onUp())
    }

    @Test
    fun deleteRepeatGateStopsQueuedRepeatsAfterRelease() {
        val state = FullKeyboardDeleteRepeatState()

        assertTrue(state.onDown())
        assertFalse(state.onDown())
        assertTrue(state.shouldRepeat())

        state.onUpOrCancel()
        assertFalse(state.shouldRepeat())
        assertTrue(state.onDown())
    }

    @Test
    fun longPressAlternatesAreSelectableForLettersAndSymbols() {
        val englishKeys = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.ENGLISH,
            page = FullKeyboardPage.LETTERS,
            shiftState = FullKeyboardShiftState.ONCE,
        ).flatten()
        val eAlternates = englishKeys
            .single { it.action == FullKeyboardAction.Character("E") }
            .longPressAction as FullKeyboardAction.ShowAlternates
        assertTrue("É" in eAlternates.alternatives)
        assertEquals(
            FullKeyboardAction.Character(eAlternates.alternatives.first()),
            eAlternates.selectionAt(0),
        )
        assertNull(eAlternates.selectionAt(eAlternates.alternatives.size))

        val symbolKeys = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.CHINESE,
            page = FullKeyboardPage.NUMBERS,
            shiftState = FullKeyboardShiftState.OFF,
        ).flatten()
        val currencyAlternates = symbolKeys
            .single { it.action == FullKeyboardAction.Character("¥") }
            .longPressAction as FullKeyboardAction.ShowAlternates
        assertTrue(listOf("\$", "€", "£").all(currencyAlternates.alternatives::contains))
    }

    @Test
    fun forceAsciiLayoutDisablesLockedControlsAndNonAsciiAlternates() {
        val letters = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.ENGLISH,
            page = FullKeyboardPage.LETTERS,
            shiftState = FullKeyboardShiftState.OFF,
            languageSwitchEnabled = false,
            asciiOnly = true,
        ).flatten()
        assertFalse(letters.single { it.action == FullKeyboardAction.SwitchLanguage }.enabled)
        assertTrue(letters.filter { it.action is FullKeyboardAction.Character }
            .all { it.longPressAction == null })

        val symbols = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.ENGLISH,
            page = FullKeyboardPage.NUMBERS,
            shiftState = FullKeyboardShiftState.OFF,
            pageSwitchEnabled = false,
            asciiOnly = true,
        ).flatten()
        assertFalse(symbols.single { it.action == FullKeyboardAction.SwitchPage }.enabled)
        val values = symbols.mapNotNull { (it.action as? FullKeyboardAction.Character)?.value }
        assertTrue(values.all { value -> value.all { it.code <= 0x7f } })
        assertTrue(symbols.filter { it.action is FullKeyboardAction.Character }
            .all { it.longPressAction == null })
    }

    @Test
    fun editorActionControlsVisibleLabelAccessibilityAndActionId() {
        val search = FullKeyboardEditorAction(
            label = "搜索",
            actionId = 3,
            accessibilityLabel = "执行搜索",
        )
        val enterKey = FullKeyboardLayout.rows(
            language = FullKeyboardLanguage.CHINESE,
            page = FullKeyboardPage.LETTERS,
            shiftState = FullKeyboardShiftState.OFF,
            editorAction = search,
        ).flatten().single { it.action == FullKeyboardAction.PerformEditorAction(3) }

        assertEquals("搜索", enterKey.label)
        assertEquals("执行搜索", enterKey.accessibilityLabel)
        assertEquals(FullKeyboardAction.Enter, FullKeyboardEditorAction.ENTER.keyAction)
    }
}
