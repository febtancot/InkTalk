package com.inktalk.ime.cli

import com.inktalk.ime.ai.InstructionContextResolver

enum class CliEditorSecurity { REGULAR, TERMINAL_AMBIGUOUS, CONFIRMED_SENSITIVE }

object CliEditorPolicy {
    private val knownTerminalPackages = setOf(
        "com.termux",
        "org.connectbot",
        "com.sonelli.juicessh",
        "com.server.auditor.ssh.client",
    )

    fun classify(packageName: String?, inputType: Int): CliEditorSecurity {
        if (packageName in knownTerminalPackages) return CliEditorSecurity.TERMINAL_AMBIGUOUS
        return if (InstructionContextResolver.isSensitiveInputType(inputType)) {
            CliEditorSecurity.CONFIRMED_SENSITIVE
        } else {
            CliEditorSecurity.REGULAR
        }
    }
}
