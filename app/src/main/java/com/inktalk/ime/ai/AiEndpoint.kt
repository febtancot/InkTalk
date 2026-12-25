package com.inktalk.ime.ai

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

internal object AiEndpoint {
    fun completionsUrl(base: String): HttpUrl {
        val url = base.trim().trimEnd('/').toHttpUrl()
        require(url.username.isEmpty() && url.password.isEmpty())
        require(url.query == null && url.fragment == null)
        return url.newBuilder().addPathSegment("chat").addPathSegment("completions").build()
    }
}
