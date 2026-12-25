package com.inktalk.ime.keyboard

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinEngineTest {
    @Test
    fun combinesMultipleSegmentsWhenWholeInputHasNoEntry() {
        val engine = lexicon(
            """
            wo	我
            xiang	想
            chi	吃
            fan	饭
            """,
        )

        val candidate = engine.query("woxiangchifan").candidates.first()

        assertEquals("我想吃饭", candidate.text)
        assertEquals("woxiangchifan".length, candidate.consumedRawChars)
    }

    @Test
    fun apostropheIsAHardBoundaryRatherThanBeingDeleted() {
        val engine = lexicon(
            """
            xian	先
            xi	西
            an	安
            """,
        )

        val withoutSeparator = engine.query("xian").candidates.first()
        val withSeparator = engine.query("xi'an").candidates.first()

        assertEquals("先", withoutSeparator.text)
        assertEquals("西安", withSeparator.text)
        assertNotEquals(withoutSeparator, withSeparator)
        assertEquals("xi'an", engine.query("Xi’An").normalizedPinyin)
    }

    @Test
    fun exposesHowManyRawCharactersAPrefixCandidateConsumes() {
        val engine = lexicon(
            """
            ni	你
            hao	好
            ma	吗
            """,
        )

        val result = engine.query("nihaoma")
        val partial = result.candidates.first { it.text == "你好" }

        assertEquals(5, partial.consumedRawChars)
        assertTrue(partial.consumedRawChars < result.rawPinyin.length)
        assertEquals("你好吗", result.candidates.first().text)
    }

    @Test
    fun prefixAtSeparatorConsumesTheSeparatorToo() {
        val engine = lexicon(
            """
            xi	西
            an	安
            men	门
            """,
        )

        val partial = engine.query("xi'anmen").candidates.first { it.text == "西" }

        assertEquals("xi'".length, partial.consumedRawChars)
    }

    @Test
    fun pagesCandidatesWithoutChangingTheirDictionaryOrder() {
        val engine = lexicon("a\t甲 乙 丙 丁 戊 己 庚 辛 壬 癸")

        val secondPage = engine.query("a", pageIndex = 1, pageSize = 3)
        val lastPage = engine.query("a", pageIndex = 3, pageSize = 3)

        assertEquals(listOf("丁", "戊", "己"), secondPage.candidates.map { it.text })
        assertEquals(10, secondPage.totalCandidateCount)
        assertTrue(secondPage.hasPreviousPage)
        assertTrue(secondPage.hasNextPage)
        assertEquals(listOf("癸"), lastPage.candidates.map { it.text })
        assertFalse(lastPage.hasNextPage)
    }

    @Test
    fun mergesRepeatedRowsAndDeduplicatesCandidatesInFirstSeenOrder() {
        val engine = lexicon(
            """
            ni	你 妮
            ni	尼 你
            NI	泥 妮
            """,
        )

        assertEquals(
            listOf("你", "妮", "尼", "泥"),
            engine.query("ni", pageSize = 20).candidates.map { it.text },
        )
    }

    @Test
    fun legacyAdapterStillReturnsAtMostTwelveStringsByDefault() {
        val row = (1..15).joinToString(separator = " ") { "词$it" }
        val engine = lexicon("ci\t$row")

        assertEquals((1..12).map { "词$it" }, engine.candidates("ci"))
    }

    @Test
    fun selectionKeepsUnconsumedCompositionWithoutLeadingSeparator() {
        assertEquals(
            "ma",
            PinyinComposition.remainingAfterSelection(
                rawPinyin = "nihao'ma",
                candidate = PinyinCandidate("你好", consumedRawChars = 5),
            ),
        )
        assertEquals(
            "nihaoma",
            PinyinComposition.remainingAfterSelection(
                rawPinyin = "nihaoma",
                candidate = PinyinCandidate("未知范围", 0),
            ),
        )
    }

    @Test
    fun externalEngineCandidatesReuseFallbackConsumptionBoundaries() {
        val resolved = PinyinCandidateConsumption.resolve(
            rawPinyin = "woxiangchifan",
            candidateTexts = listOf("我想吃饭", "我想", "未知"),
            fallbackCandidates = listOf(
                PinyinCandidate("我想吃饭", 13),
                PinyinCandidate("我想", 7),
            ),
        )

        assertEquals(listOf(13, 7, 0), resolved.map(PinyinCandidate::consumedRawChars))
    }

    @Test
    fun ambiguousTextConsumptionFailsClosed() {
        val resolved = PinyinCandidateConsumption.resolve(
            rawPinyin = "xianmen",
            candidateTexts = listOf("西安"),
            fallbackCandidates = listOf(
                PinyinCandidate("西安", 4),
                PinyinCandidate("西安", 7),
            ),
        )

        assertEquals(0, resolved.single().consumedRawChars)
    }

    @Test
    fun boundaryActionsDoNotMistakePartialCandidateForFullCommit() {
        val candidates = listOf(
            PinyinCandidate("你好", 5),
            PinyinCandidate("你", 2),
            PinyinCandidate("你好啊", 7),
        )

        assertEquals(
            PinyinCandidate("你好啊", 7),
            PinyinCommitPolicy.fullConsumptionCandidate("nihaoaa", candidates),
        )
        assertEquals(
            null,
            PinyinCommitPolicy.fullConsumptionCandidate("nihaoxxx", candidates),
        )
    }

    private fun lexicon(tsv: String): PinyinLexicon = PinyinLexicon.from(
        ByteArrayInputStream(
            tsv.trimIndent().trim().plus('\n').toByteArray(Charsets.UTF_8),
        ),
    )
}
