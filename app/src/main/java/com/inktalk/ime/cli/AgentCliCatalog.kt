package com.inktalk.ime.cli

import com.inktalk.ime.asr.HotwordCatalog
import java.util.Locale

enum class AgentCli(
    val preferenceValue: String,
    val displayName: String,
    val executable: String?,
) {
    AUTO("auto", "自动", null),
    CODEX("codex", "Codex", "codex"),
    CLAUDE_CODE("claude-code", "Claude", "claude"),
    GITHUB_COPILOT("github-copilot", "Copilot", "copilot"),
    CURSOR("cursor", "Cursor", "agent"),
    GROK_BUILD("grok-build", "Grok", "grok");

    companion object {
        val selectable: List<AgentCli> = entries.filter { it != AUTO }

        fun fromPreference(value: String?): AgentCli =
            entries.firstOrNull { it.preferenceValue == value } ?: AUTO
    }
}

enum class CliVoiceIntent(val preferenceValue: String) {
    COMMAND("command"),
    AGENT_PROMPT("agent-prompt");

    companion object {
        fun fromPreference(value: String?): CliVoiceIntent =
            entries.firstOrNull { it.preferenceValue == value } ?: COMMAND
    }
}

enum class AgentCommandSurface { SHELL_ENTRY, SESSION_SLASH_COMMAND }

enum class AgentCommandRisk { NORMAL, REVIEW, HIGH }

data class AgentCommand(
    val canonical: String,
    val surface: AgentCommandSurface,
    val risk: AgentCommandRisk = AgentCommandRisk.NORMAL,
    val suggestByDefault: Boolean = risk == AgentCommandRisk.NORMAL,
)

data class AgentCliPack(
    val agent: AgentCli,
    val recognitionPhrases: List<String>,
    val correctionAliases: Map<String, String>,
    val commands: List<AgentCommand>,
)

/**
 * 随 APK 发布的 Agent CLI 目录。这里只保存机器可读的规范命令和 ASR 词组；命令
 * 是否适用于设备上的具体版本，仍以对应 CLI 的 --help 或会话内 / 菜单为准。
 */
object AgentCliCatalog {
    private fun shell(
        canonical: String,
        risk: AgentCommandRisk = AgentCommandRisk.NORMAL,
        suggest: Boolean = risk == AgentCommandRisk.NORMAL,
    ) = AgentCommand(canonical, AgentCommandSurface.SHELL_ENTRY, risk, suggest)

    private fun slash(
        canonical: String,
        risk: AgentCommandRisk = AgentCommandRisk.NORMAL,
        suggest: Boolean = risk == AgentCommandRisk.NORMAL,
    ) = AgentCommand(canonical, AgentCommandSurface.SESSION_SLASH_COMMAND, risk, suggest)

