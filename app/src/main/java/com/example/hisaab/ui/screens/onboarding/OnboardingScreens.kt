package com.example.hisaab.ui.screens.onboarding

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import com.example.hisaab.ui.theme.TealFill
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.QuestionMark
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hisaab.HisaabApplication
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.HisaabSwitch
import com.example.hisaab.ui.components.HisaabTopBar
import com.example.hisaab.ui.components.IconTile
import com.example.hisaab.ui.components.ListRow
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.raised
import com.example.hisaab.ui.screens.reads.NotificationAccessRow
import com.example.hisaab.ui.screens.reads.SmsAccessRow
import com.example.hisaab.ui.screens.reads.findActivity
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealTint
import com.example.hisaab.ui.theme.TrackGrey
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Welcome: three short moving pictures

private data class DemoPage(val title: String, val spoken: String)

private val demoPages = listOf(
    DemoPage("Bank alerts add themselves", "A bank message turns into a payment in your list."),
    DemoPage("Say it, or type it", "Press the plus button and say 450 lunch. It becomes a payment."),
    DemoPage("You check the unclear transactions", "A payment Hisaab is unsure about waits until you confirm it."),
)

@Composable
fun WelcomeScreen(onNext: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    // Starting over (for example after "Delete all data") saves the built-in sources again.
    LaunchedEffect(Unit) { vm.reload() }
    val pager = rememberPagerState { demoPages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == demoPages.lastIndex

    Column(Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.example.hisaab.R.drawable.ic_logo_wallet), contentDescription = null, modifier = Modifier.size(width = 36.dp, height = 31.dp))
            Spacer(Modifier.width(8.dp))
            Text("Hisaab", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onNext) { Text("Skip", color = Teal) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // The picture is described in one sentence for screen readers; its parts are not read one by one.
                Box(Modifier.fillMaxWidth().height(300.dp).clearAndSetSemantics { contentDescription = demoPages[page].spoken }, contentAlignment = Alignment.Center) {
                    // The picture is a drawing of the app, so its words grow only as far as the drawing has room.
                    // The sentence under it follows the phone's text size in full.
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
                        when (page) {
                            0 -> AlertDemo()
                            1 -> AddDemo()
                            else -> CheckDemo()
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(demoPages[page].title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics(mergeDescendants = true) { contentDescription = "Picture ${pager.currentPage + 1} of ${demoPages.size}" },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            repeat(demoPages.size) { Box(Modifier.size(width = if (it == pager.currentPage) 22.dp else 8.dp, height = 8.dp).clip(CircleShape).background(if (it == pager.currentPage) Teal else TrackGrey)) }
        }
        PrimaryButton(if (last) "Get started" else "Next", { if (last) onNext() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } })
        Spacer(Modifier.height(16.dp))
    }
}

/** A value that runs from 0 to 1 again and again. With animations switched off it rests at 1, showing the finished picture. */
@Composable
private fun demoPhase(): Float {
    val phase by rememberInfiniteTransition(label = "demo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    return phase
}

/** 0 before [from], then rising to 1 over a short time. */
private fun appear(phase: Float, from: Float) = ((phase - from) / 0.15f).coerceIn(0f, 1f)

@Composable
private fun AlertDemo() {
    val p = demoPhase()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Bubble(Icons.Outlined.Sms, "HBL: Rs 450 paid at Chai Khana", Modifier.alpha(appear(p, 0.05f)))
        Icon(Icons.Outlined.KeyboardArrowDown, null, tint = Teal, modifier = Modifier.size(36.dp).alpha(appear(p, 0.3f)))
        DemoPayment(Icons.Outlined.LocalCafe, "Chai Khana", "Rs 450", Modifier.alpha(appear(p, 0.45f)).scale(0.9f + 0.1f * appear(p, 0.45f)))
    }
}

@Composable
private fun AddDemo() {
    val p = demoPhase()
    // The button is pressed first, then the two choices, then the spoken words and the payment they become.
    val press = if (p < 0.2f) 1f - 0.15f * kotlin.math.sin(p / 0.2f * Math.PI).toFloat() else 1f
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.scale(press).size(72.dp).clip(CircleShape).background(TealFill), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        Row(Modifier.alpha(appear(p, 0.2f)), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            IconTile(Icons.Outlined.Mic, size = 56.dp, tint = Teal, background = TealTint)
            IconTile(Icons.Outlined.Keyboard, size = 56.dp, background = MaterialTheme.colorScheme.surface)
        }
        Bubble(Icons.Outlined.Mic, "“450 lunch”", Modifier.alpha(appear(p, 0.4f)))
        DemoPayment(Icons.Outlined.LocalCafe, "Lunch", "Rs 450", Modifier.alpha(appear(p, 0.6f)))
    }
}

