package com.inktalk.ime.cli

enum class CliKeyboardPage { LETTERS, SYMBOLS }

enum class CliInputMode { COMPOSE, INTERACTIVE, SECURE_DIRECT }

enum class CliModifier { CONTROL, ALT }

sealed interface CliKeyboardAction {
    data class Character(val value: String) : CliKeyboardAction
    data object Shift : CliKeyboardAction
    data object Backspace : CliKeyboardAction
    data object Space : CliKeyboardAction
    data object SwitchPage : CliKeyboardAction
    data object Escape : CliKeyboardAction
    data object Tab : CliKeyboardAction
    data object Control : CliKeyboardAction
    data object Alt : CliKeyboardAction
    data object MoveLeft : CliKeyboardAction
    data object MoveRight : CliKeyboardAction
    data object MoveUp : CliKeyboardAction
    data object MoveDown : CliKeyboardAction
    data object ToggleInteractive : CliKeyboardAction
    data object Enter : CliKeyboardAction
}

data class CliKeyboardKey(
    val label: String,
    val action: CliKeyboardAction,
    val weight: Float = 1f,
    val accessibilityLabel: String = label,
)

object CliKeyboardLayout {
    fun rows(page: CliKeyboardPage, uppercase: Boolean): List<List<CliKeyboardKey>> =
        listOf(controlRow()) + when (page) {
            CliKeyboardPage.LETTERS -> letterRows(uppercase)
            CliKeyboardPage.SYMBOLS -> symbolRows()
        }

    private fun controlRow(): List<CliKeyboardKey> = listOf(
        CliKeyboardKey("Esc", CliKeyboardAction.Escape, accessibilityLabel = "Escape"),
        CliKeyboardKey("Tab", CliKeyboardAction.Tab),
        CliKeyboardKey("Ctrl", CliKeyboardAction.Control, accessibilityLabel = "Control"),
        CliKeyboardKey("Alt", CliKeyboardAction.Alt),
        CliKeyboardKey("直发", CliKeyboardAction.ToggleInteractive, 1.25f, "切换交互直发"),
        CliKeyboardKey("←", CliKeyboardAction.MoveLeft, accessibilityLabel = "向左"),
        CliKeyboardKey("↓", CliKeyboardAction.MoveDown, accessibilityLabel = "向下"),
        CliKeyboardKey("↑", CliKeyboardAction.MoveUp, accessibilityLabel = "向上"),
        CliKeyboardKey("→", CliKeyboardAction.MoveRight, accessibilityLabel = "向右"),
    )

    private fun letterRows(uppercase: Boolean): List<List<CliKeyboardKey>> {
        fun letters(raw: String): List<CliKeyboardKey> = raw.map { char ->
            val value = if (uppercase) char.uppercaseChar().toString() else char.toString()
            CliKeyboardKey(value, CliKeyboardAction.Character(value))
        }
        return listOf(
            letters("qwertyuiop"),
            letters("asdfghjkl"),
            listOf(CliKeyboardKey("⇧", CliKeyboardAction.Shift, 1.25f, "切换大小写")) +
                letters("zxcvbnm") +
                CliKeyboardKey("⌫", CliKeyboardAction.Backspace, 1.25f, "删除"),
            listOf(
                CliKeyboardKey("123", CliKeyboardAction.SwitchPage, 1.2f, "数字和符号"),
                CliKeyboardKey("/", CliKeyboardAction.Character("/")),
                CliKeyboardKey("-", CliKeyboardAction.Character("-")),
                CliKeyboardKey("_", CliKeyboardAction.Character("_")),
                CliKeyboardKey("空格", CliKeyboardAction.Space, 2.5f),
                CliKeyboardKey(".", CliKeyboardAction.Character(".")),
                CliKeyboardKey("↵", CliKeyboardAction.Enter, 1.3f, "送入或执行"),
            ),
        )
    }

    private fun symbolRows(): List<List<CliKeyboardKey>> {
        fun chars(vararg values: String): List<CliKeyboardKey> = values.map { value ->
            CliKeyboardKey(value, CliKeyboardAction.Character(value))
        }
        return listOf(
            chars("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
            chars("@", "#", "\$", "%", "^", "&", "*", "(", ")"),
            chars("`", "~", "\\", "|", "=", "+", "[", "]", "{", "}") +
                CliKeyboardKey("⌫", CliKeyboardAction.Backspace, 1.3f, "删除"),
            listOf(
                CliKeyboardKey("ABC", CliKeyboardAction.SwitchPage, 1.2f, "字母键盘"),
            ) + chars("'", "\"", ":", ";") + listOf(
                CliKeyboardKey("空格", CliKeyboardAction.Space, 2.2f),
            ) + chars("<", ">") + CliKeyboardKey(
                "↵",
                CliKeyboardAction.Enter,
                1.3f,
                "送入或执行",
            ),
        )
    }
}
