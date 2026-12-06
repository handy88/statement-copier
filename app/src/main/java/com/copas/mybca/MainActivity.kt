package com.copas.mybca

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Setup: turn the service on and name the app whose statement we copy. */
class MainActivity : Activity() {

    companion object {
        const val PREFS = "settings"
        const val KEY_TARGET = "target_package"
        const val DEFAULT_TARGET = "com.bca.mybca.omni.android"

        fun targetPackage(context: Context): String =
            context.getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_TARGET, DEFAULT_TARGET)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: DEFAULT_TARGET
    }

    private lateinit var status: TextView
    private lateinit var field: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dp = { value: Int -> (value * resources.displayMetrics.density).toInt() }

        status = TextView(this).apply {
            textSize = 16f
            setPadding(0, 0, 0, dp(16))
        }

        field = EditText(this).apply {
            setText(targetPackage(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT
            hint = "target app package"
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(32), dp(24), dp(24))
            addView(TextView(this@MainActivity).apply {
                text = "Statement Copier"
                textSize = 22f
            })
            addView(status)
            addView(Button(this@MainActivity).apply {
                text = "1. Enable accessibility service"
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            })
            addView(TextView(this@MainActivity).apply {
                text = "If the toggle is greyed out: App info → ⋮ → Allow restricted settings."
                textSize = 12f
                setTextColor(Color.GRAY)
                setPadding(0, dp(4), 0, dp(20))
            })
            addView(TextView(this@MainActivity).apply {
                text = "Target app"
                textSize = 14f
            })
            addView(field)
            addView(Button(this@MainActivity).apply {
                text = "2. Save target app"
                setOnClickListener { save() }
            })
            addView(TextView(this@MainActivity).apply {
                text = "Tap the floating Copy button to copy what is on screen. " +
                    "Long-press it to scroll the statement and copy all of it."
                textSize = 12f
                setTextColor(Color.GRAY)
                setPadding(0, dp(20), 0, 0)
            })
        }

        setContentView(
            layout,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    override fun onResume() {
        super.onResume()
        status.text = if (isServiceEnabled()) {
            "Service: enabled. The Copy button appears over ${targetPackage(this)}."
        } else {
            "Service: disabled — press the button above."
        }
        status.setTextColor(if (isServiceEnabled()) Color.parseColor("#1A7F37") else Color.parseColor("#B42318"))
    }

    private fun save() {
        val value = field.text.toString().trim()
        if (value.isEmpty()) {
            Toast.makeText(this, "Package name is empty", Toast.LENGTH_SHORT).show()
            return
        }
        if (value == targetPackage(this)) {
            Toast.makeText(this, "Unchanged", Toast.LENGTH_SHORT).show()
            return
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_TARGET, value).apply()
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        onResume()
    }

    private fun isServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val flat = ComponentName(this, StatementCopyService::class.java).flattenToString()
        val short = StatementCopyService::class.java.simpleName
        return enabled.split(':').any { it.equals(flat, true) || it.endsWith(short, true) }
    }
}
