package com.arounre.controlay.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Safely unwrap the context to find the closest Activity.
 */
private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/**
 * A side-effect Composable to manage system UI attributes like screen brightness,
 * screen orientation, and the KEEP_SCREEN_ON flag, based on the `isDimModeActive` state.
 */
@Composable
fun SystemUiEffect(isDimModeActive: Boolean) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()

    var originalBrightness by remember { mutableFloatStateOf(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    var originalOrientation by remember { mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) }

    DisposableEffect(isDimModeActive, isDarkTheme) {
        val activity = context.findActivity() ?: return@DisposableEffect onDispose {}
        val window = activity.window

        val layoutParams = window.attributes
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)

        insetsController.isAppearanceLightStatusBars = !isDimModeActive && !isDarkTheme
        insetsController.isAppearanceLightNavigationBars = !isDimModeActive && !isDarkTheme

        if (isDimModeActive) {
            if (originalBrightness == WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                originalBrightness = layoutParams.screenBrightness
            }
            if (originalOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                originalOrientation = activity.requestedOrientation
            }

            // Set to minimum brightness and keep screen on
            layoutParams.screenBrightness = 0.0f
            window.attributes = layoutParams
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            // Hide system bars for immersive mode
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

            // Lock orientation to the current orientation
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED

        } else {
            // Restore window properties
            layoutParams.screenBrightness = originalBrightness
            window.attributes = layoutParams
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            // Show system bars
            insetsController.show(WindowInsetsCompat.Type.systemBars())

            // Restore original orientation
            activity.requestedOrientation = originalOrientation
        }

        onDispose {
            layoutParams.screenBrightness = originalBrightness
            window.attributes = layoutParams
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = originalOrientation
        }
    }
}