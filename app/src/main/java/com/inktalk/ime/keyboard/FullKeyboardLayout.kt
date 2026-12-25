package com.inktalk.ime.keyboard

enum class FullKeyboardLanguage { CHINESE, ENGLISH }

enum class FullKeyboardPage { LETTERS, NUMBERS }

object FullKeyboardUiMetrics {
    const val MIN_TOUCH_TARGET_DP = 48
}

/** Shift is deliberately modelled as three states so one-shot uppercase and caps lock differ. */
enum class FullKeyboardShiftState { OFF, ONCE, LOCKED }

object FullKeyboardShiftReducer {
    fun onTap(state: FullKeyboardShiftState): FullKeyboardShiftState = when (state) {
        FullKeyboardShiftState.OFF -> FullKeyboardShiftState.ONCE
        FullKeyboardShiftState.ONCE,
        FullKeyboardShiftState.LOCKED,
        -> FullKeyboardShiftState.OFF
    }

    fun onLongPress(state: FullKeyboardShiftState): FullKeyboardShiftState = when (state) {
        FullKeyboardShiftState.LOCKED -> FullKeyboardShiftState.OFF
        FullKeyboardShiftState.OFF,
        FullKeyboardShiftState.ONCE,
        -> FullKeyboardShiftState.LOCKED
    }

    fun afterCharacter(state: FullKeyboardShiftState): FullKeyboardShiftState = when (state) {
        FullKeyboardShiftState.ONCE -> FullKeyboardShiftState.OFF
        FullKeyboardShiftState.OFF,
        FullKeyboardShiftState.LOCKED,
        -> state
    }
}

sealed interface FullKeyboardAction {
    data class Character(val value: String) : FullKeyboardAction
    data object Shift : FullKeyboardAction
    data object ShiftLock : FullKeyboardAction
    data object Delete : FullKeyboardAction
    data object SwitchLanguage : FullKeyboardAction
    data object SwitchPage : FullKeyboardAction
    data object Space : FullKeyboardAction
    data object Enter : FullKeyboardAction
    data object ReturnToVoice : FullKeyboardAction

    /** Relative cursor movement emitted by a horizontal gesture on the space key. */
    data class MoveCursor(val characterOffset: Int) : FullKeyboardAction {
        init {
            require(characterOffset != 0) { "characterOffset must not be zero" }
        }
    }

    /** Requests a chooser for the supplied long-press alternatives. */
    data class ShowAlternates(
        val anchor: String,
        val alternatives: List<String>,
    ) : FullKeyboardAction {
        init {
            require(anchor.isNotEmpty()) { "anchor must not be empty" }
            require(alternatives.isNotEmpty()) { "alternatives must not be empty" }
        }

        fun selectionAt(index: Int): Character? = alternatives.getOrNull(index)?.let(::Character)
    }

    /** Performs an EditorInfo action without importing Android types into the layout model. */
    data class PerformEditorAction(val actionId: Int) : FullKeyboardAction
}

data class FullKeyboardKey(
    val label: String,
    val action: FullKeyboardAction,
    val weight: Float = 1f,
    val accessibilityLabel: String = label,
    val longPressAction: FullKeyboardAction? = null,
    val activated: Boolean = false,
    val enabled: Boolean = true,
)

/** Label plus action-id presentation for the enter key. A null id means a literal Enter. */
data class FullKeyboardEditorAction(
    val label: String,
    val actionId: Int?,
    val accessibilityLabel: String = label,
) {
    init {
        require(label.isNotEmpty()) { "label must not be empty" }
        require(accessibilityLabel.isNotEmpty()) { "accessibilityLabel must not be empty" }
    }

    val keyAction: FullKeyboardAction
        get() = actionId?.let(FullKeyboardAction::PerformEditorAction) ?: FullKeyboardAction.Enter

    companion object {
        val ENTER = FullKeyboardEditorAction(
            label = "↵",
            actionId = null,
            accessibilityLabel = "回车",
        )
    }
}

