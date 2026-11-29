package com.example.hisaab.ui.screens.reads

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.data.capture.CaptureStatusInfo
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.CaptureOutcome
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.SectionTitle
import com.example.hisaab.ui.components.SmallButton
import com.example.hisaab.ui.components.captureStatusText
import com.example.hisaab.ui.components.relativeTime
import com.example.hisaab.ui.screens.sources.SourceSwitches
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.util.Months
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReadsViewModel(private val app: HisaabApplication) : ViewModel() {
    private val whileSubscribed = SharingStarted.WhileSubscribed(5_000)
    private val month = Months.containing(System.currentTimeMillis())

    val status = app.captureMonitor.status.stateIn(viewModelScope, whileSubscribed, CaptureStatusInfo())
    val permissions = app.captureMonitor.permissions
    val counts = app.database.transactionDao().observeSourceCounts(month.start, month.end).stateIn(viewModelScope, whileSubscribed, emptyList())
    val lastCaptureAt = app.database.transactionDao().observeLastCaptureAt().stateIn(viewModelScope, whileSubscribed, null)
    val log = app.database.captureEventDao().observeRecent(20).stateIn(viewModelScope, whileSubscribed, emptyList())
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, whileSubscribed, emptyList())
    val readNewSenders = app.settings.readNewSenders
    val readPastMessages = app.settings.readPastMessages
    val capturePaused = app.settings.capturePaused

    init {
        // Every built-in bank and wallet is listed, even one that has not sent anything yet.
        viewModelScope.launch(Dispatchers.IO) { app.database.sourceDao().insertMissing(SourceCatalog.defaults()) }
    }

    fun refresh() = app.captureMonitor.refresh()
    fun setPaused(paused: Boolean) = app.settings.setCapturePaused(paused)
    fun setReadNewSenders(on: Boolean) = app.settings.setReadNewSenders(on)

    fun setEnabled(source: SourceEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { app.database.sourceDao().setEnabled(source.id, enabled) }
    }

    fun setReadPastMessages(on: Boolean) {
        app.settings.setReadPastMessages(on)
        if (!on) {
            app.undo.show("Only new messages are read from now. Records already added stay.")
            return
        }
        app.applicationScope.launch {
            runCatching { app.captureEngine.backfillOnce() }.getOrNull()?.let { added ->
                app.undo.show("Read $added older payment${if (added == 1) "" else "s"}.")
            }
        }
    }

    /** Looks through the inbox now and says what it found. */
    fun checkNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val added = app.captureEngine.catchUp()
            app.undo.show(if (added == 0) "Checked · nothing new" else "$added new payment${if (added == 1) "" else "s"} found")
        }
    }
}

/** What Hisaab reads: whether it works, the access it has, and every bank and wallet. */
@Composable
fun ReadsScreen(onBack: () -> Unit, vm: ReadsViewModel = appViewModel { _, app -> ReadsViewModel(app) }) {
    val status by vm.status.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val lastAt by vm.lastCaptureAt.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val readNew by vm.readNewSenders.collectAsStateWithLifecycle()
    val readPast by vm.readPastMessages.collectAsStateWithLifecycle()
    val paused by vm.capturePaused.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    var showSteps by rememberSaveable { mutableStateOf(false) }
    var showLog by rememberSaveable { mutableStateOf(false) }
    val nameById = sources.associate { it.id to it.displayName }

    ScreenColumn(topBar = { HisaabTopBar("What Hisaab reads", onBack) }) {
        Card {
            val (icon, tint) = when (status.overall) {
                CaptureStatus.ACTIVE -> Icons.Outlined.CheckCircle to GreenText
                CaptureStatus.PAUSED -> Icons.Outlined.PauseCircleOutline to Amber
                else -> Icons.Outlined.WarningAmber to Amber
            }
            Row(Modifier.padding(14.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null, tint = tint)
                Text(captureStatusText(status.overall, lastAt), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                SmallButton("Check now", vm::checkNow, primary = false)
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("Access")
        Spacer(Modifier.height(8.dp))
        Card {
            SmsAccessRow(permissions.smsGranted, vm::refresh)
            RowDivider()
            NotificationAccessRow(permissions.notificationAccessGranted)
        }
        Spacer(Modifier.height(10.dp))
        Card {
            ListRow(Icons.Outlined.PauseCircleOutline, "Pause reading", subtitle = if (paused) "Paused. No message is read." else null, trailing = {
                HisaabSwitch(paused, vm::setPaused, "Pause reading")
            })
            RowDivider()
            ListRow(Icons.Outlined.History, "Past messages", subtitle = if (readPast) "Older alerts are read too" else "Only new messages", trailing = {
                HisaabSwitch(readPast, vm::setReadPastMessages, "Read past messages")
            })
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("Banks and wallets")
        Spacer(Modifier.height(8.dp))
        SourceSwitches(sources, readNew, vm::setEnabled, vm::setReadNewSenders) { source ->
            val item = status.sources.firstOrNull { it.source.id == source.id }
            val count = counts.firstOrNull { it.sourceId == source.id }
            when {
                item?.status == CaptureStatus.DISCONNECTED -> "Stopped. Allow access above."
                count != null -> "${count.count} this month" + (count.lastAt?.let { " · ${relativeTime(it)}" } ?: "")
                else -> null
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("Trouble")
        Spacer(Modifier.height(8.dp))
        Card {
            ListRow(
                Icons.Outlined.BatterySaver, "Keep Hisaab running",
                subtitle = if (permissions.batteryUnrestricted) "Already allowed" else "If new payments stop appearing",
                onClick = { showSteps = !showSteps },
                trailing = { Chevron(showSteps) },
            )
            if (showSteps) BackgroundSteps()
            RowDivider()
            ListRow(Icons.Outlined.ListAlt, "Recent activity", onClick = { showLog = !showLog }, trailing = { Chevron(showLog) })
            if (showLog) {
                if (log.isEmpty()) Text("Nothing read yet.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                log.forEach { LogRow(it, nameById[it.sourceId] ?: it.sourceId) }
                Text("Message text is deleted after reading.", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun Chevron(open: Boolean) = Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, if (open) "Shown" else "Hidden", tint = InkMuted)

/** Some phones stop apps in the background. The menu names differ by maker, so these are examples. */
@Composable
private fun BackgroundSteps() {
    val context = LocalContext.current
    val device = deviceStepsFor(Build.MANUFACTURER.orEmpty())
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(device.title, style = MaterialTheme.typography.titleSmall)
        device.steps.forEachIndexed { i, step -> Text("${i + 1}. $step", style = MaterialTheme.typography.bodyMedium) }
        SecondaryButton("Open battery settings", onClick = {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
    }
}

@Composable
private fun LogRow(event: CaptureEventEntity, sourceName: String) {
    val (text, icon, color) = when (event.outcome) {
        CaptureOutcome.PARSED -> Triple("Added", Icons.Outlined.CheckCircle, GreenText)
        CaptureOutcome.FLAGGED -> Triple("Needs your check", Icons.Outlined.WarningAmber, Amber)
        CaptureOutcome.IGNORED -> Triple("Ignored: ${event.detail.ifBlank { "not a payment" }}", Icons.Outlined.Remove, InkMuted)
        CaptureOutcome.UNREADABLE -> Triple("Could not read", Icons.Outlined.ErrorOutline, Amber)
    }
    ListRow(
        icon, sourceName,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        subtitle = "$text · ${SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(event.occurredAt))}",
        subtitleColor = color,
        trailing = {},
    )
}
