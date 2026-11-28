package com.example.hisaab.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.RedSoft
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.capture.CaptureMonitor
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SectionTitle
import com.example.hisaab.ui.components.captureStatusText
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.FieldBorder
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.util.Months
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    onBudget: () -> Unit,
    onPrivacy: () -> Unit,
    onCaptureHealth: () -> Unit,
    onRules: () -> Unit,
    onSources: () -> Unit,
    onDeleted: () -> Unit,
    vm: SettingsViewModel = appViewModel { _, app -> SettingsViewModel(app) },
) {
    val context = LocalContext.current
    val status by vm.status.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val showPaisa by vm.showPaisa.collectAsStateWithLifecycle()
    val appLock by vm.appLockEnabled.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val lastCaptureAt by vm.lastCaptureAt.collectAsStateWithLifecycle()
    val ownerNames by vm.ownerNames.collectAsStateWithLifecycle()
    var editingName by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshPermissions() }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) vm.export(context.contentResolver, uri)
    }

    val aiReader by vm.aiReader.collectAsStateWithLifecycle()
    val readPast by vm.readPastMessages.collectAsStateWithLifecycle()
    val capturePaused by vm.capturePaused.collectAsStateWithLifecycle()
    val switchedOn = sources.count { it.type != SourceType.CASH && it.enabled && !it.paused }
    val monthLabel = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date()) }
    val overall = budgets.firstOrNull { it.category == BudgetEntity.OVERALL }?.amountMinor
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    ScreenColumn(topBar = { HisaabTopBar("Settings", onBack = null) }) {
        SectionTitle("Account")
        Spacer(Modifier.height(8.dp))
        NavRow(
            Icons.Outlined.Person,
            "Your name",
            if (ownerNames.isBlank()) "Not set · used to spot your own transfers" else ownerNames,
            onClick = { editingName = true },
        )
        if (editingName) {
            OwnerNameDialog(
                current = ownerNames,
                onDismiss = { editingName = false },
                onSave = { vm.setOwnerNames(it); editingName = false },
            )
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Reading messages")
        Spacer(Modifier.height(8.dp))
        Card {
            PermissionRow(Icons.Outlined.Sms, "SMS access", permissions.smsGranted) {
                if (permissions.smsGranted) context.openAppSettings() else smsLauncher.launch(CaptureMonitor.SMS_PERMISSIONS)
            }
            HorizontalDivider(color = PanelBlue)
            PermissionRow(Icons.Outlined.Notifications, "Notification access", permissions.notificationAccessGranted) {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        Spacer(Modifier.height(12.dp))
        NavRow(Icons.Outlined.AccountBalance, "Banks and wallets", "$switchedOn switched on", onSources)
        Spacer(Modifier.height(12.dp))
        Card {
            SwitchRow(
                Icons.Outlined.History, "Past messages",
                if (readPast) "Older alerts are read too" else "Only new messages are read",
                readPast, vm::setReadPastMessages,
            )
            HorizontalDivider(color = PanelBlue)
            SwitchRow(
                Icons.Outlined.PauseCircleOutline, "Pause capture",
                if (capturePaused) "Paused. No message is read." else "Stop reading all messages for now",
                capturePaused, vm::setCapturePaused,
            )
        }
        Spacer(Modifier.height(12.dp))
        NavRow(Icons.Outlined.Sync, "Capture health", captureStatusText(status.overall, lastCaptureAt), onCaptureHealth)

        Spacer(Modifier.height(20.dp))
        SectionTitle("Privacy and security")
        Spacer(Modifier.height(8.dp))
        Card {
            SwitchRow(
                Icons.Outlined.AutoAwesome, "AI reader",
                when {
                    !vm.aiReaderAvailable -> "Not available in this build"
                    aiReader -> "Alert text is sent to Groq, numbers hidden"
                    else -> "Off · no message text is sent"
                },
                aiReader && vm.aiReaderAvailable, vm::setAiReader,
            )
            HorizontalDivider(color = PanelBlue)
            SwitchRow(Icons.Outlined.Lock, "App lock", "Fingerprint, face or screen lock to open", appLock, vm::setAppLock)
        }
        Spacer(Modifier.height(12.dp))
        NavRow(Icons.Outlined.Shield, "Privacy Centre", "What is read, stored and sent", onPrivacy)

        Spacer(Modifier.height(20.dp))
        SectionTitle("Preferences")
        Spacer(Modifier.height(8.dp))
        NavRow(Icons.Outlined.AccountBalanceWallet, "Monthly budget", "${overall?.let { formatMoney(it) } ?: "Not set"} · $monthLabel", onBudget)
        Spacer(Modifier.height(12.dp))
        NavRow(Icons.Outlined.Rule, "Category rules", "Which category each shop gets", onRules)
        Spacer(Modifier.height(12.dp))
        Card {
            SwitchRow(Icons.Outlined.Pin, "Show paisa", "Rs 1,250.00 instead of Rs 1,250", showPaisa, vm::setShowPaisa)
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Your data")
        Spacer(Modifier.height(8.dp))
        NavRow(Icons.Outlined.Download, "Export all data (CSV)", "Save your records as a spreadsheet file", onClick = {
            exportLauncher.launch("hisaab-transactions-${Months.containing(System.currentTimeMillis()).key}.csv")
        })

        if (vm.isDebugBuild) {
            Spacer(Modifier.height(20.dp))
            SectionTitle("Developer (debug builds only)")
            Spacer(Modifier.height(8.dp))
            NavRow(Icons.Outlined.Bolt, "Load demo data", "Fills an empty ledger with the Figma sample data.", vm::loadDemo)
            Spacer(Modifier.height(12.dp))
            NavRow(Icons.Outlined.Bolt, "Simulate incoming messages", "Runs sample bank and wallet alerts through the real parser.", vm::simulate)
            Spacer(Modifier.height(12.dp))
            NavRow(Icons.Outlined.Bolt, "Add test sources", "Adds a Test wallet whose notifications (posted from adb) go through the real listener.", vm::addTestSources)
            Spacer(Modifier.height(12.dp))
            NavRow(Icons.Outlined.Bolt, "Add forecast samples", "Salary, a subscription price rise, bank charges and cash, for the Insights forecasts.", vm::addForecastSamples)
        }

        // Last on the screen, where apps usually put it.
        Spacer(Modifier.height(28.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(RedSoft)
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = { confirmDelete = true })
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.Outlined.DeleteOutline, null, tint = RedText, modifier = Modifier.size(24.dp))
            Text("Delete all data", style = MaterialTheme.typography.titleMedium, color = RedText)
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.End) {
            Text("Hisaab · Android · ${vm.versionName}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
    }

    if (confirmDelete) DeleteAllSheet(onDismiss = { confirmDelete = false }, onConfirm = { vm.deleteEverything(onDeleted) })
}

private fun android.content.Context.openAppSettings() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** An Android permission with its state; tapping asks for it or opens the Android setting that changes it. */
@Composable
private fun PermissionRow(icon: ImageVector, title: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = InkNavy, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber, null, tint = if (granted) GreenText else Amber, modifier = Modifier.size(14.dp))
                Text(if (granted) "Allowed · tap to change" else "Not allowed · tap to allow", style = MaterialTheme.typography.labelMedium, color = if (granted) GreenText else Amber)
            }
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = InkNavy)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = InkNavy, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HisaabSwitch(checked, onChange, title)
    }
}

/** Set, change or remove the user's name. [onSave] gets "" to remove it. */
@Composable
private fun OwnerNameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your name") },
        text = {
            Column {
                Text(
                    "As your bank writes it, e.g. ALI RAZA (commas between spellings). Transfers to or from you are not counted " +
                        "as spending, and the name is hidden from the AI reader.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                HisaabTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "e.g. Ali Raza",
                    leading = null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (current.isNotBlank()) TextButton(onClick = { onSave("") }) { Text("Remove", color = RedText) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** A bordered tappable row with a chevron, used for navigation inside Settings. */
@Composable
fun NavRow(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, FieldBorder, RoundedCornerShape(16.dp))
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = InkNavy, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = InkNavy)
    }
}
