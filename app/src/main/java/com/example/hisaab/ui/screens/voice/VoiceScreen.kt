package com.example.hisaab.ui.screens.voice

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.hisaab.ui.components.hugeText
import com.example.hisaab.ui.theme.RedFill
import com.example.hisaab.ui.theme.TealFill
import com.example.hisaab.ui.components.GlassMenuItem
import com.example.hisaab.ui.components.GlassMenu
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.data.model.Categories
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.voice.VoiceParser
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.DayDialog
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.IconTile
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.RoundButton
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.TimeWheelDialog
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.clockText
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.components.raised
import com.example.hisaab.ui.components.withTime
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.Fill
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Say one sentence about what you spent; each expense appears as a card, and only what is missing is asked for. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VoiceScreen(
    onDone: () -> Unit,
    onBack: () -> Unit,
    /** Opens the ordinary form, starting with whatever was understood. */
    onType: (amount: Long?, place: String?) -> Unit,
    vm: VoiceViewModel = appViewModel { _, app -> VoiceViewModel(app) },
) {
    val context = LocalContext.current
    var permissionBlocked by remember { mutableStateOf(false) }
    val sources by vm.sources.collectAsStateWithLifecycle()

    val listener = remember {
        SpeechListener(
            context,
            onHeard = { vm.partial = it; vm.lastPartial = it },
            onFinished = { text ->
                vm.listening = false
                vm.partial = ""
                if (text.isBlank()) { if (vm.message == null) vm.message = SpeechListener.NOTHING_HEARD } else vm.addText(text)
            },
            onProblem = { vm.message = it },
        )
    }
    DisposableEffect(Unit) { onDispose { listener.stop() } }

    fun begin() {
        if (!SpeechListener.available(context)) {
            vm.message = "No speech service on this phone. Type instead."
            return
        }
        vm.message = null
        vm.partial = ""
        vm.listening = true
        listener.start()
    }

    val askMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionBlocked = !granted
        if (granted) begin()
    }

    fun onMicTap() {
        if (vm.listening) { listener.finish(); return }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) begin() else askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(vm.saved) { if (vm.saved) onDone() }

    var showTyping by rememberSaveable { mutableStateOf(false) }
    // Keeps the Read it button on screen, above the keyboard, as the typed lines grow.
    val readIt = remember { BringIntoViewRequester() }
    LaunchedEffect(vm.typed.length, showTyping) { if (showTyping) readIt.bringIntoView() }

    ScreenColumn(Modifier.imePadding(), topBar = { HisaabTopBar("Add by voice", onBack) }) {
        if (vm.rows.isNotEmpty()) {
            Text(
                "${vm.rows.size} ${if (vm.rows.size == 1) "expense" else "expenses"}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 10.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite },
            )
            vm.rows.forEach { row ->
                DraftCard(row, sources, onRemove = { vm.remove(row) })
                Spacer(Modifier.height(10.dp))
            }
            PrimaryButton(
                "Save ${vm.rows.size} ${if (vm.rows.size == 1) "expense" else "expenses"}",
                { vm.save() },
                enabled = vm.allAmountsValid && !vm.tidying,
                icon = Icons.Outlined.Check,
            )
            if (vm.missingAmount > 0) Text("Add the missing amount to save.", style = MaterialTheme.typography.bodySmall, color = RedText, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(20.dp))
        } else if (!vm.listening && !vm.tidying) {
            Spacer(Modifier.height(8.dp))
            Example()
            Spacer(Modifier.height(28.dp))
        } else Spacer(Modifier.height(28.dp))

        // What to do right now, in one line that changes as the words come in.
        val prompt = when {
            vm.listening && vm.partial.isBlank() -> "Say the amount, then what for"
            vm.listening && VoiceParser.parse(vm.partial).none { it.amountMinor > 0 } -> "Now say the amount"
            vm.listening -> "Say the next one, or tap Done"
            vm.tidying -> "Tidying…"
            vm.rows.isNotEmpty() -> "Tap to add more"
            else -> "Tap and speak"
        }
        Text(
            prompt, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (vm.tidying) CircularProgressIndicator(Modifier.size(56.dp), color = Teal)
            else MicButton(vm.listening, small = vm.rows.isNotEmpty() && !vm.listening, onClick = ::onMicTap)
        }
        if (vm.partial.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("“${vm.partial}”", style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        if (vm.listening) {
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Done", { listener.finish() })
        }
        vm.message?.let {
            Spacer(Modifier.height(14.dp))
            InfoBox(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, tint = Amber, background = AmberTint)
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Fill in a form instead", { vm.understoodSoFar().let { (amount, place) -> onType(amount, place) } })
        }
        if (permissionBlocked) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Allow the microphone", {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            })
        }

        if (!vm.listening) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { showTyping = !showTyping }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (showTyping) "Hide typing" else "Type instead", color = Teal)
            }
            if (showTyping) {
                HisaabTextField(
                    value = vm.typed,
                    onValueChange = { vm.typed = it },
                    placeholder = "450 lunch, 200 rickshaw",
                    singleLine = false,
                    filled = false,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Type your expenses" },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Read it", { vm.addText(vm.typed); vm.typed = "" }, Modifier.bringIntoViewRequester(readIt), enabled = vm.typed.isNotBlank())
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

private val examples = listOf("450 lunch, 200 rickshaw", "800 petrol yesterday", "1,200 at Imtiaz")

/** A sentence to copy, changing every few seconds. */
@Composable
private fun Example() {
    val phase by rememberInfiniteTransition(label = "example").animateFloat(
        0f, examples.size.toFloat(), infiniteRepeatable(tween(examples.size * 3500, easing = LinearEasing), RepeatMode.Restart), label = "which",
    )
    Column(
        Modifier.fillMaxWidth().raised().padding(vertical = 22.dp, horizontal = 16.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Say it like this", style = MaterialTheme.typography.labelLarge, color = InkMuted)
        Box(contentAlignment = Alignment.Center) {
            // Every sentence takes up its room unseen, so the height never changes and nothing below jumps.
            examples.forEach { ExampleText(it, Modifier.alpha(0f).clearAndSetSemantics {}) }
            Crossfade(phase.toInt().coerceIn(0, examples.lastIndex), label = "sentence") { ExampleText(examples[it]) }
        }
    }
}

@Composable
private fun ExampleText(sentence: String, modifier: Modifier = Modifier) {
    Text("“$sentence”", modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
}

@Composable
private fun MicButton(listening: Boolean, small: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(if (small) 72.dp else 112.dp)
            .clip(CircleShape)
            .background(if (listening) RedFill else TealFill)
            .clickable(role = Role.Button, onClickLabel = if (listening) "Stop listening" else "Start listening", onClick = onClick)
            .semantics { contentDescription = if (listening) "Stop listening" else "Microphone" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (listening) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (small) 34.dp else 52.dp))
    }
}

/** One heard expense. Closed it reads as a payment; open, every part can be changed. */
@Composable
private fun DraftCard(row: DraftRow, sources: List<SourceEntity>, onRemove: () -> Unit) {
    // Decided once, so the box does not disappear while the amount is still being typed.
    val askAmount = remember(row.id) { row.amountMinor == null }
    val title = row.merchant.ifBlank { row.note }.ifBlank { "Expense" }
    Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconTile(categoryStyle(row.category).icon)
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(row.amountMinor?.let { formatMoney(it) } ?: "Amount missing", style = MaterialTheme.typography.titleMedium, color = if (row.amountMinor == null) RedText else Teal)
                    val from = sources.firstOrNull { it.id == row.sourceId && it.type != SourceType.CASH }?.let { " · ${it.displayName}" }.orEmpty()
                    Text("${row.category ?: "No category"} · ${dayText(row.occurredAt)}, ${clockText(row.occurredAt)}$from", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                }
                if (!hugeText()) DraftButtons(row, title, onRemove)
            }
            // With very large text the two buttons get their own line, so the words keep the full width.
            if (hugeText()) Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(10.dp)) { DraftButtons(row, title, onRemove) }
            if (askAmount || row.open) {
                HisaabTextField(
                    value = row.amountText,
                    onValueChange = { row.amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    placeholder = "How much?",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Amount in rupees" },
                )
            }
            if (row.category == null && !row.open) {
                Text("What was it for?", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Categories.all.forEach { c -> Chip(categoryStyle(c).icon, c, "Choose $c") { row.category = c } }
                }
            }
            if (row.open) Details(row, sources)
        }
    }
}

