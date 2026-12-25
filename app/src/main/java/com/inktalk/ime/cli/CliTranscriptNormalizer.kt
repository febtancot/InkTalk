package com.inktalk.ime.cli

import java.util.Locale

data class CliTranscriptCorrection(
    val original: String,
    val replacement: String,
)

data class CliTranscriptResult(
    val original: String,
    val normalized: String,
    val corrections: List<CliTranscriptCorrection>,
)

/** 将明确口述的 CLI 符号、拼读命令和 Agent 名称变成可检查的命令草稿。 */
object CliTranscriptNormalizer {
    private val quoteMarker = Regex(
        "(?i)(双引号|\\bdouble quote\\b|单引号|\\bsingle quote\\b)",
    )

    private data class SpokenReplacement(
        val pattern: Regex,
        val replacement: String,
        val display: String,
    )

    private val spokenReplacements = listOf(
        SpokenReplacement(
            Regex("(?i)(追加重定向|\\bappend redirect\\b)"),
            ">>",
            "追加重定向",
        ),
        SpokenReplacement(
            Regex("(?i)(双横线|\\bdouble dash\\b)\\s*([a-z][a-z0-9_-]*)"),
            "--\$2",
            "双横线",
        ),
        SpokenReplacement(
            Regex("(?i)(短横线|\\bsingle dash\\b|\\bdash\\b)\\s*([a-z0-9])\\b"),
            "-\$2",
            "短横线",
        ),
        SpokenReplacement(
            Regex("(?i)(斜杠|\\bslash\\b)\\s*([a-z][a-z0-9-]*)"),
            "/\$2",
            "斜杠",
        ),
        SpokenReplacement(Regex("(?i)(双竖线|\\bdouble pipe\\b)"), "||", "双竖线"),
        SpokenReplacement(Regex("(?i)(双与|\\bdouble ampersand\\b)"), "&&", "双与"),
        SpokenReplacement(Regex("(?i)(管道|\\bpipe\\b)"), "|", "管道"),
        SpokenReplacement(Regex("(?i)(重定向|\\bredirect\\b)"), ">", "重定向"),
        SpokenReplacement(Regex("(?i)(艾特)\\s*"), "@", "艾特"),
    )

    private val spelledTokenSequence = Regex(
        "(?i)(?<![a-z0-9])(?:[a-z0-9]\\s+)+[a-z0-9](?![a-z0-9])",
    )
    private val commandHead = Regex(
        "(?i)(^|\\|\\||&&|[|;])(\\s*)([a-z][a-z0-9_.-]*)",
    )
    private val wrappedCommand = Regex(
        "(?i)(\\b(?:sudo|nohup|command|time)\\s+)([a-z][a-z0-9_.-]*)",
    )

    fun normalize(
        raw: String,
        selectedAgent: AgentCli,
        intent: CliVoiceIntent,
        enabledAgents: Set<AgentCli> = AgentCliCatalog.defaultEnabledAgents,
    ): CliTranscriptResult {
        val original = raw.trim()
        if (original.isEmpty() || '\uE000' in original || '\uE001' in original ||
            intent == CliVoiceIntent.AGENT_PROMPT) {
            return CliTranscriptResult(original, original, emptyList())
        }

        val corrections = mutableListOf<CliTranscriptCorrection>()
        val protected = protectQuotedSegments(original, corrections)
        var normalized = normalizeOutsideQuotes(protected.first, corrections)
        val aliasResult = normalizeLeadingAgent(normalized, selectedAgent, enabledAgents)
        normalized = cleanSpacing(aliasResult.first)
        aliasResult.second?.let(corrections::add)
        protected.second.forEachIndexed { index, value ->
            normalized = normalized.replace("\uE000${index}\uE001", value)
        }
        return CliTranscriptResult(original, normalized, corrections.distinct())
    }

