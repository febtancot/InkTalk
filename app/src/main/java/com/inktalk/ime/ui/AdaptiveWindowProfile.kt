package com.inktalk.ime.ui

import kotlin.math.min
import kotlin.math.roundToInt

data class WideImePlacement(
    val inputContentOnRight: Boolean,
    val voiceControlsOnRight: Boolean,
) {
    /** The swap affordance sits against the gutter between the two wide-screen columns. */
    val controlInnerEdgeAtStart: Boolean
        get() = voiceControlsOnRight
}

/**
 * 宽屏语音页的左右分配策略。
 *
 * 未启动辅助键盘时沿用已保存的内容区位置；启动数字键盘、全键盘或 CLI 键盘后，键盘占用
 * 原语音控制区所在的一侧，语音控制区移动到另一侧。手写模式不触发此交换。
 */
object WideImePlacementPolicy {
    fun resolve(
        configuredContentOnRight: Boolean,
        auxiliaryKeyboardActive: Boolean,
    ): WideImePlacement {
        val configuredVoiceControlsOnRight = !configuredContentOnRight
        val inputContentOnRight = if (auxiliaryKeyboardActive) {
            configuredVoiceControlsOnRight
        } else {
            configuredContentOnRight
        }
        return WideImePlacement(
            inputContentOnRight = inputContentOnRight,
            voiceControlsOnRight = !inputContentOnRight,
        )
    }
}

/**
 * 只依据当前窗口可用空间生成布局配置，不依赖设备型号或是否为折叠屏。
 */
data class AdaptiveWindowProfile(
    val widthDp: Int,
    val heightDp: Int,
) {
    enum class WidthClass {
        COMPACT,
        MEDIUM,
        EXPANDED,
    }

    val widthClass: WidthClass = when {
        widthDp >= EXPANDED_WIDTH_DP -> WidthClass.EXPANDED
        widthDp >= MEDIUM_WIDTH_DP -> WidthClass.MEDIUM
        else -> WidthClass.COMPACT
    }

    val isWide: Boolean get() = widthClass != WidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == WidthClass.EXPANDED

    /** 语音、手写和辅助键盘主区域不在大屏上无限拉伸。 */
    val imePrimaryContentMaxWidthDp: Int = when (widthClass) {
        WidthClass.COMPACT -> widthDp
        WidthClass.MEDIUM, WidthClass.EXPANDED -> IME_PRIMARY_MAX_WIDTH_DP
    }

    /** 快捷键允许比语音内容稍宽，但仍保持可触达的按键宽度。 */
    val imeShortcutContentMaxWidthDp: Int = when (widthClass) {
        WidthClass.COMPACT -> widthDp
        WidthClass.MEDIUM -> IME_PRIMARY_MAX_WIDTH_DP
        WidthClass.EXPANDED -> IME_SHORTCUT_MAX_WIDTH_DP
    }

    val imeControlColumnWidthDp: Int = when (widthClass) {
        WidthClass.COMPACT -> widthDp
        WidthClass.MEDIUM -> IME_CONTROL_MEDIUM_WIDTH_DP
        WidthClass.EXPANDED -> IME_CONTROL_EXPANDED_WIDTH_DP
    }

    /** Medium windows keep auxiliary keyboards full-width so ten-key rows remain tappable. */
    fun useSplitImeLayout(auxiliaryKeyboardActive: Boolean): Boolean =
        isWide && (
            !auxiliaryKeyboardActive || widthDp >= IME_AUXILIARY_SPLIT_MIN_WIDTH_DP
            )

    /** On expanded windows reserve more width for a QWERTY keyboard than for voice content. */
    fun controlColumnWidthDp(auxiliaryKeyboardActive: Boolean): Int =
        if (auxiliaryKeyboardActive) {
            min(imeControlColumnWidthDp, IME_AUXILIARY_CONTROL_WIDTH_DP)
        } else {
            imeControlColumnWidthDp
        }

    fun contentWidthPx(availableWidthPx: Int, density: Float, maxWidthDp: Int): Int {
        val maximum = (maxWidthDp * density).roundToInt()
        return min(availableWidthPx, maximum).coerceAtLeast(1)
    }

    companion object {
        const val MEDIUM_WIDTH_DP = 600
        const val EXPANDED_WIDTH_DP = 840
        const val IME_PRIMARY_MAX_WIDTH_DP = 900
        const val IME_SHORTCUT_MAX_WIDTH_DP = 840
        const val IME_CONTROL_MEDIUM_WIDTH_DP = 340
        const val IME_CONTROL_EXPANDED_WIDTH_DP = 380
        const val IME_AUXILIARY_SPLIT_MIN_WIDTH_DP = 900
        // 12dp start + 124dp mode pill + 8dp gap + 56dp centred microphone requires
        // at least 344dp. This also leaves a 530dp QWERTY area inside the 900dp page.
        const val IME_AUXILIARY_CONTROL_WIDTH_DP = 344
        const val APP_CONTENT_MAX_WIDTH_DP = 840

        fun fromPixels(widthPx: Int, heightPx: Int, density: Float): AdaptiveWindowProfile {
            val safeDensity = density.takeIf { it > 0f } ?: 1f
            return AdaptiveWindowProfile(
                widthDp = (widthPx / safeDensity).roundToInt().coerceAtLeast(1),
                heightDp = (heightPx / safeDensity).roundToInt().coerceAtLeast(1),
            )
        }
    }
}
