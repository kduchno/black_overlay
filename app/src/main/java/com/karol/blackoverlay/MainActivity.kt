package com.karol.blackoverlay

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.*
import android.widget.LinearLayout.VERTICAL

class MainActivity : Activity() {
    private lateinit var btSwitch: Switch
    private lateinit var info: TextView
    private lateinit var toggle: Button
    private val handler = Handler(Looper.getMainLooper())
    private val refreshInfo = object : Runnable {
        override fun run() {
            info.text = batteryInfo()
            handler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val d = resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()
        fun rounded(color: Int, dp: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp * d }
        fun text(s: String, size: Float, color: Int) =
            TextView(this).apply { text = s; textSize = size; setTextColor(color) }

        val card = LinearLayout(this).apply {
            orientation = VERTICAL
            background = rounded(0xFF161616.toInt(), 20)
            setPadding(px(20), px(8), px(20), px(8))
        }
        listOf("Clock", "Bluetooth battery", "Phone battery", "Charging time left", "Voltage", "Current").forEachIndexed { i, name ->
            val bit = 1 shl i
            val sw = Switch(this).apply {
                text = name; textSize = 16f; setTextColor(Color.WHITE)
                isChecked = prefs.getInt(KEY, DEFAULT) and bit != 0
                setOnCheckedChangeListener { _, on ->
                    val m = prefs.getInt(KEY, DEFAULT)
                    prefs.edit().putInt(KEY, if (on) m or bit else m and bit.inv()).apply()
                    if (on && i == 1) askBluetooth()
                }
            }
            if (i == 1) btSwitch = sw
            card.addView(sw, LinearLayout.LayoutParams(MATCH_PARENT, px(56)))
        }

        info = text("", 14f, 0xFFBDBDBD.toInt()).apply {
            background = rounded(0xFF161616.toInt(), 20)
            setPadding(px(20), px(16), px(20), px(16))
            setLineSpacing(0f, 1.3f)
        }

        toggle = Button(this).apply {
            isAllCaps = false; textSize = 16f; setTextColor(Color.BLACK)
            background = rounded(0xFFE6E6E6.toInt(), 28)
            setOnClickListener { toggle() }
        }

        window.setBackgroundDrawableResource(android.R.color.black)
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(ScrollView(context).apply { isFillViewport = true; addView(LinearLayout(context).apply {
                orientation = VERTICAL
                setPadding(px(24), px(24), px(24), px(24))
                addView(text("Blackout", 28f, Color.WHITE))
                addView(text("Pick what to show on the black screen.", 14f, 0xFF9E9E9E.toInt()).apply {
                    setPadding(0, px(4), 0, px(24))
                })
                addView(card)
                addView(text("Battery now", 14f, 0xFF9E9E9E.toInt()).apply { setPadding(px(4), px(20), 0, px(8)) })
                addView(info)
                addView(View(context), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
                addView(toggle, LinearLayout.LayoutParams(MATCH_PARENT, px(56)))
                addView(text("Switch to your app or game and tap the 🌙 button to go black. Tap the black screen for \u2212 / + and Unlock; hold the button to open this screen.", 12f, 0xFF9E9E9E.toInt()).apply {
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, px(12), 0, 0)
                })
                addView(text("About", 14f, 0xFF9E9E9E.toInt()).apply {
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, px(12), 0, px(4))
                    setOnClickListener { about() }
                })
            }) })
        })

        if (btSwitch.isChecked) askBluetooth()
    }

    override fun onResume() {
        super.onResume()
        updateButton()
        refreshInfo.run()
    }

    override fun onPause() {
        handler.removeCallbacks(refreshInfo)
        super.onPause()
    }

    private fun batteryInfo() = """Charging: ${if (getSystemService(BatteryManager::class.java).isCharging) "yes" else "no"}
Time to full: ${chargeTimeLeft() ?: "\u2013"}
Voltage: ${voltage() ?: "\u2013"}
Current: ${current() ?: "\u2013"}"""

    private fun about() {
        AlertDialog.Builder(this)
            .setTitle("About Blackout")
            .setMessage(
                "Blackout turns your phone into a dark bedside display: a black screen showing only " +
                    "what you choose \u2014 the clock, your Bluetooth headphones' battery and your phone's battery.\n\n" +
                    "On an AMOLED screen black pixels emit no light, so it uses very little power, and the " +
                    "text drifts a little every couple of minutes to prevent burn-in.\n\n" +
                    "It runs as an accessibility overlay that never reads your screen, and the app has no " +
                    "internet access. Tap the floating moon button in any app to go black. Tap the black " +
                    "screen to show \u2212 / + (lighter / darker, never brighter than half) and an Unlock " +
                    "button, and hold the moon button to open this screen, where Stop closes it.\n\n" +
                    "Coded together with Claude, an AI assistant made by Anthropic."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun askBluetooth() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 0)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (results.firstOrNull() != PackageManager.PERMISSION_GRANTED) btSwitch.isChecked = false
    }

    private val me by lazy { ComponentName(this, BlackAccessibilityService::class.java) }

    private fun enabledServices() =
        (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').filter { it.isNotEmpty() }

    private fun isRunning() = enabledServices().any { ComponentName.unflattenFromString(it) == me }

    private fun updateButton() {
        toggle.text = if (isRunning()) "Stop" else "Start"
    }

    /** Starts (shows the floating button) or stops the accessibility service; needs WRITE_SECURE_SETTINGS, granted once via adb. */
    private fun toggle() {
        val start = !isRunning()
        try {
            val others = enabledServices().filter { ComponentName.unflattenFromString(it) != me }
            Settings.Secure.putString(
                contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                (if (start) others + me.flattenToString() else others).joinToString(":")
            )
            if (start) {
                Settings.Secure.putInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                finish()
            } else {
                updateButton()
            }
        } catch (_: SecurityException) {
            Toast.makeText(this, "Enable or disable \"Blackout\" in Accessibility settings", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
}
