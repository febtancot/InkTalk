package com.inktalk.ime.settings

import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView
import com.inktalk.ime.R

/** Offline viewer for every license text shipped with the native Rime binary. */
class ThirdPartyLicensesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.third_party_licenses_title)
        val content = TextView(this).apply {
            setTextColor(getColor(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setTextIsSelectable(true)
            text = getString(R.string.third_party_licenses_loading)
        }
        setContentView(
            ScrollView(this).apply {
                setBackgroundColor(getColor(R.color.panel_bg))
                addView(content)
            },
        )

        Thread({
            val result = runCatching {
                assets.open(LICENSE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                content.text = result.getOrElse {
                    getString(R.string.third_party_licenses_load_failed)
                }
            }
        }, "InkTalkLicenseReader").start()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val LICENSE_ASSET = "third_party_licenses/THIRD_PARTY_LICENSES.txt"
    }
}
