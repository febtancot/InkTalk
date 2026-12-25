package com.inktalk.ime.keyboard

/**
 * 可替换的拼音候选引擎。
 *
 * 页码从 0 开始。实现应保留输入中的拼音分隔符语义，并用
 * [PinyinCandidate.consumedRawChars] 告知调用方提交候选后应移除多少原始输入。
 */
interface PinyinEngine {
    fun query(
        rawPinyin: String,
        pageIndex: Int = 0,
        pageSize: Int = DEFAULT_PAGE_SIZE,
    ): PinyinResult

    /** Records an explicit candidate choice. Implementations may ignore learning. */
    fun recordSelection(rawPinyin: String, candidate: PinyinCandidate) = Unit

    /** Releases native or database resources owned by this engine. */
    fun close() = Unit

    companion object {
        const val DEFAULT_PAGE_SIZE = 12
    }
}

data class PinyinCandidate(
    val text: String,
    val consumedRawChars: Int,
)

object PinyinComposition {
    fun remainingAfterSelection(
        rawPinyin: String,
        candidate: PinyinCandidate,
    ): String {
        if (rawPinyin.isEmpty()) return ""
        if (candidate.consumedRawChars <= 0) return rawPinyin
        val consumed = candidate.consumedRawChars.coerceIn(1, rawPinyin.length)
        return rawPinyin.drop(consumed).trimStart('\'', '’', '‘', 'ʼ')
    }
}

object PinyinCandidateConsumption {
    fun resolve(
        rawPinyin: String,
        candidateTexts: List<String>,
        fallbackCandidates: List<PinyinCandidate>,
    ): List<PinyinCandidate> {
        val consumedByText = fallbackCandidates.groupBy(PinyinCandidate::text)
            .mapValues { (_, matches) ->
                val boundaries = matches.map(PinyinCandidate::consumedRawChars).distinct()
                boundaries.singleOrNull()?.coerceAtMost(rawPinyin.length) ?: UNKNOWN_CONSUMPTION
            }
        return candidateTexts.map { text ->
            PinyinCandidate(
                text = text,
                consumedRawChars = consumedByText[text] ?: UNKNOWN_CONSUMPTION,
            )
        }
    }

    const val UNKNOWN_CONSUMPTION = 0
}

object PinyinCommitPolicy {
    fun fullConsumptionCandidate(
        rawPinyin: String,
        candidates: List<PinyinCandidate>,
    ): PinyinCandidate? = candidates.firstOrNull { candidate ->
        candidate.consumedRawChars == rawPinyin.length
    }
}

data class PinyinResult(
    val rawPinyin: String,
    val normalizedPinyin: String,
    val candidates: List<PinyinCandidate>,
    val pageIndex: Int,
    val pageSize: Int,
    val totalCandidateCount: Int,
) {
    val hasPreviousPage: Boolean
        get() = pageIndex > 0

    val hasNextPage: Boolean
        get() = pageSize > 0 &&
            (pageIndex.toLong() + 1L) * pageSize.toLong() < totalCandidateCount.toLong()
}