    /** Protect literal quotes, escapes and spoken quote payloads before any normalization. */
    private fun protectQuotedSegments(
        input: String,
        corrections: MutableList<CliTranscriptCorrection>,
    ): Pair<String, List<String>> {
        val protected = mutableListOf<String>()
        val masked = StringBuilder()
        fun save(value: String) {
            masked.append("\uE000${protected.size}\uE001")
            protected += value
        }
        var cursor = 0
        while (cursor < input.length) {
            val char = input[cursor]
            if (char == '\\' && cursor + 1 < input.length) {
                save(input.substring(cursor, cursor + 2))
                cursor += 2
                continue
            }
            val spoken = quoteMarker.find(input, cursor)?.takeIf { it.range.first == cursor }
            val literal = char == '\'' || char == '"'
            if (!literal && spoken == null) {
                masked.append(char)
                cursor += 1
                continue
            }
            val quote = if (literal) char else if (
                spoken!!.value.contains("单") || spoken.value.contains("single", ignoreCase = true)
            ) '\'' else '"'
            val start = cursor
            cursor = if (literal) cursor + 1 else spoken!!.range.last + 1
            val contentStart = cursor
            var closed = false
            while (cursor < input.length) {
                if (input[cursor] == '\\' && quote != '\'' && cursor + 1 < input.length) {
                    cursor += 2
                    continue
                }
                if (literal && input[cursor] == quote) {
                    cursor += 1
                    save(input.substring(start, cursor))
                    closed = true
                    break
                }
                if (!literal) {
                    val close = quoteMarker.find(input, cursor)?.takeIf { it.range.first == cursor }
                    val closeQuote = close?.value?.let {
                        if (it.contains("单") || it.contains("single", ignoreCase = true)) '\'' else '"'
                    }
                    if (close != null && closeQuote == quote) {
                        save("$quote${input.substring(contentStart, cursor).trim()}$quote")
                        corrections += CliTranscriptCorrection(spoken!!.value, quote.toString())
                        corrections += CliTranscriptCorrection(close.value, quote.toString())
                        cursor = close.range.last + 1
                        closed = true
                        break
                    }
                }
                cursor += 1
            }
            if (!closed) {
                // Preserve unfinished input; the risk classifier will request review.
                save(if (literal) input.substring(start) else
                    "$quote${input.substring(contentStart).trimStart()}")
            }
        }
        return masked.toString() to protected
    }

    private fun normalizeOutsideQuotes(
        input: String,
        corrections: MutableList<CliTranscriptCorrection>,
    ): String {
        var value = input
        spokenReplacements.forEach { rule ->
            if (rule.pattern.containsMatchIn(value)) {
                val before = value
                value = rule.pattern.replace(value, rule.replacement)
                if (value != before) {
                    corrections += CliTranscriptCorrection(rule.display, rule.replacement)
                }
            }
        }
        value = collapseSpelledCommandTokens(value, corrections)
        value = normalizeCommandCase(value, corrections)
        return value
    }

    private fun collapseSpelledCommandTokens(
        input: String,
        corrections: MutableList<CliTranscriptCorrection>,
    ): String = spelledTokenSequence.replace(input) { match ->
        if (!isCommandPosition(input, match.range.first)) return@replace match.value
        val symbols = match.value.filter(Char::isLetterOrDigit).map(Char::toString)
        if (symbols.size < 2) return@replace match.value

        val parts = mutableListOf<String>()
        var index = 0
        var foundLeadingCommand = false
        while (index < symbols.size) {
            var canonical: String? = null
            var end = symbols.size
            while (end >= index + 2) {
                val candidate = symbols.subList(index, end)
                    .joinToString("")
                    .lowercase(Locale.ROOT)
                if (candidate in AgentCliCatalog.canonicalCommandTokens) {
                    canonical = candidate
                    break
                }
                end -= 1
            }
            if (canonical == null || (index == 0 && !isKnownCommandStart(canonical))) {
                if (index == 0) return@replace match.value
                parts += symbols[index]
                index += 1
                continue
            }
            val original = symbols.subList(index, end).joinToString(" ")
            parts += canonical
            corrections += CliTranscriptCorrection(original, canonical)
            foundLeadingCommand = true
            index = end
        }
        if (foundLeadingCommand) parts.joinToString(" ") else match.value
    }

