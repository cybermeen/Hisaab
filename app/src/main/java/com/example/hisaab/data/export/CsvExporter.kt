package com.example.hisaab.data.export

import com.example.hisaab.data.model.TransactionEntity
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Writes every transaction as CSV (FR19). Amounts are built from whole paisa, never from floating point. */
object CsvExporter {
    private const val HEADER = "txn_id,date,merchant,amount,direction,category,source,channel,status,transfer,note"

    fun write(transactions: List<TransactionEntity>, out: OutputStream) {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        out.bufferedWriter().use { writer ->
            writer.append(HEADER).append('\n')
            transactions.forEach { t ->
                val cells = listOf(
                    t.txnId,
                    date.format(Date(t.occurredAt)),
                    t.merchant,
                    amount(t.amountMinor),
                    t.direction.name.lowercase(),
                    t.category.orEmpty(),
                    t.sourceId,
                    t.channel.name.lowercase(),
                    t.status.name.lowercase(),
                    t.isTransfer.toString(),
                    t.note,
                )
                writer.append(cells.joinToString(",") { escape(it) }).append('\n')
            }
        }
    }

    /** 125050 -> "1250.50" */
    fun amount(minor: Long): String = "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"

    private fun escape(value: String): String {
        // A leading = + - @ would be run as a formula by a spreadsheet, so the cell is made plain text.
        val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
