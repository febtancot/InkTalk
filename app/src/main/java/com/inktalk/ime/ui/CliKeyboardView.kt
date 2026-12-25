package com.inktalk.ime.ui

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.inktalk.ime.R
import com.inktalk.ime.cli.CliKeyboardAction
import com.inktalk.ime.cli.CliKeyboardLayout
import com.inktalk.ime.cli.CliKeyboardPage
import com.inktalk.ime.cli.CliModifier

class CliKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    var onKey: ((CliKeyboardAction) -> Unit)? = null
    var onSuggestion: ((String) -> Unit)? = null

    private val draftLabel = textView().apply {
        typeface = Typeface.MONOSPACE
        setTextColor(context.getColor(R.color.mic_accent))
        setPadding(dp(8), 0, dp(8), 0)
    }
    private val suggestionRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(draftLabel)
    }
    private val keyRows = LinearLayout(context).apply { orientation = VERTICAL }
    private var renderKey: String? = null

    init {
        orientation = VERTICAL
        setPadding(dp(3), dp(2), dp(3), dp(3))
        addView(
            HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                isFillViewport = true
                addView(suggestionRow)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, dp(36)),
        )
        addView(keyRows, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun render(
        draftWithCaret: String,
        suggestions: List<String>,
        page: CliKeyboardPage,
        uppercase: Boolean,
        direct: Boolean,
        secure: Boolean,
        modifiers: Set<CliModifier>,
        lockedModifiers: Set<CliModifier>,
    ) {
        val nextRenderKey = "$page:$uppercase:$direct:$secure:" +
            "${modifiers.sortedBy { it.name }}:${lockedModifiers.sortedBy { it.name }}"
        if (renderKey != nextRenderKey) {
            renderKey = nextRenderKey
            renderKeys(page, uppercase, direct, secure, modifiers, lockedModifiers)
        }
        renderDraftAndSuggestions(draftWithCaret, suggestions, direct, secure)
    }

    private fun renderKeys(
        page: CliKeyboardPage,
        uppercase: Boolean,
        direct: Boolean,
        secure: Boolean,
        modifiers: Set<CliModifier>,
        lockedModifiers: Set<CliModifier>,
    ) {
        keyRows.removeAllViews()
        CliKeyboardLayout.rows(page, uppercase).forEach { rowKeys ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                isBaselineAligned = false
            }
            rowKeys.forEach { key ->
                val selected = when (key.action) {
                    CliKeyboardAction.Control -> CliModifier.CONTROL in modifiers
                    CliKeyboardAction.Alt -> CliModifier.ALT in modifiers
                    CliKeyboardAction.ToggleInteractive -> direct || secure
                    else -> false
                }
                row.addView(
                    textView().apply {
                        text = when {
                            key.action == CliKeyboardAction.ToggleInteractive && secure -> "保密"
                            key.action == CliKeyboardAction.ToggleInteractive && direct -> "草稿"
                            key.action == CliKeyboardAction.Control &&
                                CliModifier.CONTROL in lockedModifiers -> "Ctrl•"
                            key.action == CliKeyboardAction.Alt &&
                                CliModifier.ALT in lockedModifiers -> "Alt•"
                            else -> key.label
                        }
                        contentDescription = when {
                            direct && key.action == CliKeyboardAction.Enter -> "向终端发送 Enter"
                            key.action == CliKeyboardAction.Control &&
                                CliModifier.CONTROL in lockedModifiers -> "Control，已锁定"
                            key.action == CliKeyboardAction.Alt &&
                                CliModifier.ALT in lockedModifiers -> "Alt，已锁定"
                            else -> key.accessibilityLabel
                        }
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (rowKeys.size >= 10) 13f else 14f)
                        setBackgroundResource(
                            if (selected) R.drawable.bg_icon_button_selected else R.drawable.bg_fnkey,
                        )
                        isClickable = true
                        setOnClickListener {
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onKey?.invoke(key.action)
                        }
                    },
                    LayoutParams(0, LayoutParams.MATCH_PARENT, key.weight).apply {
                        setMargins(dp(1), dp(1), dp(1), dp(1))
                    },
                )
            }
            keyRows.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun renderDraftAndSuggestions(
        draftWithCaret: String,
        suggestions: List<String>,
        direct: Boolean,
        secure: Boolean,
    ) {
        while (suggestionRow.childCount > 1) suggestionRow.removeViewAt(1)
        draftLabel.text = when {
            secure -> context.getString(R.string.cli_secure_direct)
            direct -> context.getString(R.string.cli_interactive_direct)
            else -> "\$ $draftWithCaret"
        }
        if (direct || secure) return
        suggestions.forEach { suggestion ->
            suggestionRow.addView(textView().apply {
                text = suggestion
                contentDescription = context.getString(R.string.cli_suggestion, suggestion)
                setPadding(dp(10), 0, dp(10), 0)
                setBackgroundResource(R.drawable.bg_action_chip)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onSuggestion?.invoke(suggestion)
                }
            }, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                marginEnd = dp(4)
            })
        }
    }

    private fun textView() = TextView(context).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(context.getColor(R.color.text_primary))
        isFocusable = true
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