    private val packs: Map<AgentCli, AgentCliPack> = listOf(
        AgentCliPack(
            agent = AgentCli.CODEX,
            recognitionPhrases = listOf(
                "Codex", "Codex CLI", "OpenAI Codex", "exec", "resume", "review",
                "sandbox", "app server", "exec policy", "MCP", "plugin marketplace",
                "remote control", "permissions", "worktree",
            ),
            correctionAliases = linkedMapOf(
                "code x" to "codex",
                "codex cli" to "codex",
                "openai codex" to "codex",
            ),
            commands = listOf(
                shell("codex"), shell("codex app"), shell("codex apply"),
                shell("codex archive"), shell("codex completion"),
                shell("codex delete", AgentCommandRisk.HIGH, suggest = false),
                shell("codex doctor"), shell("codex exec"), shell("codex features"),
                shell("codex fork"), shell("codex login"), shell("codex logout"),
                shell("codex mcp"), shell("codex plugin"),
                shell("codex plugin marketplace"), shell("codex resume"),
                shell("codex review"), shell("codex sandbox"),
                shell("codex unarchive"), shell("codex update"),
                slash("/permissions"), slash("/agent"), slash("/plugins"),
                slash("/clear"), slash("/compact"), slash("/copy"), slash("/diff"),
                slash("/exit"), slash("/approve", AgentCommandRisk.REVIEW),
                slash("/skills"), slash("/init"), slash("/mcp"), slash("/model"),
                slash("/fast"), slash("/plan"), slash("/goal"), slash("/fork"),
                slash("/resume"), slash("/review"), slash("/status"),
                slash("/usage"), slash("/quit"),
                slash("/delete", AgentCommandRisk.HIGH, suggest = false),
            ),
        ),
        AgentCliPack(
            agent = AgentCli.CLAUDE_CODE,
            recognitionPhrases = listOf(
                "Claude", "Claude Code", "Anthropic", "Sonnet", "Opus", "MCP",
                "permissions", "compact", "code review", "remote control", "subtask",
            ),
            correctionAliases = linkedMapOf(
                "claude code" to "claude",
                "cloud code" to "claude",
                "克劳德 code" to "claude",
            ),
            commands = listOf(
                shell("claude"), shell("claude -p"), shell("claude -c"),
                shell("claude -r"), shell("claude update"), shell("claude doctor"),
                shell("claude import"), shell("claude logs"), shell("claude mcp"),
                shell("claude plugin"), shell("claude remote-control"), shell("claude stop"),
                shell("claude setup-token", AgentCommandRisk.HIGH, suggest = false),
                slash("/add-dir"), slash("/clear"), slash("/compact"),
                slash("/context"), slash("/code-review"), slash("/review"),
                slash("/doctor"), slash("/exit"), slash("/fast"), slash("/fork"),
                slash("/goal"), slash("/help"), slash("/init"), slash("/login"),
                slash("/logout"), slash("/mcp"), slash("/memory"), slash("/model"),
                slash("/permissions"), slash("/plan"), slash("/plugin"),
                slash("/resume"), slash("/skills"), slash("/status"),
                slash("/subtask"), slash("/tasks"), slash("/usage"),
                slash("/verify"), slash("/voice"),
            ),
        ),
        AgentCliPack(
            agent = AgentCli.GITHUB_COPILOT,
            recognitionPhrases = listOf(
                "GitHub Copilot", "Copilot CLI", "Copilot", "GitHub", "autopilot",
                "delegate", "chronicle", "sidekick", "MCP", "skills", "permissions",
            ),
            correctionAliases = linkedMapOf(
                "github copilot cli" to "copilot",
                "github copilot" to "copilot",
                "copilot cli" to "copilot",
                "github co-pilot" to "copilot",
            ),
            commands = listOf(
                shell("copilot"), shell("copilot app"), shell("copilot completion"),
                shell("copilot help"), shell("copilot init"), shell("copilot login"),
                shell("copilot mcp"), shell("copilot plugin"),
                shell("copilot plugins list"), shell("copilot skill"),
                shell("copilot update"), shell("copilot version"),
                slash("/add-dir"), slash("/agent"), slash("/ask"),
                slash("/autopilot"), slash("/goal"), slash("/clear"), slash("/new"),
                slash("/compact"), slash("/context"), slash("/copy"), slash("/cwd"),
                slash("/cd"), slash("/delegate"), slash("/diagnose"), slash("/diff"),
                slash("/help"), slash("/init"), slash("/login"), slash("/logout"),
                slash("/mcp"), slash("/model"), slash("/models"),
                slash("/permissions"), slash("/plan"), slash("/refine"),
                slash("/remote"), slash("/review"), slash("/sandbox"),
                slash("/skills"), slash("/tasks"),
                slash("/terminal", AgentCommandRisk.REVIEW), slash("/usage"),
                slash("/allow-all", AgentCommandRisk.HIGH, suggest = false),
                slash("/yolo", AgentCommandRisk.HIGH, suggest = false),
            ),
        ),
        AgentCliPack(
            agent = AgentCli.CURSOR,
            recognitionPhrases = listOf(
                "Cursor Agent", "Cursor CLI", "Cursor", "agent", "worktree", "sandbox",
                "Run Everything", "Cloud Agent", "ACP", "MCP",
            ),
            correctionAliases = linkedMapOf(
                "cursor agent" to "agent",
                "cursor cli" to "agent",
                "cusor agent" to "agent",
                "cusor" to "agent",
                "cursor-agent" to "agent",
            ),
            commands = listOf(
                shell("agent"), shell("agent login"), shell("agent logout"),
                shell("agent status"), shell("agent whoami"), shell("agent about"),
                shell("agent models"), shell("agent mcp"), shell("agent sandbox"),
                shell("agent worker"), shell("agent acp"), shell("agent update"),
                shell("agent ls"), shell("agent resume"), shell("agent create-chat"),
                shell("agent generate-rule"), shell("agent install-shell-integration"),
                shell("agent uninstall-shell-integration"), shell("agent help"),
                slash("/model"),
                slash("/run-everything", AgentCommandRisk.REVIEW, suggest = false),
                slash("/plan"), slash("/ask"), slash("/debug"), slash("/goal"),
                slash("/logs"), slash("/update"), slash("/rename"), slash("/clear"),
                slash("/resume"), slash("/fork"), slash("/summarize"),
                slash("/compress"), slash("/rewind"),
                slash("/shell", AgentCommandRisk.REVIEW), slash("/help"),
                slash("/open"), slash("/logout"), slash("/quit"), slash("/exit"),
                slash("/mcp"), slash("/plugin"), slash("/config"), slash("/sandbox"),
            ),
        ),
        AgentCliPack(
            agent = AgentCli.GROK_BUILD,
            recognitionPhrases = listOf(
                "Grok", "Grok Build", "Grok CLI", "xAI", "inspect", "always approve",
                "deep research", "workflow", "personas", "marketplace", "MCP",
            ),
            correctionAliases = linkedMapOf(
                "gork" to "grok",
                "grok build" to "grok",
                "grok cli" to "grok",
            ),
            commands = listOf(
                shell("grok"), shell("grok -p"), shell("grok login"),
                shell("grok logout"), shell("grok inspect"), shell("grok models"),
                shell("grok mcp"), shell("grok plugin"),
                shell("grok plugin marketplace"), shell("grok sessions"),
                shell("grok export"), shell("grok import"), shell("grok memory clear"),
                shell("grok worktree"), shell("grok dashboard"), shell("grok agent stdio"),
                shell("grok wrap", AgentCommandRisk.REVIEW), shell("grok update"),
                shell("grok version"), shell("grok completions"), shell("grok setup"),
                slash("/quit"), slash("/exit"), slash("/help"), slash("/home"),
                slash("/new"), slash("/clear"), slash("/resume"), slash("/sessions"),
                slash("/fork"), slash("/rename"), slash("/context"), slash("/compact"),
                slash("/model"), slash("/effort"), slash("/plan"), slash("/view-plan"),
                slash("/btw"), slash("/tasks"), slash("/settings"), slash("/config"),
                slash("/usage"), slash("/privacy"), slash("/plugins"),
                slash("/marketplace"), slash("/skills"), slash("/mcps"),
                slash("/deep-research"), slash("/workflow"), slash("/workflows"),
                slash("/always-approve", AgentCommandRisk.HIGH, suggest = false),
                slash("/auto", AgentCommandRisk.REVIEW, suggest = false),
            ),
        ),
    ).associateBy(AgentCliPack::agent)

