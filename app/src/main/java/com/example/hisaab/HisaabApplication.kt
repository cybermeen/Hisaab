package com.example.hisaab

import android.app.Application
import android.content.pm.ApplicationInfo
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.seed.DemoData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HisaabApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Opened on first use. Creating it generates the encryption key, so it is kept off the main thread. */
    val database: HisaabDatabase by lazy { HisaabDatabase.createEncrypted(this) }

    override fun onCreate() {
        super.onCreate()
        val isDebugBuild = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (isDebugBuild) {
            applicationScope.launch { DemoData.seedIfEmpty(database) }
        }
    }
}
