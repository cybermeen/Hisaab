package com.example.hisaab

import android.app.Application
import android.content.pm.ApplicationInfo
import com.example.hisaab.data.capture.CaptureEngine
import com.example.hisaab.data.capture.CaptureMonitor
import com.example.hisaab.data.capture.CaptureProcessor
import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.capture.llm.GroqParser
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.repo.TransactionRepository
import com.example.hisaab.data.settings.AppSettings
import com.example.hisaab.ui.UndoController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the app's long-lived pieces. Everything is created on first use. */
class HisaabApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val isDebugBuild: Boolean
        get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** Opened on first use. Creating it generates the encryption key, so keep it off the main thread. */
    val database: HisaabDatabase by lazy { HisaabDatabase.createEncrypted(this, allowDestructiveMigration = isDebugBuild) }

    val settings: AppSettings by lazy { AppSettings(this) }
    val repository: TransactionRepository by lazy { TransactionRepository(database) }
    val undo: UndoController by lazy { UndoController(applicationScope, repository) }

    val categorizer by lazy { RuleBasedCategorizer(repository::findRuleCategory) }
    /** Settings > Your name, as a list of spellings. */
    private val ownerNames: () -> List<String> = { OwnAccounts.parse(settings.ownerNames.value) }

    /** Reads alerts with an LLM when a Groq key is set in local.properties (groq.apiKey); otherwise null. */
    private val smartParser by lazy {
        BuildConfig.GROQ_API_KEY.takeIf { it.isNotBlank() }?.let { GroqParser(it, GroqParser.modelsFor(BuildConfig.GROQ_MODEL), ownerNames) }
    }
    private val captureProcessor by lazy {
        CaptureProcessor(database, repository, categorizer, isCapturePaused = { settings.capturePaused.value }, smartParser = smartParser, ownerNames = ownerNames)
    }
    val captureEngine: CaptureEngine by lazy { CaptureEngine(this, database, captureProcessor, settings, applicationScope) }
    val captureMonitor: CaptureMonitor by lazy { CaptureMonitor(this, database, settings) }
}
