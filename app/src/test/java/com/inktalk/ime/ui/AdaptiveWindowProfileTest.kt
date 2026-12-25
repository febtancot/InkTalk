package com.inktalk.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveWindowProfileTest {
    @Test
    fun classifiesCurrentWindowWidth() {
        val compact = AdaptiveWindowProfile(widthDp = 599, heightDp = 800)
        val medium = AdaptiveWindowProfile(widthDp = 600, heightDp = 800)
        val expanded = AdaptiveWindowProfile(widthDp = 840, heightDp = 800)

        assertEquals(AdaptiveWindowProfile.WidthClass.COMPACT, compact.widthClass)
        assertEquals(AdaptiveWindowProfile.WidthClass.MEDIUM, medium.widthClass)
        assertEquals(AdaptiveWindowProfile.WidthClass.EXPANDED, expanded.widthClass)
        assertFalse(compact.isWide)
        assertTrue(medium.isWide)
        assertTrue(expanded.isExpanded)
        assertEquals(900, expanded.imePrimaryContentMaxWidthDp)
        assertEquals(340, medium.imeControlColumnWidthDp)
        assertEquals(380, expanded.imeControlColumnWidthDp)
    }

    @Test
    fun constrainsImeContentWithoutExpandingCompactWindows() {
        val profile = AdaptiveWindowProfile(widthDp = 1000, heightDp = 800)

        assertEquals(1440, profile.contentWidthPx(2000, density = 2f, maxWidthDp = 720))
        assertEquals(900, profile.contentWidthPx(900, density = 2f, maxWidthDp = 720))
    }

    @Test
    fun auxiliaryKeyboardWaitsForEnoughSplitWidthAndThenReservesControlWidth() {
        val medium = AdaptiveWindowProfile(widthDp = 700, heightDp = 800)
        val narrowExpanded = AdaptiveWindowProfile(widthDp = 840, heightDp = 800)
        val splitReady = AdaptiveWindowProfile(widthDp = 900, heightDp = 800)

        assertFalse(medium.useSplitImeLayout(auxiliaryKeyboardActive = true))
        assertTrue(medium.useSplitImeLayout(auxiliaryKeyboardActive = false))
        assertFalse(narrowExpanded.useSplitImeLayout(auxiliaryKeyboardActive = true))
        assertTrue(splitReady.useSplitImeLayout(auxiliaryKeyboardActive = true))
        assertEquals(344, splitReady.controlColumnWidthDp(auxiliaryKeyboardActive = true))
        assertEquals(380, narrowExpanded.controlColumnWidthDp(auxiliaryKeyboardActive = false))
    }

    @Test
    fun buildsProfileFromCurrentPixels() {
        val profile = AdaptiveWindowProfile.fromPixels(widthPx = 1768, heightPx = 2208, density = 2f)

        assertEquals(884, profile.widthDp)
        assertEquals(1104, profile.heightDp)
        assertTrue(profile.isExpanded)
    }

    @Test
    fun auxiliarySplitAvoidsVoiceControlOverlapWithoutSqueezingQwertyKeys() {
        val profile = AdaptiveWindowProfile(widthDp = 900, heightDp = 700)
        val controlWidth = profile.controlColumnWidthDp(auxiliaryKeyboardActive = true)
        val purposePillRight = 12 + 124
        val microphoneLeft = controlWidth / 2 - 56 / 2
        val keyboardWidth = 900 - 16 - 10 - controlWidth
        val tenKeyWidth = (keyboardWidth - 8 - 10 * 4) / 10f

        assertTrue(microphoneLeft - purposePillRight >= 8)
        assertTrue(tenKeyWidth >= 48f)
    }

    @Test
    fun auxiliaryKeyboardTakesTheConfiguredVoiceSideAndPushesVoiceAcross() {
        val configuredVoiceRight = WideImePlacementPolicy.resolve(
            configuredContentOnRight = false,
            auxiliaryKeyboardActive = true,
        )
        val configuredVoiceLeft = WideImePlacementPolicy.resolve(
            configuredContentOnRight = true,
            auxiliaryKeyboardActive = true,
        )

        assertTrue(configuredVoiceRight.inputContentOnRight)
        assertFalse(configuredVoiceRight.voiceControlsOnRight)
        assertFalse(configuredVoiceRight.controlInnerEdgeAtStart)
        assertFalse(configuredVoiceLeft.inputContentOnRight)
        assertTrue(configuredVoiceLeft.voiceControlsOnRight)
        assertTrue(configuredVoiceLeft.controlInnerEdgeAtStart)
    }

    @Test
    fun voiceAndHandwritingKeepTheConfiguredWideContentSide() {
        val contentRight = WideImePlacementPolicy.resolve(
            configuredContentOnRight = true,
            auxiliaryKeyboardActive = false,
        )
        val contentLeft = WideImePlacementPolicy.resolve(
            configuredContentOnRight = false,
            auxiliaryKeyboardActive = false,
        )

        assertTrue(contentRight.inputContentOnRight)
        assertFalse(contentRight.voiceControlsOnRight)
        assertFalse(contentLeft.inputContentOnRight)
        assertTrue(contentLeft.voiceControlsOnRight)
    }
}
