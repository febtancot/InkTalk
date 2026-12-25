package com.inktalk.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class InputPanelSizingTest {
    @Test
    fun instructionModeExpandsExtremePanelAndCancellationRestoresPreference() {
        for (extreme in listOf(false, true)) {
            for (active in listOf(false, true, false, true, false)) {
                val height = InputPanelSizing.desiredHeightDp(
                    expandedInput = false,
                    extremeHeightMode = extreme,
                    instructionModeActive = active,
                )
                assertEquals(if (extreme && !active) 128f else 240f, height)
            }
        }
    }

    @Test
    fun voiceModeUsesCompactHeightUntilExpandedInputIsActive() {
        assertEquals(240f, InputPanelSizing.desiredHeightDp(expandedInput = false))
        assertEquals(340f, InputPanelSizing.desiredHeightDp(expandedInput = true))
    }

    @Test
    fun extremeModeOnlyChangesTheVoicePageHeight() {
        assertEquals(
            128f,
            InputPanelSizing.desiredHeightDp(
                expandedInput = false,
                extremeHeightMode = true,
            ),
        )
        assertEquals(
            240f,
            InputPanelSizing.desiredHeightDp(
                expandedInput = false,
                extremeHeightMode = true,
                shortcutPageVisible = true,
            ),
        )
    }

    @Test
    fun expandedInputWinsOverExtremeMode() {
        assertEquals(
            340f,
            InputPanelSizing.desiredHeightDp(
                expandedInput = true,
                extremeHeightMode = true,
            ),
        )
    }

    @Test
    fun cliKeyboardGetsExtraHeightButStillUsesTheSharedScreenCap() {
        assertEquals(
            400f,
            InputPanelSizing.desiredHeightDp(
                expandedInput = true,
                cliKeyboardActive = true,
            ),
        )
        assertEquals(
            360,
            InputPanelSizing.heightPx(
                screenHeightPx = 720,
                density = 1f,
                desiredHeightDp = InputPanelSizing.desiredHeightDp(
                    expandedInput = true,
                    cliKeyboardActive = true,
                ),
            ),
        )
    }

    @Test
    fun narrowExtremeModeKeepsModeButtonsAtBottomLeft() {
        assertEquals(
            false,
            InputPanelSizing.canPlaceExtremeModeButtonsInToolbar(
                availableWidthPx = 720,
                density = 2f,
                aiActionsWidthPx = 384,
            ),
        )
        assertEquals(
            false,
            InputPanelSizing.canPlaceExtremeModeButtonsInToolbar(
                availableWidthPx = 891,
                density = 2f,
                aiActionsWidthPx = 384,
            ),
        )
        assertEquals(
            true,
            InputPanelSizing.canPlaceExtremeModeButtonsInToolbar(
                availableWidthPx = 892,
                density = 2f,
                aiActionsWidthPx = 384,
            ),
        )
    }

    @Test
    fun wideExtremeModeKeepsToolbarFullWidthAndMirrorsOnlyTheLowerControlZone() {
        assertEquals(1280, InputPanelSizing.extremeWideToolbarWidthPx(1280))
        assertEquals(
            320f,
            InputPanelSizing.extremeWideControlTranslationPx(1280, controlsOnRight = true),
        )
        assertEquals(
            -320f,
            InputPanelSizing.extremeWideControlTranslationPx(1280, controlsOnRight = false),
        )
        assertEquals(
            51f,
            InputPanelSizing.extremeWideSwapTranslationPx(1.5f, controlsOnRight = true),
        )
        assertEquals(
            -51f,
            InputPanelSizing.extremeWideSwapTranslationPx(1.5f, controlsOnRight = false),
        )
    }

    @Test
    fun screenshotSizedExpandedWindowKeepsToolbarStableAcrossKeyboardAndVoiceModes() {
        // 1280px / 960dp, matching the screenshot's 64px rendering of the 48dp toolbar.
        val density = 4f / 3f
        val profile = AdaptiveWindowProfile.fromPixels(
            widthPx = 1280,
            heightPx = 960,
            density = density,
        )

        assertEquals(AdaptiveWindowProfile.WidthClass.EXPANDED, profile.widthClass)
        assertEquals(true, profile.useSplitImeLayout(auxiliaryKeyboardActive = true))
        assertEquals(344, profile.controlColumnWidthDp(auxiliaryKeyboardActive = true))
        assertEquals(1280, InputPanelSizing.extremeWideToolbarWidthPx(1280))
        assertEquals(
            453,
            InputPanelSizing.heightPx(
                screenHeightPx = 960,
                density = density,
                desiredHeightDp = InputPanelSizing.EXPANDED_INPUT_HEIGHT_DP,
                maximumScreenFraction = 0.85f,
            ),
        )
        assertEquals(
            171,
            InputPanelSizing.heightPx(
                screenHeightPx = 960,
                density = density,
                desiredHeightDp = InputPanelSizing.EXTREME_VOICE_HEIGHT_DP,
            ),
        )
    }

    @Test
    fun portraitInnerScreenKeepsTheOuterScreenExtremeLayout() {
        assertEquals(
            false,
            InputPanelSizing.usesExtremeWideSingleHandLayout(
                isWideWindow = true,
                isLandscape = false,
            ),
        )
        assertEquals(
            true,
            InputPanelSizing.usesExtremeWideSingleHandLayout(
                isWideWindow = true,
                isLandscape = true,
            ),
        )
    }

    @Test
    fun compactVoiceHeightStillHonorsHalfScreenLimit() {
        assertEquals(
            720,
            InputPanelSizing.heightPx(
                screenHeightPx = 2400,
                density = 3f,
                desiredHeightDp = InputPanelSizing.desiredHeightDp(expandedInput = false),
            ),
        )
    }

    @Test
    fun desiredHeightIsUsedWhenBelowHalfScreen() {
        assertEquals(1020, InputPanelSizing.heightPx(screenHeightPx = 2400, density = 3f))
    }

    @Test
    fun heightNeverExceedsHalfScreen() {
        assertEquals(450, InputPanelSizing.heightPx(screenHeightPx = 900, density = 2f))
    }

    @Test
    fun fullKeyboardCanUseMoreLandscapeHeightWhenRequested() {
        assertEquals(
            306,
            InputPanelSizing.heightPx(
                screenHeightPx = 360,
                density = 1f,
                desiredHeightDp = InputPanelSizing.EXPANDED_INPUT_HEIGHT_DP,
                maximumScreenFraction = 0.85f,
            ),
        )
    }
}
