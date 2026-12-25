package com.inktalk.ime.cli

class CliModifierState(private val doubleTapWindowMs: Long = 450L) {
    private val activeModifiers = linkedSetOf<CliModifier>()
    private val lockedModifiers = linkedSetOf<CliModifier>()
    private val lastTapAt = mutableMapOf<CliModifier, Long>()

    val active: Set<CliModifier> get() = activeModifiers.toSet()
    val locked: Set<CliModifier> get() = lockedModifiers.toSet()

    fun tap(modifier: CliModifier, nowMs: Long) {
        if (modifier in lockedModifiers) {
            lockedModifiers.remove(modifier)
            activeModifiers.remove(modifier)
            lastTapAt.remove(modifier)
            return
        }
        val lastTap = lastTapAt[modifier]
        if (modifier in activeModifiers && lastTap != null && nowMs - lastTap <= doubleTapWindowMs) {
            lockedModifiers += modifier
            lastTapAt.remove(modifier)
            return
        }
        if (!activeModifiers.add(modifier)) activeModifiers.remove(modifier)
        lastTapAt[modifier] = nowMs
    }

    fun afterKey() {
        activeModifiers.retainAll(lockedModifiers)
        lastTapAt.keys.retainAll(activeModifiers)
    }

    fun clear() {
        activeModifiers.clear()
        lockedModifiers.clear()
        lastTapAt.clear()
    }
}
