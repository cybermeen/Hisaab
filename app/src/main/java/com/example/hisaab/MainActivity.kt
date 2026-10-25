package com.example.hisaab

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                        HisaabApp()
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Rotation also stops the activity, so only lock when the user really left.
        if (!isChangingConfigurations) locked = true
    }
}
