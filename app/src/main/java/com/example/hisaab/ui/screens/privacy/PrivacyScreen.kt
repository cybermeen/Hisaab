package com.example.hisaab.ui.screens.privacy

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.DangerFilledButton
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.GreenSoft
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.RedSoft
import com.example.hisaab.ui.theme.RedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PrivacyViewModel(private val app: HisaabApplication) : ViewModel() {
    private val whileSubscribed = SharingStarted.WhileSubscribed(5_000)

    val capturePaused = app.settings.capturePaused
    val aiReader = app.settings.aiReader
    val readPastMessages = app.settings.readPastMessages
    val sources = app.database.sourceDao().observeAll().stateIn(viewModelScope, whileSubscribed, emptyList())
    val status = app.captureMonitor.status.stateIn(viewModelScope, whileSubscribed, com.example.hisaab.data.capture.CaptureStatusInfo())

    /** What each source captured in the last 24 hours, from the capture log. */
    val last24h = app.database.captureEventDao().observeRecent(500).let { events ->
        combine(events, sources) { list, _ ->
            val since = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            list.filter { it.occurredAt >= since && it.outcome != com.example.hisaab.data.model.CaptureOutcome.IGNORED }
                .groupingBy(CaptureEventEntity::sourceId).eachCount()
        }
    }.stateIn(viewModelScope, whileSubscribed, emptyMap())

    /** Honest wording: this is true only while the manifest has no INTERNET permission. */
    val hasInternetPermission: Boolean
        get() = runCatching {
            app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions.orEmpty().contains(Manifest.permission.INTERNET)
        }.getOrDefault(false)

}

@Composable
fun PrivacyScreen(
    onBack: () -> Unit,
    vm: PrivacyViewModel = appViewModel { _, app -> PrivacyViewModel(app) },
) {
    val aiReader by vm.aiReader.collectAsStateWithLifecycle()
    val readPast by vm.readPastMessages.collectAsStateWithLifecycle()
    val paused by vm.capturePaused.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val counts by vm.last24h.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val digital = sources.filter { it.type != SourceType.CASH && it.enabled }
    val hasInternet = remember { vm.hasInternetPermission }
    val context = androidx.compose.ui.platform.LocalContext.current

    ScreenColumn(topBar = { HisaabTopBar("Privacy Centre", onBack) }) {
        val active = !paused && status.overall != CaptureStatus.DISCONNECTED
        StatusCard(
            good = active,
            title = if (paused) "Capture paused" else if (status.overall == CaptureStatus.DISCONNECTED) "Capture needs attention" else "Capture on",
            body = if (paused) "New alerts are ignored. Your existing records are kept."
            else "Only bank and wallet alerts are read.",
        )

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Read senders & apps", style = MaterialTheme.typography.titleMedium)
            Text("Last sync · 24 hours", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Spacer(Modifier.height(8.dp))
        Card {
            if (digital.isEmpty()) Text("No bank or wallet alert has been read yet.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            digital.forEach { SourceReadRow(it, counts[it.id] ?: 0) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            (if (readPast) "Past and new messages are read." else "Only new messages are read.") + " Cash is added by hand.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )

        Spacer(Modifier.height(16.dp))
        Text("What we never read", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        listOf("Personal chats", "SMS from people's phone numbers", "Notifications from other apps").forEach {
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.Remove, null, tint = InkMuted, modifier = Modifier.size(16.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("OTP codes are never stored.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Spacer(Modifier.height(4.dp))
        Text(
            "Other notifications are discarded unread.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )

        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelBlue).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (hasInternet) "Hisaab can use the internet." else "Your records never leave your phone.",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (hasInternet) "Your records are stored only on this phone."
                else "No internet permission. Records stay on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasInternet) {
                Text(
                    if (aiReader) {
                        "AI reader is on. New bank and wallet alerts that mention money are sent to Groq.\n" +
                            "Hidden first: account, card, phone and ID numbers, balances, emails, your name.\n" +
                            "Still sent: amount, wording, shop names, other people's names.\n" +
                            "Never sent: OTPs, passwords, personal messages, past messages."
                    } else {
                        "AI reader is off. No message text is sent."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (!hasInternet) {
                Text(
                    "Check it yourself: open App info › Permissions, then the ⋮ menu › All permissions (on most phones). An app that can use the internet lists \"Have full network access\". Hisaab does not.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                androidx.compose.material3.TextButton(
                    onClick = {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Open App info", color = com.example.hisaab.ui.theme.Teal) }
            }
            Text(
                "Voice entry: your phone's speech service (usually Google) turns audio into text. Hisaab keeps only the text.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        Text("Change what is read or sent in Settings.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatusCard(good: Boolean, title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(if (good) GreenSoft else AmberTint).padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(if (good) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber, null, tint = if (good) GreenText else Amber, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (good) GreenText else Amber)
        }
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceReadRow(source: SourceEntity, count: Int) {
    val bank = source.type == SourceType.BANK
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(if (bank) Icons.Outlined.Sms else Icons.Outlined.Notifications, null, tint = InkNavy, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(if (bank) "${source.displayName} · bank sender" else "${source.displayName} · wallet app", style = MaterialTheme.typography.titleMedium)
            // The exact identifiers matched, so the user can check precisely what is read (S20, FR17).
            val ids = (com.example.hisaab.data.capture.SourceCatalog.byId(source.id)?.identifiers ?: listOfNotNull(source.identifier)).joinToString(", ")
            Text(
                if (bank) "SMS from sender: $ids" else "Notifications from package: $ids",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                color = InkMuted,
            )
        }
        Text(
            if (bank) "$count SMS" else "$count alert${if (count == 1) "" else "s"}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