    val defaultEnabledAgents: Set<AgentCli> = AgentCli.selectable.toSet()

    val commonRecognitionPhrases: List<String> = listOf(
        "CLI", "Agent", "TUI", "MCP", "ACP", "sandbox", "worktree", "model",
        "plan", "ask", "review", "resume", "status", "context", "compact",
        "permissions", "plugin", "skills", "usage", "login", "logout",
    )

    private val coreLinuxCommandRecognitionPhrases: List<String> = listOf(
        "git", "ls", "cd", "pwd", "cp", "mv", "rm", "mkdir", "touch", "cat",
        "grep", "find", "rg", "curl", "ssh", "sudo", "chmod", "ps", "kill",
        "systemctl", "docker", "kubectl", "npm", "pnpm", "python", "pip", "tar",
        "unzip", "sed", "awk", "wget", "scp", "rsync", "journalctl", "bash", "zsh",
    )

    /** CLI 命令语音使用的只读 Linux/Shell 默认词表。 */
    val linuxCommandRecognitionPhrases: List<String> = (
        coreLinuxCommandRecognitionPhrases + listOf(
            "rmdir", "ln", "less", "head", "tail", "ripgrep", "locate", "which",
            "whereis", "sort", "uniq", "wc", "xargs", "tee", "diff", "echo",
            "printf", "env", "export", "unset", "source", "alias", "history", "clear",
            "man", "chown", "top", "htop", "killall", "jobs", "fg", "bg", "nohup",
            "uname", "whoami", "id", "hostname", "date", "df", "du", "free", "mount",
            "umount", "service", "ip", "ping", "traceroute", "ss", "netstat", "lsof",
            "gzip", "gunzip", "zip", "apt", "apt-get", "dnf", "yum", "pacman", "brew",
            "sh", "fish", "docker compose", "podman", "yarn", "node", "python3", "pip3",
            "java", "gradle", "gradlew", "mvn", "make", "cmake", "gcc", "clang", "go",
            "cargo", "help", "version", "verbose", "recursive", "force", "dry run",
            "localhost",
        )
    ).distinctBy { it.lowercase(Locale.ROOT) }

