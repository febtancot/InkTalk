package com.inktalk.ime.ui

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.inktalk.ime.R

/** CLI 语音页底部控件；动态创建子视图，避免增加主 IME XML 的常驻层级。 */
class CliVoiceControlsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    var onClear: (() -> Unit)? = null
    var onSecure: (() -> Unit)? = null
    var onKeyboard: (() -> Unit)? = null
    var onPrimaryAction: (() -> Unit)? = null

    private lateinit var clearButton: TextView
    private lateinit var secureButton: ImageButton
    private lateinit var keyboardButton: ImageButton
    private lateinit var primaryButton: TextView
    private var childrenReady = false

    init {
        isClickable = false
        isFocusable = false
    }

    private fun ensureChildren() {
        if (childrenReady) return
        childrenReady = true
        clearButton = textButton(context.getString(R.string.cli_clear))
        secureButton = iconButton(
            R.drawable.ic_material_shield_24,
            context.getString(R.string.a11y_cli_secure),
        )
        keyboardButton = iconButton(
            R.drawable.ic_material_keyboard_24,
            context.getString(R.string.a11y_open_cli_keyboard),
        )
        primaryButton = textButton(context.getString(R.string.cli_send_to_terminal)).apply {
            setTextColor(context.getColor(android.R.color.white))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setBackgroundResource(R.drawable.bg_settings_primary)
        }
        val left = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(clearButton, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(secureButton, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(keyboardButton, LinearLayout.LayoutParams(dp(40), dp(40)))
        }
        addView(
            left,
            LayoutParams(dp(120), dp(44), Gravity.START or Gravity.CENTER_VERTICAL).apply {
                marginStart = dp(4)
            },
        )
        addView(
            primaryButton,
            LayoutParams(dp(70), dp(44), Gravity.END or Gravity.CENTER_VERTICAL).apply {
                marginEnd = dp(62)
            },
        )

        clearButton.bind { onClear?.invoke() }
        secureButton.bind { onSecure?.invoke() }
        keyboardButton.bind { onKeyboard?.invoke() }
        primaryButton.bind { onPrimaryAction?.invoke() }
    }

    fun render(
        compose: Boolean,
        awaitingExecution: Boolean,
        sendConfirmationArmed: Boolean,
        clearConfirmationArmed: Boolean,
        secure: Boolean,
        keyboardVisible: Boolean,
    ) {
        ensureChildren()
        clearButton.visibility = if (compose) View.VISIBLE else View.INVISIBLE
        clearButton.text = context.getString(when {
            awaitingExecution -> R.string.cli_edit_again
            clearConfirmationArmed -> R.string.cli_confirm_clear
            else -> R.string.cli_clear
        })
        clearButton.contentDescription = context.getString(when {
            awaitingExecution -> R.string.a11y_cli_edit_again
            clearConfirmationArmed -> R.string.a11y_cli_confirm_clear
            else -> R.string.a11y_cli_clear
        })
        primaryButton.visibility = if (compose) View.VISIBLE else View.GONE
        primaryButton.text = context.getString(when {
            awaitingExecution -> R.string.cli_execute_enter
            sendConfirmationArmed -> R.string.cli_confirm_send
            else -> R.string.cli_send_to_terminal
        })
        primaryButton.contentDescription = context.getString(
            if (awaitingExecution) R.string.a11y_cli_execute_enter
            else R.string.a11y_cli_send_to_terminal,
        )
        secureButton.setBackgroundResource(
            if (secure) R.drawable.bg_icon_button_selected else R.drawable.bg_icon_button,
        )
        keyboardButton.setBackgroundResource(
            if (keyboardVisible) R.drawable.bg_icon_button_selected else R.drawable.bg_icon_button,
        )
    }

    private fun textButton(label: String) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTextColor(context.getColor(R.color.chip_text))
        setBackgroundResource(R.drawable.bg_icon_button)
        isClickable = true
        isFocusable = true
    }

    private fun iconButton(icon: Int, description: String) = ImageButton(context).apply {
        setImageResource(icon)
        contentDescription = description
        imageTintList = ColorStateList.valueOf(context.getColor(R.color.icon_primary))
        setPadding(dp(9), dp(9), dp(9), dp(9))
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        setBackgroundResource(R.drawable.bg_icon_button)
        isClickable = true
        isFocusable = true
    }

    private fun View.bind(action: () -> Unit) {
        setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            action()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