@Composable
private fun CheckDemo() {
    val p = demoPhase()
    val checked = appear(p, 0.6f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(contentAlignment = Alignment.Center) {
            DemoPayment(Icons.Outlined.QuestionMark, "Unsure", "Rs 1,200", Modifier.alpha(1f - checked), AmberTint, Amber)
            DemoPayment(Icons.Outlined.Check, "Counted", "Rs 1,200", Modifier.alpha(checked), TealTint, Teal)
        }
        Box(
            Modifier.scale(if (p in 0.45f..0.6f) 0.92f else 1f).alpha(appear(p, 0.2f)).clip(CircleShape).background(TealFill).padding(horizontal = 28.dp, vertical = 12.dp),
        ) { Text("Confirm", style = MaterialTheme.typography.titleMedium, color = Color.White) }
    }
}

@Composable
private fun Bubble(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(modifier.raised().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = InkMuted)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun DemoPayment(icon: ImageVector, name: String, amount: String, modifier: Modifier, tile: Color? = null, tint: Color? = null) {
    Row(modifier.width(260.dp).raised().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (tile != null && tint != null) IconTile(icon, tint = tint, background = tile) else IconTile(icon)
        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(amount, style = MaterialTheme.typography.titleMedium)
    }
}

// ---------------------------------------------------------------- Allow: everything on one page

@Composable
fun AllowScreen(onBack: () -> Unit, onChooseBanks: () -> Unit, onDone: () -> Unit, vm: OnboardingViewModel = onboardingViewModel()) {
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val readPast by vm.readPastMessages.collectAsStateWithLifecycle()
    val aiReader by vm.aiReader.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }

    Column(Modifier.fillMaxSize()) {
        HisaabTopBar("Read your alerts", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding)) {
            Row(Modifier.padding(bottom = 12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lock, null, tint = InkMuted, modifier = Modifier.size(18.dp))
                Text("Saved only on your phone. Personal messages are never read.", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
            Card {
                SmsAccessRow(permissions.smsGranted, vm::refreshPermissions)
                RowDivider()
                NotificationAccessRow(permissions.notificationAccessGranted)
            }
            Spacer(Modifier.height(12.dp))
            Card {
                val banks = sources.filter { it.type != SourceType.CASH }
                ListRow(
                    Icons.Outlined.AccountBalance, "Banks and wallets",
                    subtitle = banks.count { it.enabled }.let { on -> if (on == banks.size) "All on" else "$on on" },
                    onClick = onChooseBanks,
                )
                RowDivider()
                ListRow(Icons.Outlined.History, "Past messages", subtitle = "Add older payments too", trailing = {
                    HisaabSwitch(readPast, vm::setReadPastMessages, "Read past messages")
                })
                if (vm.aiReaderAvailable) {
                    RowDivider()
                    // Says what is sent, because turning this on sends text off the phone.
                    ListRow(Icons.Outlined.AutoAwesome, "AI help", subtitle = "Better reading and voice. Sends text to Groq, numbers hidden.", trailing = {
                        HisaabSwitch(aiReader, vm::setAiReader, "AI help")
                    })
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.padding(start = ScreenPadding, end = ScreenPadding, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton("Start", { vm.start(onDone) })
            TextButton(onClick = { vm.useCashOnly(onDone) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cash only for now", color = Teal) }
        }
    }
}

/** One ViewModel for both set-up pages, tied to the activity so it outlives the move from one to the other. */
@Composable
fun onboardingViewModel(): OnboardingViewModel {
    val owner = LocalContext.current.findActivity() as ComponentActivity
    return viewModel(
        viewModelStoreOwner = owner,
        factory = viewModelFactory { initializer { OnboardingViewModel(this[APPLICATION_KEY] as HisaabApplication) } },
    )
}
