package com.inktalk.ime.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * 将宿主编辑器属性收敛为全键盘需要的安全与动作策略。
 *
 * 密码字段强制使用直接英文/数字键面，不显示拼音组合与候选，也不允许个性化学习。
 */
data class FullKeyboardEditorProfile(
    val forcedLanguage: FullKeyboardLanguage?,
    val forcedPage: FullKeyboardPage?,
    val editorAction: FullKeyboardEditorAction,
    val sensitive: Boolean,
    val lockLanguage: Boolean,
    val asciiOnly: Boolean,
    val allowPersonalizedLearning: Boolean,
)

object FullKeyboardEditorPolicy {
    fun effectiveLanguage(
        preferredLanguage: FullKeyboardLanguage,
        profile: FullKeyboardEditorProfile,
    ): FullKeyboardLanguage = profile.forcedLanguage ?: preferredLanguage

    fun resolve(editorInfo: EditorInfo?): FullKeyboardEditorProfile {
        val inputType = editorInfo?.inputType ?: InputType.TYPE_NULL
        val imeOptions = editorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val sensitive = isSensitiveInputType(inputType)
        val noLearning = imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        val asciiOnly = imeOptions and EditorInfo.IME_FLAG_FORCE_ASCII != 0

        val forcedPage = when (inputClass) {
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_DATETIME,
            InputType.TYPE_CLASS_PHONE,
            -> FullKeyboardPage.NUMBERS
            else -> null
        }
        val forcedLanguage = when {
            sensitive -> FullKeyboardLanguage.ENGLISH
            asciiOnly -> FullKeyboardLanguage.ENGLISH
            inputClass != InputType.TYPE_CLASS_TEXT -> null
            isAsciiTextVariation(inputType) -> FullKeyboardLanguage.ENGLISH
            else -> null
        }

        return FullKeyboardEditorProfile(
            forcedLanguage = forcedLanguage,
            forcedPage = forcedPage,
            editorAction = resolveEditorAction(editorInfo),
            sensitive = sensitive,
            lockLanguage = sensitive || asciiOnly,
            asciiOnly = asciiOnly,
            allowPersonalizedLearning = !sensitive && !noLearning,
        )
    }

    fun initialShiftState(
        cursorCapsMode: Int,
        effectiveLanguage: FullKeyboardLanguage,
    ): FullKeyboardShiftState {
        if (effectiveLanguage != FullKeyboardLanguage.ENGLISH) {
            return FullKeyboardShiftState.OFF
        }
        return if (cursorCapsMode != 0) FullKeyboardShiftState.ONCE else FullKeyboardShiftState.OFF
    }

    fun isSensitiveInputType(inputType: Int): Boolean {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private fun isAsciiTextVariation(inputType: Int): Boolean {
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI
    }

    private fun resolveEditorAction(editorInfo: EditorInfo?): FullKeyboardEditorAction {
        if (editorInfo == null) return FullKeyboardEditorAction.ENTER
        if (editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) {
            return FullKeyboardEditorAction.ENTER
        }
        val customLabel = editorInfo.actionLabel?.toString()?.takeIf(String::isNotBlank)
        if (customLabel != null && editorInfo.actionId != 0) {
            return FullKeyboardEditorAction(
                label = customLabel.take(MAX_ACTION_LABEL_CHARS),
                actionId = editorInfo.actionId,
                accessibilityLabel = customLabel,
            )
        }

        val action = editorInfo.imeOptions and EditorInfo.IME_MASK_ACTION
        return when (action) {
            EditorInfo.IME_ACTION_GO -> action("前往", "前往", action)
            EditorInfo.IME_ACTION_SEARCH -> action("搜索", "搜索", action)
            EditorInfo.IME_ACTION_SEND -> action("发送", "发送", action)
            EditorInfo.IME_ACTION_NEXT -> action("下一项", "移动到下一项", action)
            EditorInfo.IME_ACTION_DONE -> action("完成", "完成输入", action)
            EditorInfo.IME_ACTION_PREVIOUS -> action("上一项", "移动到上一项", action)
            else -> FullKeyboardEditorAction.ENTER
        }
    }

    private fun action(
        label: String,
        accessibilityLabel: String,
        id: Int,
    ) = FullKeyboardEditorAction(
        label = label,
        actionId = id,
        accessibilityLabel = accessibilityLabel,
    )

    private const val MAX_ACTION_LABEL_CHARS = 4
}
