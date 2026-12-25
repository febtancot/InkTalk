package com.inktalk.ime.cli

sealed interface CliSubmissionDecision {
    data object EmptyDraft : CliSubmissionDecision
    data object SendEnter : CliSubmissionDecision
    data class ConfirmRisk(val assessment: CommandRiskAssessment) : CliSubmissionDecision
    data class SendDraft(val assessment: CommandRiskAssessment) : CliSubmissionDecision
}

object CliSubmissionPolicy {
    fun decide(
        draft: String,
        awaitingExecution: Boolean,
        riskConfirmationArmed: Boolean,
        assessment: CommandRiskAssessment?,
    ): CliSubmissionDecision {
        if (awaitingExecution) return CliSubmissionDecision.SendEnter
        if (draft.isBlank()) return CliSubmissionDecision.EmptyDraft
        val resolved = requireNotNull(assessment) { "assessment is required for a non-empty draft" }
        return if (resolved.level != CommandRiskLevel.NO_KNOWN_HAZARD &&
            !riskConfirmationArmed
        ) {
            CliSubmissionDecision.ConfirmRisk(resolved)
        } else {
            CliSubmissionDecision.SendDraft(resolved)
        }
    }
}
