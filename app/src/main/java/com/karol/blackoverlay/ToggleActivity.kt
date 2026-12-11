package com.karol.blackoverlay

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/**
 * Headless quick toggle (no UI), e.g. for `adb shell am start -n com.karol.blackoverlay/.ToggleActivity`.
 * The main menu is [MainActivity].
 */
class ToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!OverlayControl.toggle(this)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        finish()
    }
}
