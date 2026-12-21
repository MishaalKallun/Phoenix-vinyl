package com.personal.tunog.ui

import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * The app keeps the phone's status bar hidden everywhere (a swipe down from the top edge
 * shows it for a moment); the navigation bar stays. Immersion mode and full-screen video
 * hide both, then come back to this.
 */
internal fun Window.appBars() {
    val bars = WindowInsetsControllerCompat(this, decorView)
    bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    bars.hide(WindowInsetsCompat.Type.statusBars())
    bars.show(WindowInsetsCompat.Type.navigationBars())
}

/**
 * Sheets and dialogs are windows of their own, and the status bar follows whichever window
 * is in front — so each one hides it too. Call from inside the sheet's content.
 */
@Composable
internal fun HideStatusBarHere() {
    val view = LocalView.current
    DisposableEffect(view) {
        (view.parent as? DialogWindowProvider)?.window?.appBars()
        onDispose { }
    }
}
