package com.example.hisaab.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.outlined.DarkMode
import com.example.hisaab.ui.components.GlassMenuItem
import com.example.hisaab.ui.components.GlassMenu
import com.example.hisaab.data.settings.Look
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.TipsAndUpdates
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SectionTitle
import com.example.hisaab.ui.components.captureStatusText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.util.Months

/** Settings on one short page, in three groups, with deleting everything kept apart at the end. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onReads: () -> Unit,
    onPrivacy: () -> Unit,
    onRules: () -> Unit,
    onTour: () -> Unit,
    onDeleted: () -> Unit,
    vm: SettingsViewModel = appViewModel { _, app -> SettingsViewModel(app) },
) {
    val context = LocalContext.current
    val status by vm.status.collectAsStateWithLifecycle()
    val showPaisa by vm.showPaisa.collectAsStateWithLifecycle()
    val lastCaptureAt by vm.lastCaptureAt.collectAsStateWithLifecycle()
    val ownerNames by vm.ownerNames.collectAsStateWithLifecycle()
    var editingName by remember { mutableStateOf(false) }
    val look by vm.look.collectAsStateWithLifecycle()
    var choosingLook by remember { mutableStateOf(false) }
    var developer by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) vm.export(context.contentResolver, uri)
    }

    ScreenColumn(topBar = { HisaabTopBar("Settings", onBack) }) {
        Card {
            ListRow(Icons.Outlined.Sms, "What Hisaab reads", subtitle = captureStatusText(status.overall, lastCaptureAt), onClick = onReads)
            RowDivider()
            ListRow(Icons.Outlined.Shield, "Privacy and security", subtitle = "AI help, app lock", onClick = onPrivacy)
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("Preferences")
        Spacer(Modifier.height(8.dp))
        Card {
            ListRow(Icons.Outlined.Rule, "Category rules", subtitle = "Which category each shop gets", onClick = onRules)
            RowDivider()
            ListRow(Icons.Outlined.Person, "Your name", subtitle = ownerNames.ifBlank { "Spots your own transfers" }, onClick = { editingName = true })
            RowDivider()
            Box {
                ListRow(Icons.Outlined.DarkMode, "Appearance", subtitle = look.label, onClick = { choosingLook = true })
                GlassMenu(choosingLook, { choosingLook = false }) {
                    Look.entries.forEach { option ->
                        GlassMenuItem(option.label, { choosingLook = false; vm.setLook(option) }, selected = option == look)
                    }
                }
            }
            RowDivider()
            ListRow(Icons.Outlined.Pin, "Show paisa", subtitle = "Rs 1,250.00", trailing = { HisaabSwitch(showPaisa, vm::setShowPaisa, "Show paisa") })
            RowDivider()
            ListRow(Icons.Outlined.TipsAndUpdates, "Show tips again", onClick = { vm.showTips(); onTour() })
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("Your data")
        Spacer(Modifier.height(8.dp))
        Card {
            ListRow(Icons.Outlined.Download, "Export to spreadsheet", subtitle = "CSV file", onClick = {
                exportLauncher.launch("hisaab-transactions-${Months.containing(System.currentTimeMillis()).key}.csv")
            })
            RowDivider()
            ListRow(Icons.Outlined.DeleteOutline, "Delete all data", titleColor = RedText, onClick = { confirmDelete = true })
        }

        if (vm.isDebugBuild) {
            Spacer(Modifier.height(18.dp))
            Card {
                ListRow(Icons.Outlined.Bolt, "Developer tools", subtitle = "Debug builds only", onClick = { developer = !developer }, trailing = {
                    Icon(if (developer) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, if (developer) "Shown" else "Hidden", tint = InkMuted)
                })
                if (developer) {
                    ListRow(Icons.Outlined.Bolt, "Load demo data", subtitle = "Fills an empty ledger with sample records", onClick = vm::loadDemo)
                    ListRow(Icons.Outlined.Bolt, "Simulate incoming messages", subtitle = "Sample alerts through the real reader", onClick = vm::simulate)
                    ListRow(Icons.Outlined.Bolt, "Add test sources", subtitle = "A Test wallet for adb notifications", onClick = vm::addTestSources)
                    ListRow(Icons.Outlined.Bolt, "Add forecast samples", subtitle = "Salary, price rise, charges and cash", onClick = vm::addForecastSamples)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("Hisaab ${vm.versionName}", style = MaterialTheme.typography.bodySmall, color = InkMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }

    if (editingName) {
        OwnerNameDialog(current = ownerNames, onDismiss = { editingName = false }, onSave = { vm.setOwnerNames(it); editingName = false })
    }
    if (confirmDelete) DeleteAllSheet(onDismiss = { confirmDelete = false }, onConfirm = { vm.deleteEverything(onDeleted) })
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
                Text("As your bank writes it. Money you send to yourself is then not counted as spending.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                HisaabTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "e.g. Ali Raza",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Other spellings: separate with commas.", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save", color = Teal) } },
        dismissButton = {
            Row {
                if (current.isNotBlank()) TextButton(onClick = { onSave("") }) { Text("Remove", color = RedText) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
