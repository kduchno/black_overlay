package com.karol.blackoverlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager.LayoutParams.*
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.random.Random

// What to show is one bitmask in SharedPreferences: 1 clock, 2 Bluetooth battery, 4 phone battery,
// 8 charge time left, 16 voltage, 32 current.
internal const val PREFS = "p"
internal const val KEY = "m"
internal const val DEFAULT = 3
internal const val DIM = "dim" // how dark the overlay is in percent: 100 = black, 50 = lightest

class BlackAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val d by lazy { resources.displayMetrics.density }
    private var shown = false // is the black screen up (vs. only the floating button)?
    private var bat: Int? = null // optional override: adb shell am broadcast -a com.karol.blackoverlay.UPDATE_BAT --es bat 80

    private val label by lazy {
        TextView(this).apply {
            setTextColor(0xFF383838.toInt()); textSize = 16f; gravity = Gravity.CENTER
            setPadding((24 * d).toInt(), 0, (24 * d).toInt(), 0) // long text wraps instead of running off-screen
        }
    }

    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }

    private val percent by lazy {
        TextView(this).apply {
            setTextColor(0xFF9E9E9E.toInt()); textSize = 16f; gravity = Gravity.CENTER
            minWidth = (64 * d).toInt()
        }
    }

    // Shown on tap, fades after 3 s: [ - 100% + ] (the number = how dark; - lightens, + darkens) and Unlock.
    private val controls by lazy {
        fun pill(radiusDp: Int) = GradientDrawable().apply { setColor(0xFF1A1A1A.toInt()); cornerRadius = radiusDp * d }
        fun button(s: String, step: Int) = TextView(this).apply {
            text = s; textSize = 26f; gravity = Gravity.CENTER; setTextColor(0xFFBDBDBD.toInt())
            layoutParams = LinearLayout.LayoutParams((56 * d).toInt(), (56 * d).toInt())
            setOnClickListener { setDim(dim() + step); showControls() }
        }
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.INVISIBLE; alpha = 0f
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = pill(28)
                addView(button("\u2212", -10))
                addView(percent)
                addView(button("+", 10))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(TextView(context).apply {
                text = "Unlock"; textSize = 16f; gravity = Gravity.CENTER; setTextColor(0xFFBDBDBD.toInt())
                setPadding((32 * d).toInt(), 0, (32 * d).toInt(), 0)
                background = pill(24)
                setOnClickListener { hideOverlay() }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, (48 * d).toInt()).apply { topMargin = (12 * d).toInt() })
        }
    }

    private val hideControls = Runnable {
        controls.animate().alpha(0f).setDuration(400)
            .withEndAction { if (controls.alpha == 0f) controls.visibility = View.INVISIBLE }.start()
    }

    private fun showControls() {
        handler.removeCallbacks(hideControls)
        controls.animate().cancel()
        controls.visibility = View.VISIBLE
        controls.animate().alpha(1f).setDuration(150).start()
        handler.postDelayed(hideControls, 3000L)
    }

    private fun dim() = prefs.getInt(DIM, 100).coerceIn(50, 100)

    private fun setDim(p: Int) {
        prefs.edit().putInt(DIM, p.coerceIn(50, 100)).apply()
        applyDim()
    }

    private fun applyDim() {
        val p = dim()
        root.setBackgroundColor(Color.argb(p * 255 / 100, 0, 0, 0))
        percent.text = "$p%"
    }

    private val root by lazy {
        FrameLayout(this).apply {
            addView(label, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
            addView(controls, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = (72 * d).toInt() })
            val tap = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent) = true
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    showControls()
                    return true
                }
            })
            setOnTouchListener { _, e -> tap.onTouchEvent(e); true }
        }
    }

    // Small floating button: tap = go black, drag = move, long-press = open the app (Stop is there).
    private val triggerParams by lazy {
        val size = (48 * d).toInt()
        WindowManager.LayoutParams(
            size, size, TYPE_ACCESSIBILITY_OVERLAY, FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Last dragged position if there is one (clamped to the current screen), else right edge, mid-height.
            val m = resources.displayMetrics
            x = prefs.getInt("tx", m.widthPixels - size - (8 * d).toInt()).coerceIn(0, m.widthPixels - size)
            y = prefs.getInt("ty", m.heightPixels / 2).coerceIn(0, m.heightPixels - size)
        }
    }

    private val trigger by lazy {
        TextView(this).apply {
            text = "🌙"; textSize = 20f; gravity = Gravity.CENTER; alpha = 0.7f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC000000.toInt())
                setStroke(d.toInt().coerceAtLeast(1), 0xFF555555.toInt())
            }
            val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent) = true
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    showOverlay()
                    return true
                }
                override fun onLongPress(e: MotionEvent) {
                    startActivity(Intent(this@BlackAccessibilityService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }) // taps and long-press only; dragging is done below

            // Drag from raw screen coordinates: the window moves under the finger, so
            // view-relative deltas (GestureDetector.onScroll) feed back and make it jitter.
            val slop = ViewConfiguration.get(context).scaledTouchSlop
            var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragging = false
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY
                        startX = triggerParams.x; startY = triggerParams.y
                        dragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (dragging || hypot(dx, dy) > slop) {
                            dragging = true
                            val m = resources.displayMetrics
                            triggerParams.x = (startX + dx).toInt().coerceIn(0, m.widthPixels - triggerParams.width)
                            triggerParams.y = (startY + dy).toInt().coerceIn(0, m.heightPixels - triggerParams.height)
                            wm.updateViewLayout(v, triggerParams)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                        prefs.edit().putInt("tx", triggerParams.x).putInt("ty", triggerParams.y).apply()
                    }
                }
                gestures.onTouchEvent(e)
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            bat = intent?.getStringExtra("bat")?.trim()?.toIntOrNull()?.takeIf { it in 0..100 }
            refresh()
        }
    }

    // Power button / screen off: drop the black screen (the floating button stays).
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = hideOverlay()
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 120_000L) // refresh + burn-in shift
        }
    }

    override fun onServiceConnected() {
        registerReceiver(receiver, IntentFilter("com.karol.blackoverlay.UPDATE_BAT"), RECEIVER_EXPORTED)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED)
        wm.addView(trigger, triggerParams)
    }

    private fun showOverlay() {
        if (shown) return
        shown = true
        applyDim()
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

    private fun hideOverlay() {
        if (!shown) return
        shown = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(hideControls)
        controls.animate().cancel()
        controls.alpha = 0f
        controls.visibility = View.INVISIBLE
        wm.removeView(root)
    }

    private fun refresh() {
        val m = prefs.getInt(KEY, DEFAULT)
        label.text = listOfNotNull(
            if (m and 1 != 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) else null,
            if (m and 2 != 0) "🎧 ${bat ?: btBattery()}%" else null,
            if (m and 4 != 0) "📱 ${phoneBattery()}%" else null,
            if (m and 8 != 0) chargeTimeLeft()?.let { "⚡ $it" } else null,
            if (m and 16 != 0) voltage() else null,
            if (m and 32 != 0) current() else null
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
        runCatching { unregisterReceiver(receiver) }
        runCatching { unregisterReceiver(screenOff) }
        runCatching { wm.removeView(root) }
        runCatching { wm.removeView(trigger) }
        super.onDestroy()
    }
}