/** Change (or finish changing) one heard expense, and remove it. */
@Composable
private fun DraftButtons(row: DraftRow, title: String, onRemove: () -> Unit) {
    RoundButton(if (row.open) Icons.Outlined.Check else Icons.Outlined.Edit, if (row.open) "Finish changing $title" else "Change $title", { row.open = !row.open })
    RoundButton(Icons.Outlined.Close, "Remove $title", onRemove)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(row: DraftRow, sources: List<SourceEntity>) {
    var categoryOpen by remember { mutableStateOf(false) }
    var sourceOpen by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    HisaabTextField(
        value = row.merchant,
        onValueChange = { row.merchant = it },
        placeholder = "Paid to (optional)",
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Where the money was spent" },
    )
    HisaabTextField(
        value = row.note,
        onValueChange = { row.note = it },
        placeholder = "Note (optional)",
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "A note about this expense" },
    )
    Box {
        Chip(categoryStyle(row.category).icon, row.category ?: "Choose category", "Change the category", Icons.Outlined.KeyboardArrowDown) { categoryOpen = true }
        GlassMenu(categoryOpen, { categoryOpen = false }) {
            Categories.all.forEach { c ->
                GlassMenuItem(c, { row.category = c; categoryOpen = false }, categoryStyle(c).icon, selected = c == row.category)
            }
        }
    }
    Box {
        val name = sources.firstOrNull { it.id == row.sourceId }?.displayName ?: "Cash"
        Chip(Icons.Outlined.AccountBalanceWallet, "Paid from: $name", "Change where it was paid from", Icons.Outlined.KeyboardArrowDown) { sourceOpen = true }
        GlassMenu(sourceOpen, { sourceOpen = false }) {
            sources.forEach { s -> GlassMenuItem(s.displayName, { row.sourceId = s.id; sourceOpen = false }, selected = s.id == row.sourceId) }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(Icons.Outlined.CalendarToday, dayText(row.occurredAt), "Change the day") { pickDay = true }
        Chip(Icons.Outlined.Schedule, clockText(row.occurredAt), "Change the time") { pickTime = true }
    }
    if (pickDay) DayDialog(row.occurredAt, onDismiss = { pickDay = false }) { row.occurredAt = minOf(it, System.currentTimeMillis()); pickDay = false }
    if (pickTime) TimeWheelDialog(row.occurredAt, onDismiss = { pickTime = false }) { hour, minute ->
        row.occurredAt = minOf(withTime(row.occurredAt, hour, minute), System.currentTimeMillis())
        pickTime = false
    }
}

@Composable
private fun Chip(icon: ImageVector, text: String, action: String, trailing: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).background(Fill)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        if (trailing != null) { Spacer(Modifier.width(0.dp)); Icon(trailing, null, tint = InkMuted) }
    }
}

/** "Today", "Yesterday" or "Sat 24 Oct". */
private fun dayText(millis: Long, now: Long = System.currentTimeMillis()): String {
    fun day(ms: Long) = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return when (Math.round((day(now) - day(millis)) / (24.0 * 60 * 60 * 1000)).toInt()) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(millis))
    }
}
