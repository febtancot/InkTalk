package com.inktalk.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.inktalk.ime.R
import com.inktalk.ime.keyboard.FullKeyboardAction
import com.inktalk.ime.keyboard.FullKeyboardCandidateCommand
import com.inktalk.ime.keyboard.FullKeyboardCandidateState
import com.inktalk.ime.keyboard.FullKeyboardDeleteRepeatState
import com.inktalk.ime.keyboard.FullKeyboardEditorAction
import com.inktalk.ime.keyboard.FullKeyboardKey
import com.inktalk.ime.keyboard.FullKeyboardLanguage
import com.inktalk.ime.keyboard.FullKeyboardLayout
import com.inktalk.ime.keyboard.FullKeyboardPage
import com.inktalk.ime.keyboard.FullKeyboardRepeatTiming
import com.inktalk.ime.keyboard.FullKeyboardShiftState
import com.inktalk.ime.keyboard.FullKeyboardSpaceGesture
import com.inktalk.ime.keyboard.FullKeyboardUiMetrics

class FullKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    var onKey: ((FullKeyboardAction) -> Unit)? = null
    var onCandidate: ((String) -> Unit)? = null
    /** Preferred callback for partial decoding, where display text alone is not a stable identity. */
    var onCandidateAtIndex: ((visibleIndex: Int, candidate: String) -> Unit)? = null
    var onCandidateCommand: ((FullKeyboardCandidateCommand) -> Unit)? = null
    var onAlternate: ((String) -> Unit)? = null

    /** Accessibility copy can be supplied by the IME without adding resource dependencies here. */
    var candidateAccessibilityLabel: (String) -> CharSequence = { candidate ->
        "拼音候选：$candidate"
    }
    var previousCandidatePageAccessibilityLabel: CharSequence = "上一页候选"
    var nextCandidatePageAccessibilityLabel: CharSequence = "下一页候选"
    var expandCandidatesAccessibilityLabel: CharSequence = "展开所有候选"
    var collapseCandidatesAccessibilityLabel: CharSequence = "收起候选"

    private val compositionLabel = candidateTextView().apply {
        setTextColor(context.getColor(R.color.mic_accent))
        setPadding(dp(8), 0, dp(8), 0)
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val candidateRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            compositionLabel,
            LayoutParams(LayoutParams.WRAP_CONTENT, FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx()),
        )
    }
    private val candidateScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(
            candidateRow,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT),
        )
    }
    private val previousCandidatePage = candidateCommandView("‹").apply {
        contentDescription = previousCandidatePageAccessibilityLabel
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dispatchCandidateCommand(FullKeyboardCandidateCommand.PreviousPage)
        }
    }
    private val nextCandidatePage = candidateCommandView("›").apply {
        contentDescription = nextCandidatePageAccessibilityLabel
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dispatchCandidateCommand(FullKeyboardCandidateCommand.NextPage)
        }
    }
    private val expandCandidates = candidateCommandView("⌄").apply {
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val state = renderedCandidateState
            dispatchCandidateCommand(
                FullKeyboardCandidateCommand.SetExpanded(!state.expanded),
            )
        }
    }
    private val candidateBar = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            expandCandidates,
            LayoutParams(
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
            ),
        )
        addView(
            previousCandidatePage,
            LayoutParams(
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
            ),
        )
        addView(
            candidateScroll,
            LayoutParams(0, FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(), 1f),
        )
        addView(
            nextCandidatePage,
            LayoutParams(
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
            ),
        )
    }
    private val keyRows = LinearLayout(context).apply {
        orientation = VERTICAL
    }

    private var renderedLayout: RenderedLayout? = null
    private var renderedComposition = ""
    private var renderedCandidateState = FullKeyboardCandidateState.unpaged(emptyList())
    private val deleteRepeatState = FullKeyboardDeleteRepeatState()
    private var activeDeleteKey: View? = null
    private val deleteRepeatRunnable = object : Runnable {
        override fun run() {
            if (!deleteRepeatState.shouldRepeat() || !isAttachedToWindow || !isShown) {
                stopDeleteRepeat()
                return
            }
            activeDeleteKey?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dispatchKey(FullKeyboardAction.Delete)
            postDelayed(this, FullKeyboardRepeatTiming.INTERVAL_MILLIS)
        }
    }
    private var suppressNextSemanticClick: View? = null
    private var alternatePopup: PopupWindow? = null
    private var expandedCandidatePopup: PopupWindow? = null
    private var expandedCandidateSignature: Int? = null

    init {
        orientation = VERTICAL
        setPadding(dp(4), dp(2), dp(4), dp(3))
        addView(
            candidateBar,
            LayoutParams(LayoutParams.MATCH_PARENT, FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx()),
        )
        addView(keyRows, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    /** Compatibility entry point: preserves the original unpaged candidate strip. */
    fun render(
        language: FullKeyboardLanguage,
        page: FullKeyboardPage,
        uppercase: Boolean,
        composition: String,
        candidates: List<String>,
    ) {
        render(
            language = language,
            page = page,
            shiftState = if (uppercase) {
                FullKeyboardShiftState.ONCE
            } else {
                FullKeyboardShiftState.OFF
            },
            composition = composition,
            candidateState = FullKeyboardCandidateState.unpaged(candidates),
            editorAction = FullKeyboardEditorAction.ENTER,
        )
    }

    fun render(
        language: FullKeyboardLanguage,
        page: FullKeyboardPage,
        shiftState: FullKeyboardShiftState,
        composition: String,
        candidateState: FullKeyboardCandidateState,
        editorAction: FullKeyboardEditorAction = FullKeyboardEditorAction.ENTER,
        languageSwitchEnabled: Boolean = true,
        pageSwitchEnabled: Boolean = true,
        asciiOnly: Boolean = false,
    ) {
        val layoutKey = RenderedLayout(
            language,
            page,
            shiftState,
            editorAction,
            languageSwitchEnabled,
            pageSwitchEnabled,
            asciiOnly,
        )
        if (renderedLayout != layoutKey) {
            renderedLayout = layoutKey
            renderKeys(
                language,
                page,
                shiftState,
                editorAction,
                languageSwitchEnabled,
                pageSwitchEnabled,
                asciiOnly,
            )
        }
        renderedComposition = composition
        renderedCandidateState = candidateState
        renderCandidates(composition, candidateState)
    }

    private fun renderKeys(
        language: FullKeyboardLanguage,
        page: FullKeyboardPage,
        shiftState: FullKeyboardShiftState,
        editorAction: FullKeyboardEditorAction,
        languageSwitchEnabled: Boolean,
        pageSwitchEnabled: Boolean,
        asciiOnly: Boolean,
    ) {
        stopDeleteRepeat()
        keyRows.removeAllViews()
        FullKeyboardLayout.rows(
            language,
            page,
            shiftState,
            editorAction,
            languageSwitchEnabled,
            pageSwitchEnabled,
            asciiOnly,
        ).forEach { rowKeys ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                isBaselineAligned = false
            }
            rowKeys.forEach { key ->
                row.addView(
                    createKeyView(key),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, key.weight).apply {
                        setMargins(dp(2), dp(2), dp(2), dp(2))
                    },
                )
            }
            keyRows.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun createKeyView(key: FullKeyboardKey): TextView = TextView(context).apply {
        text = key.label
        contentDescription = key.accessibilityLabel
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(
            context.getColor(if (key.activated) R.color.mic_accent else R.color.text_primary),
        )
        setBackgroundResource(R.drawable.bg_fnkey)
        isActivated = key.activated
        isEnabled = key.enabled
        alpha = if (key.enabled) 1f else DISABLED_ALPHA
        isClickable = key.enabled
        isFocusable = key.enabled
        if (key.enabled) {
            setOnClickListener { clicked ->
                if (suppressNextSemanticClick === clicked) {
                    suppressNextSemanticClick = null
                } else {
                    clicked.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    dispatchKey(key.action)
                }
            }
            key.longPressAction?.let { action ->
                setOnLongClickListener { pressed ->
                    pressed.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    if (action is FullKeyboardAction.ShowAlternates) {
                        showAlternatePopup(pressed, action)
                    } else {
                        dispatchKey(action)
                    }
                    true
                }
            }
            when (key.action) {
                FullKeyboardAction.Delete -> bindDeleteGesture(this)
                FullKeyboardAction.Space -> bindSpaceGesture(this)
                else -> Unit
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindDeleteGesture(keyView: TextView) {
        keyView.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    stopDeleteRepeat()
                    if (deleteRepeatState.onDown()) {
                        activeDeleteKey = touched
                        touched.isPressed = true
                        touched.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        dispatchKey(FullKeyboardAction.Delete)
                        postDelayed(deleteRepeatRunnable, FullKeyboardRepeatTiming.INITIAL_DELAY_MILLIS)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (
                        event.x < -DELETE_EXIT_SLOP_DP.toPx() ||
                        event.x > touched.width + DELETE_EXIT_SLOP_DP.toPx() ||
                        event.y < -DELETE_EXIT_SLOP_DP.toPx() ||
                        event.y > touched.height + DELETE_EXIT_SLOP_DP.toPx()
                    ) {
                        touched.isPressed = false
                        stopDeleteRepeat()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val completedInside = deleteRepeatState.isPressed
                    touched.isPressed = false
                    stopDeleteRepeat()
                    if (completedInside) performSemanticClickWithoutDispatch(touched)
                    true
                }
                MotionEvent.ACTION_CANCEL,
                MotionEvent.ACTION_OUTSIDE,
                -> {
                    touched.isPressed = false
                    stopDeleteRepeat()
                    true
                }
                else -> true
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindSpaceGesture(keyView: TextView) {
        val gesture = FullKeyboardSpaceGesture(SPACE_CURSOR_STEP_DP.toPx().toFloat())
        keyView.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    gesture.onDown(event.x)
                    touched.isPressed = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val steps = gesture.onMove(event.x)
                    if (steps != 0) {
                        touched.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        dispatchKey(FullKeyboardAction.MoveCursor(steps))
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    touched.isPressed = false
                    if (gesture.onUp()) {
                        touched.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        dispatchKey(FullKeyboardAction.Space)
                        performSemanticClickWithoutDispatch(touched)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL,
                MotionEvent.ACTION_OUTSIDE,
                -> {
                    touched.isPressed = false
                    gesture.cancel()
                    true
                }
                else -> true
            }
        }
    }

    private fun performSemanticClickWithoutDispatch(view: View) {
        suppressNextSemanticClick = view
        view.performClick()
        if (suppressNextSemanticClick === view) suppressNextSemanticClick = null
    }

    private fun showAlternatePopup(
        anchor: View,
        action: FullKeyboardAction.ShowAlternates,
    ) {
        alternatePopup?.dismiss()
        val optionRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), 0)
        }
        val optionScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(optionRow)
        }
        val popupWidth = minOf(
            action.alternatives.size * FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx() + dp(4),
            resources.displayMetrics.widthPixels - dp(16),
        ).coerceAtLeast(FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx())
        val popup = PopupWindow(
            optionScroll,
            popupWidth,
            FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
            true,
        ).apply {
            isOutsideTouchable = true
            isClippingEnabled = true
            elevation = dp(6).toFloat()
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setOnDismissListener {
                if (alternatePopup === this) alternatePopup = null
            }
        }
        action.alternatives.forEachIndexed { index, value ->
            optionRow.addView(
                candidateCommandView(value).apply {
                    contentDescription = value
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        popup.dismiss()
                        val selected = action.selectionAt(index)?.value ?: return@setOnClickListener
                        onAlternate?.invoke(selected)
                            ?: dispatchKey(FullKeyboardAction.Character(selected))
                    }
                },
                LayoutParams(
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
                FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
                ),
            )
        }
        alternatePopup = popup
        popup.showAsDropDown(
            anchor,
            0,
            -(anchor.height + FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx()),
        )
    }

    private fun stopDeleteRepeat() {
        deleteRepeatState.onUpOrCancel()
        removeCallbacks(deleteRepeatRunnable)
        activeDeleteKey = null
    }

    private fun dispatchKey(action: FullKeyboardAction) {
        onKey?.invoke(action)
    }

    private fun dispatchCandidateCommand(command: FullKeyboardCandidateCommand) {
        if (renderedCandidateState.usesExternalPaging) {
            onCandidateCommand?.invoke(command)
            return
        }
        val nextState = renderedCandidateState.reduce(command)
        if (nextState == renderedCandidateState) return
        renderedCandidateState = nextState
        renderCandidates(renderedComposition, nextState)
        onCandidateCommand?.invoke(command)
    }

    private fun renderCandidates(
        composition: String,
        state: FullKeyboardCandidateState,
    ) {
        if (!state.expanded || state.candidates.isEmpty()) dismissExpandedCandidatePopup()
        while (candidateRow.childCount > 1) candidateRow.removeViewAt(1)
        compositionLabel.text = composition
        compositionLabel.visibility = if (composition.isEmpty()) View.GONE else View.VISIBLE
        val barCandidates = if (state.expanded) {
            state.candidates.take(COMPACT_CANDIDATE_COUNT)
        } else {
            state.visibleCandidates()
        }
        barCandidates.forEachIndexed { visibleIndex, candidate ->
            candidateRow.addView(
                candidateTextView().apply {
                    text = candidate
                    contentDescription = candidatePositionAccessibilityLabel(
                        candidate,
                        state.pageIndex * state.pageSize + visibleIndex,
                        state.totalCandidateCount,
                    )
                    setPadding(dp(12), 0, dp(12), 0)
                    background = InsetDrawable(
                        context.getDrawable(R.drawable.bg_action_chip),
                        0,
                        CANDIDATE_VISUAL_INSET_DP.toPx(),
                        0,
                        CANDIDATE_VISUAL_INSET_DP.toPx(),
                    )
                    isClickable = true
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onCandidateAtIndex?.invoke(visibleIndex, candidate)
                            ?: onCandidate?.invoke(candidate)
                    }
                },
                LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx(),
                ).apply {
                    marginEnd = dp(4)
                },
            )
        }

        val paged = state.canExpand && !state.expanded
        previousCandidatePage.visibility = if (paged) View.VISIBLE else View.GONE
        previousCandidatePage.isEnabled = state.canGoPrevious
        previousCandidatePage.alpha = if (state.canGoPrevious) 1f else DISABLED_ALPHA
        previousCandidatePage.contentDescription = previousCandidatePageAccessibilityLabel

        nextCandidatePage.visibility = if (paged) View.VISIBLE else View.GONE
        nextCandidatePage.isEnabled = state.canGoNext
        nextCandidatePage.alpha = if (state.canGoNext) 1f else DISABLED_ALPHA
        nextCandidatePage.contentDescription = nextCandidatePageAccessibilityLabel

        expandCandidates.visibility = if (state.canExpand) View.VISIBLE else View.GONE
        expandCandidates.text = if (state.expanded) "⌃" else "⌄"
        expandCandidates.contentDescription = if (state.expanded) {
            collapseCandidatesAccessibilityLabel
        } else {
            expandCandidatesAccessibilityLabel
        }
        candidateScroll.post { candidateScroll.scrollTo(0, 0) }
        if (state.expanded && state.candidates.isNotEmpty()) {
            post {
                if (renderedCandidateState == state) showExpandedCandidatePopup(state)
            }
        }
    }

    private fun showExpandedCandidatePopup(state: FullKeyboardCandidateState) {
        if (!isAttachedToWindow || !isShown) return
        val signature = 31 * state.totalCandidateCount + state.candidates.hashCode()
        if (expandedCandidatePopup?.isShowing == true && expandedCandidateSignature == signature) {
            return
        }
        dismissExpandedCandidatePopup()
        val content = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setBackgroundColor(context.getColor(R.color.panel_bg))
        }
        val close = candidateCommandView("⌃  收起候选").apply {
            contentDescription = collapseCandidatesAccessibilityLabel
        }
        content.addView(
            close,
            LayoutParams(LayoutParams.MATCH_PARENT, FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx()),
        )
        val columns = if (resources.configuration.screenWidthDp >= 600) 6 else 4
        val grid = GridLayout(context).apply {
            columnCount = columns
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
        }
        lateinit var popup: PopupWindow
        state.candidates.forEachIndexed { visibleIndex, candidate ->
            grid.addView(
                candidateTextView().apply {
                    text = candidate
                    contentDescription = candidatePositionAccessibilityLabel(
                        candidate,
                        visibleIndex,
                        state.totalCandidateCount,
                    )
                    setBackgroundResource(R.drawable.bg_action_chip)
                    isClickable = true
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        expandedCandidatePopup = null
                        expandedCandidateSignature = null
                        popup.dismiss()
                        onCandidateAtIndex?.invoke(visibleIndex, candidate)
                            ?: onCandidate?.invoke(candidate)
                    }
                },
                GridLayout.LayoutParams(
                    GridLayout.spec(visibleIndex / columns),
                    GridLayout.spec(visibleIndex % columns, 1f),
                ).apply {
                    width = 0
                    height = FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx()
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                },
            )
        }
        content.addView(
            ScrollView(context).apply {
                isFillViewport = true
                addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            },
            LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f),
        )
        val availablePopupHeight = (height - candidateBar.bottom)
            .coerceAtLeast(FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx())
        val popupHeight = minOf(
            EXPANDED_CANDIDATE_HEIGHT_DP.toPx(),
            availablePopupHeight,
        )
        popup = PopupWindow(
            content,
            width.takeIf { it > 0 } ?: LayoutParams.MATCH_PARENT,
            popupHeight,
            true,
        ).apply {
            isOutsideTouchable = true
            isClippingEnabled = true
            elevation = dp(6).toFloat()
            setBackgroundDrawable(ColorDrawable(context.getColor(R.color.panel_bg)))
            setOnDismissListener {
                if (expandedCandidatePopup === this) {
                    expandedCandidatePopup = null
                    expandedCandidateSignature = null
                    onCandidateCommand?.invoke(
                        FullKeyboardCandidateCommand.SetExpanded(false),
                    )
                }
            }
        }
        close.setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            dispatchCandidateCommand(FullKeyboardCandidateCommand.SetExpanded(false))
        }
        expandedCandidatePopup = popup
        expandedCandidateSignature = signature
        popup.showAsDropDown(candidateBar)
    }

    private fun dismissExpandedCandidatePopup() {
        val popup = expandedCandidatePopup ?: return
        expandedCandidatePopup = null
        expandedCandidateSignature = null
        popup.dismiss()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (width == oldWidth && height == oldHeight) return
        dismissExpandedCandidatePopup()
        val state = renderedCandidateState
        if (state.expanded && state.candidates.isNotEmpty()) {
            post {
                if (renderedCandidateState == state) showExpandedCandidatePopup(state)
            }
        }
    }

    private fun candidatePositionAccessibilityLabel(
        candidate: String,
        zeroBasedIndex: Int,
        total: Int,
    ): CharSequence = buildString {
        append(candidateAccessibilityLabel(candidate))
        if (total > 0) append("，第 ${zeroBasedIndex + 1} 项，共 $total 项")
    }

    private fun candidateTextView() = TextView(context).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(context.getColor(R.color.text_primary))
        isFocusable = true
        minWidth = FullKeyboardUiMetrics.MIN_TOUCH_TARGET_DP.toPx()
    }

    private fun candidateCommandView(label: String) = candidateTextView().apply {
        text = label
        isClickable = true
        background = InsetDrawable(
            context.getDrawable(R.drawable.bg_action_chip),
            CANDIDATE_COMMAND_INSET_DP.toPx(),
            CANDIDATE_VISUAL_INSET_DP.toPx(),
            CANDIDATE_COMMAND_INSET_DP.toPx(),
            CANDIDATE_VISUAL_INSET_DP.toPx(),
        )
    }

    override fun onDetachedFromWindow() {
        stopDeleteRepeat()
        alternatePopup?.dismiss()
        alternatePopup = null
        dismissExpandedCandidatePopup()
        super.onDetachedFromWindow()
    }

    private fun Int.toPx(): Int = dp(this)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class RenderedLayout(
        val language: FullKeyboardLanguage,
        val page: FullKeyboardPage,
        val shiftState: FullKeyboardShiftState,
        val editorAction: FullKeyboardEditorAction,
        val languageSwitchEnabled: Boolean,
        val pageSwitchEnabled: Boolean,
        val asciiOnly: Boolean,
    )

    private companion object {
        const val CANDIDATE_VISUAL_INSET_DP = 8
        const val CANDIDATE_COMMAND_INSET_DP = 5
        const val DELETE_EXIT_SLOP_DP = 16
        const val SPACE_CURSOR_STEP_DP = 18
        const val DISABLED_ALPHA = 0.36f
        const val EXPANDED_CANDIDATE_HEIGHT_DP = 240
        const val COMPACT_CANDIDATE_COUNT = 8
    }
}
