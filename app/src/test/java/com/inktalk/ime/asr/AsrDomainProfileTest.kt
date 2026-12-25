package com.inktalk.ime.asr

import com.inktalk.ime.cli.AgentCli
import com.inktalk.ime.cli.CliVoiceIntent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrDomainProfileTest {
    @Test
    fun cliCommandDisablesPunctuationAndDdcButUsesCliItnChoice() {
        val options = AsrDomainProfileResolver.featureOptions(
            profile = AsrDomainProfile.Cli(
                agent = AgentCli.CODEX,
                intent = CliVoiceIntent.COMMAND,
                draftPrefix = "",
            ),
            generalPunctuation = true,
            generalItn = false,
            generalDdc = true,
            cliCommandItn = true,
        )

        assertFalse(options.enablePunctuation)
        assertTrue(options.enableInverseTextNormalization)
        assertFalse(options.enableDisfluencyDetection)
    }

    @Test
    fun agentPromptKeepsGeneralSpeechFeatures() {
        val options = AsrDomainProfileResolver.featureOptions(
            profile = AsrDomainProfile.Cli(
                agent = AgentCli.CLAUDE_CODE,
                intent = CliVoiceIntent.AGENT_PROMPT,
                draftPrefix = "",
            ),
            generalPunctuation = true,
            generalItn = false,
            generalDdc = true,
            cliCommandItn = true,
        )

        assertTrue(options.enablePunctuation)
        assertFalse(options.enableInverseTextNormalization)
        assertTrue(options.enableDisfluencyDetection)
    }
}