sealed interface FullKeyboardCandidateCommand {
    data object PreviousPage : FullKeyboardCandidateCommand
    data object NextPage : FullKeyboardCandidateCommand
    data class SetExpanded(val expanded: Boolean) : FullKeyboardCandidateCommand
}

/** Immutable, bounds-safe candidate paging state shared by the view and its owner. */
data class FullKeyboardCandidateState(
    val candidates: List<String>,
    val pageIndex: Int = 0,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
    val expanded: Boolean = false,
    val totalCandidateCount: Int = candidates.size,
    val hasPreviousPage: Boolean? = null,
    val hasNextPage: Boolean? = null,
) {
    init {
        require(pageSize > 0) { "pageSize must be positive" }
        require(totalCandidateCount >= candidates.size) {
            "totalCandidateCount must cover the supplied candidates"
        }
    }

    val usesExternalPaging: Boolean
        get() = hasPreviousPage != null || hasNextPage != null

    val pageCount: Int
        get() = if (totalCandidateCount == 0) {
            0
        } else {
            (totalCandidateCount + pageSize - 1) / pageSize
        }

    val effectivePageIndex: Int
        get() = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

    val canGoPrevious: Boolean
        get() = !expanded && (hasPreviousPage ?: (effectivePageIndex > 0))

    val canGoNext: Boolean
        get() = !expanded && (hasNextPage ?: (effectivePageIndex + 1 < pageCount))

    val canExpand: Boolean
        get() = pageCount > 1 || (expanded && usesExternalPaging)

    fun visibleCandidates(): List<String> {
        if (expanded || usesExternalPaging) return candidates
        if (candidates.isEmpty()) return emptyList()
        val start = effectivePageIndex * pageSize
        return candidates.subList(start, (start + pageSize).coerceAtMost(candidates.size))
    }

    fun reduce(command: FullKeyboardCandidateCommand): FullKeyboardCandidateState = when (command) {
        FullKeyboardCandidateCommand.PreviousPage -> copy(
            pageIndex = (effectivePageIndex - 1).coerceAtLeast(0),
        )
        FullKeyboardCandidateCommand.NextPage -> copy(
            pageIndex = (effectivePageIndex + 1).coerceAtMost((pageCount - 1).coerceAtLeast(0)),
        )
        is FullKeyboardCandidateCommand.SetExpanded -> copy(expanded = command.expanded)
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 5

        /** Compatibility state for callers that previously rendered one scrolling candidate list. */
        fun unpaged(candidates: List<String>) = FullKeyboardCandidateState(
            candidates = candidates,
            pageSize = candidates.size.coerceAtLeast(1),
            expanded = false,
        )

        fun externalPage(
            candidates: List<String>,
            pageIndex: Int,
            pageSize: Int,
            totalCandidateCount: Int,
            hasPreviousPage: Boolean,
            hasNextPage: Boolean,
        ) = FullKeyboardCandidateState(
            candidates = candidates,
            pageIndex = pageIndex,
            pageSize = pageSize,
            totalCandidateCount = totalCandidateCount,
            hasPreviousPage = hasPreviousPage,
            hasNextPage = hasNextPage,
        )
    }
}

/** Pure space-gesture interpreter; the view only supplies coordinates. */
class FullKeyboardSpaceGesture(
    private val stepDistance: Float,
) {
    init {
        require(stepDistance > 0f) { "stepDistance must be positive" }
    }

    private var anchorX = 0f
    private var started = false
    private var moved = false

    fun onDown(x: Float) {
        anchorX = x
        started = true
        moved = false
    }

    fun onMove(x: Float): Int {
        if (!started) return 0
        val steps = ((x - anchorX) / stepDistance).toInt()
        if (steps != 0) {
            anchorX += steps * stepDistance
            moved = true
        }
        return steps
    }

    /** Returns true only when the gesture should remain a normal space-key tap. */
    fun onUp(): Boolean {
        val isTap = started && !moved
        reset()
        return isTap
    }

    fun cancel() = reset()

    private fun reset() {
        started = false
        moved = false
    }
}

