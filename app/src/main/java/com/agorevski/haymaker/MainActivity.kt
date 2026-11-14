package com.agorevski.haymaker

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.agorevski.haymaker.data.CameraResolution
import com.agorevski.haymaker.data.ModelQuality
import com.agorevski.haymaker.tracking.TrackingHub
import com.agorevski.haymaker.ui.nav.Navigator
import com.agorevski.haymaker.ui.nav.Screen
import com.agorevski.haymaker.ui.nav.ScreenHost
import com.agorevski.haymaker.ui.theme.HaymakerTheme

/**
 * Single activity. Handles orientation/size changes itself (see manifest configChanges), so the
 * camera pipeline and navigation state survive rotation without a restart.
 *
 * QA: `adb shell am start -n com.agorevski.haymaker/.MainActivity --es screen diagnostics`
 * jumps directly to a [Screen] route (see Screen.all). Optional QA extras: model, delegate, res.
 */
class MainActivity : ComponentActivity() {
    private val navigator: Navigator by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleDebugIntent(intent)
        setContent {
            HaymakerTheme {
                ScreenHost(navigator, onExit = { finish() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // screens read QA extras (e.g. fight --ez demo true) from the latest intent
        handleDebugIntent(intent)
    }

    private fun handleDebugIntent(intent: Intent?) {
        val target = Screen.fromRoute(intent?.getStringExtra("screen")) ?: return
        if (app.profiles.activeProfile() == null && target.usesCamera) app.profiles.create("PLAYER 1").also { app.onActiveProfileChanged() }
        // QA overrides: --es model full|lite  --es delegate gpu|cpu  --es res low|medium|high
        intent?.getStringExtra("model")?.let { m ->
            ModelQuality.entries.firstOrNull { it.name.equals(m, true) }?.let { q -> app.settings.update { it.copy(modelQuality = q) } }
        }
        intent?.getStringExtra("delegate")?.let { d -> app.settings.update { it.copy(useGpu = d.equals("gpu", true)) } }
        intent?.getStringExtra("res")?.let { r ->
            CameraResolution.entries.firstOrNull { it.name.equals(r, true) }?.let { c -> app.settings.update { it.copy(cameraResolution = c) } }
        }
        Log.i(TAG, "Debug intent -> ${target.route} settings=${app.settings.settings.value}")
        navigator.reset(Screen.MainMenu, target)
    }

    override fun onStart() {
        super.onStart()
        app.audio.start()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        TrackingHub.updateRotation()
    }

    override fun onStop() {
        app.audio.stop()
        app.profiles.flush()
        super.onStop()
    }
}
