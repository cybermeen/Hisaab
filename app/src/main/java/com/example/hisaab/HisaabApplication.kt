package com.example.hisaab

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import com.example.hisaab.data.capture.CaptureEngine
import com.example.hisaab.data.capture.CaptureMonitor
import com.example.hisaab.data.capture.CaptureProcessor
import com.example.hisaab.data.capture.OwnAccounts
import com.example.hisaab.data.capture.SmartParser
import com.example.hisaab.data.capture.llm.GroqParser
import com.example.hisaab.data.voice.GroqVoiceParser
import com.example.hisaab.data.voice.VoiceDraft
import com.example.hisaab.data.voice.VoiceParser
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import com.example.hisaab.data.db.HisaabDatabase
import com.example.hisaab.data.repo.TransactionRepository
import com.example.hisaab.data.settings.AppSettings
import com.example.hisaab.ui.RulePromptController
import com.example.hisaab.ui.UndoController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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
    val rulePrompts: RulePromptController by lazy { RulePromptController(applicationScope, repository, undo) }

    val categorizer by lazy { RuleBasedCategorizer(repository::findRuleCategory) }
    /** Settings > Your name, as a list of spellings. */
    private val ownerNames: () -> List<String> = { OwnAccounts.parse(settings.ownerNames.value) }

    /** Whether this build can offer the AI reader at all: it needs a Groq key in local.properties (groq.apiKey). */
    val aiReaderAvailable: Boolean get() = BuildConfig.GROQ_API_KEY.isNotBlank()

    /** Reads alerts with an LLM, only while the user has the AI reader switched on. */
    private val smartParser: SmartParser? by lazy {
        if (!aiReaderAvailable) return@lazy null
        val groq = GroqParser(BuildConfig.GROQ_API_KEY, GroqParser.modelsFor(BuildConfig.GROQ_MODEL), ownerNames)
        SmartParser { text, source -> if (settings.aiReader.value) groq.parse(text, source) else null }
    }
    private val voiceReader: GroqVoiceParser? by lazy {
        if (!aiReaderAvailable) null else GroqVoiceParser(BuildConfig.GROQ_API_KEY, GroqParser.modelsFor(BuildConfig.GROQ_MODEL), ownerNames)
    }

    /** The expenses in a spoken or typed sentence: corrected by Groq while AI help is on, otherwise (or if that fails) read on the phone. */
    suspend fun readExpenses(text: String): List<VoiceDraft> =
        (if (settings.aiReader.value) voiceReader?.parse(text) else null) ?: VoiceParser.parse(text)

    private val captureProcessor by lazy {
        CaptureProcessor(database, repository, categorizer, isCapturePaused = { settings.capturePaused.value }, smartParser = smartParser, ownerNames = ownerNames)
    }
    val captureEngine: CaptureEngine by lazy { CaptureEngine(this, database, captureProcessor, settings, applicationScope) }
    val captureMonitor: CaptureMonitor by lazy { CaptureMonitor(this, database, settings) }

    override fun onCreate() {
        super.onCreate()
        QuickAddWidget.watch(this)
    }

    /** The phone switching between light and dark redraws the widget. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applicationScope.launch { QuickAddWidget.refresh(this@HisaabApplication) }
    }
}
