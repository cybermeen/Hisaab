package com.example.hisaab.ui.screens.home

import com.example.hisaab.ui.theme.Appearance
import com.example.hisaab.ui.theme.OverBudgetRed
import com.example.hisaab.ui.theme.Hairline
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.components.frosted
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hisaab.R
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.Card
import com.example.hisaab.ui.components.CategoryBar
import com.example.hisaab.ui.components.CategoryBars
import com.example.hisaab.ui.components.CategoryBudgetDialog
import com.example.hisaab.ui.components.GlassScreen
import com.example.hisaab.ui.components.IconTile
import com.example.hisaab.ui.components.LocalBottomInset
import com.example.hisaab.ui.components.MonthPickerButton
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ProgressLine
import com.example.hisaab.ui.components.RowDivider
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.SectionHeader
import com.example.hisaab.ui.components.SettingsButton
import com.example.hisaab.ui.components.SmallButton
import com.example.hisaab.ui.components.ToCheckCard
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.captureStatusText
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.components.tourTarget
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.GreenText
import com.example.hisaab.ui.theme.InkMuted
import com.example.hisaab.ui.theme.Teal

/** Home: what was spent, what needs checking, the budget, and the latest payments. */
@Composable
fun HomeScreen(
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    onReviewClick: () -> Unit,
    onViewAllClick: () -> Unit,
    onCaptureStatusClick: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onBudgetClick: (monthKey: String) -> Unit,
    onTotalClick: () -> Unit,
    onAddUnreadable: (UnreadableInfo) -> Unit,
    viewModel: HomeViewModel = appViewModel { _, app -> HomeViewModel(app) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingBudget by remember { mutableStateOf<CategoryBar?>(null) }
    val showEmpty = !state.loading && !state.hasAnyTransactions && state.isCurrentMonth

    GlassScreen(topBar = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp).heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.ic_logo_wallet), contentDescription = null, modifier = Modifier.size(width = 38.dp, height = 32.dp))
            Spacer(Modifier.width(10.dp))
            Text("Hisaab", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).semantics { heading() })
            SettingsButton(onSettings)
        }
    }) { top ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Room for the header the page scrolls under (the 14 dp gap between items follows it).
            Spacer(Modifier.height(top - 14.dp))
            if (state.loading) {
                Box(Modifier.fillMaxWidth().padding(top = 96.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Teal, modifier = Modifier.semantics { contentDescription = "Loading your expenses" })
                }
                return@Column
            }
            CaptureLine(state, onCaptureStatusClick)
            state.notice?.let { notice ->
                NoticeCard(
                    notice,
                    onDismiss = { viewModel.dismissNotice(notice) },
                    onView = { viewModel.dismissNotice(notice); onTransactionClick(notice.txnId) },
                    onRemove = { viewModel.removeDuplicate(notice) },
                )
            }
            state.unreadable?.let { info ->
                UnreadableCard(info, onAdd = { viewModel.dismissUnreadable(); onAddUnreadable(info) }, onDismiss = viewModel::dismissUnreadable)
            }
            if (showEmpty) {
                EmptyHome(onAdd)
            } else {
                SpendCard(state, viewModel::selectMonth, onTotalClick) { onBudgetClick(state.month.key) }
                if (state.excluded.count > 0) {
                    ToCheckCard(state.excluded.count, state.excluded.amountMinor, onReviewClick, Modifier.tourTarget("check"))
                }
                Column {
                    SectionHeader("Recent", "See all", onViewAllClick)
                    Card {
                        if (state.recent.isEmpty()) Text("Nothing yet this month.", style = MaterialTheme.typography.bodyMedium, color = InkMuted, modifier = Modifier.padding(16.dp))
                        state.recent.forEachIndexed { i, row ->
                            if (i > 0) RowDivider()
                            TransactionRow(row, onClick = { onTransactionClick(row.txnId) })
                        }
                    }
                }
                if (state.breakdown.isNotEmpty()) {
                    Column {
                        SectionHeader("By category")
                        Card { CategoryBars(state.breakdown, onClick = { if (!it.grouped) editingBudget = it else onTotalClick() }, actionLabel = { if (it.grouped) "See every category" else "Set ${it.name} budget" }) }
                    }
                }
            }
            Spacer(Modifier.height(LocalBottomInset.current))
        }
    }

    editingBudget?.let { bar ->
        CategoryBudgetDialog(bar, onDismiss = { editingBudget = null }, onSave = { viewModel.setCategoryBudget(bar.name, it); editingBudget = null })
    }
}

