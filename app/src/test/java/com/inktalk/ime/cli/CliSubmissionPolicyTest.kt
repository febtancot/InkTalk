package com.inktalk.ime.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CliSubmissionPolicyTest {
    @Test
    fun sendingAndExecutingRequireTwoSeparateDecisions() {
        val safe = CommandRiskClassifier.assess("codex review")

        assertTrue(
            CliSubmissionPolicy.decide("codex review", false, false, safe) is
                CliSubmissionDecision.SendDraft,
        )
        assertEquals(
            CliSubmissionDecision.SendEnter,
            CliSubmissionPolicy.decide("codex review", true, false, safe),
        )
    }

    @Test
    fun highRiskDraftRequiresConfirmationBeforeItCanBeSent() {
        val high = CommandRiskClassifier.assess("rm -rf ./build")

        assertTrue(
            CliSubmissionPolicy.decide("rm -rf ./build", false, false, high) is
                CliSubmissionDecision.ConfirmRisk,
        )
        assertTrue(
            CliSubmissionPolicy.decide("rm -rf ./build", false, true, high) is
                CliSubmissionDecision.SendDraft,
        )
    }

    @Test
    fun emptyDraftCannotBeSent() {
        assertEquals(
            CliSubmissionDecision.EmptyDraft,
            CliSubmissionPolicy.decide(" ", false, false, null),
        )
    }
}
