package com.example.hisaab

import com.example.hisaab.ui.theme.BarDark
import androidx.compose.ui.graphics.toArgb
import androidx.activity.SystemBarStyle
import android.content.Intent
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
        // The bottom bar is dark teal, so the system navigation bar behind it is dark too (older phones paint a light scrim otherwise).
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(BarDark.toArgb()))
        openTarget = intent?.getStringExtra(EXTRA_OPEN)
        val app = application as HisaabApplication
        setContent {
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
    }
}
