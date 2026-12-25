package com.inktalk.ime.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class PinyinCandidateRankerTest {
    @Test
    fun preferredTermsComeBeforeLearnedAndDictionaryCandidates() {
        val candidates = listOf(
            PinyinCandidate("泥", 2),
            PinyinCandidate("你", 2),
            PinyinCandidate("拟", 2),
        )
        val ranked = PinyinCandidateRanker.rank(
            rawPinyin = "ni",
            candidates = candidates,
            learningSignals = mapOf(
                ("ni" to "你") to PinyinLearningSignal(5, 100),
                ("ni" to "泥") to PinyinLearningSignal(1, 200),
            ),
            preferredTerms = setOf("拟"),
        )

        assertEquals(listOf("拟", "你", "泥"), ranked.map(PinyinCandidate::text))
    }

    @Test
    fun learningUsesOnlyTheConsumedPinyinPrefix() {
        val candidate = PinyinCandidate("你好", consumedRawChars = 5)

        assertEquals("nihao" to "你好", PinyinCandidateRanker.learningKey("nihaoma", candidate))
    }
}
