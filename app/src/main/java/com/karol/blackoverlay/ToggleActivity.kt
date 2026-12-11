package com.karol.blackoverlay

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

class ToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val component = ComponentName(this, BlackAccessibilityService::class.java)
        val full = component.flattenToString()
        val short = component.flattenToShortString()
        try {
            val current = Settings.Secure.getString(
                contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            val all = current.split(':').filter { it.isNotBlank() }
            val others = all.filter { it != full && it != short }
            val wasEnabled = others.size != all.size

            // Real toggle: launching while the overlay is active turns it off.
            val updated = if (wasEnabled) others else others + full
            Settings.Secure.putString(
                contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                updated.joinToString(":")
            )
            if (!wasEnabled) {
                Settings.Secure.putInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }
        } catch (_: SecurityException) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        finish()
    }
}
