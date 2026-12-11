package com.karol.blackoverlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { OverlayPrefs.get(this) }
    private lateinit var btSwitch: MaterialSwitch
    private lateinit var toggleButton: MaterialButton

    private val btPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            btSwitch.isChecked = false // listener persists the change
            Toast.makeText(this, R.string.bt_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bind(findViewById(R.id.switch_clock), OverlayPrefs.KEY_CLOCK, OverlayPrefs.DEFAULT_CLOCK)
        btSwitch = findViewById(R.id.switch_bt)
        bind(btSwitch, OverlayPrefs.KEY_BT, OverlayPrefs.DEFAULT_BT) { checked ->
            if (checked) ensureBtPermission()
        }
        bind(findViewById(R.id.switch_phone), OverlayPrefs.KEY_PHONE, OverlayPrefs.DEFAULT_PHONE)

        toggleButton = findViewById(R.id.button_toggle)
        toggleButton.setOnClickListener {
            if (OverlayControl.toggle(this)) {
                if (OverlayControl.isEnabled(this)) finish() else updateButton()
            } else {
                // WRITE_SECURE_SETTINGS not granted: let the user enable it manually.
                Toast.makeText(this, R.string.enable_manually, Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        if (btSwitch.isChecked) ensureBtPermission()
    }

    override fun onResume() {
        super.onResume()
        updateButton()
    }

    private fun updateButton() {
        toggleButton.setText(
            if (OverlayControl.isEnabled(this)) R.string.stop_overlay else R.string.start_overlay
        )
    }

    private fun bind(sw: MaterialSwitch, key: String, default: Boolean, onChange: ((Boolean) -> Unit)? = null) {
        sw.isChecked = prefs.getBoolean(key, default)
        sw.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(key, checked).apply()
            onChange?.invoke(checked)
        }
    }

    private fun ensureBtPermission() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
}
