package com.inktalk.ime.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

class ExtremeHeightLayoutContractTest {
    @Test
    fun topToolbarIsGlobalFullWidthChromeAboveTheModePages() {
        val document = document("ime_voice_panel.xml")
        val root = document.documentElement
        val toolbar = document.elementById("topToolbar")
        val voicePage = document.elementById("pageVoice")
        val aiActions = document.elementById("aiActionRow")
        val toolbarActions = document.elementById("toolbarActionGroup")

        assertSame(root, toolbar.parentNode)
        assertEquals("match_parent", toolbar.getAttributeNS(ANDROID_NAMESPACE, "layout_width"))
        assertSame(toolbar, aiActions.parentNode?.parentNode)
        assertSame(toolbar, toolbarActions.parentNode)
        assertTrue(
            toolbar.compareDocumentPosition(voicePage).toInt() and
                Node.DOCUMENT_POSITION_FOLLOWING.toInt() != 0,
        )
        assertTrue(
            aiActions.compareDocumentPosition(toolbarActions).toInt() and
                Node.DOCUMENT_POSITION_FOLLOWING.toInt() != 0,
        )
    }

    @Test
    fun modeButtonsCanMoveBetweenVoiceRowAndTopToolbar() {
        val document = document("ime_voice_panel.xml")
        val voiceRow = document.elementById("voicePurposeButtonRow")
        val purposeControls = document.elementById("voicePurposeControls")
        val purposePill = document.elementById("voicePurposeModePill")
        val microphone = document.elementById("btnMic")
        val voiceActionArea = document.elementById("voiceActionArea")
        val settings = document.elementById("btnSettings")
        val sideSwap = document.elementById("btnExtremeSideSwap")

        document.elementById("topToolbar")
        document.elementById("toolbarActionGroup")
        assertSame(voiceRow, document.elementById("btnHandwritingMode").parentNode)
        assertSame(voiceRow, document.elementById("btnNumericKeypadMode").parentNode)
        assertSame(purposeControls, purposePill.parentNode)
        assertSame(purposeControls, microphone.parentNode)
        assertSame(voiceActionArea, purposeControls.parentNode)
        assertSame(voiceActionArea, settings.parentNode)
        assertSame(voiceActionArea, sideSwap.parentNode)
        assertEquals("gone", sideSwap.getAttributeNS(ANDROID_NAMESPACE, "visibility"))
        assertEquals(
            "78dp",
            document.elementById("voiceActionArea")
                .getAttributeNS(ANDROID_NAMESPACE, "layout_height"),
        )
    }

    @Test
    fun settingsExposeTheExtremeHeightSwitch() {
        val switch = document("activity_settings.xml").elementById("switchExtremeHeight")

        assertEquals(
            "@string/settings_extreme_height_title",
            switch.getAttributeNS(ANDROID_NAMESPACE, "contentDescription"),
        )
    }

    @Test
    fun settingsExposeFullKeyboardSwitchAndImeContainsReplacementPanel() {
        val switch = document("activity_settings.xml").elementById("switchFullKeyboard")
        val ime = document("ime_voice_panel.xml")

        assertEquals(
            "@string/settings_full_keyboard_title",
            switch.getAttributeNS(ANDROID_NAMESPACE, "contentDescription"),
        )
        assertEquals(
            "gone",
            ime.elementById("fullKeyboardPanel")
                .getAttributeNS(ANDROID_NAMESPACE, "visibility"),
        )
        ime.elementById("btnNumericKeypadMode")
    }

    @Test
    fun settingsExposeRimeFallbackLearningAndClearControls() {
        val settings = document("activity_settings.xml")

        assertEquals(
            "@string/settings_rime_pinyin_title",
            settings.elementById("switchRimePinyin")
                .getAttributeNS(ANDROID_NAMESPACE, "contentDescription"),
        )
        assertEquals(
            "@string/settings_pinyin_learning_title",
            settings.elementById("switchPinyinLearning")
                .getAttributeNS(ANDROID_NAMESPACE, "contentDescription"),
        )
        assertEquals(
            "@string/settings_clear_pinyin_learning",
            settings.elementById("btnClearPinyinLearning")
                .getAttributeNS(ANDROID_NAMESPACE, "text"),
        )
    }

    @Test
    fun cliEntryStaysInTopToolbarAndHasDedicatedVoiceAndKeyboardControls() {
        val ime = document("ime_voice_panel.xml")

        assertSame(ime.elementById("aiActionRow"), ime.elementById("btnCliMode").parentNode)
        assertEquals(
            "@drawable/ic_tabler_command_24",
            ime.elementById("btnCmd").getAttributeNS(ANDROID_NAMESPACE, "src"),
        )
        assertSame(
            ime.elementById("voiceActionArea"),
            ime.elementById("cliVoiceControls").parentNode,
        )
        assertEquals(
            "gone",
            ime.elementById("cliKeyboardPanel")
                .getAttributeNS(ANDROID_NAMESPACE, "visibility"),
        )
        document("activity_settings.xml").elementById("btnEditCliHotwords")
    }

    private fun document(fileName: String): Document =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(File("src/main/res/layout/$fileName"))

    private fun Document.elementById(id: String): Element {
        val elements = getElementsByTagName("*")
        return (0 until elements.length)
            .map { elements.item(it) as Element }
            .firstOrNull {
                it.getAttributeNS(ANDROID_NAMESPACE, "id") == "@+id/$id"
            } ?: throw AssertionError("Missing $id")
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