/** Small state gate that prevents a queued delete repeat from firing after release/cancel. */
class FullKeyboardDeleteRepeatState {
    var isPressed: Boolean = false
        private set

    fun onDown(): Boolean {
        if (isPressed) return false
        isPressed = true
        return true
    }

    fun shouldRepeat(): Boolean = isPressed

    fun onUpOrCancel() {
        isPressed = false
    }
}

object FullKeyboardRepeatTiming {
    const val INITIAL_DELAY_MILLIS = 360L
    const val INTERVAL_MILLIS = 55L
}

/** 可测试的全键盘键位定义；视图只负责渲染，不持有输入连接。 */
object FullKeyboardLayout {
    fun rows(
        language: FullKeyboardLanguage,
        page: FullKeyboardPage,
        uppercase: Boolean,
    ): List<List<FullKeyboardKey>> = rows(
        language = language,
        page = page,
        shiftState = if (uppercase) FullKeyboardShiftState.ONCE else FullKeyboardShiftState.OFF,
        editorAction = FullKeyboardEditorAction.ENTER,
    )

    fun rows(
        language: FullKeyboardLanguage,
        page: FullKeyboardPage,
        shiftState: FullKeyboardShiftState,
        editorAction: FullKeyboardEditorAction = FullKeyboardEditorAction.ENTER,
        languageSwitchEnabled: Boolean = true,
        pageSwitchEnabled: Boolean = true,
        asciiOnly: Boolean = false,
    ): List<List<FullKeyboardKey>> = when (page) {
        FullKeyboardPage.LETTERS -> letterRows(
            language,
            shiftState,
            editorAction,
            languageSwitchEnabled,
            pageSwitchEnabled,
            asciiOnly,
        )
        FullKeyboardPage.NUMBERS -> numberAndSymbolRows(
            editorAction,
            pageSwitchEnabled,
            asciiOnly,
        )
    }

    private fun letterRows(
        language: FullKeyboardLanguage,
        shiftState: FullKeyboardShiftState,
        editorAction: FullKeyboardEditorAction,
        languageSwitchEnabled: Boolean,
        pageSwitchEnabled: Boolean,
        asciiOnly: Boolean,
    ): List<List<FullKeyboardKey>> {
        val uppercase = shiftState != FullKeyboardShiftState.OFF
        fun letters(value: String): List<FullKeyboardKey> = value.map { raw ->
            val text = if (uppercase && language == FullKeyboardLanguage.ENGLISH) {
                raw.uppercaseChar().toString()
            } else {
                raw.toString()
            }
            FullKeyboardKey(
                label = text,
                action = FullKeyboardAction.Character(text),
                longPressAction = if (asciiOnly) null else {
                    alternatesForLetter(raw, language, uppercase)?.let { alternatives ->
                        FullKeyboardAction.ShowAlternates(text, alternatives)
                    }
                },
            )
        }
        val thirdRowLeading = if (language == FullKeyboardLanguage.CHINESE) {
            FullKeyboardKey(
                label = "'",
                action = FullKeyboardAction.Character("'"),
                weight = 1.3f,
                accessibilityLabel = "拼音分隔符",
                longPressAction = FullKeyboardAction.ShowAlternates(
                    anchor = "'",
                    alternatives = listOf("’", "‘", "“", "”"),
                ),
            )
        } else {
            FullKeyboardKey(
                label = if (shiftState == FullKeyboardShiftState.LOCKED) "⇪" else "⇧",
                action = FullKeyboardAction.Shift,
                weight = 1.3f,
                accessibilityLabel = when (shiftState) {
                    FullKeyboardShiftState.OFF -> "启用一次大写"
                    FullKeyboardShiftState.ONCE -> "一次大写已启用"
                    FullKeyboardShiftState.LOCKED -> "大写锁定已启用"
                },
                longPressAction = FullKeyboardAction.ShiftLock,
                activated = shiftState != FullKeyboardShiftState.OFF,
            )
        }
        val languageLabel = if (language == FullKeyboardLanguage.CHINESE) "中" else "EN"
        val comma = if (language == FullKeyboardLanguage.CHINESE) "，" else ","
        val period = if (language == FullKeyboardLanguage.CHINESE) "。" else "."
        return listOf(
            letters("qwertyuiop"),
            letters("asdfghjkl"),
            listOf(thirdRowLeading) + letters("zxcvbnm") + FullKeyboardKey(
                "⌫",
                FullKeyboardAction.Delete,
                1.3f,
                "删除",
            ),
            listOf(
                FullKeyboardKey(
                    languageLabel,
                    FullKeyboardAction.SwitchLanguage,
                    1.2f,
                    if (!languageSwitchEnabled) {
                        "英文输入，当前字段已锁定"
                    } else if (language == FullKeyboardLanguage.CHINESE) {
                        "切换到英文"
                    } else {
                        "切换到中文"
                    },
                    enabled = languageSwitchEnabled,
                ),
                FullKeyboardKey(
                    "语音",
                    FullKeyboardAction.ReturnToVoice,
                    1.2f,
                    "返回语音输入",
                ),
                FullKeyboardKey(
                    "123",
                    FullKeyboardAction.SwitchPage,
                    1.2f,
                    if (pageSwitchEnabled) "数字和符号" else "数字和符号，当前字段已锁定",
                    enabled = pageSwitchEnabled,
                ),
                characterKey(comma, allowAlternates = !asciiOnly),
                FullKeyboardKey("空格", FullKeyboardAction.Space, 3f, "空格；左右滑动移动光标"),
                characterKey(period, allowAlternates = !asciiOnly),
                editorKey(editorAction, weight = 1.3f),
            ),
        )
    }

