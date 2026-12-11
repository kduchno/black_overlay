package com.karol.blackoverlay

import android.annotation.SuppressLint
import android.app.*
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.widget.FrameLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.*
import kotlin.random.Random

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var label: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var overrideBat: String? = null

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
            handler.postDelayed(this, 120_000L) // 2-minute refresh + burn-in shift
        }
    }

    @SuppressLint("ClickableViewAccessibility", "UnspecifiedRegisterReceiverFlag")
    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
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
                stopSelf()
                return true
            }
        })
        root.setOnTouchListener { _, event -> detector.onTouchEvent(event); true }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        registerReceiver(batReceiver, IntentFilter("com.karol.blackoverlay.UPDATE_BAT"), RECEIVER_EXPORTED)
        wm.addView(root, params)
        handler.post(tick)
    }

    private fun updateOverlay() {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val bat = overrideBat?.takeIf { it.isNotBlank() } ?: readConnectedBtBattery()
        label.text = "$time  |  🎧 $bat%"
        label.translationX = Random.nextInt(-45, 46).toFloat()
        label.translationY = Random.nextInt(-45, 46).toFloat()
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

    private fun startForegroundNotification() {
        val chId = "black_overlay_ch"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(chId, "Black Overlay", NotificationManager.IMPORTANCE_MIN))
        val notif = Notification.Builder(this, chId)
            .setContentTitle("Black Overlay Active")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .build()
        startForeground(1, notif)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        unregisterReceiver(batReceiver)
        if (::root.isInitialized) wm.removeView(root)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null
}