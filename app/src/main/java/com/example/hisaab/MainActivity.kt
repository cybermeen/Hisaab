package com.example.hisaab

import androidx.compose.foundation.isSystemInDarkTheme
import com.example.hisaab.ui.theme.Appearance
import android.content.res.Configuration
import android.graphics.Color
import com.example.hisaab.ui.theme.ScreenBackground
import androidx.compose.ui.graphics.toArgb
import androidx.activity.SystemBarStyle
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.ui.components.LocalShowPaisa
import com.example.hisaab.ui.lock.LockScreen
import com.example.hisaab.ui.lock.canLock
import com.example.hisaab.ui.navigation.HisaabApp
import com.example.hisaab.ui.theme.HisaabTheme

class MainActivity : FragmentActivity() {
    /** True from the moment the app leaves the screen until the user passes the lock again. */
    private var locked by mutableStateOf(true)

    /** Set when the home-screen widget opened the app; the app navigates there once and clears it. */
    private var openTarget by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as HisaabApplication
        // Set before anything is drawn, so a dark app never flashes light first.
        val phoneIsDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        applyLook(app.settings.look.value.isDark(phoneIsDark))
        openTarget = intent?.getStringExtra(EXTRA_OPEN)
        setContent {
            val look by app.settings.look.collectAsStateWithLifecycle()
            val dark = look.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) { applyLook(dark) }
            val showPaisa by app.settings.showPaisa.collectAsStateWithLifecycle()
            val lockEnabled by app.settings.appLockEnabled.collectAsStateWithLifecycle()
            // Turning the lock on while using the app must not lock the user out of the screen they are on.
            LaunchedEffect(lockEnabled) { if (!lockEnabled || !locked) locked = false }
            HisaabTheme {
                CompositionLocalProvider(LocalShowPaisa provides showPaisa) {
                    if (lockEnabled && locked && canLock(this@MainActivity)) {
                        LockScreen(this@MainActivity, onUnlocked = { locked = false })
                    } else {
                        HisaabApp(openTarget = openTarget, onOpenHandled = { openTarget = null })
                    }
                }
            }
        }
    }

    /** Colours the app and the phone's bars around it. */
    private fun applyLook(dark: Boolean) {
        Appearance.dark = dark
        // Replaces the start screen picture, so it never shows through behind the app.
        window.setBackgroundDrawable(ColorDrawable(ScreenBackground.toArgb()))
        // Phones too old for dark navigation icons get a dark strip under the light app.
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = if (dark) SystemBarStyle.dark(ScreenBackground.toArgb()) else SystemBarStyle.light(ScreenBackground.toArgb(), Color.BLACK),
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTarget = intent.getStringExtra(EXTRA_OPEN)
    }

    override fun onStop() {
        super.onStop()
        // Rotation also stops the activity, so only lock when the user really left.
        if (!isChangingConfigurations) locked = true
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_ENTRY = "entry"
        const val OPEN_VOICE = "voice"
        const val OPEN_ADD = "add"
    }
}