    /** 与 CliTranscriptNormalizer 对应的口述符号词。 */
    val spokenShellSyntaxRecognitionPhrases: List<String> = listOf(
        "双横线", "短横线", "斜杠", "管道", "重定向", "追加重定向", "双竖线", "双与",
        "双引号", "单引号", "double dash", "single dash", "slash", "pipe",
        "redirect", "append redirect", "double pipe", "double ampersand",
        "double quote", "single quote",
    )

    val genericShellSuggestions: List<String> = listOf(
        "git status", "git diff", "git log", "pwd", "ls", "cd", "rg", "find",
        "npm test", "pnpm test", "./gradlew test",
    )

    private val nonCommandRecognitionPhrases = setOf(
        "docker compose", "help", "version", "verbose", "recursive", "force",
        "dry run", "localhost",
    )

    /** 可安全用于 ASR 拼读合并的规范 token；不包含路径、参数值或用户文本。 */
    val canonicalCommandTokens: Set<String> by lazy {
        commandCatalogPhrases()
            .flatMap(::canonicalTokens)
            .filter { it.length > 1 }
            .toCollection(linkedSetOf())
    }

    /** Shell 或 Agent 命令段首允许转为小写的可执行文件名。 */
    val commandHeadTokens: Set<String> by lazy {
        buildList {
            linuxCommandRecognitionPhrases
                .filterNot { it.lowercase(Locale.ROOT) in nonCommandRecognitionPhrases }
                .forEach { phrase -> canonicalTokens(phrase).firstOrNull()?.let(::add) }
            genericShellSuggestions.forEach { phrase ->
                canonicalTokens(phrase).firstOrNull()?.let(::add)
            }
            AgentCli.selectable.mapNotNullTo(this) { it.executable }
        }.toCollection(linkedSetOf())
    }

    /** 已知工具的一级子命令，用于规范化 `git STATUS`、`codex RESUME` 等结果。 */
    val canonicalSubcommandsByHead: Map<String, Set<String>> by lazy {
        val result = linkedMapOf<String, LinkedHashSet<String>>()
        commandCatalogPhrases().forEach { phrase ->
            val tokens = canonicalTokens(phrase)
            if (tokens.size >= 2) {
                result.getOrPut(tokens.first()) { linkedSetOf() }.add(tokens[1])
            }
        }
        COMMON_SHELL_SUBCOMMANDS.forEach { (head, subcommands) ->
            result.getOrPut(head) { linkedSetOf() }.addAll(subcommands)
        }
        result
    }