    private fun numberAndSymbolRows(
        editorAction: FullKeyboardEditorAction,
        pageSwitchEnabled: Boolean,
        asciiOnly: Boolean,
    ): List<List<FullKeyboardKey>> {
        fun characters(values: List<String>): List<FullKeyboardKey> = values.map { value ->
            characterKey(value, allowAlternates = !asciiOnly)
        }
        return listOf(
            characters((1..9).map(Int::toString) + "0"),
            characters(
                listOf("@", "#", if (asciiOnly) "$" else "¥", "_", "&", "-", "+", "(", ")", "/"),
            ),
            characters(listOf("*", "\"", "'", ":", ";", "!", "?", "%")) + FullKeyboardKey(
                "⌫",
                FullKeyboardAction.Delete,
                2f,
                "删除",
            ),
            listOf(
                FullKeyboardKey(
                    "ABC",
                    FullKeyboardAction.SwitchPage,
                    1.4f,
                    if (pageSwitchEnabled) "返回字母键盘" else "数字键盘，当前字段已锁定",
                    enabled = pageSwitchEnabled,
                ),
                FullKeyboardKey(
                    "语音",
                    FullKeyboardAction.ReturnToVoice,
                    1.2f,
                    "返回语音输入",
                ),
                characterKey(",", allowAlternates = !asciiOnly),
                FullKeyboardKey("空格", FullKeyboardAction.Space, 3f, "空格；左右滑动移动光标"),
                characterKey(".", allowAlternates = !asciiOnly),
                editorKey(editorAction, weight = 1.4f),
            ),
        )
    }

    private fun characterKey(
        value: String,
        allowAlternates: Boolean = true,
    ): FullKeyboardKey = FullKeyboardKey(
        label = value,
        action = FullKeyboardAction.Character(value),
        longPressAction = if (allowAlternates) {
            SYMBOL_ALTERNATES[value]?.let { alternatives ->
                FullKeyboardAction.ShowAlternates(value, alternatives)
            }
        } else {
            null
        },
    )

