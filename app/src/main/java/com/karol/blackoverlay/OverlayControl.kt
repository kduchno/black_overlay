package com.karol.blackoverlay

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** Enables/disables the accessibility service that draws the overlay. */
object OverlayControl {
    private fun component(context: Context) =
        ComponentName(context, BlackAccessibilityService::class.java)

    fun isEnabled(context: Context): Boolean {
        val c = component(context)
        val current = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        return current.split(':').any { it == c.flattenToString() || it == c.flattenToShortString() }
    }

    /** Returns false if WRITE_SECURE_SETTINGS has not been granted. */
    fun setEnabled(context: Context, enable: Boolean): Boolean {
        val c = component(context)
        return try {
            val current = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            val others = current.split(':')
                .filter { it.isNotBlank() && it != c.flattenToString() && it != c.flattenToShortString() }
            val updated = if (enable) others + c.flattenToString() else others
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                updated.joinToString(":")
            )
            if (enable) {
                Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun toggle(context: Context): Boolean = setEnabled(context, !isEnabled(context))
}
