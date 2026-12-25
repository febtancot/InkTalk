package com.inktalk.ime.ai

/** Single-use edit authorization tied to the exact editor snapshot and request lifetime. */
internal class AiEditGuard {
    private var generation = 0L
    private var pending: InstructionDocumentSnapshot? = null

    fun begin(document: InstructionDocumentSnapshot): Long {
        generation += 1
        pending = document
        return generation
    }

    fun isCurrent(id: Long): Boolean = id == generation && pending != null

    fun cancel() {
        generation += 1
        pending = null
    }

    fun complete(id: Long, current: InstructionDocumentSnapshot?): Boolean {
        if (!isCurrent(id)) return false
        val original = pending!!
        pending = null
        return InstructionApplyPolicy.canApply(original, current)
    }
}