    fun pack(agent: AgentCli): AgentCliPack? = packs[agent]

    fun inferredAgent(draft: String): AgentCli {
        val first = draft.trimStart().substringBefore(' ').lowercase(Locale.ROOT)
        return when (first) {
            "codex" -> AgentCli.CODEX
            "claude" -> AgentCli.CLAUDE_CODE
            "copilot" -> AgentCli.GITHUB_COPILOT
            "agent", "cursor-agent" -> AgentCli.CURSOR
            "grok", "gork" -> AgentCli.GROK_BUILD
            else -> AgentCli.AUTO
        }
    }

    fun effectiveAgent(selected: AgentCli, draft: String): AgentCli =
        if (selected == AgentCli.AUTO) inferredAgent(draft) else selected

    fun suggestions(selected: AgentCli, draft: String, limit: Int = 6): List<String> {
        if (limit <= 0) return emptyList()
        val trimmed = draft.trimStart()
        val effective = effectiveAgent(selected, trimmed)
        val candidates = if (effective == AgentCli.AUTO) {
            genericShellSuggestions + AgentCli.selectable.mapNotNull(AgentCli::executable)
        } else {
            pack(effective).orEmptyCommands().filter(AgentCommand::suggestByDefault)
                .map(AgentCommand::canonical)
        }
        if (trimmed.isEmpty()) return candidates.distinct().take(limit)
        val lower = trimmed.lowercase(Locale.ROOT)
        return candidates.asSequence()
            .filter { candidate ->
                val candidateLower = candidate.lowercase(Locale.ROOT)
                candidateLower.startsWith(lower) ||
                    candidateLower.substringAfterLast(' ').startsWith(lower.substringAfterLast(' '))
            }
            .distinct()
            .take(limit)
            .toList()
    }

    fun contextualRecognitionPhrases(selected: AgentCli, draft: String): List<String> {
        val effective = effectiveAgent(selected, draft)
        val pack = pack(effective) ?: return emptyList()
        val normalized = draft.trim().lowercase(Locale.ROOT)
        val commandVocabulary = pack.commands.asSequence()
            .flatMap { it.canonical.split(Regex("\\s+")).asSequence() }
            .map { it.trimStart('/', '-') }
            .filter { it.length > 1 && it != effective.executable }
            .distinct()
            .toList()
        if (normalized.isEmpty()) return pack.recognitionPhrases + commandVocabulary
        val typedTokens = normalized.split(Regex("\\s+"))
        val endsWithSpace = draft.lastOrNull()?.isWhitespace() == true
        val nextTokens = pack.commands.asSequence()
            .map(AgentCommand::canonical)
            .filter { it.lowercase(Locale.ROOT).startsWith(normalized) }
            .mapNotNull { candidate ->
                val candidateTokens = candidate.lowercase(Locale.ROOT).split(Regex("\\s+"))
                val index = when {
                    endsWithSpace -> typedTokens.size
                    candidateTokens.getOrNull(typedTokens.lastIndex) == typedTokens.last() ->
                        typedTokens.size
                    else -> typedTokens.lastIndex
                }
                candidateTokens.getOrNull(index)?.trimStart('/', '-')
            }
            .filter(String::isNotEmpty)
            .toList()
        return nextTokens + pack.recognitionPhrases + commandVocabulary
    }

    private fun AgentCliPack?.orEmptyCommands(): List<AgentCommand> = this?.commands.orEmpty()

    private fun commandCatalogPhrases(): List<String> =
        linuxCommandRecognitionPhrases +
            genericShellSuggestions +
            packs.values.flatMap { pack -> pack.commands.map(AgentCommand::canonical) }

    private fun canonicalTokens(command: String): List<String> = command
        .trim()
        .split(Regex("\\s+"))
        .map { token -> token.trimStart('.', '/', '-') }
        .map { token -> token.lowercase(Locale.ROOT) }
        .filter(CANONICAL_TOKEN::matches)