    private fun normalizeCommandCase(
        input: String,
        corrections: MutableList<CliTranscriptCorrection>,
    ): String {
        var value = commandHead.replace(input) { match ->
            val original = match.groupValues[3]
            val canonical = original.lowercase(Locale.ROOT)
            if (canonical !in AgentCliCatalog.commandHeadTokens || original == canonical) {
                match.value
            } else {
                corrections += CliTranscriptCorrection(original, canonical)
                match.groupValues[1] + match.groupValues[2] + canonical
            }
        }
        value = wrappedCommand.replace(value) { match ->
            val original = match.groupValues[2]
            val canonical = original.lowercase(Locale.ROOT)
            if (canonical !in AgentCliCatalog.commandHeadTokens || original == canonical) {
                match.value
            } else {
                corrections += CliTranscriptCorrection(original, canonical)
                match.groupValues[1] + canonical
            }
        }
        AgentCliCatalog.canonicalSubcommandsByHead.forEach { (head, subcommands) ->
            val pattern = Regex(
                "(?i)(?<![a-z0-9_.-])${Regex.escape(head)}\\s+([a-z][a-z0-9-]*)",
            )
            value = pattern.replace(value) { match ->
                val original = match.groupValues[1]
                val canonical = original.lowercase(Locale.ROOT)
                if (canonical !in subcommands || original == canonical) {
                    match.value
                } else {
                    corrections += CliTranscriptCorrection(original, canonical)
                    match.value.dropLast(original.length) + canonical
                }
            }
        }
        return value
    }

    private fun isKnownCommandStart(token: String): Boolean =
        token in AgentCliCatalog.commandHeadTokens ||
            AgentCliCatalog.canonicalSubcommandsByHead.values.any { token in it }

    private fun isCommandPosition(input: String, start: Int): Boolean {
        val prefix = input.substring(0, start).trimEnd()
        return prefix.isEmpty() || prefix.endsWith('|') || prefix.endsWith("&&") ||
            prefix.endsWith(';')
    }

    private fun normalizeLeadingAgent(
        input: String,
        selectedAgent: AgentCli,
        enabledAgents: Set<AgentCli>,
    ): Pair<String, CliTranscriptCorrection?> {
        val candidates = if (selectedAgent == AgentCli.AUTO) {
            AgentCli.selectable.filter { it in enabledAgents }
        } else {
            listOf(selectedAgent)
        }
        candidates.forEach { agent ->
            val pack = AgentCliCatalog.pack(agent) ?: return@forEach
            val aliases = pack.correctionAliases.keys.sortedByDescending(String::length) +
                listOfNotNull(agent.executable)
            aliases.forEach { alias ->
                val pattern = Regex(
                    "^\\s*${Regex.escape(alias)}(?=\\s|$)",
                    RegexOption.IGNORE_CASE,
                )
                val match = pattern.find(input) ?: return@forEach
                val executable = agent.executable ?: return@forEach
                val result = input.replaceRange(match.range, executable)
                val original = match.value.trim()
                return result to if (original.equals(executable, ignoreCase = true)) {
                    null
                } else {
                    CliTranscriptCorrection(original, executable)
                }
            }
        }
        return input to null
    }

    private fun cleanSpacing(input: String): String = input
        .trim()
        .replace(Regex("\\s+"), " ")
        .replace(Regex("/\\s+([a-z])", RegexOption.IGNORE_CASE), "/\$1")
        .replace(Regex("--\\s+([a-z])", RegexOption.IGNORE_CASE), "--\$1")
        .replace(Regex("\\s*(\\|\\||&&|>>|\\|)\\s*"), " \$1 ")
        .replace(Regex("\\s+([,.;])"), "\$1")
        .trim()
}

enum class CommandRiskLevel { NO_KNOWN_HAZARD, REVIEW_REQUIRED, HIGH_RISK, UNKNOWN }

data class CommandRiskAssessment(
    val level: CommandRiskLevel,
    val reasons: List<String>,
)

