package com.karol.blackoverlay

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlin.math.abs

private fun Context.batteryManager() = getSystemService(BatteryManager::class.java)

/** Time until fully charged, e.g. "45m" or "1h 05m"; null when not charging or unknown. */
fun Context.chargeTimeLeft(): String? {
    val minutes = batteryManager().computeChargeTimeRemaining() / 60_000
    return when {
        minutes <= 0 -> null
        minutes >= 60 -> "%dh %02dm".format(minutes / 60, minutes % 60)
        else -> "${minutes}m"
    }
}

/** Battery voltage, e.g. "4.12 V"; null if unavailable. */
fun Context.voltage(): String? {
    val mv = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
    return if (mv > 0) "%.2f V".format(mv / 1000.0) else null
}

/** Battery current in mA, "+" while charging and "-" while discharging; null if unsupported. */
fun Context.current(): String? {
    val raw = batteryManager().getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    if (raw == Long.MIN_VALUE) return null
    val a = abs(raw)
    // The API specifies microamps, but some phones report milliamps; values this small are mA.
    val ma = if (a < 10_000) a else a / 1000
    // Vendors disagree on the raw sign, so take it from the charging state instead.
    val sign = if (ma == 0L) "" else if (batteryManager().isCharging) "+" else "-"
    return "$sign$ma mA"
}
