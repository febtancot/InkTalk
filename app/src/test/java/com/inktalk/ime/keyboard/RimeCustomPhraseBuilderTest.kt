package com.inktalk.ime.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RimeCustomPhraseBuilderTest {
    @Test
    fun keepsExactReadingsAndSynthesizesMissingChineseAndAsciiTerms() {
        val rows = RimeCustomPhraseBuilder.build(
            dictionaryLines = sequenceOf(
                "刘\tliu\t10",
                "宇\tyu\t10",
                "航\thang\t20",
                "行\thang\t5",
                "行\txing\t30",
                "阿里云\ta li yun\t50",
            ),
            preferredTerms = linkedSetOf("阿里云", "刘宇航", "InkTalk", "行"),
        )

        assertTrue("阿里云\taliyun\t100" in rows)
        assertTrue("刘宇航\tliuyuhang\t100" in rows)
        assertTrue("InkTalk\tinktalk\t100" in rows)
        assertEquals("行\txing\t100", rows.first { it.startsWith("行\t") })
        assertEquals(
            PinyinCandidate("刘宇航", 9),
            RimeCustomPhraseBuilder.candidatesForInput("liuyuhang", rows)
                .first { it.text == "刘宇航" },
        )
    }

    @Test
    fun skipsTermsWhoseReadingCannotBeDerived() {
        val rows = RimeCustomPhraseBuilder.build(
            dictionaryLines = sequenceOf("已\tyi\t10"),
            preferredTerms = setOf("未知词"),
        )

        assertTrue(rows.isEmpty())
    }
}