    private fun editorKey(
        editorAction: FullKeyboardEditorAction,
        weight: Float,
    ) = FullKeyboardKey(
        label = editorAction.label,
        action = editorAction.keyAction,
        weight = weight,
        accessibilityLabel = editorAction.accessibilityLabel,
    )

    private fun alternatesForLetter(
        letter: Char,
        language: FullKeyboardLanguage,
        uppercase: Boolean,
    ): List<String>? {
        val source = when (language) {
            FullKeyboardLanguage.CHINESE -> PINYIN_LETTER_ALTERNATES[letter]
            FullKeyboardLanguage.ENGLISH -> ENGLISH_LETTER_ALTERNATES[letter]
        } ?: return null
        return if (uppercase && language == FullKeyboardLanguage.ENGLISH) {
            source.map { it.uppercase() }
        } else {
            source
        }
    }

    private val PINYIN_LETTER_ALTERNATES = mapOf(
        'q' to listOf("1"),
        'w' to listOf("2"),
        'e' to listOf("3", "ē", "é", "ě", "è"),
        'r' to listOf("4"),
        't' to listOf("5"),
        'y' to listOf("6"),
        'u' to listOf("7", "ū", "ú", "ǔ", "ù", "ü"),
        'i' to listOf("8", "ī", "í", "ǐ", "ì"),
        'o' to listOf("9", "ō", "ó", "ǒ", "ò"),
        'p' to listOf("0"),
        'a' to listOf("ā", "á", "ǎ", "à"),
        'v' to listOf("ü", "ǖ", "ǘ", "ǚ", "ǜ"),
    )

    private val ENGLISH_LETTER_ALTERNATES = mapOf(
        'q' to listOf("1"),
        'w' to listOf("2"),
        'e' to listOf("3", "è", "é", "ê", "ë"),
        'r' to listOf("4"),
        't' to listOf("5"),
        'y' to listOf("6", "ý", "ÿ"),
        'u' to listOf("7", "ù", "ú", "û", "ü"),
        'i' to listOf("8", "ì", "í", "î", "ï"),
        'o' to listOf("9", "ò", "ó", "ô", "ö", "õ", "œ"),
        'p' to listOf("0"),
        'a' to listOf("à", "á", "â", "ä", "ã", "å", "æ"),
        's' to listOf("ß", "ś", "š"),
        'd' to listOf("ð"),
        'c' to listOf("ç", "ć", "č"),
        'n' to listOf("ñ", "ń", "ň"),
        'z' to listOf("ź", "ž"),
        'l' to listOf("ł"),
    )

    private val SYMBOL_ALTERNATES = mapOf(
        "1" to listOf("①", "一"),
        "2" to listOf("②", "二"),
        "3" to listOf("③", "三"),
        "4" to listOf("④", "四"),
        "5" to listOf("⑤", "五"),
        "6" to listOf("⑥", "六"),
        "7" to listOf("⑦", "七"),
        "8" to listOf("⑧", "八"),
        "9" to listOf("⑨", "九"),
        "0" to listOf("⓪", "零"),
        "@" to listOf("©", "®"),
        "#" to listOf("＃", "№"),
        "¥" to listOf("\$", "€", "£", "₩"),
        "_" to listOf("—", "–"),
        "&" to listOf("＆", "§"),
        "-" to listOf("—", "–", "−"),
        "+" to listOf("±", "＋"),
        "(" to listOf("[", "{", "（"),
        ")" to listOf("]", "}", "）"),
        "/" to listOf("\\", "÷"),
        "*" to listOf("×", "•"),
        "\"" to listOf("“", "”", "「", "」"),
        "'" to listOf("‘", "’"),
        ":" to listOf("：", "∶"),
        ";" to listOf("；"),
        "!" to listOf("！", "¡"),
        "?" to listOf("？", "¿"),
        "%" to listOf("％", "‰"),
        "," to listOf("，", "、"),
        "." to listOf("。", "…"),
        "，" to listOf(",", "、"),
        "。" to listOf(".", "…"),
    )
}
