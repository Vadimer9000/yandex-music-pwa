package ru.bezkupyur.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import ru.bezkupyur.app.data.ThemeMode
import ru.bezkupyur.app.ui.MusicTheme
import ru.bezkupyur.app.ui.AppScreen
import ru.bezkupyur.app.ui.PlayerViewModel

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()
    private val shakeDetector = ShakeDetector()

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification permission handled */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (savedInstanceState == null) handleIncomingIntent(intent)
        observeShakeSetting()

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (state.settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = !dark
                }
                if (Build.VERSION.SDK_INT < 35) {
                    val barColor = if (dark) android.graphics.Color.rgb(11, 11, 14)
                    else android.graphics.Color.rgb(245, 245, 247)
                    window.navigationBarColor = barColor
                }
            }
            MusicTheme(state.settings.themeMode) {
                AppScreen(state = state, vm = vm)
            }
        }
    }

    private fun observeShakeSetting() {
        val manager = getSystemService(SensorManager::class.java) ?: return
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                    !vm.state.value.settings.shakeForWave) return
                val gravity = SensorManager.GRAVITY_EARTH
                if (shakeDetector.onAcceleration(
                        event.values[0] / gravity, event.values[1] / gravity,
                        event.values[2] / gravity, event.timestamp / 1_000_000L
                    ) && vm.shakeForWave()) {
                    window.decorView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    Toast.makeText(this@MainActivity, "Обновляем Мою волну…", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.state.map { it.settings.shakeForWave }.distinctUntilChanged().collectLatest { enabled ->
                    if (enabled) {
                        try {
                            manager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
                            awaitCancellation()
                        } finally {
                            manager.unregisterListener(listener)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.dataString?.let(vm::openTrackLink)
        } else if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                vm.openSharedText(text)
            }
        }
    }
}
