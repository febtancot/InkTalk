package com.inktalk.ime.keyboard

import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinLexiconTest {
    @Test
    fun parsesCandidatesAndPreservesSeparatorsWhileNormalizingCase() {
        val lexicon = PinyinLexicon.from(
            ByteArrayInputStream("ni'hao\t你好 你号\nzhongwen\t中文\n".toByteArray())
        )

        assertEquals(listOf("你好", "你号"), lexicon.candidates("Ni'Hao"))
        assertEquals(listOf("中文"), lexicon.candidates("zhongwen"))
        assertTrue(lexicon.candidates("missing").isEmpty())
    }

    @Test
    fun bundledDictionaryContainsRepresentativeChinesePhrases() {
        val dictionary = File("src/main/res/raw/pinyin_dictionary.tsv").readText()

        assertTrue(dictionary.contains("nihao\t你好"))
        assertTrue(dictionary.contains("zhongwen\t中文"))
        assertTrue(dictionary.contains("shurufa\t输入法"))
        assertTrue(dictionary.lineSequence().count() > 30_000)
    }

    @Test
    fun bundledDictionaryComposesACommonSentenceWithoutAWholeEntry() {
        val lexicon = File("src/main/res/raw/pinyin_dictionary.tsv")
            .inputStream()
            .use(PinyinLexicon::from)

        val candidates = lexicon.query("woxiangchifan", pageSize = 100).candidates
        val first = candidates.first()

        assertEquals("我想吃饭", first.text)
        assertEquals("woxiangchifan".length, first.consumedRawChars)
        assertEquals(7, candidates.first { it.text == "我想" }.consumedRawChars)
    }
}
