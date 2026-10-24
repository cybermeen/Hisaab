package com.example.hisaab

import android.app.Application
import android.content.pm.ApplicationInfo
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.seed.DemoData
import com.example.hisaab.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HisaabApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Opened on first use. Creating it generates the encryption key, so keep it off the main thread. */
    val database: HisaabDatabase by lazy { HisaabDatabase.createEncrypted(this) }

    val settings: AppSettings by lazy { AppSettings(this) }

    val isDebugBuild: Boolean
        get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    override fun onCreate() {
        super.onCreate()
        if (isDebugBuild) {
            applicationScope.launch { DemoData.seedIfEmpty(database) }
        }
    }
}
