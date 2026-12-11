package com.karol.blackoverlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.*
import kotlin.random.Random

class BlackAccessibilityService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var label: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var overrideBat: String? = null
    private val prefs by lazy { OverlayPrefs.get(this) }
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> updateOverlay() }

    private val batReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Accept only an integer 0..100, so other apps can't put arbitrary text on screen.
            overrideBat = intent?.getStringExtra("bat")
                ?.trim()
                ?.toIntOrNull()
                ?.takeIf { it in 0..100 }
                ?.toString()
            updateOverlay()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            updateOverlay()
            handler.postDelayed(this, 120_000L)
        }
    }

    @SuppressLint("ClickableViewAccessibility", "UnspecifiedRegisterReceiverFlag")
    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        label = TextView(this).apply {
            setTextColor(Color.parseColor("#383838"))
            textSize = 16f
            gravity = Gravity.CENTER
        }

        root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(label, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ))
        }

        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                disableSelf()
                return true
            }
        })
        root.setOnTouchListener { _, event -> detector.onTouchEvent(event); true }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }

        registerReceiver(batReceiver, IntentFilter("com.karol.blackoverlay.UPDATE_BAT"), RECEIVER_EXPORTED)
        wm.addView(root, params)
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        handler.post(tick)
    }

    private fun updateOverlay() {
        val parts = mutableListOf<String>()
        if (prefs.getBoolean(OverlayPrefs.KEY_CLOCK, OverlayPrefs.DEFAULT_CLOCK)) {
            parts += SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        }
        if (prefs.getBoolean(OverlayPrefs.KEY_BT, OverlayPrefs.DEFAULT_BT)) {
            val bat = overrideBat?.takeIf { it.isNotBlank() } ?: readConnectedBtBattery()
            parts += "🎧 $bat%"
        }
        if (prefs.getBoolean(OverlayPrefs.KEY_PHONE, OverlayPrefs.DEFAULT_PHONE)) {
            parts += "📱 ${readPhoneBattery()}%"
        }
        label.text = parts.joinToString("  |  ")
        label.translationX = Random.nextInt(-45, 46).toFloat()
        label.translationY = Random.nextInt(-45, 46).toFloat()
    }

    private fun readPhoneBattery(): String {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "--"
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) (level * 100 / scale).toString() else "--"
    }

    @SuppressLint("MissingPermission")
    private fun readConnectedBtBattery(): String {
        return try {
            val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return "--"
            val isConnected = BluetoothDevice::class.java.getMethod("isConnected")
            val getBattery = BluetoothDevice::class.java.getMethod("getBatteryLevel")
            for (dev in adapter.bondedDevices) {
                if (isConnected.invoke(dev) == true) {
                    val lvl = getBattery.invoke(dev) as Int
                    if (lvl in 0..100) return lvl.toString()
                }
            }
            "--"
        } catch (_: Exception) {
            "--"
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        runCatching { unregisterReceiver(batReceiver) }
        if (::root.isInitialized) runCatching { wm.removeView(root) }
        super.onDestroy()
    }
}