package com.example.hisaab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.ui.components.LocalShowPaisa
import com.example.hisaab.ui.navigation.HisaabApp
import com.example.hisaab.ui.theme.HisaabTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HisaabApplication
        setContent {
            val showPaisa by app.settings.showPaisa.collectAsStateWithLifecycle()
            HisaabTheme {
                CompositionLocalProvider(LocalShowPaisa provides showPaisa) {
                    HisaabApp()
                }
            }
        }
    }
}
