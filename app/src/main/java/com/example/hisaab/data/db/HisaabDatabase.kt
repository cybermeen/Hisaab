package com.example.hisaab.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Database
import com.example.hisaab.data.model.AuditLogEntity
import com.example.hisaab.data.model.BudgetEntity
import com.example.hisaab.data.model.CaptureEventEntity
import com.example.hisaab.data.model.CategoryRuleEntity
import com.example.hisaab.data.model.SourceEntity
import com.example.hisaab.data.model.TransactionEntity
import com.example.hisaab.data.security.DatabaseKeyProvider
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        TransactionEntity::class,
        AuditLogEntity::class,
        CategoryRuleEntity::class,
        BudgetEntity::class,
        CaptureEventEntity::class,
        SourceEntity::class,
    ],
    version = 1,
)
abstract class HisaabDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun categoryRuleDao(): CategoryRuleDao
    abstract fun budgetDao(): BudgetDao
    abstract fun captureEventDao(): CaptureEventDao
    abstract fun sourceDao(): SourceDao

    companion object {
        private const val FILE_NAME = "hisaab.db"

        /** The real database: encrypted on disk with SQLCipher (NFR3). */
        fun createEncrypted(context: Context): HisaabDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = DatabaseKeyProvider(context).getOrCreatePassphrase()
            return Room.databaseBuilder(context, HisaabDatabase::class.java, FILE_NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
        }

        /** For tests only: lives in memory and is not encrypted. */
        fun createInMemory(context: Context): HisaabDatabase =
            Room.inMemoryDatabaseBuilder(context, HisaabDatabase::class.java).build()
    }
}
