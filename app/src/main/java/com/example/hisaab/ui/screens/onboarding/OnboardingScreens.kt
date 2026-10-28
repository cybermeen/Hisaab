package com.example.hisaab.ui.screens.onboarding

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.capture.CaptureMonitor
import com.example.hisaab.data.capture.SourceCatalog
import com.example.hisaab.data.model.SourceType
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hisaab.HisaabApplication
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.PillKind
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.StatusPill
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.components.toRowData
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.GreenSoft
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import com.example.hisaab.ui.theme.TrackGrey

private const val TOTAL_STEPS = 6

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.openAppInfo() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)

private fun Context.openNotificationAccess() = startActivity(
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)

/** The frame every onboarding step shares: logo and step label, six progress segments, then the step. */
@Composable
private fun OnboardingFrame(
    step: Int,
    label: String,
    onBack: (() -> Unit)?,
    title: String,
    subtitle: String?,
    buttons: @Composable ColumnScope.() -> Unit,
    eyebrow: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            }
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.example.hisaab.R.drawable.ic_logo_wallet), contentDescription = null, modifier = Modifier.size(width = 36.dp, height = 31.dp))
            Spacer(Modifier.size(8.dp))
            Text("Hisaab", style = MaterialTheme.typography.titleLarge, color = Teal)
            Spacer(Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .semantics { contentDescription = "Step $step of $TOTAL_STEPS" },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(TOTAL_STEPS) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (index < step) Teal else TrackGrey)
                )
            }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            if (eyebrow != null) Text(eyebrow, style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.padding(bottom = 8.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
            if (subtitle != null) {
                Spacer(Modifier.height(8.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
            content()
            Spacer(Modifier.height(16.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp, top = 8.dp)) { buttons() }
    }
}

// ---------------------------------------------------------------- S1 Welcome

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    var showHow by rememberSaveable { mutableStateOf(false) }
    // Starting over (for example after "Delete all data") must not show an old selection.
    LaunchedEffect(Unit) { vm.reload() }
    OnboardingFrame(
        step = 1, label = "Welcome · 1/6", onBack = null,
        title = "Your spending, recorded without typing.",
        subtitle = "A quiet ledger for everyday spending. No bank login. No account to create.",
        buttons = {
            PrimaryButton("Get started", onClick = onGetStarted)
            SecondaryButton("How it works", onClick = { showHow = true })
        },
        eyebrow = "LOCAL-FIRST SPENDING TRACKER",
    ) {
        Bullet(Icons.Outlined.Sms, "reads your bank SMS and wallet alerts")
        Bullet(Icons.Outlined.PhoneAndroid, "stays on your phone")
        Bullet(Icons.Outlined.CheckCircle, "you confirm anything it's unsure about")
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("How it works", style = MaterialTheme.typography.titleMedium)
            Text(
                "Select your sources, allow access, then review anything uncertain. Cash is always available to add yourself.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Shield, null, tint = InkNavy, modifier = Modifier.size(18.dp))
                Text("On your phone. Under your control.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (showHow) {
        AlertDialog(
            onDismissRequest = { showHow = false },
            confirmButton = { TextButton(onClick = { showHow = false }) { Text("Got it") } },
            title = { Text("How Hisaab works") },
            text = {
                Text(
                    "1. You pick the banks and wallets you use.\n" +
                        "2. Hisaab reads only their messages and alerts, on this phone.\n" +
                        "3. Clear ones are recorded for you. Unclear ones wait for your confirmation and are not counted until you do.\n" +
                        "4. Cash is added by you in a few taps.",
                )
            },
        )
    }
}

@Composable
private fun Bullet(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(TealTint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Teal, modifier = Modifier.size(22.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------- S2 Sources

@Composable
fun SourcesScreen(
    onBack: () -> Unit,
    onContinue: (hasBank: Boolean, hasWallet: Boolean) -> Unit,
    onCashOnly: () -> Unit = {},
    vm: OnboardingViewModel = onboardingViewModel(),
) {
    val selected by vm.selected.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val shown = SourceCatalog.all.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val ready = selected.isNotEmpty()

    OnboardingFrame(
        step = 2, label = "Sources · 2/6", onBack = onBack,
        title = "Choose your sources",
        subtitle = "Select the banks and wallets you use. Only selected sources are processed.",
        buttons = {
            PrimaryButton("Continue", enabled = ready, onClick = { vm.saveSources { onContinue(vm.hasBank, vm.hasWallet) } })
            // Skipping capture entirely still leaves a working app for cash (Flow C).
            if (!ready) SecondaryButton("Use cash only for now", onClick = { vm.useCashOnly(onCashOnly) })
        },
    ) {
        HisaabTextField(query, vm::setQuery, "Search banks or wallets", leading = Icons.Outlined.Search, filled = false)
        Spacer(Modifier.height(12.dp))
        Card {
            shown.forEachIndexed { index, source ->
                SourceRow(source.name, source.channelLabel, checked = source.id in selected, onToggle = { vm.toggle(source.id) })
                if (index < shown.lastIndex) HorizontalDivider(color = PanelBlue)
            }
            if (shown.isEmpty()) Text("No bank or wallet matches \"$query\".", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            if (query.isBlank()) {
                HorizontalDivider(color = PanelBlue)
                Row(
                    modifier = Modifier.fillMaxWidth().background(TealTint).heightIn(min = 56.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CheckBox(checked = true)
                    Column(Modifier.weight(1f)) {
                        Text("Cash", style = MaterialTheme.typography.titleMedium)
                        Text("Always available · cannot be unchecked", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                    Icon(Icons.Outlined.Lock, "Cash is always on", tint = Teal, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.Info, null, tint = if (ready) GreenText else InkMuted, modifier = Modifier.size(18.dp))
            Text(
                if (ready) "${selected.size} digital source${if (selected.size == 1) "" else "s"} selected. Cash is always on."
                else "Pick at least one bank or wallet to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Cash is manual entry, not a digital source.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
    }
}

@Composable
private fun SourceRow(name: String, channel: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (checked) TealTint else androidx.compose.ui.graphics.Color.Transparent)
            .heightIn(min = 56.dp)
            .clickable(role = Role.Checkbox, onClickLabel = if (checked) "Remove $name" else "Select $name", onClick = onToggle)
            .padding(horizontal = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$name, $channel, ${if (checked) "selected" else "not selected"}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CheckBox(checked)
        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(channel, style = MaterialTheme.typography.bodySmall, color = InkMuted)
    }
}

@Composable
private fun CheckBox(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (checked) Teal else androidx.compose.ui.graphics.Color.White)
            .border(2.dp, if (checked) Teal else androidx.compose.ui.graphics.Color(0xFFB8C4D2), RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Filled.Check, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(16.dp))
    }
}

// ---------------------------------------------------------------- S3 SMS permission

@Composable
fun SmsPermissionScreen(onBack: () -> Unit, onNext: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    var blocked by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        vm.refreshPermissions()
        val activity = context.findActivity()
        // Denied without Android offering a retry: either "don't ask again" or the sideload "restricted setting".
        blocked = !result.values.all { it } && activity != null &&
            CaptureMonitor.SMS_PERMISSIONS.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
    }
    val granted = permissions.smsGranted
    val banks = vm.selectedDefinitions.filter { it.type == SourceType.BANK }
    val wallets = vm.selectedDefinitions.filter { it.type == SourceType.WALLET }

    OnboardingFrame(
        step = 3, label = "SMS · 3/6", onBack = onBack,
        title = "Read bank SMS",
        subtitle = "We read only messages from the senders you picked. Everything else is ignored.",
        buttons = {
            if (granted) {
                PrimaryButton("Continue", onClick = onNext)
                SecondaryButton("Manage access", onClick = { context.openAppInfo() })
            } else {
                if (blocked) PrimaryButton("Open app info", onClick = { context.openAppInfo() })
                else PrimaryButton("Grant", onClick = { launcher.launch(CaptureMonitor.SMS_PERMISSIONS) })
                SecondaryButton("Skip", onClick = onNext)
            }
        },
    ) {
        when {
            granted -> StatusPill("Granted", PillKind.Good)
            blocked -> StatusPill("Blocked by Android", PillKind.Danger)
            else -> StatusPill("Not granted", PillKind.Neutral, icon = Icons.Outlined.Block)
        }
        Spacer(Modifier.height(12.dp))
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Sms, null, tint = InkNavy, modifier = Modifier.size(20.dp))
                    Text("${banks.joinToString(" · ") { it.name }} · selected bank sender", style = MaterialTheme.typography.titleMedium)
                }
                if (wallets.isNotEmpty()) {
                    Text(
                        "${wallets.joinToString(" and ") { it.name }} use notification access next.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                }
            }
        }
        if (blocked) {
            Spacer(Modifier.height(12.dp))
            Card(border = true) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Android blocked this permission", style = MaterialTheme.typography.titleMedium)
                    Text("Apps installed outside the Play Store need one extra step:", style = MaterialTheme.typography.bodySmall)
                    listOf(
                        "Tap Open app info below",
                        "Tap the ⋮ menu and choose Allow restricted settings",
                        "Open Permissions, then SMS, then Allow",
                    ).forEachIndexed { i, step -> NumberedLine(i + 1, step) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        WhatWeDontDo(listOf("No personal chats", "No OTP storage", "No sending messages"))
        Spacer(Modifier.height(12.dp))
        if (granted) InfoBox("SMS access is allowed. Only your selected senders are read.", icon = Icons.Outlined.CheckCircle, tint = GreenText, background = GreenSoft)
        else InfoBox("Android will ask for SMS access. You can skip and add transactions manually.")
    }
}

@Composable
private fun WhatWeDontDo(items: List<String>) {
    Text("What we don't do", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(6.dp))
    items.forEach {
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Remove, null, tint = InkMuted, modifier = Modifier.size(16.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NumberedLine(number: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(TealTint), contentAlignment = Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.labelMedium, color = Teal)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

// ---------------------------------------------------------------- S4 Notification access

@Composable
fun NotificationAccessScreen(onBack: () -> Unit, onNext: () -> Unit, onPrivacy: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }
    val granted = permissions.notificationAccessGranted
    val wallets = vm.selectedDefinitions.filter { it.type == SourceType.WALLET }

    OnboardingFrame(
        step = 4, label = "Notifications · 4/6", onBack = onBack,
        title = "Read wallet alerts",
        subtitle = "Enable notification access in Android settings. This reads wallet alerts; it is not permission to post notifications.",
        buttons = {
            if (granted) {
                PrimaryButton("Continue", onClick = onNext)
                SecondaryButton("Manage access", onClick = { context.openNotificationAccess() })
            } else {
                PrimaryButton("Grant", onClick = { context.openNotificationAccess() })
                SecondaryButton("Skip", onClick = onNext)
            }
        },
    ) {
        if (granted) StatusPill("Granted", PillKind.Good) else StatusPill("Not granted", PillKind.Neutral, icon = Icons.Outlined.Block)
        Spacer(Modifier.height(12.dp))
        Card {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Notifications, null, tint = InkNavy, modifier = Modifier.size(20.dp))
                Text(wallets.joinToString(" · ") { it.name }.ifEmpty { "No wallet selected" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${wallets.size} app${if (wallets.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "This permission technically lets apps see all notifications. We read only ${wallets.joinToString(" and ") { it.name }.ifEmpty { "your selected wallets" }} " +
                    "and discard the rest, and you can check this any time in the Privacy Centre.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onPrivacy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Shield, null, tint = InkNavy, modifier = Modifier.size(20.dp))
                Text("Privacy Centre", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
            }
        }
        Spacer(Modifier.height(16.dp))
        WhatWeDontDo(listOf("No personal chats or sending messages", "No OTP storage"))
        Spacer(Modifier.height(12.dp))
        if (granted) {
            Text("Access granted. Hisaab only reads your selected wallets.", style = MaterialTheme.typography.bodySmall, color = GreenText)
        } else {
            Text("Grant opens Android settings; enable access for Hisaab.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            Spacer(Modifier.height(8.dp))
            // Blocked state (S4): sideloaded apps need "Allow restricted settings" before this switch works.
            InfoBox("If the switch is greyed out, open app info, tap the ⋮ menu and choose Allow restricted settings. Then try again.")
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Open app info", onClick = { context.openAppInfo() })
        }
    }
}

// ---------------------------------------------------------------- S5 Background activity

@Composable
fun BackgroundActivityScreen(onBack: () -> Unit, onNext: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }
    val device = remember { vm.deviceSteps() }

    OnboardingFrame(
        step = 5, label = "Background · 5/6", onBack = onBack,
        title = "Keep capture running",
        subtitle = "Android may stop capture while Hisaab is inactive. Allow background activity so new alerts can reach your ledger.",
        buttons = {
            PrimaryButton("I've done this", onClick = onNext)
            SecondaryButton("Skip", onClick = onNext)
        },
    ) {
        if (permissions.batteryUnrestricted) {
            InfoBox("Background activity is already unrestricted for Hisaab.", icon = Icons.Outlined.CheckCircle, tint = GreenText, background = GreenSoft)
        } else {
            Card {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Info, null, tint = InkMuted, modifier = Modifier.size(20.dp))
                    Text("Not confirmed yet. Use the example below to find the setting on your phone.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DEVICE EXAMPLE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(device.title, style = MaterialTheme.typography.titleMedium)
            device.steps.forEachIndexed { i, step -> NumberedLine(i + 1, step) }
            Text(
                "Android menu names vary by phone and version. This is an example${if (device.detected) "" else ", not a detected device"}.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
            )
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Open battery settings", color = Teal) }
        val names = vm.selectedDefinitions.joinToString(" · ") { it.name }
        if (names.isNotEmpty()) Text("Your sources: $names", style = MaterialTheme.typography.bodySmall, color = InkMuted)
    }
}

// ---------------------------------------------------------------- S6 First sync

@Composable
fun FirstSyncScreen(onBack: () -> Unit, onDone: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val sync by vm.sync.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.runFirstSync() }
    val done = sync as? SyncState.Done

    OnboardingFrame(
        step = 6, label = "Sync · 6/6", onBack = onBack,
        title = when {
            done == null -> "Looking for recent alerts…"
            done.total == 0 -> "Nothing found yet."
            else -> "Found ${done.total} transaction${if (done.total == 1) "" else "s"} from the last 24 hours"
        },
        subtitle = if (done != null && done.total == 0) "Capture starts from now. New alerts will appear on Home automatically." else null,
        buttons = {
            if (done != null) {
                Text("Continue to Home", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.align(Alignment.CenterHorizontally))
                PrimaryButton("Done", onClick = { vm.finish(); onDone() })
            }
        },
    ) {
        if (done == null) {
            Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Teal, modifier = Modifier.semantics { contentDescription = "Looking through recent alerts" })
            }
            return@OnboardingFrame
        }
        if (done.total > 0) {
            Card {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Layers, null, tint = InkNavy, modifier = Modifier.size(22.dp))
                    Column {
                        done.perSource.entries.chunked(2).forEach { pair ->
                            Text(
                                pair.joinToString(" · ") { (id, n) -> summaryLabel(id, n, done) },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text("${done.total} in total", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (done.clear.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${done.clear.size} clear transaction${if (done.clear.size == 1) "" else "s"}", style = MaterialTheme.typography.titleMedium)
                    Text("Preview · ${minOf(5, done.clear.size)} of ${done.clear.size}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
                Spacer(Modifier.height(8.dp))
                done.clear.take(5).forEach {
                    Card(Modifier.padding(bottom = 8.dp)) { TransactionRow(it.toRowData(done.sources)) }
                }
            }
            if (done.needReview.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AmberTint).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${done.needReview.size} need your review", style = MaterialTheme.typography.titleMedium, color = com.example.hisaab.ui.theme.Amber)
                    done.needReview.take(3).forEach {
                        Text(
                            "${done.sources[it.sourceId]?.displayName ?: ""} · ${formatMoney(it.amountMinor)} · ${it.reviewReason?.label?.lowercase() ?: "needs a look"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("Not included in counted spending until confirmed.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
            }
        }
    }
}

private fun summaryLabel(sourceId: String, count: Int, done: SyncState.Done): String {
    val source = done.sources[sourceId]
    val name = source?.displayName ?: sourceId
    return if (source?.type == SourceType.BANK) "$count $name SMS record${if (count == 1) "" else "s"}" else "$count $name alert${if (count == 1) "" else "s"}"
}

/** One ViewModel for the whole wizard, shared by its steps by tying it to the activity rather than to one step. */
@Composable
fun onboardingViewModel(): OnboardingViewModel {
    val owner = LocalContext.current.findActivity() as ComponentActivity
    return viewModel(
        viewModelStoreOwner = owner,
        factory = viewModelFactory { initializer { OnboardingViewModel(this[APPLICATION_KEY] as HisaabApplication) } },
    )
}
