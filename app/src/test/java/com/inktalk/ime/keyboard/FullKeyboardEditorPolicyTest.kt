package com.inktalk.ime.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullKeyboardEditorPolicyTest {
    @Test
    fun passwordForcesDirectEnglishAndDisablesLearning() {
        val profile = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            },
        )

        assertTrue(profile.sensitive)
        assertFalse(profile.allowPersonalizedLearning)
        assertEquals(FullKeyboardLanguage.ENGLISH, profile.forcedLanguage)
        assertNull(profile.forcedPage)
    }

    @Test
    fun numericPasswordUsesNumberPageAndDisablesLearning() {
        val profile = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            },
        )

        assertTrue(profile.sensitive)
        assertEquals(FullKeyboardPage.NUMBERS, profile.forcedPage)
        assertFalse(profile.allowPersonalizedLearning)
    }

    @Test
    fun noPersonalizedLearningFlagIsHonoredForNormalText() {
        val profile = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT
                imeOptions = EditorInfo.IME_ACTION_DONE or
                    EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            },
        )

        assertFalse(profile.sensitive)
        assertFalse(profile.allowPersonalizedLearning)
        assertEquals(EditorInfo.IME_ACTION_DONE, profile.editorAction.actionId)
        assertEquals("完成", profile.editorAction.label)
    }

    @Test
    fun emailAndUrlFieldsPreferEnglishWithoutDisablingLearning() {
        listOf(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        ).forEach { variation ->
            val profile = FullKeyboardEditorPolicy.resolve(
                EditorInfo().apply {
                    inputType = InputType.TYPE_CLASS_TEXT or variation
                },
            )

            assertEquals(FullKeyboardLanguage.ENGLISH, profile.forcedLanguage)
            assertTrue(profile.allowPersonalizedLearning)
        }
    }

    @Test
    fun searchAndCustomEditorActionsDriveEnterPresentation() {
        val search = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_SEARCH },
        )
        val custom = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply {
                actionId = 42
                actionLabel = "立即提交"
            },
        )

        assertEquals("搜索", search.editorAction.label)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, search.editorAction.actionId)
        assertEquals("立即提交", custom.editorAction.label)
        assertEquals(42, custom.editorAction.actionId)
    }

    @Test
    fun noEnterActionKeepsLiteralEnterAndForceAsciiUsesEnglish() {
        val profile = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                imeOptions = EditorInfo.IME_ACTION_SEND or
                    EditorInfo.IME_FLAG_NO_ENTER_ACTION or
                    EditorInfo.IME_FLAG_FORCE_ASCII
            },
        )

        assertNull(profile.editorAction.actionId)
        assertEquals("↵", profile.editorAction.label)
        assertEquals(FullKeyboardLanguage.ENGLISH, profile.forcedLanguage)
        assertTrue(profile.lockLanguage)
        assertTrue(profile.asciiOnly)
    }

    @Test
    fun userSelectedEnglishStillHonorsCursorCapsModeInNormalText() {
        assertEquals(
            FullKeyboardShiftState.ONCE,
            FullKeyboardEditorPolicy.initialShiftState(
                cursorCapsMode = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                effectiveLanguage = FullKeyboardLanguage.ENGLISH,
            ),
        )
        assertEquals(
            FullKeyboardShiftState.OFF,
            FullKeyboardEditorPolicy.initialShiftState(
                cursorCapsMode = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                effectiveLanguage = FullKeyboardLanguage.CHINESE,
            ),
        )
    }

    @Test
    fun forcedPasswordLanguageDoesNotOverwriteChinesePreference() {
        val password = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            },
        )
        val normal = FullKeyboardEditorPolicy.resolve(
            EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT },
        )

        assertEquals(
            FullKeyboardLanguage.ENGLISH,
            FullKeyboardEditorPolicy.effectiveLanguage(FullKeyboardLanguage.CHINESE, password),
        )
        assertEquals(
            FullKeyboardLanguage.CHINESE,
            FullKeyboardEditorPolicy.effectiveLanguage(FullKeyboardLanguage.CHINESE, normal),
        )
    }
}
