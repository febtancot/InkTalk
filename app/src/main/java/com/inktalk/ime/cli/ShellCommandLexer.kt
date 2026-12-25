package com.inktalk.ime.cli

/** Limited lexical analysis, not a Shell interpreter. Unsupported expansion stays UNKNOWN. */
internal object ShellCommandLexer {
    fun parse(text: String): List<List<String>>? {
        val commands = mutableListOf<List<String>>()
        val tokens = mutableListOf<String>()
        val token = StringBuilder()
        var started = false
        var quote: Char? = null
        var escaped = false
        fun endToken() {
            if (started) tokens += token.toString()
            token.clear()
            started = false
        }
        fun endCommand() {
            endToken()
            if (tokens.isNotEmpty()) commands += tokens.toList()
            tokens.clear()
        }
        for (char in text) {
            if (escaped) {
                token.append(char)
                started = true
                escaped = false
                continue
            }
            if (char == '\\' && quote != '\'') {
                escaped = true
                started = true
                continue
            }
            if (quote != '\'' && (char == '$' || char == '`')) return null
            if (quote != null) {
                if (char == quote) quote = null else token.append(char)
                continue
            }
            when {
                char == '\'' || char == '"' -> { quote = char; started = true }
                char in "(){}" -> return null
                char in ";|&\n\r" -> endCommand()
                char.isWhitespace() -> endToken()
                else -> { token.append(char); started = true }
            }
        }
        if (quote != null || escaped) return null
        endCommand()
        return commands
    }

    fun recursivelyForceDeletes(tokens: List<String>): Boolean {
        val head = tokens.firstOrNull()?.substringAfterLast('/') ?: return false
        val command = if (head in setOf("sudo", "command", "nohup", "time", "env")) {
            val index = tokens.indexOfFirst { it.substringAfterLast('/') == "rm" }
            if (index < 0) return false
            tokens.drop(index)
        } else tokens
        if (command.first().substringAfterLast('/') != "rm") return false
        val options = command.drop(1).takeWhile { it != "--" }.filter { it.startsWith('-') }
        val short = options.filterNot { it.startsWith("--") }.joinToString("")
        return ('r' in short || 'R' in short || "--recursive" in options) &&
            ('f' in short || "--force" in options)
    }
}
