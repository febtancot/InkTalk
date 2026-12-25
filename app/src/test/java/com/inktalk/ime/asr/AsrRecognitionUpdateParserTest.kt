package com.inktalk.ime.asr

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrRecognitionUpdateParserTest {
    @Test
    fun emptyUtterancesFallsBackToRealtimeResultText() {
        val response = JSONObject().put(
            "result",
            JSONObject()
                .put("text", "git status")
                .put("utterances", JSONArray()),
        )

        val update = AsrRecognitionUpdateParser.parse(response)

        assertTrue(update.committed.isEmpty())
        assertEquals("git status", update.interim)
    }

    @Test
    fun blankUtteranceEntriesAlsoFallBackToResultText() {
        val response = JSONObject().put(
            "result",
            JSONObject()
                .put("text", "systemctl status")
                .put("utterances", JSONArray().put(JSONObject().put("text", ""))),
        )

        assertEquals("systemctl status", AsrRecognitionUpdateParser.parse(response).interim)
    }

    @Test
    fun validUtterancesWinOverCumulativeResultText() {
        val utterances = JSONArray()
            .put(
                JSONObject()
                    .put("text", "git ")
                    .put("definite", true)
                    .put("start_time", 10)
                    .put("end_time", 20),
            )
            .put(JSONObject().put("text", "status").put("definite", false))
        val response = JSONObject().put(
            "result",
            JSONObject().put("text", "git status").put("utterances", utterances),
        )

        val update = AsrRecognitionUpdateParser.parse(response)

        assertEquals(listOf(AsrCommittedText("10-20-git ", "git ")), update.committed)
        assertEquals("status", update.interim)
    }
}
