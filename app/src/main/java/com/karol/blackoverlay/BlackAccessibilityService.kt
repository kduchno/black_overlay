package com.karol.blackoverlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager.LayoutParams.*
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

// What to show is one bitmask in SharedPreferences: 1 = clock, 2 = Bluetooth battery, 4 = phone battery.
internal const val PREFS = "p"
internal const val KEY = "m"
internal const val DEFAULT = 3

class BlackAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var bat: Int? = null // optional override: adb shell am broadcast -a com.karol.blackoverlay.UPDATE_BAT --es bat 80

    private val label by lazy {
        TextView(this).apply { setTextColor(0xFF383838.toInt()); textSize = 16f }
    }

    private val root by lazy {
        FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(label, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
            val tap = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    disableSelf()
                    return true
                }
            })
            setOnTouchListener { _, e -> tap.onTouchEvent(e); true }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            bat = intent?.getStringExtra("bat")?.trim()?.toIntOrNull()?.takeIf { it in 0..100 }
            refresh()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 120_000L) // refresh + burn-in shift
        }
    }

    override fun onServiceConnected() {
        registerReceiver(receiver, IntentFilter("com.karol.blackoverlay.UPDATE_BAT"), RECEIVER_EXPORTED)
        wm.addView(root, WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT, TYPE_ACCESSIBILITY_OVERLAY,
            FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN or FLAG_LAYOUT_NO_LIMITS or FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        })
        tick.run()
    }

    private fun refresh() {
        val m = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY, DEFAULT)
        label.text = listOfNotNull(
            if (m and 1 != 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) else null,
            if (m and 2 != 0) "🎧 ${bat ?: btBattery()}%" else null,
            if (m and 4 != 0) "📱 ${phoneBattery()}%" else null
        ).joinToString("  |  ")
        label.translationX = Random.nextInt(-45, 46).toFloat()
        label.translationY = Random.nextInt(-45, 46).toFloat()
    }

    private fun phoneBattery() =
        getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    // isConnected / getBatteryLevel are hidden APIs, hence reflection.
    @SuppressLint("MissingPermission")
    private fun btBattery(): String = try {
        val c = BluetoothDevice::class.java
        getSystemService(BluetoothManager::class.java).adapter.bondedDevices.firstNotNullOfOrNull {
            if (c.getMethod("isConnected").invoke(it) == true)
                (c.getMethod("getBatteryLevel").invoke(it) as Int).takeIf { l -> l in 0..100 }
            else null
        }?.toString() ?: "--"
    } catch (_: Exception) {
        "--"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        runCatching { unregisterReceiver(receiver); wm.removeView(root) }
        super.onDestroy()
    }
}
