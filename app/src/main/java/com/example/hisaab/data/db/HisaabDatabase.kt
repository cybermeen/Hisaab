package com.example.hisaab.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 3,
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

        /** Unreadable-message events now remember what could be understood, for the manual form; Mobile became Bills. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE capture_events ADD COLUMN partialAmountMinor INTEGER")
                db.execSQL("ALTER TABLE capture_events ADD COLUMN partialMerchant TEXT")
                db.execSQL("ALTER TABLE capture_events ADD COLUMN messageAt INTEGER")
                // Mobile was folded into Bills when the category list changed.
                db.execSQL("UPDATE transactions SET category = 'Bills' WHERE category = 'Mobile'")
                db.execSQL("UPDATE category_rules SET category = 'Bills' WHERE category = 'Mobile'")
                db.execSQL("DELETE FROM budgets WHERE category = 'Mobile'")
            }
        }

        /** The real database: encrypted on disk with SQLCipher (NFR3). */
        fun createEncrypted(context: Context, allowDestructiveMigration: Boolean = false): HisaabDatabase {
            System.loadLibrary("sqlcipher")
            val key = DatabaseKeyProvider(context).getOrCreatePassphrase()
            // Our key is 32 random bytes, not a human password, so SQLCipher's slow password-stretching
            // step (256,000 rounds on every open) adds nothing. The x'..' form hands it the raw key instead.
            val rawKey = "x'${key.joinToString("") { "%02x".format(it) }}'".toByteArray()
            return Room.databaseBuilder(context, HisaabDatabase::class.java, FILE_NAME)
                .openHelperFactory(SupportOpenHelperFactory(rawKey))
                .addMigrations(MIGRATION_2_3)
                // Before the first release the schema still changes. Debug builds may wipe their demo data
                // instead of migrating; release builds never do and need a real migration for every change.
                .apply { if (allowDestructiveMigration) fallbackToDestructiveMigration(dropAllTables = true) }
                .build()
        }

        /** For tests only: lives in memory and is not encrypted. */
        fun createInMemory(context: Context): HisaabDatabase =
            Room.inMemoryDatabaseBuilder(context, HisaabDatabase::class.java).build()
    }
}
