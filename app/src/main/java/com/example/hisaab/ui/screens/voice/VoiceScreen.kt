package com.example.hisaab.ui.screens.voice

import java.text.SimpleDateFormat
import java.util.TimeZone
import java.util.Locale
import java.util.Date
import java.util.Calendar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.hisaab.data.model.Categories
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabTextField
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.InfoBox
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenColumn
import com.example.hisaab.ui.components.SecondaryButton
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.PanelBlue
import com.example.hisaab.ui.theme.RedText
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint

/** Speak or type several cash expenses at once. Each one is checked here before anything is saved. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VoiceScreen(onDone: () -> Unit, onBack: () -> Unit, vm: VoiceViewModel = appViewModel { _, app -> VoiceViewModel(app) }) {
    val context = LocalContext.current
    var permissionBlocked by remember { mutableStateOf(false) }

    val listener = remember {
        SpeechListener(
            context,
<<<<<<< HEAD
            onPartial = { vm.partial = it },
            onResult = { vm.addText(it) },
            onProblem = { text, offline -> vm.message = text; vm.offlineUnavailable = offline },
            onStopped = { vm.listening = false; vm.partial = "" },
=======
            onHeard = { vm.partial = it },
            onFinished = { text ->
                vm.listening = false
                vm.partial = ""
                if (text.isBlank()) { if (vm.message == null) vm.message = SpeechListener.NOTHING_HEARD } else vm.addText(text)
            },
            onProblem = { vm.message = it },
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
        )
    }
    DisposableEffect(Unit) { onDispose { listener.stop() } }

<<<<<<< HEAD
    fun begin(offlineOnly: Boolean = true) {
        if (!SpeechListener.available(context)) {
            vm.message = "This phone has no speech service installed. Type your expenses below instead."
            return
        }
        vm.message = null
        vm.offlineUnavailable = false
        vm.listening = true
        listener.start(offlineOnly)
=======
    fun begin() {
        if (!SpeechListener.available(context)) {
            vm.message = "No speech service on this phone. Type instead."
            return
        }
        vm.message = null
        vm.partial = ""
        vm.listening = true
        listener.start()
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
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

    var showTips by rememberSaveable { mutableStateOf(false) }
    var showTyping by rememberSaveable { mutableStateOf(false) }
    // Keeps the Read it button on screen, above the keyboard, as the typed lines grow.
    val readIt = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(vm.typed.length, showTyping) { if (showTyping) readIt.bringIntoView() }

<<<<<<< HEAD
    ScreenColumn(Modifier.imePadding(), topBar = { HisaabTopBar("Speak your expenses", onBack) }) {
        Text("Say the amount, the place, then the category.", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Say “category” before the category, and “next” between expenses:",
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
        )
        Text(
            "“500 Imtiaz category shopping, next, 300 Careem category transport”",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
=======
    ScreenColumn(Modifier.imePadding(), topBar = { HisaabTopBar("Add by voice", onBack) }) {
        Text("Say what you spent", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Step(1, "Tap the microphone and speak. It listens until you tap Done.")
        Spacer(Modifier.height(8.dp))
        Step(2, "Say the amount and what it was for. Say “next” between expenses.")
        Spacer(Modifier.height(10.dp))
        Text("For example:", style = MaterialTheme.typography.bodySmall, color = InkMuted)
        Text(
            "“2500 electricity bill, next, 500 petrol, next, 800 Imtiaz”",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "The shop is optional. You can add a day or time: “yesterday”, “at 8 pm”.",
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
            modifier = Modifier.padding(top = 2.dp),
        )
        TextButton(onClick = { showTips = !showTips }, contentPadding = PaddingValues(0.dp)) {
            Text(if (showTips) "Hide tips" else "More tips", color = Teal)
        }
        if (showTips) {
            Tips()
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(12.dp))

        MicButton(vm.listening, ::onMicTap)
        Spacer(Modifier.height(8.dp))
        Text(
<<<<<<< HEAD
            if (vm.listening) "Listening… tap again when you are done" else "Tap to speak",
=======
            if (vm.listening) "Listening… tap Done when you have finished" else "Tap the microphone to start",
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (vm.partial.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("“${vm.partial}”", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
<<<<<<< HEAD
=======
        if (vm.listening) {
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Done", { listener.finish() }, Modifier.fillMaxWidth())
        }
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
        vm.message?.let {
            Spacer(Modifier.height(12.dp))
            InfoBox(it, tint = RedText, background = Color(0xFFFCE4E8))
        }
<<<<<<< HEAD
        if (vm.offlineUnavailable) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Open voice settings", {
                runCatching { context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                    .onFailure { vm.message = "Open your phone's Settings, then Language and input, then Speech, to install the offline pack." }
            }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Use online speech this once", { begin(offlineOnly = false) }, Modifier.fillMaxWidth())
            Text(
                "Online speech lets your phone's speech service send the audio to Google for that attempt. Hisaab itself still never keeps it.",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
=======
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
        if (permissionBlocked) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Open Settings to allow the microphone", {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }, Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { showTyping = !showTyping }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showTyping) "Hide typing" else "Type instead", color = Teal)
        }
        if (showTyping) {
<<<<<<< HEAD
            Text("One expense per line: amount, place, category, with commas between. For example 500, Imtiaz, Shopping. Press Enter for the next one.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
=======
            Text("One expense per line: amount, then what it was for. Example: 2500, Electricity Bill. Press Enter for the next line.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
            Spacer(Modifier.height(8.dp))
            HisaabTextField(
                value = vm.typed,
                onValueChange = { vm.typed = it },
                placeholder = "Type your expenses here",
                singleLine = false,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Type your expenses" },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Read it", { vm.addText(vm.typed); vm.typed = "" }, Modifier.fillMaxWidth().bringIntoViewRequester(readIt), enabled = vm.typed.isNotBlank())
        }

        if (vm.rows.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(
                "${vm.rows.size} ${if (vm.rows.size == 1) "expense" else "expenses"} heard",
                style = MaterialTheme.typography.titleMedium,
            )
<<<<<<< HEAD
            Text("Check each one. Change anything that is wrong before saving.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
=======
            Text("Check each one before saving.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
            Spacer(Modifier.height(8.dp))
            vm.rows.forEach { row ->
                DraftCard(row, onRemove = { vm.remove(row) })
                Spacer(Modifier.height(10.dp))
            }
            if (vm.missingCategory > 0) {
                InfoBox(
<<<<<<< HEAD
                    "${vm.missingCategory} ${if (vm.missingCategory == 1) "expense has" else "expenses have"} no category yet. " +
                        "Pick one above, or save anyway and choose later in Review.",
=======
                    "${vm.missingCategory} without a category. Pick one, or choose later in Review.",
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
                )
                Spacer(Modifier.height(10.dp))
            }
            PrimaryButton(
                "Save ${vm.rows.size} ${if (vm.rows.size == 1) "expense" else "expenses"}",
                { vm.save() },
                Modifier.fillMaxWidth(),
                enabled = vm.allAmountsValid,
            )
            if (!vm.allAmountsValid) Text("Every expense needs an amount above zero.", style = MaterialTheme.typography.bodySmall, color = RedText, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Start over", { vm.startOver() }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun Tips() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
<<<<<<< HEAD
        Step(1, "Speak clearly and pause briefly between expenses. The category is one of Food, Transport, Bills, Shopping, Healthcare, Subscriptions, Entertainment or Other.")
        Step(2, "Say “yesterday”, “3 days ago” or a weekday such as “Monday” to date an expense. Otherwise it is saved as today.")
        Step(3, "Amounts can be digits or words: “1,200” or “twelve hundred”.")
        Step(4, "You can fix anything in the list before it is saved.")
        Text(
            "Hisaab never records or keeps your voice. Your phone's own speech service turns it into text, and Hisaab asks it to work offline. Hisaab itself has no internet access.",
=======
        Step(1, "Amounts can be digits or words: “1,200” or “twelve hundred”.")
        Step(2, "Known shops (Imtiaz, Careem) and words like “petrol” or “electricity bill” fill in the category.")
        Step(3, "To set the category, say “category” and its name: “500 Zaitoon category food”.")
        Step(4, "For an earlier day, say “yesterday”, “3 days ago” or “Monday”.")
        Step(5, "You can edit anything in the list before saving.")
        Text(
            "Speech is turned into text by your phone's speech service, which usually sends audio to Google. Hisaab keeps only the text. Everything else stays on your phone.",
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
            style = MaterialTheme.typography.bodySmall,
            color = InkMuted,
        )
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(TealTint), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = Teal, fontWeight = FontWeight.Bold)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MicButton(listening: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(if (listening) RedText else Teal)
                .clickable(role = Role.Button, onClickLabel = if (listening) "Stop listening" else "Start listening", onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (listening) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
    }
}

@Composable
private fun DraftCard(row: DraftRow, onRemove: () -> Unit) {
    Card(border = true) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HisaabTextField(
                    value = row.merchant,
                    onValueChange = { row.merchant = it },
                    placeholder = "Where? (optional)",
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Where the money was spent" },
                )
                IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove this expense")
                }
            }
            HisaabTextField(
                value = row.note,
                onValueChange = { row.note = it },
                placeholder = "Note (optional)",
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "A note about this expense" },
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HisaabTextField(
                    value = row.amountText,
                    onValueChange = { row.amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    placeholder = "Amount",
                    leading = null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(116.dp).semantics { contentDescription = "Amount in rupees" },
                )
                CategoryMenu(row, Modifier.weight(1f))
            }
            DateLine(row)
        }
    }
}

@Composable
private fun CategoryMenu(row: DraftRow, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val chosen = row.category
    val style = categoryStyle(chosen)
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (chosen == null) Color(0xFFFFF1D6) else PanelBlue)
                .clickable(role = Role.DropdownList, onClickLabel = "Choose a category") { open = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chosen != null) Icon(style.icon, null, tint = style.color, modifier = Modifier.size(20.dp))
            Text(chosen ?: "Choose category", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = InkMuted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Categories.all.forEach { c ->
                val s = categoryStyle(c)
                DropdownMenuItem(
                    text = { Text(c) },
                    leadingIcon = { Icon(s.icon, null, tint = s.color) },
                    onClick = { row.category = c; open = false },
                )
            }
        }
    }
}


/** When the expense happened, always shown so a spoken day or time is visibly understood. Tap to change the day. */
@Composable
private fun DateLine(row: DraftRow) {
    var picking by remember { mutableStateOf(false) }
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = "Change the day") { picking = true }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.CalendarMonth, null, tint = Teal, modifier = Modifier.size(18.dp))
        Text(whenLabel(row.occurredAt), style = MaterialTheme.typography.bodyMedium)
        Text("Change", style = MaterialTheme.typography.labelLarge, color = Teal)
    }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = row.occurredAt)
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        val keep = Calendar.getInstance().apply { timeInMillis = row.occurredAt }
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                        val result = Calendar.getInstance().apply {
                            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), keep.get(Calendar.HOUR_OF_DAY), keep.get(Calendar.MINUTE), 0)
                        }
                        row.occurredAt = minOf(result.timeInMillis, System.currentTimeMillis())
                    }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

/** "Today, 8:30 pm", "Yesterday, 1:00 pm" or "Sat 24 Oct, 8:30 pm". */
private fun whenLabel(millis: Long, now: Long = System.currentTimeMillis()): String {
    fun day(ms: Long) = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val apart = Math.round((day(now) - day(millis)) / (24.0 * 60 * 60 * 1000)).toInt()
    val dayText = when (apart) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(millis))
    }
    return dayText + ", " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}
