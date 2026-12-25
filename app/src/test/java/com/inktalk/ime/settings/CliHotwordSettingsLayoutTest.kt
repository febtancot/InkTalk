package com.inktalk.ime.settings

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

class CliHotwordSettingsLayoutTest {
    @Test
    fun pageSeparatesAgentPacksFromCustomAndReadOnlyBuiltIns() {
        val document = document()
        val custom = document.elementById("editCliHotwordList")
        val builtIns = document.elementById("textCliBuiltInHotwords")

        listOf(
            "switchCliCodex",
            "switchCliClaude",
            "switchCliCopilot",
            "switchCliCursor",
            "switchCliGrok",
        ).forEach { id -> document.elementById(id) }
        assertEquals(
            "@string/cli_hotwords_custom_hint",
            custom.getAttributeNS(ANDROID_NAMESPACE, "hint"),
        )
        assertEquals("true", builtIns.getAttributeNS(ANDROID_NAMESPACE, "textIsSelectable"))
        assertTrue((custom.parentNode as Element).tagName.endsWith("AdaptiveContentLayout"))
    }

    private fun document(): Document = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(File("src/main/res/layout/activity_cli_hotword_settings.xml"))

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
