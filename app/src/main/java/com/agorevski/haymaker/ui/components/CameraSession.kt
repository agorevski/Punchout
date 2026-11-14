package com.agorevski.haymaker.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agorevski.haymaker.tracking.TrackingHub

fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * Put this in any screen that needs tracking (calibration, diagnostics, fight, training). Runs the
 * camera + pose pipeline only while the screen is shown AND the activity is resumed, keeps the
 * screen on, and stops everything on dispose. Optionally attaches a [previewView].
 */
@Composable
fun CameraSession(previewView: PreviewView? = null, enabled: Boolean = true) {
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    DisposableEffect(owner, previewView, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        view.keepScreenOn = true
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> TrackingHub.start(owner, previewView)
                Lifecycle.Event.ON_PAUSE -> TrackingHub.stop()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            TrackingHub.stop()
            view.keepScreenOn = false
        }
    }
}
