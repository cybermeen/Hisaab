package com.example.hisaab.ui.components

import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.SourceType
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** "Bank SMS" for banks, the wallet's name for wallets, "Cash" for cash. */
fun sourceLabel(source: SourceEntity?): String = when (source?.type) {
    SourceType.BANK -> "Bank SMS"
    SourceType.CASH -> "Cash"
    else -> source?.displayName ?: "Unknown source"
}

/**
 * One mapping for every list, so the transaction card looks identical everywhere (IR13). The screens where a payment is
 * being judged ([judging]) also name where it came from, and leave out "To check", which the screen itself says.
 */
fun TransactionEntity.toRowData(sources: Map<String, SourceEntity>, now: Long = System.currentTimeMillis(), judging: Boolean = false, dated: Boolean = true): TransactionRowData =
    TransactionRowData(
        txnId = txnId,
        merchant = merchant,
        amountMinor = amountMinor,
        direction = direction,
        subtitle = timeText(occurredAt, if (dated) now else occurredAt) + if (judging) " · ${sourceLabel(sources[sourceId])}" else "",
        category = category,
        badge = when {
            !judging && (status == TxnStatus.UNCLEAR || status == TxnStatus.POSSIBLE_DUPLICATE) -> RowBadge("To check", PillKind.Warning)
            isTransfer -> RowBadge("Own accounts", PillKind.Neutral)
            direction == Direction.CREDIT -> RowBadge("Money in", PillKind.Good)
            else -> null
        },
    )

/** "15:20" for today, "24 Oct · 15:20" otherwise. */
fun timeText(timeMillis: Long, now: Long = System.currentTimeMillis()): String {
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timeMillis))
    return if (sameDay(timeMillis, now)) clock else "${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(timeMillis))} · $clock"
}

fun sameDay(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a }
    val y = Calendar.getInstance().apply { timeInMillis = b }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
}

fun relativeTime(timeMillis: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = ((now - timeMillis) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(timeMillis))
    }
}

/** "16 Oct 2026, 14:02" */
fun detailDateTime(timeMillis: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(timeMillis))
