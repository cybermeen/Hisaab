package com.example.hisaab.ui.screens.home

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import com.example.hisaab.data.capture.CaptureStatus
import com.example.hisaab.ui.appViewModel
import com.example.hisaab.ui.components.AppIcons
import com.example.hisaab.ui.components.CaptureStatusChip
import com.example.hisaab.ui.components.PrimaryButton
import com.example.hisaab.ui.components.ScreenPadding
import com.example.hisaab.ui.components.TransactionRow
import com.example.hisaab.ui.components.captureStatusText
import com.example.hisaab.ui.components.categoryStyle
import com.example.hisaab.ui.components.formatMoney
import com.example.hisaab.ui.theme.Amber
import com.example.hisaab.ui.theme.AmberTint
import com.example.hisaab.ui.theme.Berry
import com.example.hisaab.ui.theme.InkNavy
import com.example.hisaab.ui.theme.Teal
import com.example.hisaab.ui.theme.TealMint
import com.example.hisaab.util.MonthRange

private val CardDark = Color(0xFF0B6670)
private val CardMid = Color(0xFF1B8A8D)
private val CardGlow = Color(0xFF86E0CE)
private val CardSwoosh = Color(0xFF04363B)

@Composable
fun HomeScreen(
    onAddType: (category: String?) -> Unit,
    onReviewClick: () -> Unit,
    onViewAllClick: () -> Unit,
    onCaptureStatusClick: () -> Unit,
    onTransactionClick: (String) -> Unit,
    onBudgetClick: () -> Unit,
    viewModel: HomeViewModel = appViewModel { _, app -> HomeViewModel(app) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAdd by rememberSaveable { mutableStateOf(false) }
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
                CaptureStatusChip(
                    state.captureStatus,
                    captureStatusText(state.captureStatus, state.lastCaptureAt.takeIf { state.hasAnyTransactions }),
                    onClick = onCaptureStatusClick,
                )
                state.unreadableFrom?.let {
                    Spacer(Modifier.height(12.dp))
                    UnreadablePrompt(it, onAdd = { viewModel.dismissUnreadable(); showAdd = true }, onDismiss = viewModel::dismissUnreadable)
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
                TotalCard(state, onBudgetClick)
                if (state.excluded.count > 0) {
                    Spacer(Modifier.height(12.dp))
                    ReviewBanner(state, onClick = onReviewClick)
                }
                Spacer(Modifier.height(20.dp))
                CategorySection(state)
                Spacer(Modifier.height(20.dp))
                RecentSection(state, onViewAllClick, onTransactionClick)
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

    if (showAdd) {
        AddSheet(
            recentCategories = state.recentCategories,
            onDismiss = { showAdd = false },
            onType = { category -> showAdd = false; onAddType(category) },
        )
    }
}

@Composable
private fun Header(state: HomeUiState, onMonthSelected: (MonthRange) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Wallet, contentDescription = null, tint = InkNavy, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(8.dp))
        Text("Hisaab", style = MaterialTheme.typography.headlineMedium, color = Teal)
        Spacer(Modifier.weight(1f))
        if (!state.loading) Box {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { menuOpen = true }
                    .semantics { contentDescription = "Month: ${state.monthLabel}. Tap to change." },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.monthLabel, style = MaterialTheme.typography.labelLarge)
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                state.monthOptions.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            menuOpen = false
                            onMonthSelected(option.range)
                        },
                    )
                }
            }
        }
    }
}

/** A one-time prompt after a message from a selected source could not be understood (7.2 case 2). */
@Composable
private fun UnreadablePrompt(sourceName: String, onAdd: () -> Unit, onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AmberTint).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.WarningAmber, null, tint = Amber)
            Text("A message from $sourceName could not be read. Add it manually?", style = MaterialTheme.typography.bodyMedium, color = Amber)
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Dismiss", color = Amber) }
            TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add manually", color = Amber, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun TotalCard(state: HomeUiState, onBudgetClick: () -> Unit) {
    val spent = formatMoney(state.spentMinor)
    val budget = state.budgetMinor
    val description = buildString {
        append("Total spent $spent")
        if (budget != null) append(" of ${formatMoney(budget)} budget")
    }
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, shape, ambientColor = CardDark, spotColor = CardDark)
            .clip(shape)
            .glossyTealBackground()
            .padding(20.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(
            "TOTAL SPENT",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.85f),
            letterSpacing = 0.4.sp,
        )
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
                        .background(TealMint),
                )
            }
            Spacer(Modifier.height(8.dp))
            val percent = if (budget > 0) (state.spentMinor * 100 / budget).toInt() else 0
            val paceText = if (state.spentMinor > budget) {
                "Over budget by ${formatMoney(state.spentMinor - budget)}"
            } else {
                "Day ${state.dayOfMonth} of ${state.daysInMonth} · $percent% spent"
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(paceText, style = MaterialTheme.typography.bodySmall, color = Color.White)
                Text("Budget pace", style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
        }
    }
}

/**
 * The Total spent card's finish from the Figma: dark teal at the bottom-left rising to the top-right,
 * a bright mint glow in the top-right corner, a glassy sheen, a darker curved swoosh and a light rim.
 */
private fun Modifier.glossyTealBackground(): Modifier = drawBehind {
    drawRect(
        Brush.linearGradient(
            listOf(CardDark, CardMid),
            start = Offset(0f, size.height),
            end = Offset(size.width, 0f),
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(CardGlow.copy(alpha = 0.95f), CardGlow.copy(alpha = 0f)),
            center = Offset(size.width, 0f),
            radius = size.width * 0.62f,
        )
    )
    drawRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
            start = Offset(size.width, 0f),
            end = Offset(size.width * 0.4f, size.height * 0.8f),
        )
    )
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), endY = size.height * 0.25f))
    val swoosh = Path().apply {
        moveTo(size.width, size.height * 0.42f)
        quadraticTo(size.width * 0.93f, size.height * 0.92f, size.width * 0.68f, size.height)
        lineTo(size.width, size.height)
        close()
    }
    drawPath(swoosh, CardSwoosh.copy(alpha = 0.34f))
    val swooshEdge = Path().apply {
        moveTo(size.width, size.height * 0.42f)
        quadraticTo(size.width * 0.93f, size.height * 0.92f, size.width * 0.68f, size.height)
    }
    drawPath(swooshEdge, Color.White.copy(alpha = 0.14f), style = Stroke(width = 1.5.dp.toPx()))
    val inset = 0.5.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.30f)),
            start = Offset(0f, 0f),
            end = Offset(size.width, size.height),
        ),
        topLeft = Offset(inset, inset),
        size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius(24.dp.toPx()),
        style = Stroke(width = 1.dp.toPx()),
    )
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AmberTint)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Amber)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Amber, modifier = Modifier.weight(1f))
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = Amber)
    }
}

@Composable
private fun CategorySection(state: HomeUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("By category", style = MaterialTheme.typography.titleMedium)
        Text(
            if (state.isCurrentMonth) "This month" else state.monthLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(8.dp))
    if (state.categories.isEmpty()) {
        Text(
            "Nothing counted in this month yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    state.categories.forEach { row ->
        val style = categoryStyle(row.name)
        val amount = formatMoney(row.amountMinor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(style.icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                row.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = 84.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(com.example.hisaab.ui.theme.Outline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(row.fraction.coerceIn(0.02f, 1f))
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(style.color),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                amount,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = 96.dp),
            )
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
        TextButton(onClick = onViewAllClick, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("View all", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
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
            "Transactions appear here automatically when your bank or wallet sends an alert.",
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
