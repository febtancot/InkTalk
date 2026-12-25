package com.inktalk.ime.keyboard

import java.io.InputStream

/**
 * 从随包 TSV 词典读取“无声调拼音 -> 高频中文候选”，不访问网络。
 *
 * 这是轻量回退引擎：优先返回整串词条；整串缺失时用词典中的较长片段组合候选，
 * 并补充可部分提交的前缀候选。撇号是硬分段符，不会与未分隔拼音混为一谈。
 */
class PinyinLexicon private constructor(
    private val entries: Map<String, List<String>>,
) : PinyinEngine {
    private val trie = Trie(entries)

    override fun query(
        rawPinyin: String,
        pageIndex: Int,
        pageSize: Int,
    ): PinyinResult {
        val safePageIndex = pageIndex.coerceAtLeast(0)
        val safePageSize = pageSize.coerceAtLeast(0)
        val normalized = normalizeWithOffsets(rawPinyin)
        val allCandidates = buildCandidates(normalized)
        val offset = safePageIndex.toLong() * safePageSize.toLong()
        val page = if (
            safePageSize == 0 ||
            offset >= allCandidates.size.toLong() ||
            offset > Int.MAX_VALUE.toLong()
        ) {
            emptyList()
        } else {
            allCandidates.drop(offset.toInt()).take(safePageSize)
        }
        return PinyinResult(
            rawPinyin = rawPinyin,
            normalizedPinyin = normalized.value,
            candidates = page,
            pageIndex = safePageIndex,
            pageSize = safePageSize,
            totalCandidateCount = allCandidates.size,
        )
    }

    /** 兼容原先“最多 12 个字符串候选”的调用方式。 */
    fun candidates(rawPinyin: String, limit: Int = DEFAULT_LIMIT): List<String> {
        if (limit <= 0) return emptyList()
        return buildCandidates(normalizeWithOffsets(rawPinyin))
            .map(PinyinCandidate::text)
            .distinct()
            .take(limit)
    }

    private fun buildCandidates(input: NormalizedPinyin): List<PinyinCandidate> {
        if (input.value.isEmpty()) return emptyList()

        val candidates = LinkedHashSet<PinyinCandidate>()
        val exact = entries[input.value].orEmpty()
        exact.forEach { text ->
            candidates += PinyinCandidate(
                text = text,
                consumedRawChars = input.rawCharsForPrefix(input.value.length),
            )
        }

        val variantsByEnd = buildCompositionVariants(input.value)
        val fullVariants = ranked(variantsByEnd[input.value.length])
        if (exact.isEmpty()) {
            fullVariants.take(PRIMARY_FULL_VARIANT_COUNT).forEach { variant ->
                if (variant.text.isNotEmpty()) {
                    candidates += PinyinCandidate(
                        text = variant.text,
                        consumedRawChars = input.rawCharsForPrefix(input.value.length),
                    )
                }
            }
        }

        // Keep one useful candidate for every decodable prefix near the front. Without this,
        // hundreds of full-sentence combinations can make partial selection unreachable.
        addPrefixCandidates(input, variantsByEnd, candidates, perPrefixLimit = 1)

        if (exact.isEmpty()) {
            fullVariants.drop(PRIMARY_FULL_VARIANT_COUNT).forEach { variant ->
                if (variant.text.isNotEmpty()) {
                    candidates += PinyinCandidate(
                        text = variant.text,
                        consumedRawChars = input.rawCharsForPrefix(input.value.length),
                    )
                }
            }
        }

        addPrefixCandidates(
            input,
            variantsByEnd,
            candidates,
            perPrefixLimit = SECONDARY_PREFIX_VARIANT_COUNT,
            skipFirst = true,
        )
        return candidates.toList()
    }

    private fun addPrefixCandidates(
        input: NormalizedPinyin,
        variantsByEnd: Array<LinkedHashMap<String, Variant>>,
        candidates: LinkedHashSet<PinyinCandidate>,
        perPrefixLimit: Int,
        skipFirst: Boolean = false,
    ) {
        // 较长前缀更接近用户当前意图，优先于更短的拆分结果。
        for (end in input.value.length - 1 downTo 1) {
            // 分隔符本身应与它前面的音节一起消费，避免提交后留下开头撇号。
            if (input.value[end] == PINYIN_SEPARATOR) continue
            ranked(variantsByEnd[end])
                .drop(if (skipFirst) 1 else 0)
                .take(perPrefixLimit)
                .forEach { variant ->
                if (variant.text.isNotEmpty()) {
                    candidates += PinyinCandidate(
                        text = variant.text,
                        consumedRawChars = input.rawCharsForPrefix(end),
                    )
                }
            }
        }
    }

    private fun buildCompositionVariants(value: String): Array<LinkedHashMap<String, Variant>> {
        val variantsByEnd = Array(value.length + 1) { LinkedHashMap<String, Variant>() }
        variantsByEnd[0][""] = Variant(text = "", segmentCount = 0, candidateRank = 0L)

        for (start in value.indices) {
            val prefixes = ranked(variantsByEnd[start])
            if (prefixes.isEmpty()) continue

            if (value[start] == PINYIN_SEPARATOR) {
                prefixes.forEach { prefix -> putBetter(variantsByEnd[start + 1], prefix) }
                continue
            }

            trie.matches(value, start).forEach { match ->
                prefixes.forEach { prefix ->
                    match.candidates.forEachIndexed { candidateIndex, text ->
                        putBetter(
                            variantsByEnd[match.endExclusive],
                            Variant(
                                text = prefix.text + text,
                                segmentCount = prefix.segmentCount + 1,
                                candidateRank = prefix.candidateRank + candidateIndex.toLong(),
                            ),
                        )
                    }
                }
            }
        }
        return variantsByEnd
    }

    private fun putBetter(target: LinkedHashMap<String, Variant>, candidate: Variant) {
        val existing = target[candidate.text]
        if (existing == null || VARIANT_COMPARATOR.compare(candidate, existing) < 0) {
            target[candidate.text] = candidate
        }
        if (target.size > VARIANT_TRIM_THRESHOLD) {
            val best = ranked(target)
            target.clear()
            best.forEach { target[it.text] = it }
        }
    }

    private fun ranked(variants: Map<String, Variant>): List<Variant> = variants.values
        .sortedWith(VARIANT_COMPARATOR)
        .take(MAX_VARIANTS_PER_PREFIX)

    companion object {
        private const val DEFAULT_LIMIT = PinyinEngine.DEFAULT_PAGE_SIZE
        private const val MAX_VARIANTS_PER_PREFIX = 256
        private const val VARIANT_TRIM_THRESHOLD = MAX_VARIANTS_PER_PREFIX * 2
        private const val PRIMARY_FULL_VARIANT_COUNT = 32
        private const val SECONDARY_PREFIX_VARIANT_COUNT = 7
        private const val PINYIN_SEPARATOR = '\''

        private val VARIANT_COMPARATOR = compareBy<Variant>(
            Variant::segmentCount,
            Variant::candidateRank,
        )

        fun from(input: InputStream): PinyinLexicon {
            val mergedEntries = LinkedHashMap<String, LinkedHashSet<String>>()
            input.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    val separator = line.indexOf('\t')
                    if (separator <= 0 || separator == line.lastIndex) return@forEach
                    val key = normalize(line.substring(0, separator))
                    if (key.isEmpty()) return@forEach
                    val rowCandidates = line.substring(separator + 1)
                        .split(' ')
                        .filter(String::isNotBlank)
                    if (rowCandidates.isNotEmpty()) {
                        mergedEntries.getOrPut(key, ::LinkedHashSet).addAll(rowCandidates)
                    }
                }
            }
            val entries = mergedEntries.mapValues { (_, candidates) -> candidates.toList() }
            return PinyinLexicon(entries)
        }

        internal fun normalize(value: String): String = normalizeWithOffsets(value).value

        private fun normalizeWithOffsets(raw: String): NormalizedPinyin {
            val normalized = StringBuilder(raw.length)
            val rawEndOffsets = ArrayList<Int>(raw.length)
            raw.forEachIndexed { index, rawCharacter ->
                val character = rawCharacter.lowercaseChar()
                when {
                    character in 'a'..'z' -> {
                        normalized.append(character)
                        rawEndOffsets += index + 1
                    }

                    rawCharacter.isPinyinSeparator() &&
                        normalized.isNotEmpty() &&
                        normalized.last() != PINYIN_SEPARATOR -> {
                        normalized.append(PINYIN_SEPARATOR)
                        rawEndOffsets += index + 1
                    }

                    rawCharacter.isPinyinSeparator() &&
                        normalized.isNotEmpty() &&
                        normalized.last() == PINYIN_SEPARATOR -> {
                        rawEndOffsets[rawEndOffsets.lastIndex] = index + 1
                    }

                    normalized.isNotEmpty() -> {
                        // 被过滤字符位于两个有效字符之间时，也应随前缀一并消费。
                        rawEndOffsets[rawEndOffsets.lastIndex] = index + 1
                    }
                }
            }
            return NormalizedPinyin(
                value = normalized.toString(),
                rawEndOffsets = rawEndOffsets.toIntArray(),
                rawLength = raw.length,
            )
        }

        private fun Char.isPinyinSeparator(): Boolean = this == '\'' ||
            this == '\u2018' ||
            this == '\u2019' ||
            this == '\u02bc'
    }

    private data class NormalizedPinyin(
        val value: String,
        val rawEndOffsets: IntArray,
        val rawLength: Int,
    ) {
        fun rawCharsForPrefix(normalizedLength: Int): Int = when {
            normalizedLength <= 0 -> 0
            normalizedLength >= value.length -> rawLength
            else -> rawEndOffsets[normalizedLength - 1]
        }
    }

    private data class Variant(
        val text: String,
        val segmentCount: Int,
        val candidateRank: Long,
    )

    private data class Match(
        val endExclusive: Int,
        val candidates: List<String>,
    )

    private class Trie(entries: Map<String, List<String>>) {
        private val root = Node()

        init {
            entries.forEach { (key, candidates) ->
                var node = root
                key.forEach { character ->
                    node = node.children.getOrPut(character, ::Node)
                }
                node.candidates = candidates
            }
        }

        fun matches(value: String, start: Int): List<Match> {
            val matches = ArrayList<Match>()
            var node = root
            for (index in start until value.length) {
                node = node.children[value[index]] ?: break
                node.candidates?.let { candidates ->
                    matches += Match(endExclusive = index + 1, candidates = candidates)
                }
            }
            // 相同分段数下优先更长的词典片段。
            matches.reverse()
            return matches
        }

        private class Node {
            val children = LinkedHashMap<Char, Node>()
            var candidates: List<String>? = null
        }
    }
}
