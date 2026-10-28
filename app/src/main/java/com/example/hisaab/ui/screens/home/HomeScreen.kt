package com.example.hisaab.ui.screens.home

import com.example.hisaab.ui.components.CategoryBars
import com.example.hisaab.ui.components.CategoryBudgetDialog
import com.example.hisaab.ui.components.HeroCard
import com.example.hisaab.ui.components.CategoryBar
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.ActionBanner
import com.example.hisaab.ui.components.SectionLink
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.CaptureStatusChip
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.MonthPickerButton
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.captureStatusText
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.Berry
import com.example.hisaab.ui.theme.OverBudgetRed
import com.example.hisaab.ui.theme.OverBudgetRedOnDark
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealMint
import com.example.hisaab.util.MonthRange


@Composable
fun HomeScreen(
    onAddType: (category: String?) -> Unit,
    onAddSpeak: () -> Unit,
    onReviewClick: () -> Unit,
    onViewAllClick: () -> Unit,
    onCaptureStatusClick: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onBudgetClick: () -> Unit,
    onTotalClick: () -> Unit,
    onAddUnreadable: (UnreadableInfo) -> Unit,
    viewModel: HomeViewModel = appViewModel { _, app -> HomeViewModel(app) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<CategoryBar?>(null) }
    val showEmpty = !state.loading && !state.hasAnyTransactions && state.isCurrentMonth

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding),
        ) {
            Header(state, onMonthSelected = viewModel::selectMonth)
            if (!state.loading) {
                Spacer(Modifier.height(4.dp))
                val issueSince = state.captureIssueSince
                if (issueSince == null) CaptureStatusChip(
                    state.captureStatus,
                    captureStatusText(state.captureStatus, state.lastCaptureAt.takeIf { state.hasAnyTransactions }),
                    onClick = onCaptureStatusClick,
                )
                issueSince?.let { since ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = Amber, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Capture paused since " + java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(since)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Amber,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onCaptureStatusClick, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reconnect", color = Amber, fontWeight = FontWeight.Bold) }
                    }
                }
                state.notice?.let { notice ->
                    Spacer(Modifier.height(12.dp))
                    NoticeBanner(
                        notice,
                        onDismiss = { viewModel.dismissNotice(notice) },
                        onView = { viewModel.dismissNotice(notice); onTransactionClick(notice.txnId) },
                        onRemove = { viewModel.removeDuplicate(notice) },
                    )
                }
                state.unreadable?.let { info ->
                    Spacer(Modifier.height(12.dp))
                    UnreadablePrompt(info, onAdd = { viewModel.dismissUnreadable(); onAddUnreadable(info) }, onDismiss = viewModel::dismissUnreadable)
                }
            }
            Spacer(Modifier.height(16.dp))

            if (state.loading) {
                Box(Modifier.fillMaxWidth().padding(top = 96.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Teal, modifier = Modifier.semantics { contentDescription = "Loading your transactions" })
                }
            } else if (showEmpty) {
                EmptyHome(onAddClick = { showAdd = true }, onCaptureStatusClick = onCaptureStatusClick)
            } else {
                TotalCard(state, onBudgetClick, onTotalClick)
                if (state.excluded.count > 0) {
                    Spacer(Modifier.height(12.dp))
                    ReviewBanner(state, onClick = onReviewClick)
                }
                Spacer(Modifier.height(20.dp))
                CategorySection(state, onSeeAll = onTotalClick)
                Spacer(Modifier.height(20.dp))
                RecentSection(state, onViewAllClick, onTransactionClick)
                if (state.breakdown.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    Text("Where your money went", style = MaterialTheme.typography.titleMedium)
                    Text("Tap a category to set its budget", style = MaterialTheme.typography.bodySmall, color = com.example.hisaab.ui.theme.InkMuted)
                    Spacer(Modifier.height(8.dp))
                    CategoryBars(
                        state.breakdown,
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 16.dp, vertical = 8.dp),
                        onClick = { editingBudget = it },
                    )
                }
                Spacer(Modifier.height(96.dp)) // room for the floating button
            }
        }

        FloatingActionButton(
            onClick = { showAdd = true },
            shape = CircleShape,
            containerColor = Berry,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(ScreenPadding),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add a cash expense")
        }
    }

    editingBudget?.let { bar ->
        CategoryBudgetDialog(bar, onDismiss = { editingBudget = null }, onSave = { viewModel.setCategoryBudget(bar.name, it); editingBudget = null })
    }

    if (showAdd) {
        AddSheet(
            recentCategories = state.recentCategories,
            onDismiss = { showAdd = false },
            onType = { category -> showAdd = false; onAddType(category) },
            onSpeak = { showAdd = false; onAddSpeak() },
        )
    }
}

@Composable
private fun Header(state: HomeUiState, onMonthSelected: (MonthRange) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.example.hisaab.R.drawable.ic_logo_wallet), contentDescription = null, modifier = Modifier.size(width = 40.dp, height = 34.dp))
        Spacer(Modifier.width(8.dp))
        Text("Hisaab", style = MaterialTheme.typography.headlineMedium, color = Teal)
        Spacer(Modifier.weight(1f))
        if (!state.loading) MonthPickerButton(state.month, onMonthSelected)
    }
}