/** Whether messages are being read (IR1): one quiet line while all is well, a card with a button when it is not. */
@Composable
private fun CaptureLine(state: HomeUiState, onClick: () -> Unit) {
    val text = captureStatusText(state.captureStatus, state.lastCaptureAt.takeIf { state.hasAnyTransactions })
    if (state.captureStatus == CaptureStatus.DISCONNECTED) {
        Card(onClick = onClick, onClickLabel = "Fix message reading") {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.WarningAmber, null, tint = Amber, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text("Reading stopped", style = MaterialTheme.typography.titleMedium)
                    state.captureIssueSince?.let {
                        Text(
                            "Since " + java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(it)),
                            style = MaterialTheme.typography.bodySmall, color = InkMuted,
                        )
                    }
                }
                SmallButton("Fix", onClick, primary = false)
            }
        }
        return
    }
    val (icon, tint) = when (state.captureStatus) {
        CaptureStatus.ACTIVE -> Icons.Outlined.CheckCircle to GreenText
        CaptureStatus.PAUSED -> Icons.Outlined.PauseCircleOutline to Amber
        else -> Icons.Outlined.WarningAmber to Amber
    }
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "See what Hisaab reads", onClick = onClick).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = InkMuted)
        Icon(Icons.Outlined.ChevronRight, null, tint = InkMuted, modifier = Modifier.size(18.dp))
    }
}

/** The focus of Home: the month, what was spent, how it went day by day, and what is left of the budget. */
@Composable
private fun SpendCard(state: HomeUiState, onMonth: (com.example.hisaab.util.MonthRange) -> Unit, onChart: () -> Unit, onBudget: () -> Unit) {
    val spent = formatMoney(state.spentMinor)
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .frosted(shape, 16.dp, Brush.linearGradient(PearlTint))
            // Colour showing through the pearl, all over the card.
            .drawBehind {
                PearlColours.forEach { (colour, place, reach) ->
                    val centre = Offset(size.width * place.x, size.height * place.y)
                    val radius = size.width * reach
                    drawCircle(Brush.radialGradient(listOf(colour, colour.copy(alpha = 0f)), centre, radius), radius, centre)
                }
            },
    ) {
        Column(Modifier.clickable(role = Role.Button, onClickLabel = "See the spending chart", onClick = onChart).padding(start = 22.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Spent", style = MaterialTheme.typography.titleMedium, color = InkMuted, modifier = Modifier.weight(1f))
                MonthPickerButton(state.month, onMonth)
            }
            Text(heroAmount(spent), color = Ink, maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "Total spent $spent" })
            if (state.transfers.count > 0) {
                Text("${formatMoney(state.transfers.amountMinor)} moved between your accounts", style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
            DayBars(state.daily, state.dayOfMonth, Modifier.padding(top = 12.dp, end = 6.dp).fillMaxWidth().height(52.dp))
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("See chart", style = MaterialTheme.typography.labelLarge, color = Teal)
                Icon(Icons.Outlined.ChevronRight, null, tint = Teal, modifier = Modifier.size(20.dp))
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = Hairline)
        BudgetLine(state, onBudget)
    }
}

/** One bar for each day of the month: days gone by are clear, the chosen day is solid, days to come are faint. */
@Composable
private fun DayBars(daily: List<Long>, today: Int, modifier: Modifier) {
    val largest = daily.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Canvas(modifier) {
        if (daily.isEmpty()) return@Canvas
        val slot = size.width / daily.size
        val width = slot * 0.62f
        daily.forEachIndexed { i, amount ->
            val height = (size.height * (amount.toFloat() / largest)).coerceAtLeast(width)
            val alpha = when {
                i + 1 == today -> 1f
                i + 1 > today -> 0.14f
                amount == 0L -> 0.22f
                else -> 0.5f
            }
            drawRoundRect(
                Teal.copy(alpha = alpha),
                topLeft = Offset(i * slot + (slot - width) / 2, size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2),
            )
        }
    }
}

/** The month's budget, at the foot of the spending card: set it here, and see what is left. */
@Composable
private fun BudgetLine(state: HomeUiState, onClick: () -> Unit) {
    val budget = state.budgetMinor
    val tap = Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (budget == null) "Set a monthly budget" else "Change the budget", onClick = onClick)
    if (budget == null) {
        Row(tap.padding(start = 22.dp, end = 16.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.AccountBalanceWallet, null, tint = Ink)
            Text("Monthly budget", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
            SmallButton("Set", onClick, primary = false)
        }
        return
    }
    val left = budget - state.spentMinor
    val over = left < 0
    val daysLeft = (state.daysInMonth - state.dayOfMonth).coerceAtLeast(0)
    Column(tap.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (over) Icon(Icons.Outlined.WarningAmber, null, tint = OverBudgetRed, modifier = Modifier.size(22.dp))
            Text(
                if (over) "Over budget by ${formatMoney(-left)}" else "${formatMoney(left)} left",
                style = MaterialTheme.typography.titleLarge,
                color = if (over) OverBudgetRed else Ink,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Outlined.Edit, contentDescription = null, tint = InkMuted, modifier = Modifier.size(20.dp))
        }
        ProgressLine(if (budget > 0) state.spentMinor.toFloat() / budget else 0f, if (over) OverBudgetRed else Teal, height = 10.dp)
        Text(
            "Budget ${formatMoney(budget)}" + when {
                !state.isCurrentMonth -> ""
                daysLeft == 0 -> " · Last day"
                else -> " · $daysLeft day${if (daysLeft == 1) "" else "s"} left"
            },
            style = MaterialTheme.typography.bodySmall, color = InkMuted,
        )
    }
}

