package com.inktalk.ime.settings

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.inktalk.ime.R
import com.inktalk.ime.asr.HotwordCatalog
import com.inktalk.ime.cli.AgentCli
import com.inktalk.ime.cli.AgentCliCatalog

/** 独立管理 CLI 自定义热词，以及内置 Linux/Shell 与 Agent 词包。 */
@SuppressLint("UseSwitchCompatOrMaterialCode")
class CliHotwordSettingsActivity : Activity() {
    private lateinit var editor: EditText
    private lateinit var countView: TextView
    private lateinit var builtInView: TextView
    private lateinit var itnSwitch: Switch

    private val agentSwitchIds = linkedMapOf(
        AgentCli.CODEX to R.id.switchCliCodex,
        AgentCli.CLAUDE_CODE to R.id.switchCliClaude,
        AgentCli.GITHUB_COPILOT to R.id.switchCliCopilot,
        AgentCli.CURSOR to R.id.switchCliCursor,
        AgentCli.GROK_BUILD to R.id.switchCliGrok,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cli_hotword_settings)

        editor = findViewById(R.id.editCliHotwordList)
        countView = findViewById(R.id.textCliHotwordCount)
        builtInView = findViewById(R.id.textCliBuiltInHotwords)
        itnSwitch = findViewById(R.id.switchCliItn)

        findViewById<View>(R.id.btnCliHotwordsBack).setSystemHapticClick { finish() }
        findViewById<View>(R.id.btnClearCliHotwords).setSystemHapticClick {
            editor.setText("")
        }
        findViewById<View>(R.id.btnSaveCliHotwords).setSystemHapticClick { saveAndFinish() }

        editor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateCount(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        val enabled = Prefs.enabledCliAgents(this)
        agentSwitchIds.forEach { (agent, id) ->
            findViewById<Switch>(id).isChecked = agent in enabled
        }
        itnSwitch.isChecked = Prefs.getBool(this, Prefs.KEY_CLI_ENABLE_ITN, true)
        editor.setText(
            savedInstanceState?.getString(STATE_EDITOR_DRAFT)
                ?: HotwordCatalog.toEditorText(Prefs.cliCustomHotwords(this)),
        )
        editor.setSelection(
            savedInstanceState?.getInt(STATE_EDITOR_SELECTION, editor.text.length)
                ?.coerceIn(0, editor.text.length) ?: editor.text.length,
        )
        val commonShellSection = buildString {
            append(getString(R.string.cli_hotwords_linux_commands))
            append('\n')
            append(
                (
                    AgentCliCatalog.linuxCommandRecognitionPhrases +
                        AgentCliCatalog.spokenShellSyntaxRecognitionPhrases
                    ).joinToString(" · "),
            )
        }
        val agentSections = AgentCli.selectable.joinToString("\n\n") { agent ->
            val words = AgentCliCatalog.pack(agent)?.recognitionPhrases.orEmpty()
            "${agent.displayName}\n${words.joinToString(" · ")}"
        }
        builtInView.text = getString(
            R.string.cli_hotwords_builtin_sections,
            commonShellSection,
            agentSections,
        )
        updateCount(editor.text.toString())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::editor.isInitialized) {
            outState.putString(STATE_EDITOR_DRAFT, editor.text.toString())
            outState.putInt(STATE_EDITOR_SELECTION, editor.selectionStart.coerceAtLeast(0))
        }
        super.onSaveInstanceState(outState)
    }

    private fun saveAndFinish() {
        val enabled = agentSwitchIds.mapNotNullTo(linkedSetOf()) { (agent, id) ->
            agent.takeIf { findViewById<Switch>(id).isChecked }
        }
        Prefs.putEnabledCliAgents(this, enabled)
        val count = Prefs.putCliCustomHotwords(this, editor.text.toString())
        Prefs.putBool(this, Prefs.KEY_CLI_ENABLE_ITN, itnSwitch.isChecked)
        setResult(RESULT_OK)
        Toast.makeText(
            this,
            getString(R.string.cli_hotwords_saved_count, count, enabled.size),
            Toast.LENGTH_SHORT,
        ).show()
        finish()
    }

    private fun updateCount(raw: String) {
        countView.text = getString(
            R.string.cli_hotwords_count,
            HotwordCatalog.parse(raw).size,
        )
    }

    private fun View.setSystemHapticClick(action: () -> Unit) {
        setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            action()
        }
    }

    companion object {
        private const val STATE_EDITOR_DRAFT = "cli_editor_draft"
        private const val STATE_EDITOR_SELECTION = "cli_editor_selection"
    }
}