/** A note about something just added: either it landed in an earlier month, or it may duplicate another entry. */
@Composable
private fun NoticeBanner(notice: HomeNotice, onDismiss: () -> Unit, onView: () -> Unit, onRemove: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberTint).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Amber)
            Text(notice.text, style = MaterialTheme.typography.bodyMedium, color = Amber)
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (notice.isDuplicate) "Keep both" else "Dismiss", color = Amber) }
            if (notice.isDuplicate) {
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove this one", color = Amber, fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onView, modifier = Modifier.heightIn(min = 48.dp)) { Text("View", color = Amber, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** A one-time prompt after a message from a selected source could not be understood (7.2 case 2). */
@Composable
private fun UnreadablePrompt(info: UnreadableInfo, onAdd: () -> Unit, onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberTint).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Amber)
            val found = listOfNotNull(info.amountMinor?.let { formatMoney(it) }, info.merchant).joinToString(" at ")
            Text(
                (if (info.isTest) "Could not read a test message from ${info.sourceName}." else "Could not read a message from ${info.sourceName}.") + if (found.isNotEmpty()) " Found $found." else "", style = MaterialTheme.typography.bodyMedium, color = Amber)
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Dismiss", color = Amber) }
            TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add manually", color = Amber, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun TotalCard(state: HomeUiState, onBudgetClick: () -> Unit, onClick: () -> Unit) {
    val spent = formatMoney(state.spentMinor)
    val budget = state.budgetMinor
    val description = buildString {
        append("Total spent $spent")
        if (budget != null) append(" of ${formatMoney(budget)} budget")
    }
    HeroCard(
        modifier = Modifier
            .clickable(role = Role.Button, onClickLabel = "Open insights", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "TOTAL SPENT",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
                letterSpacing = 0.4.sp,
                modifier = Modifier.weight(1f),
            )
            // Tells you the card opens Insights.
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = Color.White)
        }
        Text(
            text = heroAmount(spent),
            color = Color.White,
            maxLines = 1,
            softWrap = false,
        )
        if (budget == null) {
            Text("No budget set", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
            TextButton(onClick = onBudgetClick, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Set a monthly budget", color = TealMint, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text("of ${formatMoney(budget)} budget", style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Spacer(Modifier.height(12.dp))
            val fraction = if (budget > 0) (state.spentMinor.toFloat() / budget).coerceIn(0f, 1f) else 0f
            val over = state.spentMinor > budget
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(if (over) OverBudgetRedOnDark else TealMint)
                        // Diagonal stripes on top of the colour, so being over budget never depends on telling two colours apart.
                        .drawWithContent {
                            drawContent()
                            if (over) {
                                var x = -size.height
                                while (x < size.width) {
                                    drawLine(Color.Black.copy(alpha = 0.35f), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = 3f)
                                    x += 12f
                                }
                            }
                        },
                )
            }
            Spacer(Modifier.height(8.dp))
            val percent = if (budget > 0) (state.spentMinor * 100 / budget).toInt() else 0
            val daysLeft = (state.daysInMonth - state.dayOfMonth).coerceAtLeast(0)
            val leftText = if (state.isCurrentMonth) " · $daysLeft day${if (daysLeft == 1) "" else "s"} left" else ""
            if (over) {
                // A warning icon, bold words and a striped bar: three signals that do not rely on colour.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = OverBudgetRedOnDark, modifier = Modifier.size(20.dp))
                    Text("Over budget by ${formatMoney(state.spentMinor - budget)}$leftText", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Day ${state.dayOfMonth} of ${state.daysInMonth}$leftText · $percent% spent", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Text("Budget pace", style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
    }
}

/** Big rupee amount with the paisa a little smaller, e.g. "Rs 18,420" + ".00". */
private fun heroAmount(formatted: String): AnnotatedString {
    val dot = formatted.lastIndexOf('.')
    return buildAnnotatedString {
        withStyle(SpanStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold)) {
            append(if (dot >= 0) formatted.substring(0, dot) else formatted)
        }
        if (dot >= 0) {
            withStyle(SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold)) { append(formatted.substring(dot)) }
        }
    }
}

@Composable
private fun ReviewBanner(state: HomeUiState, onClick: () -> Unit) {
    val count = state.excluded.count
    val text = "${if (count == 1) "1 needs review" else "$count need review"} · ${formatMoney(state.excluded.amountMinor)} not counted"
    ActionBanner(text, onClick)
}

/** The three biggest categories as small cards. The full breakdown lives on Insights. */
@Composable
private fun CategorySection(state: HomeUiState, onSeeAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Top categories", style = MaterialTheme.typography.titleMedium)
        SectionLink("See breakdown", onSeeAll)
    }
    if (state.categories.isEmpty()) {
        Text(
            "Nothing counted in this month yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        state.categories.forEach { row ->
            val style = categoryStyle(row.name)
            val accent = if (row.nearLimit || row.overMinor != null) OverBudgetRed else style.color
            val amount = formatMoney(row.amountMinor)
            val percent = (row.share * 100).toInt()
            val overText = row.overMinor?.let { formatMoney(it) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${row.name}, $amount, $percent percent" + (overText?.let { ", over budget by $it" } ?: if (row.nearLimit) ", close to the budget limit" else "")
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(style.icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Text(
                        overText?.let { "$percent% of spending · over budget by $it" } ?: if (row.nearLimit) "$percent% of spending · close to limit" else "$percent% of spending",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (row.nearLimit || row.overMinor != null) OverBudgetRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun RecentSection(state: HomeUiState, onViewAllClick: () -> Unit, onTransactionClick: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Recent transactions", style = MaterialTheme.typography.titleMedium)
        SectionLink("View all", onViewAllClick)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) {
        if (state.recent.isEmpty()) {
            Text(
                "Nothing confirmed yet this month.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        state.recent.forEach { row -> TransactionRow(row, onClick = { onTransactionClick(row.txnId) }) }
    }
}

/** First-run screen (S7): the app explains that transactions will appear on their own. */
@Composable
private fun EmptyHome(onAddClick: () -> Unit, onCaptureStatusClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text("Nothing captured yet.", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Bank and wallet alerts appear here automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Add one yourself", onClick = onAddClick)
        TextButton(onClick = onCaptureStatusClick, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                "Check capture status",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
