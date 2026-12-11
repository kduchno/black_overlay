package com.karol.blackoverlay

import android.content.Context
import android.content.SharedPreferences

object OverlayPrefs {
    const val KEY_CLOCK = "show_clock"
    const val KEY_BT = "show_bt_battery"
    const val KEY_PHONE = "show_phone_battery"

    const val DEFAULT_CLOCK = true
    const val DEFAULT_BT = true
    const val DEFAULT_PHONE = false

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences("overlay_prefs", Context.MODE_PRIVATE)
}
