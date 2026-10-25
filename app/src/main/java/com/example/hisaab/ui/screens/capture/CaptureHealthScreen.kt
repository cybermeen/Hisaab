package com.example.hisaab.ui.screens.capture

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.CaptureMonitor
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.data.capture.CaptureStatusInfo
import com.example.hisaab.data.capture.SourceStatus
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.CaptureOutcome
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.relativeTime
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.util.Months
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CaptureHealthViewModel(private val app: HisaabApplication) : ViewModel() {
    private val whileSubscribed = SharingStarted.WhileSubscribed(5_000)
    private val month = Months.containing(System.currentTimeMillis())

    val status = app.captureMonitor.status.stateIn(viewModelScope, whileSubscribed, CaptureStatusInfo())
    val permissions = app.captureMonitor.permissions
    val counts = app.database.transactionDao().observeSourceCounts(month.start, month.end).stateIn(viewModelScope, whileSubscribed, emptyList())
    val log = app.database.captureEventDao().observeRecent(20).stateIn(viewModelScope, whileSubscribed, emptyList())
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, whileSubscribed, emptyList())

    fun refresh() = app.captureMonitor.refresh()

    fun setPaused(sourceId: String, paused: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!paused) app.settings.setCapturePaused(false)
            app.database.sourceDao().setPaused(sourceId, paused)
        }
    }

    /** Looks through the inbox now and says what it found. */
    fun checkNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val added = app.captureEngine.catchUp()
            app.undo.show(if (added == 0) "Checked for new messages · nothing new" else "$added new transaction${if (added == 1) "" else "s"} found")
        }
    }
}

@Composable
fun CaptureHealthScreen(onBack: () -> Unit, vm: CaptureHealthViewModel = appViewModel { _, app -> CaptureHealthViewModel(app) }) {
    val context = LocalContext.current
    val status by vm.status.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val log by vm.log.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
    val nameById = sources.associate { it.id to it.displayName }
    val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date())

    ScreenColumn {
        HisaabTopBar("Capture health and sources", onBack)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Sources", style = MaterialTheme.typography.titleMedium)
            Text(monthLabel, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Spacer(Modifier.height(8.dp))
        Card {
            if (status.sources.isEmpty()) {
                Text(
                    "No bank or wallet is selected yet. Cash entries still work. Choose sources in Settings.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            status.sources.forEachIndexed { index, item ->
                val count = counts.firstOrNull { it.sourceId == item.source.id }
                SourceHealthRow(
                    item = item,
                    captured = count?.count ?: 0,
                    lastAt = count?.lastAt ?: item.source.lastEventAt,
                    onReconnect = {
                        if (item.source.type == SourceType.BANK) smsLauncher.launch(CaptureMonitor.SMS_PERMISSIONS)
                        else context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    onTogglePause = { vm.setPaused(item.source.id, item.status != CaptureStatus.PAUSED) },
                )
                if (index < status.sources.lastIndex) HorizontalDivider(color = PanelBlue)
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = vm::checkNow, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.Sync, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Check for new messages now")
        }

        Spacer(Modifier.height(12.dp))
        Text("Capture log", style = MaterialTheme.typography.titleMedium)
        Text("Last ${log.size.coerceAtLeast(0)} events", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Spacer(Modifier.height(8.dp))
        Card {
            if (log.isEmpty()) Text("Nothing has been captured yet.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            log.forEachIndexed { index, event ->
                LogRow(event, nameById[event.sourceId] ?: event.sourceId)
                if (index < log.lastIndex) HorizontalDivider(color = PanelBlue, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 24.dp)) {
            Icon(Icons.Outlined.Shield, null, tint = InkMuted, modifier = Modifier.size(18.dp))
            Text("Message text is deleted after reading.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
    }
}

@Composable
private fun SourceHealthRow(item: SourceStatus, captured: Int, lastAt: Long?, onReconnect: () -> Unit, onTogglePause: () -> Unit) {
    val (label, icon, color) = when (item.status) {
        CaptureStatus.ACTIVE -> Triple("Active", Icons.Outlined.CheckCircle, GreenText)
        CaptureStatus.PAUSED -> Triple("Paused", Icons.Outlined.PauseCircleOutline, InkMuted)
        CaptureStatus.DISCONNECTED -> Triple("Disconnected", Icons.Outlined.WarningAmber, Amber)
        CaptureStatus.NOT_SET_UP -> Triple("Not set up", Icons.Outlined.ErrorOutline, InkMuted)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.source.displayName, style = MaterialTheme.typography.titleMedium)
                Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = color)
            }
            Text(
                "$captured captured this month · ${lastAt?.let { relativeTime(it) } ?: "no events yet"}",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
        }
        if (item.status == CaptureStatus.DISCONNECTED) {
            OutlinedButton(
                onClick = onReconnect,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Amber),
                modifier = Modifier.heightIn(min = 48.dp).background(AmberTint, RoundedCornerShape(12.dp)),
            ) { Text("Reconnect", color = Amber, fontWeight = FontWeight.SemiBold) }
        } else {
            TextButton(onClick = onTogglePause, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (item.status == CaptureStatus.PAUSED) "Resume" else "Pause")
            }
        }
    }
}

@Composable
private fun LogRow(event: CaptureEventEntity, sourceName: String) {
    val (text, icon, color) = when (event.outcome) {
        CaptureOutcome.PARSED -> Triple("Parsed", Icons.Outlined.CheckCircle, GreenText)
        CaptureOutcome.FLAGGED -> Triple("Flagged for review", Icons.Outlined.WarningAmber, Amber)
        CaptureOutcome.IGNORED -> Triple("Ignored — ${event.detail.ifBlank { "not a transaction" }}", Icons.Filled.Remove, InkMuted)
        CaptureOutcome.UNREADABLE -> Triple("Couldn't read", Icons.Outlined.ErrorOutline, RedText)
    }
    val whenText = Date(event.occurredAt).let { "${SimpleDateFormat("d MMM", Locale.getDefault()).format(it)}\n${SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)}" }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(whenText, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.width(48.dp))
        Column {
            Text(sourceName, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
                Text(text, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}