    private val CANONICAL_TOKEN = Regex("[a-z][a-z0-9-]*")

    private val COMMON_SHELL_SUBCOMMANDS = mapOf(
        "git" to setOf(
            "status", "diff", "log", "show", "add", "commit", "branch", "switch",
            "checkout", "restore", "clone", "fetch", "pull", "push", "merge", "rebase",
            "stash", "remote", "worktree",
        ),
        "docker" to setOf("ps", "run", "exec", "build", "pull", "push", "images", "logs", "compose"),
        "kubectl" to setOf("get", "describe", "logs", "apply", "delete", "exec", "config"),
        "systemctl" to setOf("status", "start", "stop", "restart", "enable", "disable"),
        "npm" to setOf("install", "add", "remove", "run", "test", "start", "update"),
        "pnpm" to setOf("install", "add", "remove", "run", "test", "start", "update"),
        "yarn" to setOf("install", "add", "remove", "run", "test", "start", "upgrade"),
    )
}

object CliHotwordResolver {
    const val DEFAULT_TOKEN_BUDGET = 80

    fun resolve(
        selectedAgent: AgentCli,
        draftPrefix: String,
        enabledAgents: Set<AgentCli> = AgentCliCatalog.defaultEnabledAgents,
        customRaw: String = "",
        priorityRaw: String = "",
        estimatedTokenBudget: Int = DEFAULT_TOKEN_BUDGET,
    ): List<String> {
        require(estimatedTokenBudget > 0) { "estimatedTokenBudget must be positive" }
        val effective = AgentCliCatalog.effectiveAgent(selectedAgent, draftPrefix)
            .takeIf { it == AgentCli.AUTO || it in enabledAgents }
            ?: AgentCli.AUTO
        val selectedPackTerms = if (effective == AgentCli.AUTO) emptyList() else
            AgentCliCatalog.contextualRecognitionPhrases(effective, draftPrefix)
        val mandatory = if (effective == AgentCli.AUTO) {
            enabledAgents.mapNotNull { agent ->
                AgentCliCatalog.pack(agent)?.recognitionPhrases?.firstOrNull()
            }
        } else {
            listOfNotNull(
                AgentCliCatalog.pack(effective)?.recognitionPhrases?.firstOrNull(),
                effective.executable,
            ) + selectedPackTerms.take(MANDATORY_ACTIVE_PACK_TERMS)
        }
        val crossAgentNames = enabledAgents.flatMap { agent ->
            AgentCliCatalog.pack(agent)?.recognitionPhrases?.take(2).orEmpty()
        }
        val ordered = mandatory +
            HotwordCatalog.parse(priorityRaw) +
            HotwordCatalog.parse(customRaw) +
            AgentCliCatalog.spokenShellSyntaxRecognitionPhrases.take(PRIORITY_SYNTAX_TERMS) +
            AgentCliCatalog.linuxCommandRecognitionPhrases +
            selectedPackTerms.drop(MANDATORY_ACTIVE_PACK_TERMS) +
            AgentCliCatalog.commonRecognitionPhrases +
            AgentCliCatalog.spokenShellSyntaxRecognitionPhrases.drop(PRIORITY_SYNTAX_TERMS) +
            crossAgentNames
        val seen = HashSet<String>()
        var remaining = estimatedTokenBudget
        return buildList {
            ordered.forEach { phrase ->
                val trimmed = phrase.trim()
                val key = trimmed.lowercase(Locale.ROOT)
                if (trimmed.isEmpty() || !seen.add(key)) return@forEach
                val cost = HotwordCatalog.estimateTokens(trimmed)
                if (cost <= remaining) {
                    add(trimmed)
                    remaining -= cost
                }
            }
        }
    }

    private const val MANDATORY_ACTIVE_PACK_TERMS = 6
    private const val PRIORITY_SYNTAX_TERMS = 4
}
