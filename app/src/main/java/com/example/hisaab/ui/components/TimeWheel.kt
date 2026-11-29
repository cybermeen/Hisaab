package com.example.hisaab.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hisaab.ui.theme.Fill
import com.example.hisaab.ui.theme.Ink
import com.example.hisaab.ui.theme.InkFaint
import com.example.hisaab.ui.theme.Teal
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val RowHeight = 56.dp

/** How many times a looping wheel repeats its values; it starts in the middle, so its end is never reached. */
private const val LOOPS = 1000

/**
 * One column of a time picker, like the Samsung alarm clock: swipe up or down and it settles on a value; a looping wheel
 * goes round without end. Only listed values can be chosen, so an impossible time cannot be entered. A screen reader
 * treats it as one adjustable control.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Wheel(
    name: String,
    count: Int,
    initial: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    loop: Boolean = true,
) {
    // A looping wheel shows the value before the first visible one; a short one has an empty row above and below instead.
    val start = if (loop) count * (LOOPS / 2) + initial - 1 else initial
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    val selected by remember(count, loop) {
        derivedStateOf {
            val top = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0
            if (loop) (top + 1).mod(count) else top.coerceIn(0, count - 1)
        }
    }
    val report by rememberUpdatedState(onSelect)
    LaunchedEffect(state) { snapshotFlow { selected }.distinctUntilChanged().collect { report(it) } }
    val scope = rememberCoroutineScope()

    fun moveBy(steps: Int) {
        scope.launch { state.animateScrollToItem((state.firstVisibleItemIndex + steps).coerceAtLeast(0)) }
    }

    Box(
        modifier
            .height(RowHeight * 3)
            .clearAndSetSemantics {
                contentDescription = name
                stateDescription = label(selected)
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..(count - 1).toFloat(), (count - 2).coerceAtLeast(0))
                setProgress { target ->
                    val wanted = target.roundToInt().coerceIn(0, count - 1)
                    scope.launch { state.scrollToItem((state.firstVisibleItemIndex + wanted - selected).coerceAtLeast(0)) }
                    true
                }
            },
    ) {
        LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state), modifier = Modifier.fillMaxWidth()) {
            val total = if (loop) count * LOOPS else count + 2
            items(total) { index ->
                val value = if (loop) index % count else index - 1
                val centre = value == selected
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(RowHeight)
                        // Tapping the value above or below moves to it.
                        .clickable(enabled = !centre && value in 0 until count) {
                            val middle = state.firstVisibleItemIndex + 1
                            moveBy(index - middle)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (value in 0 until count) {
                        Text(
                            label(value),
                            fontSize = if (centre) 34.sp else 24.sp,
                            fontWeight = if (centre) FontWeight.Bold else FontWeight.Normal,
                            color = if (centre) Teal else InkFaint,
                        )
                    }
                }
            }
        }
    }
}

/** Hour and minute wheels, plus AM and PM unless the phone uses the 24-hour clock. */
@Composable
fun TimeWheelDialog(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onPick: (hour: Int, minute: Int) -> Unit,
) {
    val context = LocalContext.current
    val twentyFour = remember { android.text.format.DateFormat.is24HourFormat(context) }
    val start = remember { Calendar.getInstance().apply { timeInMillis = initialMillis } }
    val hour24 = start.get(Calendar.HOUR_OF_DAY)
    // Index of the hour wheel: 0 to 23, or 0 to 11 standing for 1 to 12.
    var hourIndex by remember { mutableIntStateOf(if (twentyFour) hour24 else (hour24 + 11) % 12) }
    var minute by remember { mutableIntStateOf(start.get(Calendar.MINUTE)) }
    var half by remember { mutableIntStateOf(if (hour24 >= 12) 1 else 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Time") },
        text = {
            Box(contentAlignment = Alignment.Center) {
                // The band marking the chosen row.
                Box(Modifier.fillMaxWidth().height(RowHeight).clip(RoundedCornerShape(16.dp)).background(Fill))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Wheel(
                        "Hour", if (twentyFour) 24 else 12, hourIndex,
                        { if (twentyFour) "%02d".format(it) else "${it + 1}" }, { hourIndex = it }, Modifier.width(76.dp),
                    )
                    Text(":", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(horizontal = 4.dp))
                    Wheel("Minute", 60, minute, { "%02d".format(it) }, { minute = it }, Modifier.width(76.dp))
                    if (!twentyFour) Wheel("AM or PM", 2, half, { if (it == 0) "AM" else "PM" }, { half = it }, Modifier.width(76.dp).padding(start = 8.dp), loop = false)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onPick(if (twentyFour) hourIndex else ((hourIndex + 1) % 12) + half * 12, minute)
            }) { Text("OK", style = MaterialTheme.typography.labelLarge, color = Teal) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink) } },
    )
}

/** A calendar for a day up to today. Dates are only tapped, never typed. Keeps the time of day of [initialMillis]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDialog(initialMillis: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= System.currentTimeMillis() + 14 * 60 * 60 * 1000L
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = state.selectedDateMillis
                if (picked == null) onDismiss() else {
                    val keep = Calendar.getInstance().apply { timeInMillis = initialMillis }
                    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                    val result = Calendar.getInstance().apply {
                        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), keep.get(Calendar.HOUR_OF_DAY), keep.get(Calendar.MINUTE), 0)
                    }
                    onPick(minOf(result.timeInMillis, System.currentTimeMillis()))
                }
            }) { Text("OK", color = Teal) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ink) } },
    ) { DatePicker(state = state, showModeToggle = false) }
}

/** [millis] with its time of day changed, never later than now. */
fun withTime(millis: Long, hour: Int, minute: Int): Long {
    val c = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return minOf(c.timeInMillis, System.currentTimeMillis())
}

/** "5:30 pm", or "17:30" on a phone set to the 24-hour clock. */
@Composable
fun clockText(millis: Long): String {
    val twentyFour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    return java.text.SimpleDateFormat(if (twentyFour) "HH:mm" else "h:mm a", java.util.Locale.getDefault()).format(java.util.Date(millis))
}
