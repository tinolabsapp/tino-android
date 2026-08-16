package app.tinolabs.tino.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One row per bank SMS. Primary key = the SMS's own inbox id, so storing the
 * same message twice is impossible. The DB is a disposable cache of the SMS
 * inbox: schema changes just bump the version, wipe, and full-rescan.
 */
@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey val smsId: Long,
    val account: String,          // "SNB-AlAhli" / "NBD loan" (derived from sender)
    val sender: String,
    val body: String,
    val smsDateMillis: Long,
    val type: String,             // TxType name
    val direction: String,        // MONEY_IN / MONEY_OUT / INTERNAL / UNKNOWN
    val amountCents: Long?,       // in `currency` units (cents-scale)
    val currency: String,         // "SAR", "JPY", ...
    val feeCents: Long?,          // always SAR
    val costSarCents: Long?,      // true SAR cost of a foreign purchase (FxResolver)
    val accountOrCard: String?,
    val counterparty: String?,
    val txDateMillis: Long,
    val yearMonth: String,        // "2026-08" (Locale.ROOT digits)
    val balanceAfterCents: Long?, // remaining limit / loan outstanding, SAR
)

/**
 * Teach mode: a user-created classification rule. Bank formats are identified
 * by their FIRST LINE ("Bill Payment", "شراء-POS"...), so one labeled example
 * generalizes to every past and future message of the same format. This is
 * the deterministic alternative to an on-device LLM — auditable, exact, tiny.
 * (A future LLM classifier would slot in exactly where these rules apply.)
 */
@Entity(tableName = "user_rules")
data class UserRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val firstLine: String,   // trimmed first line of the message = format id
    val type: String,        // "USER_EXPENSE" / "USER_INCOME" / "USER_INTERNAL" / "IGNORED"
    val direction: String,   // MONEY_OUT / MONEY_IN / INTERNAL / UNKNOWN
)

/**
 * A sender the user marked as their bank during onboarding. Exact SMS address
 * (e.g. "SNB-AlAhli") -> account label shown in the app. Replaces the old
 * hardcoded bank list so the app works with ANY bank.
 */
@Entity(tableName = "senders")
data class BankSender(
    @PrimaryKey val sender: String,
    val account: String,
)

/** One month's totals (SAR cents). Foreign rows count via costSarCents;
 *  unresolvedForeign counts foreign expenses that could NOT be converted. */
data class MonthTotal(
    val yearMonth: String,
    val inCents: Long,
    val outCents: Long,
    val unresolvedForeign: Int,
)

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertAll(rows: List<TransactionEntity>): List<Long>

    @Query("SELECT MAX(smsDateMillis) FROM transactions")
    fun newestSmsDate(): Long?

    @Query("SELECT DISTINCT account FROM transactions ORDER BY account DESC")
    fun accounts(): Flow<List<String>>

    @Query(
        """SELECT yearMonth,
             SUM(CASE WHEN direction = 'MONEY_IN' THEN
                   CASE WHEN currency = 'SAR' THEN COALESCE(amountCents, 0)
                        ELSE COALESCE(costSarCents, 0) END ELSE 0 END) AS inCents,
             SUM(CASE WHEN direction = 'MONEY_OUT' THEN
                   CASE WHEN currency = 'SAR' THEN COALESCE(amountCents, 0) + COALESCE(feeCents, 0)
                        ELSE COALESCE(costSarCents, 0) END
                 WHEN direction = 'INTERNAL' THEN COALESCE(feeCents, 0)
                 ELSE 0 END) AS outCents,
             SUM(CASE WHEN direction = 'MONEY_OUT' AND currency != 'SAR'
                       AND costSarCents IS NULL THEN 1 ELSE 0 END) AS unresolvedForeign
           FROM transactions
           WHERE type NOT IN ('UNRECOGNIZED', 'IGNORED') AND account = :account
           GROUP BY yearMonth ORDER BY yearMonth DESC"""
    )
    fun monthTotals(account: String): Flow<List<MonthTotal>>

    @Query(
        """SELECT * FROM transactions
           WHERE yearMonth = :yearMonth AND account = :account
             AND type NOT IN ('UNRECOGNIZED', 'IGNORED')
           ORDER BY txDateMillis DESC"""
    )
    fun transactionsIn(account: String, yearMonth: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE type = 'UNRECOGNIZED' AND account = :account ORDER BY txDateMillis DESC")
    fun unrecognized(account: String): Flow<List<TransactionEntity>>

    @Query(
        """SELECT * FROM transactions
           WHERE balanceAfterCents IS NOT NULL AND account = :account
             AND type NOT IN ('UNRECOGNIZED', 'IGNORED')
           ORDER BY txDateMillis DESC LIMIT 50"""
    )
    fun recentWithBalance(account: String): Flow<List<TransactionEntity>>

    // ---- FX resolution (see FxResolver) ----

    @Query("SELECT * FROM transactions WHERE currency != 'SAR' AND direction = 'MONEY_OUT'")
    fun foreignOutRows(): List<TransactionEntity>

    /**
     * The balance-bearing event on the same card immediately before this one.
     * smsId breaks ties: bank dates have minute resolution, and two purchases
     * in the same minute must not skip each other (that would double-count).
     */
    @Query(
        """SELECT * FROM transactions
           WHERE account = :account AND accountOrCard = :card
             AND balanceAfterCents IS NOT NULL
             AND type NOT IN ('UNRECOGNIZED', 'IGNORED')
             AND (txDateMillis < :before OR (txDateMillis = :before AND smsId < :smsId))
           ORDER BY txDateMillis DESC, smsId DESC LIMIT 1"""
    )
    fun previousBalanceRow(account: String, card: String, before: Long, smsId: Long): TransactionEntity?

    @Query("UPDATE transactions SET costSarCents = :costSarCents WHERE smsId = :smsId")
    fun setCostSar(smsId: Long, costSarCents: Long)

    // ---- teach mode ----

    @Query("SELECT * FROM user_rules")
    fun userRulesNow(): List<UserRule>

    @Query("SELECT * FROM user_rules ORDER BY id DESC")
    fun userRules(): Flow<List<UserRule>>

    @Insert
    fun insertRule(rule: UserRule): Long

    @Query("DELETE FROM user_rules WHERE id = :id")
    fun deleteRule(id: Long)

    @Query("SELECT * FROM transactions WHERE type = 'UNRECOGNIZED'")
    fun allUnrecognizedNow(): List<TransactionEntity>

    @androidx.room.Update
    fun update(row: TransactionEntity)

    // ---- bank senders (onboarding) ----

    @Query("SELECT * FROM senders")
    fun sendersNow(): List<BankSender>

    @Query("SELECT * FROM senders ORDER BY account")
    fun senders(): Flow<List<BankSender>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertSender(sender: BankSender)

    @Query("DELETE FROM senders WHERE sender = :sender")
    fun deleteSender(sender: String)

    /** Manual-entry rows use negative ids; keep them below the current minimum. */
    @Query("SELECT MIN(smsId) FROM transactions")
    fun minSmsId(): Long?
}

@Database(
    entities = [TransactionEntity::class, UserRule::class, BankSender::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): TransactionDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        // v2 -> v3 adds the senders table WITHOUT wiping: user_rules are the
        // user's own work and must survive every future schema change.
        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `senders` " +
                        "(`sender` TEXT NOT NULL, `account` TEXT NOT NULL, PRIMARY KEY(`sender`))"
                )
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "tino.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    // Only for paths with no explicit migration (v1 installs):
                    // safe because the inbox re-imports transactions.
                    .fallbackToDestructiveMigration()
                    .build().also { instance = it }
            }
    }
}