/** 保守的本地词法规则；未命中不表示命令安全。 */
object CommandRiskClassifier {
    private val highRiskRules = listOf(
        Regex("(?i)(^|\\s)rm\\s+[^\\n]*(?:-[a-z]*r[a-z]*f|-[a-z]*f[a-z]*r)(\\s|$)") to
            "包含递归强制删除",
        Regex("(?i)(^|\\s)(mkfs(?:\\.[a-z0-9]+)?|fdisk|parted)(\\s|$)") to
            "可能修改磁盘或文件系统",
        Regex("(?i)(^|\\s)dd\\s+[^\\n]*\\bof=/dev/") to
            "可能直接写入块设备",
        Regex("(?i)--dangerously-(?:bypass-approvals-and-sandbox|skip-permissions)") to
            "会绕过 Agent 权限或沙箱保护",
        Regex("(?i)(?:--sandbox(?:=|\\s+)danger-full-access|--ask-for-approval(?:=|\\s+)never)") to
            "会显著放宽 Agent 的执行隔离",
        Regex("(?i)^/(?:delete)(?:\\s|$)") to "可能永久删除当前会话",
        Regex("(?i)^claude\\s+setup-token(?:\\s|$)") to "会在终端输出敏感令牌",
        Regex("(?i)^claude\\s+project\\s+purge(?:\\s|$)") to "可能删除项目本地状态",
    )

    private val reviewRules = listOf(
        Regex("(?i)(^|\\s)sudo(\\s|$)") to "包含权限提升",
        Regex("(?i)(^|\\s)(?:--force|--yolo|--always-approve)(?:=true)?(\\s|$)") to
            "会放宽 Agent 的执行确认",
        Regex("(?i)^/(?:allow-all|yolo|always-approve|run-everything)(?:\\s|$)") to
            "会放宽 Agent 的执行确认",
        Regex("(?i)^/permissions\\s+allow-all(?:\\s|$)") to
            "会放宽 Agent 的执行确认",
        Regex("(?i)^/(?:terminal|shell)(?:\\s|$)") to "会进入直接 Shell 执行入口",
        Regex("^!\\s*\\S+") to "会绕过 Agent 对话并运行本地 Shell 命令",
        Regex("(?i)(curl|wget)[^\\n]*\\|\\s*(?:sh|bash|zsh)(\\s|$)") to
            "会把下载内容直接交给 Shell",
        Regex("(?i)(^|\\s)(?:chmod|chown)\\s+[^\\n]*-R(\\s|$)") to
            "包含递归权限或属主修改",
        Regex("(?i)(^|\\s)git\\s+(?:reset\\s+--hard|clean\\s+-[a-z]*f)") to
            "可能丢弃未提交内容",
    )

    fun assess(command: String): CommandRiskAssessment {
        val text = command.trim()
        if (text.isEmpty()) return CommandRiskAssessment(CommandRiskLevel.UNKNOWN, listOf("命令为空"))
        val commands = ShellCommandLexer.parse(text) ?: return CommandRiskAssessment(
            CommandRiskLevel.UNKNOWN, listOf("包含未闭合引号、命令替换或不支持的 Shell 结构"),
        )
        if (commands.any(ShellCommandLexer::recursivelyForceDeletes)) {
            return CommandRiskAssessment(CommandRiskLevel.HIGH_RISK, listOf("包含递归强制删除"))
        }
        val lexicalText = commands.joinToString(" ; ") { tokens ->
            tokens.joinToString(" ") { token ->
                if (token.any(Char::isWhitespace)) "<quoted-argument>" else token
            }
        }
        val high = highRiskRules.filter { (pattern, _) -> pattern.containsMatchIn(lexicalText) }
            .map { it.second }
        if (high.isNotEmpty()) return CommandRiskAssessment(CommandRiskLevel.HIGH_RISK, high)
        val review = reviewRules.filter { (pattern, _) ->
            pattern.containsMatchIn(lexicalText) || pattern.containsMatchIn(text)
        }
            .map { it.second }
        if (review.isNotEmpty()) {
            return CommandRiskAssessment(CommandRiskLevel.REVIEW_REQUIRED, review)
        }
        return CommandRiskAssessment(CommandRiskLevel.NO_KNOWN_HAZARD, emptyList())
    }

}
