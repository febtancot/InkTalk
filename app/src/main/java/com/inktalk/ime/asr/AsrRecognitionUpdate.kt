package com.inktalk.ime.asr

import org.json.JSONObject

data class AsrCommittedText(
    val key: String,
    val text: String,
)

data class AsrRecognitionUpdate(
    val committed: List<AsrCommittedText>,
    val interim: String,
)

/**
 * 提取一次服务端响应中的定稿和增量文本。
 *
 * 部分响应会保留空的 utterances 数组，同时只在 result.text 中返回实时结果；此时仍需
 * 回退读取整体文本。只要 utterances 中出现有效文本，就继续以句级结果为准，避免把
 * 已定稿内容再次作为增量显示。
 */
object AsrRecognitionUpdateParser {
    fun parse(response: JSONObject): AsrRecognitionUpdate {
        val result = response.optJSONObject("result")
            ?: return AsrRecognitionUpdate(emptyList(), "")
        val utterances = result.optJSONArray("utterances")
        val committed = mutableListOf<AsrCommittedText>()
        val interim = StringBuilder()
        var hasUtteranceText = false

        if (utterances != null) {
            for (index in 0 until utterances.length()) {
                val utterance = utterances.optJSONObject(index) ?: continue
                val text = utterance.optString("text", "")
                if (text.isEmpty()) continue
                hasUtteranceText = true
                if (utterance.optBoolean("definite", false)) {
                    val key = utterance.optLong("start_time").toString() + "-" +
                        utterance.optLong("end_time").toString() + "-" + text
                    committed += AsrCommittedText(key, text)
                } else {
                    interim.append(text)
                }
            }
        }

        if (!hasUtteranceText) {
            interim.append(result.optString("text", ""))
        }
        return AsrRecognitionUpdate(committed, interim.toString())
    }
}
