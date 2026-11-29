package io.github.yashvanth1114.volumebooster

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import io.github.yashvanth1114.volumebooster.ui.BoosterScreen
import io.github.yashvanth1114.volumebooster.ui.VolumeBoosterTheme

class MainActivity : ComponentActivity() {

    // The booster works without notification permission; it only hides the status notification.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        SettingsRepository.init(this)
        setContent {
            VolumeBoosterTheme {
                BoosterScreen(onToggle = ::setBoosterEnabled)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Restore the booster if it was on but the service got killed (e.g. after an update).
        if (SettingsRepository.settings.value.enabled && !BoosterService.status.value.running) {
            BoosterService.start(this)
        }
    }

    private fun setBoosterEnabled(enabled: Boolean) {
        if (enabled) {
            maybeRequestNotificationPermission()
            SettingsRepository.update { it.copy(enabled = true) }
            BoosterService.start(this)
        } else {
            // The service watches this flag and stops itself.
            SettingsRepository.update { it.copy(enabled = false) }
        }
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
