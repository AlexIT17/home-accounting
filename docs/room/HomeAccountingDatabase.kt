package ru.nemov.homeaccounting.data

import android.content.Context
import androidx.room.*

@Entity
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    @ColumnInfo(name = "opening_kopecks") val openingKopecks: Long
)

@Entity(indices = [Index(value = ["kind", "name"], name = "ux_category", unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String
)

@Entity(
    foreignKeys = [
        ForeignKey(entity = Account::class, parentColumns = ["id"],
            childColumns = ["account_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Category::class, parentColumns = ["id"],
            childColumns = ["category_id"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [
        Index(value = ["booked_on"], name = "ix_entry_date"),
        Index(value = ["account_id"], name = "ix_entry_account"),
        Index(value = ["category_id"], name = "ix_entry_category")
    ]
)
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "booked_on") val bookedOn: String,
    @ColumnInfo(name = "amount_kopecks") val amountKopecks: Long,
    val note: String? = null
)

@Entity(
    foreignKeys = [ForeignKey(entity = Category::class, parentColumns = ["id"],
        childColumns = ["category_id"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["category_id", "period"], name = "ux_budget", unique = true)]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val period: String,
    @ColumnInfo(name = "limit_kopecks") val limitKopecks: Long
)

@Dao
interface AccountingDao {
    @Insert
    suspend fun insert(entry: LedgerEntry): Long

    @Query("""
        SELECT a.opening_kopecks + COALESCE(SUM(CASE c.kind
            WHEN 'I' THEN e.amount_kopecks ELSE -e.amount_kopecks END), 0)
        FROM Account a LEFT JOIN LedgerEntry e ON e.account_id = a.id
        LEFT JOIN Category c ON c.id = e.category_id
        WHERE a.id = :accountId GROUP BY a.id
    """)
    suspend fun balance(accountId: Long): Long?

    @Query("""
        SELECT b.limit_kopecks - COALESCE(SUM(e.amount_kopecks), 0)
        FROM Budget b LEFT JOIN LedgerEntry e ON e.category_id = b.category_id
            AND e.booked_on >= b.period || '-01'
            AND e.booked_on < date(b.period || '-01', '+1 month')
        WHERE b.id = :budgetId GROUP BY b.id
    """)
    suspend fun remaining(budgetId: Long): Long?
}

@Database(entities = [Account::class, Category::class, LedgerEntry::class, Budget::class],
    version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountingDao(): AccountingDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "home_accounting.db")
                .createFromAsset("home_accounting.db")
                .build()
    }
}