/** The spending card's pearl glass: whiter than the cards around it, tinted so that no part of it is plain white. */
private val PearlTint: List<Color>
    get() = if (Appearance.dark) listOf(Color(0x8C1B3A40), Color(0x7A262B4C), Color(0x8C3A2440))
    else listOf(Color(0xA8EAFBF7), Color(0x94EEF0FF), Color(0xA8FDEBF4))

/** The colours in the pearl: each with the point it spreads from (as parts of the card) and how far (of the width). */
private val PearlColours: List<Triple<Color, Offset, Float>>
    get() = if (Appearance.dark) NightColours else DayColours

private val DayColours = listOf(
    Triple(Color(0x8A5FDCCB), Offset(0.08f, 0.24f), 0.62f),
    Triple(Color(0x7A92AAFF), Offset(0.58f, 0.34f), 0.6f),
    Triple(Color(0x7AFF9BCB), Offset(1.0f, 0.2f), 0.56f),
    Triple(Color(0x66B59CFF), Offset(0.88f, 0.8f), 0.62f),
    Triple(Color(0x5C79D6F0), Offset(0.12f, 0.88f), 0.6f),
    Triple(Color(0x52FFC2A0), Offset(0.52f, 1.0f), 0.5f),
)

private val NightColours = listOf(
    Triple(Color(0x661FA896), Offset(0.08f, 0.24f), 0.62f),
    Triple(Color(0x523F62D8), Offset(0.58f, 0.34f), 0.6f),
    Triple(Color(0x47C04C8C), Offset(1.0f, 0.2f), 0.56f),
    Triple(Color(0x4D7658D0), Offset(0.88f, 0.8f), 0.62f),
    Triple(Color(0x38248FB4), Offset(0.12f, 0.88f), 0.6f),
    Triple(Color(0x29B8704A), Offset(0.52f, 1.0f), 0.5f),
)

/** Big rupee amount with the paisa a little smaller, e.g. "Rs 18,420" + ".00". */
private fun heroAmount(formatted: String): AnnotatedString {
    val dot = formatted.lastIndexOf('.')
    return buildAnnotatedString {
        withStyle(SpanStyle(fontSize = 46.sp, fontWeight = FontWeight.Bold)) {
            append(if (dot >= 0) formatted.substring(0, dot) else formatted)
        }
        if (dot >= 0) {
            withStyle(SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)) { append(formatted.substring(dot)) }
        }
    }
}

/** A note about something just added: either it landed in an earlier month, or it may duplicate another entry. */
@Composable
private fun NoticeCard(notice: HomeNotice, onDismiss: () -> Unit, onView: () -> Unit, onRemove: () -> Unit) {
    Card {
        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Amber)
            Text(notice.text, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth().padding(end = 6.dp)) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (notice.isDuplicate) "Keep both" else "Dismiss", color = InkMuted) }
            if (notice.isDuplicate) {
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove this one", color = Teal, fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onView, modifier = Modifier.heightIn(min = 48.dp)) { Text("View", color = Teal, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** A one-time prompt after a message from a selected source could not be understood (7.2 case 2). */
@Composable
private fun UnreadableCard(info: UnreadableInfo, onAdd: () -> Unit, onDismiss: () -> Unit) {
    Card {
        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Amber)
            val found = listOfNotNull(info.amountMinor?.let { formatMoney(it) }, info.merchant).joinToString(" at ")
            Text(
                (if (info.isTest) "Could not read a test message from ${info.sourceName}." else "Could not read a message from ${info.sourceName}.") +
                    if (found.isNotEmpty()) " Found $found." else "",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth().padding(end = 6.dp)) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Dismiss", color = InkMuted) }
            TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add it", color = Teal, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Nothing recorded yet: a picture, a few words and one button. */
@Composable
private fun EmptyHome(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        IconTile(Icons.AutoMirrored.Outlined.ReceiptLong, size = 96.dp, background = MaterialTheme.colorScheme.surface)
        Text("No expenses yet", style = MaterialTheme.typography.titleLarge)
        Text("Bank messages show up by themselves.", style = MaterialTheme.typography.bodyMedium, color = InkMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Add cash expense", onClick = onAdd)
    }
}
