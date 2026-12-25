package com.inktalk.ime.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CliTranscriptNormalizerTest {
    @Test
    fun quotedArgumentsSurviveTheEntireDraftPipeline() {
        val cases = mapOf(
            "echo 双引号 a|b 双引号" to "echo \"a|b\"",
            "echo 双引号 a  b 双引号" to "echo \"a  b\"",
            "echo 'pipeline'" to "echo 'pipeline'",
            "echo 双引号 / tmp 双引号" to "echo \"/ tmp\"",
            "echo pipeline" to "echo pipeline",
        )
        cases.forEach { (source, expected) ->
            val result = CliTranscriptNormalizer.normalize(source, AgentCli.AUTO, CliVoiceIntent.COMMAND)
            assertEquals(expected, result.normalized)
            val buffer = CommandBuffer()
            assertTrue(buffer.appendRecognized(result.normalized))
            assertEquals(expected, buffer.text)
        }
    }

    @Test
    fun normalizesCodexResumeAndLongFlag() {
        val result = CliTranscriptNormalizer.normalize(
            "Code X resume 双横线 last",
            AgentCli.CODEX,
            CliVoiceIntent.COMMAND,
        )

        assertEquals("codex resume --last", result.normalized)
        assertTrue(result.corrections.isNotEmpty())
    }

    @Test
    fun collapsesSpelledLinuxCommandAndUsesCanonicalLowercase() {
        val result = CliTranscriptNormalizer.normalize(
            "M K D I R",
            AgentCli.AUTO,
            CliVoiceIntent.COMMAND,
        )

        assertEquals("mkdir", result.normalized)
        assertTrue(
            result.corrections.contains(CliTranscriptCorrection("M K D I R", "mkdir")),
        )
    }

    @Test
    fun segmentsAdjacentSpelledCommandTokens() {
        assertEquals(
            "git status",
            CliTranscriptNormalizer.normalize(
                "G I T S T A T U S",
                AgentCli.AUTO,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
        assertEquals(
            "npm test",
            CliTranscriptNormalizer.normalize(
                "N P M T E S T",
                AgentCli.AUTO,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
    }

    @Test
    fun lowercasesKnownCommandHeadButPreservesArgumentCaseAndSpacing() {
        assertEquals(
            "mkdir MyProject",
            CliTranscriptNormalizer.normalize(
                "MKDIR MyProject",
                AgentCli.AUTO,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
        assertEquals(
            "cat BuildLog | grep ERROR",
            CliTranscriptNormalizer.normalize(
                "CAT BuildLog 管道 G R E P ERROR",
                AgentCli.AUTO,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
    }

    @Test
    fun unknownSpelledArgumentIsNotJoinedOrLowercased() {
        assertEquals(
            "echo A B C",
            CliTranscriptNormalizer.normalize(
                "ECHO A B C",
                AgentCli.AUTO,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
    }

    @Test
    fun normalizesAgentSpecificExecutables() {
        assertEquals(
            "claude -p \"review current changes\"",
            CliTranscriptNormalizer.normalize(
                "Claude Code 短横线 p 双引号 review current changes 双引号",
                AgentCli.CLAUDE_CODE,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
        assertEquals(
            "copilot init",
            CliTranscriptNormalizer.normalize(
                "GitHub Copilot init",
                AgentCli.GITHUB_COPILOT,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
        assertEquals(
            "agent resume",
            CliTranscriptNormalizer.normalize(
                "cusor agent resume",
                AgentCli.CURSOR,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
        assertEquals(
            "grok inspect",
            CliTranscriptNormalizer.normalize(
                "gork inspect",
                AgentCli.GROK_BUILD,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
    }

    @Test
    fun normalizesSlashCommandOnlyInCommandIntent() {
        assertEquals(
            "/permissions",
            CliTranscriptNormalizer.normalize(
                "斜杠 permissions",
                AgentCli.CODEX,
                CliVoiceIntent.COMMAND,
            ).normalized,
        )
        assertEquals(
            "斜杠 permissions",
            CliTranscriptNormalizer.normalize(
                "斜杠 permissions",
                AgentCli.CODEX,
                CliVoiceIntent.AGENT_PROMPT,
            ).normalized,
        )
    }

    @Test
    fun aliasesInsideQuotesAreNotRewritten() {
        val result = CliTranscriptNormalizer.normalize(
            "echo 双引号 gork 双引号",
            AgentCli.GROK_BUILD,
            CliVoiceIntent.COMMAND,
        )

        assertEquals("echo \"gork\"", result.normalized)
    }

    @Test
    fun combinesPipeAndRedirectSpokenTokens() {
        val result = CliTranscriptNormalizer.normalize(
            "cat app log 管道 grep error 追加重定向 result log",
            AgentCli.AUTO,
            CliVoiceIntent.COMMAND,
        )

        assertEquals("cat app log | grep error >> result log", result.normalized)
    }

    @Test
    fun automaticNormalizerDoesNotUseDisabledAgentAliases() {
        val result = CliTranscriptNormalizer.normalize(
            raw = "gork inspect",
            selectedAgent = AgentCli.AUTO,
            intent = CliVoiceIntent.COMMAND,
            enabledAgents = setOf(AgentCli.CODEX),
        )

        assertEquals("gork inspect", result.normalized)
    }
}
