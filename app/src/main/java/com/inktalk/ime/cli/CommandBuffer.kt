package com.inktalk.ime.cli

data class CommandBufferSnapshot(val text: String, val cursor: Int)

/** 只存在于当前输入会话内的 CLI 草稿；cursor 使用 UTF-16 下标以匹配 Android。 */
class CommandBuffer(private val maximumCodePoints: Int = DEFAULT_MAX_CODE_POINTS) {
    private val value = StringBuilder()

    private var frozen = false

    fun freeze() { frozen = true }
    fun unlock() { frozen = false }

    var cursor: Int = 0
        private set

    val text: String get() = value.toString()
    val isEmpty: Boolean get() = value.isEmpty()

    fun snapshot(): CommandBufferSnapshot = CommandBufferSnapshot(text, cursor)

    fun restore(snapshot: CommandBufferSnapshot): Boolean =
        setText(snapshot.text, snapshot.cursor)

    fun clear() {
        if (frozen) return
        value.clear()
        cursor = 0
    }

    fun setText(text: String, cursor: Int = text.length): Boolean {
        if (frozen) return false
        if (text.any(Char::isISOControl)) return false
        if (text.codePointCount(0, text.length) > maximumCodePoints) return false
        value.clear()
        value.append(text)
        this.cursor = safeCursor(cursor.coerceIn(0, value.length))
        return true
    }

    fun insert(text: String): Boolean {
        if (frozen) return false
        if (text.isEmpty()) return true
        if (text.any(Char::isISOControl)) return false
        val nextCount = value.codePointCount(0, value.length) + text.codePointCount(0, text.length)
        if (nextCount > maximumCodePoints) return false
        value.insert(cursor, text)
        cursor += text.length
        return true
    }

    fun appendRecognized(text: String): Boolean {
        val normalized = normalizeRecognized(text)
        if (normalized.isEmpty()) return true
        return insert(recognizedInsertion(normalized))
    }

    fun replaceWithSuggestion(suggestion: String): Boolean {
        if (frozen) return false
        val trimmed = suggestion.trim()
        if (trimmed.isEmpty()) return false
        val current = text.trimStart()
        if (current.isEmpty() || trimmed.lowercase().startsWith(current.lowercase())) {
            return setText(trimmed)
        }
        val tokenStart = tokenStartBeforeCursor()
        val next = value.substring(0, tokenStart) + trimmed + value.substring(cursor)
        return setText(next, tokenStart + trimmed.length)
    }

    fun backspace(): Boolean {
        if (frozen) return false
        if (cursor <= 0) return false
        val start = Character.offsetByCodePoints(text, cursor, -1)
        value.delete(start, cursor)
        cursor = start
        return true
    }

    fun moveLeft(): Boolean {
        if (frozen) return false
        if (cursor <= 0) return false
        cursor = Character.offsetByCodePoints(text, cursor, -1)
        return true
    }

    fun moveRight(): Boolean {
        if (frozen) return false
        if (cursor >= value.length) return false
        cursor = Character.offsetByCodePoints(text, cursor, 1)
        return true
    }

    fun moveToStart() {
        if (frozen) return
        cursor = 0
    }

    fun moveToEnd() {
        if (frozen) return
        cursor = value.length
    }

    fun displayText(caret: String = "▌"): String =
        value.substring(0, cursor) + caret + value.substring(cursor)

    /**
     * 在不修改草稿的前提下，把当前语音增量显示在光标处。录音结束后由上层完成
     * CLI 规范化，再通过 [appendRecognized] 一次性写入。
     */
    fun displayTextWithRecognized(recognized: String, caret: String = "▌"): String {
        val normalized = normalizeRecognized(recognized)
        if (normalized.isEmpty()) return displayText(caret)
        return value.substring(0, cursor) + recognizedInsertion(normalized) + caret +
            value.substring(cursor)
    }

    private fun recognizedInsertion(normalized: String): String {
        val needsSpace = cursor > 0 && !value[cursor - 1].isWhitespace() &&
            normalized.firstOrNull()?.let { it !in ")]}.,;|&" } == true
        return (if (needsSpace) " " else "") + normalized
    }

    private fun normalizeRecognized(text: String): String = text
        .map { if (it.isISOControl()) ' ' else it }
        .joinToString("")
        .trim()

    private fun tokenStartBeforeCursor(): Int {
        var index = cursor
        while (index > 0) {
            val previous = Character.offsetByCodePoints(text, index, -1)
            val codePoint = Character.codePointAt(text, previous)
            if (Character.isWhitespace(codePoint) || codePoint.toChar() in TOKEN_BOUNDARIES) break
            index = previous
        }
        return index
    }

    private fun safeCursor(index: Int): Int {
        if (index <= 0 || index >= value.length) return index
        return if (value[index - 1].isHighSurrogate() && value[index].isLowSurrogate()) {
            index - 1
        } else {
            index
        }
    }

    companion object {
        const val DEFAULT_MAX_CODE_POINTS = 4_096
        private val TOKEN_BOUNDARIES = setOf('|', '&', ';', '(', ')', '<', '>')
    }
}
