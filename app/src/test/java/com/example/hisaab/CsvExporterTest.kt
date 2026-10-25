package com.example.hisaab

import com.example.hisaab.data.export.CsvExporter
import com.example.hisaab.data.model.Channel
import com.example.hisaab.data.model.Direction
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.model.TxnStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class CsvExporterTest {
    private fun txn(merchant: String, minor: Long, note: String = "") = TransactionEntity(
        txnId = "txn_1", amountMinor = minor, direction = Direction.DEBIT, occurredAt = 0, merchant = merchant,
        category = "Food", sourceId = "cash", channel = Channel.MANUAL, status = TxnStatus.CONFIRMED,
        note = note, createdAt = 0, updatedAt = 0,
    )

    private fun export(vararg t: TransactionEntity) = ByteArrayOutputStream().also { CsvExporter.write(t.toList(), it) }.toString()

    @Test
    fun amountsKeepPaisaExactly() {
        assertEquals("1250.50", CsvExporter.amount(125_050))
        assertEquals("0.05", CsvExporter.amount(5))
        assertEquals("18420.00", CsvExporter.amount(1_842_000))
    }

    @Test
    fun commasAndQuotesAreEscaped() {
        val csv = export(txn("Cafe, \"The Spot\"", 45_000))
        assertTrue(csv.contains("\"Cafe, \"\"The Spot\"\"\""))
    }

    @Test
    fun spreadsheetFormulasAreNeutralised() {
        assertTrue(export(txn("=SUM(A1)", 100)).contains("'=SUM(A1)"))
    }

    @Test
    fun hasHeaderAndOneRowPerTransaction() {
        assertEquals(3, export(txn("A", 100), txn("B", 200)).trim().lines().size)
    }
}
