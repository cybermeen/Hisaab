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
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import com.example.hisaab.ui.screens.sources.SourceSwitches
import com.example.hisaab.ui.theme.FieldBorder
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
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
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
import com.example.hisaab.data.model.SourceType
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hisaab.HisaabApplication
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.Card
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

private const val TOTAL_STEPS = 7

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

/** The frame every onboarding step shares: logo and step label, the progress segments, then the step. */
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
        step = 1, label = "Welcome · 1/7", onBack = null,
        title = "Your spending, recorded without typing.",
        subtitle = "No bank login. No account.",
        buttons = {
            PrimaryButton("Get started", onClick = onGetStarted)
            SecondaryButton("How it works", onClick = { showHow = true })
        },
        eyebrow = "LOCAL-FIRST SPENDING TRACKER",
    ) {
        Bullet(Icons.Outlined.Sms, "reads your bank SMS and wallet alerts")
        Bullet(Icons.Outlined.PhoneAndroid, "your records are stored on your phone")
        Bullet(Icons.Outlined.CheckCircle, "you confirm anything it's unsure about")
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("How it works", style = MaterialTheme.typography.titleMedium)
            Text(
                "Allow access, then review anything unclear. Add cash yourself.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Shield, null, tint = InkNavy, modifier = Modifier.size(18.dp))
                Text("Stored on your phone. You choose what is read.", style = MaterialTheme.typography.bodySmall)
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
                    "1. Hisaab finds bank SMS and wallet alerts on its own. Messages from people are never read, and you can switch " +
                        "off any bank or wallet.\n" +
                        "2. Messages are read on your phone. Only if you turn on the AI reader is the text of new alerts also sent to " +
                        "an online service (Groq), with numbers hidden.\n" +
                        "3. Clear ones are recorded. Unclear ones wait for you and are not counted.\n" +
                        "4. You add cash yourself.",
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

// ---------------------------------------------------------------- S2 Banks and wallets

@Composable
fun ChooseSourcesScreen(onBack: () -> Unit, onNext: () -> Unit, onCashOnly: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val readNew by vm.readNewSenders.collectAsStateWithLifecycle()
    OnboardingFrame(
        step = 2, label = "Sources · 2/7", onBack = onBack,
        title = "Banks and wallets",
        subtitle = "Hisaab finds bank SMS on its own. Switch off anything you do not want read.",
        buttons = {
            PrimaryButton("Continue", onClick = onNext)
            // Skipping capture entirely still leaves a working app for cash.
            SecondaryButton("Use cash only for now", onClick = { vm.useCashOnly(onCashOnly) })
        },
    ) {
        SourceSwitches(sources, readNew, vm::setEnabled, vm::setReadNewSenders)
    }
}

/** One of a set of choices, shown as a card with a radio button. */
@Composable
private fun ChoiceRow(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) TealTint else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (selected) Teal else FieldBorder, RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Teal))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
    val sources by vm.sources.collectAsStateWithLifecycle()
    val readNew by vm.readNewSenders.collectAsStateWithLifecycle()
    val readPast by vm.readPastMessages.collectAsStateWithLifecycle()
    val wallets = sources.filter { it.type == SourceType.WALLET && it.enabled }

    OnboardingFrame(
        step = 3, label = "SMS · 3/7", onBack = onBack,
        title = "Read bank SMS",
        subtitle = "Only bank and wallet alerts are read. Messages from people are skipped.",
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
                    Text(if (readNew) "Bank senders · found automatically" else "Only the banks you switched on", style = MaterialTheme.typography.titleMedium)
                }
                if (wallets.isNotEmpty()) {
                    Text(
                        "${wallets.joinToString(", ") { it.displayName }} use notification access next.",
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
                    Text("Apps from outside the Play Store need one more step:", style = MaterialTheme.typography.bodySmall)
                    listOf(
                        "Tap Open app info below",
                        "Tap the ⋮ menu and choose Allow restricted settings",
                        "Open Permissions, then SMS, then Allow",
                    ).forEachIndexed { i, step -> NumberedLine(i + 1, step) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Which messages?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        ChoiceRow("Only new messages", "From the moment you allow access.", selected = !readPast) { vm.setReadPastMessages(false) }
        ChoiceRow(
            "Past messages too",
            "Also the last 24 hours, and up to six months for Insights. Past messages are read on this phone only.",
            selected = readPast,
        ) { vm.setReadPastMessages(true) }
        Text(
            "Messages are read on this phone. Sending alert text to an online AI reader (Groq) is a separate choice, off unless you turn it on.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        WhatWeDontDo(listOf("No personal chats", "No OTP storage", "No sending messages"))
        Spacer(Modifier.height(12.dp))
        if (granted) InfoBox("SMS access allowed. Only bank and wallet alerts are read.", icon = Icons.Outlined.CheckCircle, tint = GreenText, background = GreenSoft)
        else InfoBox("Android will ask for SMS access. You can skip and add by hand.")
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
    val sources by vm.sources.collectAsStateWithLifecycle()
    val wallets = sources.filter { it.type == SourceType.WALLET && it.enabled }
    val walletList = wallets.joinToString(", ") { it.displayName }

    OnboardingFrame(
        step = 4, label = "Notifications · 4/7", onBack = onBack,
        title = "Read wallet alerts",
        subtitle = if (wallets.isEmpty()) "No wallet is switched on, so you can skip this."
        else "Turn on notification access in Android settings to read wallet alerts.",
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
                Text(wallets.joinToString(" · ") { it.displayName }.ifEmpty { "No wallets" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${wallets.size} app${if (wallets.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Android gives this permission for all notifications. Hisaab reads only ${walletList.ifEmpty { "the wallets you switch on" }} " +
                    "and discards the rest.",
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
            Text("Access granted. Only wallet alerts are read.", style = MaterialTheme.typography.bodySmall, color = GreenText)
        } else {
            Text("Grant opens Android settings. Turn on access for Hisaab.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            Spacer(Modifier.height(8.dp))
            InfoBox("Switch greyed out? Open app info, tap ⋮, choose Allow restricted settings, then try again.")
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Open app info", onClick = { context.openAppInfo() })
        }
    }
}

// ---------------------------------------------------------------- S5 AI reader

@Composable
fun AiReaderScreen(onBack: () -> Unit, onNext: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val on by vm.aiReader.collectAsStateWithLifecycle()
    val available = vm.aiReaderAvailable
    OnboardingFrame(
        step = 5, label = "AI reader · 5/7", onBack = onBack,
        title = "AI reader (optional)",
        subtitle = "An online service can read unusual messages better and suggest categories.",
        buttons = { PrimaryButton("Continue", onClick = onNext) },
    ) {
        if (!available) {
            InfoBox("Not available in this build. Messages are read on this phone.")
            return@OnboardingFrame
        }
        ChoiceRow("Off", "Messages are read on this phone. Nothing from them is sent.", selected = !on) { vm.setAiReader(false) }
        ChoiceRow(
            "On",
            "The text of each new bank or wallet alert that mentions money is sent to Groq, which picks out the amount, who was paid and a category.",
            selected = on,
        ) { vm.setAiReader(true) }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Hidden before sending: account, card and phone numbers, ID numbers, balances, emails and your own name (Settings › Your name).",
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Still sent: the amount, the wording, and the names of shops and other people.", style = MaterialTheme.typography.bodySmall)
            Text("Never sent: messages with an OTP or password, messages from people, and past messages.", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        Text("You can change this in Settings.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
    }
}

// ---------------------------------------------------------------- S6 Background activity

@Composable
fun BackgroundActivityScreen(onBack: () -> Unit, onNext: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }
    val device = remember { vm.deviceSteps() }

    OnboardingFrame(
        step = 6, label = "Background · 6/7", onBack = onBack,
        title = "Keep capture running",
        subtitle = "Android may stop capture when Hisaab is idle. Allow background activity.",
        buttons = {
            PrimaryButton("I've done this", onClick = onNext)
            SecondaryButton("Skip", onClick = onNext)
        },
    ) {
        if (permissions.batteryUnrestricted) {
            InfoBox("Background activity is already allowed.", icon = Icons.Outlined.CheckCircle, tint = GreenText, background = GreenSoft)
        } else {
            Card {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Info, null, tint = InkMuted, modifier = Modifier.size(20.dp))
                    Text("Not confirmed. Find the setting using the example below.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PanelBlue).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DEVICE EXAMPLE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(device.title, style = MaterialTheme.typography.titleMedium)
            device.steps.forEachIndexed { i, step -> NumberedLine(i + 1, step) }
            Text(
                "Menu names vary by phone${if (device.detected) "" else ". This is an example"}.",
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
    }
}

// ---------------------------------------------------------------- S7 First sync

@Composable
fun FirstSyncScreen(onBack: () -> Unit, onDone: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val sync by vm.sync.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.runFirstSync() }
    val done = sync as? SyncState.Done
    val readPast by vm.readPastMessages.collectAsStateWithLifecycle()

    OnboardingFrame(
        step = 7, label = "Sync · 7/7", onBack = onBack,
        title = when {
            done == null -> if (readPast) "Looking for recent alerts…" else "Getting ready…"
            done.total == 0 -> if (readPast) "Nothing found yet." else "Ready for new alerts"
            readPast -> "Found ${done.total} transaction${if (done.total == 1) "" else "s"} from the last 24 hours"
            else -> "Found ${done.total} new transaction${if (done.total == 1) "" else "s"}"
        },
        subtitle = if (done != null && done.total == 0) "New alerts will appear on Home." else null,
        buttons = {
            if (done != null) {
                Text(
                    if (readPast) "Older alerts, up to six months, are read on this phone for Insights."
                    else "Only messages that arrive from now on are read. You can change this in Settings.",
                    style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.align(Alignment.CenterHorizontally),
                )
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
