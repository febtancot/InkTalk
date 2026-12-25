package com.inktalk.ime.cli

import com.inktalk.ime.asr.HotwordCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentCliCatalogTest {
    @Test
    fun canonicalExecutablesMatchCurrentAgentCliNames() {
        assertEquals("codex", AgentCli.CODEX.executable)
        assertEquals("claude", AgentCli.CLAUDE_CODE.executable)
        assertEquals("copilot", AgentCli.GITHUB_COPILOT.executable)
        assertEquals("agent", AgentCli.CURSOR.executable)
        assertEquals("grok", AgentCli.GROK_BUILD.executable)
    }

    @Test
    fun everyAgentPackContainsItsExecutableAndModelSlashCommand() {
        AgentCli.selectable.forEach { agent ->
            val pack = requireNotNull(AgentCliCatalog.pack(agent))
            assertTrue(pack.commands.any { it.canonical == agent.executable })
            assertTrue(pack.commands.any { it.canonical == "/model" })
        }
    }

    @Test
    fun dynamicHotwordsPrioritizeSelectedAgentWithinBudget() {
        val selected = CliHotwordResolver.resolve(
            selectedAgent = AgentCli.GROK_BUILD,
            draftPrefix = "grok ",
            customRaw = "MyProject,InternalTool",
            priorityRaw = "InternalTool",
        )

        assertEquals("Grok", selected.first())
        assertTrue(selected.any { it.equals("grok", ignoreCase = true) })
        assertTrue("InternalTool" in selected)
        assertTrue("inspect" in selected)
        assertTrue(selected.sumOf(HotwordCatalog::estimateTokens) <= 80)
    }

    @Test
    fun automaticPackIncludesEveryEnabledAgentName() {
        val selected = CliHotwordResolver.resolve(
            selectedAgent = AgentCli.AUTO,
            draftPrefix = "",
        )

        assertTrue("Codex" in selected)
        assertTrue("Claude" in selected)
        assertTrue("GitHub Copilot" in selected)
        assertTrue("Cursor Agent" in selected)
        assertTrue("Grok" in selected)
    }

    @Test
    fun defaultCliCatalogContainsCommonLinuxCommandsAndSpokenSyntax() {
        val linuxCommands = AgentCliCatalog.linuxCommandRecognitionPhrases
        val spokenSyntax = AgentCliCatalog.spokenShellSyntaxRecognitionPhrases

        listOf(
            "git", "ls", "grep", "systemctl", "curl", "ssh", "docker", "kubectl",
            "npm", "python", "bash",
        ).forEach { assertTrue("Missing Linux CLI hotword: $it", it in linuxCommands) }
        listOf("双横线", "斜杠", "管道", "重定向").forEach {
            assertTrue("Missing spoken CLI syntax hotword: $it", it in spokenSyntax)
        }
        assertEquals(
            linuxCommands.size,
            linuxCommands.map(String::lowercase).distinct().size,
        )
    }

    @Test
    fun automaticHotwordsPrioritizeCoreLinuxCommandsWithinBudget() {
        val selected = CliHotwordResolver.resolve(
            selectedAgent = AgentCli.AUTO,
            draftPrefix = "",
        )

        listOf("git", "ls", "cd", "grep", "curl", "ssh").forEach {
            assertTrue("Missing selected Linux CLI hotword: $it", it in selected)
        }
        assertTrue(selected.sumOf(HotwordCatalog::estimateTokens) <= 80)
    }

    @Test
    fun dangerousCommandsAreRecognizedButNotSuggestedByDefault() {
        val codexSuggestions = AgentCliCatalog.suggestions(AgentCli.CODEX, "/", 100)
        val cursorSuggestions = AgentCliCatalog.suggestions(AgentCli.CURSOR, "/", 100)

        assertFalse("/delete" in codexSuggestions)
        assertFalse("/run-everything" in cursorSuggestions)
        assertFalse("/yolo" in AgentCliCatalog.suggestions(AgentCli.GITHUB_COPILOT, "/", 100))
    }

    @Test
    fun automaticSelectionInfersAgentOnlyFromCommandHead() {
        assertEquals(AgentCli.CODEX, AgentCliCatalog.inferredAgent("codex resume"))
        assertEquals(AgentCli.CURSOR, AgentCliCatalog.inferredAgent("agent resume"))
        assertEquals(AgentCli.AUTO, AgentCliCatalog.inferredAgent("echo codex"))
    }

    @Test
    fun disabledAgentPackIsNotIncludedInAutomaticHotwords() {
        val selected = CliHotwordResolver.resolve(
            selectedAgent = AgentCli.AUTO,
            draftPrefix = "",
            enabledAgents = setOf(AgentCli.CODEX),
        )

        assertTrue("Codex" in selected)
        assertFalse("Grok" in selected)
    }

    @Test
    fun everyAgentHotwordPackFitsConservativeBudget() {
        AgentCli.selectable.forEach { agent ->
            val selected = CliHotwordResolver.resolve(
                selectedAgent = agent,
                draftPrefix = "",
            )

            assertTrue(selected.isNotEmpty())
            assertTrue(selected.sumOf(HotwordCatalog::estimateTokens) <= 80)
            assertTrue(
                selected.any {
                    it.equals(
                        AgentCliCatalog.pack(agent)?.recognitionPhrases?.first(),
                        ignoreCase = true,
                    )
                },
            )
        }
    }

    @Test
    fun partialDraftPromotesTheWholeExpectedSubcommand() {
        val partial = AgentCliCatalog.contextualRecognitionPhrases(
            AgentCli.CURSOR,
            "agent lo",
        )
        val next = AgentCliCatalog.contextualRecognitionPhrases(
            AgentCli.CODEX,
            "codex plugin",
        )

        assertTrue("login" in partial)
        assertTrue("logout" in partial)
        assertTrue("marketplace" in next)
    }

    @Test
    fun catalogCommandsAreUniqueAndBelongToTheirDeclaredSurface() {
        AgentCli.selectable.forEach { agent ->
            val pack = requireNotNull(AgentCliCatalog.pack(agent))
            assertEquals(
                pack.commands.size,
                pack.commands.map { it.canonical.lowercase() }.distinct().size,
            )
            pack.commands.forEach { command ->
                when (command.surface) {
                    AgentCommandSurface.SHELL_ENTRY ->
                        assertTrue(command.canonical.startsWith(requireNotNull(agent.executable)))
                    AgentCommandSurface.SESSION_SLASH_COMMAND ->
                        assertTrue(command.canonical.startsWith('/'))
                }
            }
        }
    }
}
