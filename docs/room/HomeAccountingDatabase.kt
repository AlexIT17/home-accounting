// Справочный листинг версии 1.1. Исходные файлы подключены в модуле app.
package ru.nemov.homeaccounting.data

import androidx.room.*
import android.content.Context
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

// Entities.kt
/** Структура записи SQLite по спецификации. */
@Entity
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    @ColumnInfo(name = "opening_kopecks") val openingKopecks: Long
)

/** Структура записи SQLite по спецификации. */
@Entity(indices = [Index(value = ["kind", "name"], name = "ux_category", unique = true)])
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String
)

/** Структура записи SQLite по спецификации. */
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

/** Структура записи SQLite по спецификации. */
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

// Database.kt
internal data class Entry(
    @Embedded val row: LedgerEntry,
    val account: String, val category: String, val kind: String
)

internal data class Total(val month: String, val categoryId: Long, val kind: String, val amount: Long)

internal data class Books(
    val accounts: List<Account>, val categories: List<Category>,
    val entries: List<Entry>, val budgets: List<Budget>, val totals: List<Total>
) {
    fun balance(a: Account) = balanceOf(a.openingKopecks, entries.filter { it.row.accountId == a.id })
    fun spent(b: Budget) = totals.firstOrNull { it.month == b.period && it.categoryId == b.categoryId }?.amount ?: 0L
    fun used(c: Category) = entries.any { it.row.categoryId == c.id } || budgets.any { it.categoryId == c.id }
    fun name(id: Long) = categories.first { it.id == id }.name
}

/** Запросы журнала и месячных итогов включают данные связанных таблиц. */
@Dao
internal interface AccountingDao {
    @Query("SELECT * FROM Account ORDER BY id") suspend fun accounts(): List<Account>
    @Query("SELECT * FROM Category ORDER BY id") suspend fun categories(): List<Category>
    @Query("SELECT * FROM Budget ORDER BY id") suspend fun budgets(): List<Budget>

    @Query("""SELECT e.*, a.name AS account, c.name AS category, c.kind
        FROM LedgerEntry e JOIN Account a ON a.id=e.account_id
        JOIN Category c ON c.id=e.category_id ORDER BY booked_on DESC, e.id DESC""")
    suspend fun journal(): List<Entry>

    @Query("""SELECT substr(booked_on,1,7) AS month, category_id AS categoryId,
        c.kind, SUM(amount_kopecks) AS amount FROM LedgerEntry
        JOIN Category c ON category_id=c.id GROUP BY month, category_id ORDER BY category_id""")
    suspend fun totals(): List<Total>

    @Upsert suspend fun save(account: Account)
    @Upsert suspend fun save(category: Category)
    @Upsert suspend fun save(entry: LedgerEntry)
    @Upsert suspend fun save(budget: Budget)
    @Delete suspend fun delete(account: Account)
    @Delete suspend fun delete(category: Category)
    @Delete suspend fun delete(entry: LedgerEntry)
    @Delete suspend fun delete(budget: Budget)
}

@Database(entities = [Account::class, Category::class, LedgerEntry::class, Budget::class],
    version = 1, exportSchema = false)
internal abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AccountingDao

    companion object {
        fun open(context: Context) =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "home_accounting.db")
                .createFromAsset("home_accounting.db").build()
    }
}

/** Один снимок данных для всех экранов исключает частично обновлённые итоги. */
internal interface BookStore : AutoCloseable {
    val books: kotlinx.coroutines.flow.Flow<Books>
    suspend fun write(action: suspend AccountingDao.() -> Unit)
}

internal class Repository(private val db: AppDatabase) : BookStore {
    override fun close() = db.close()
    override val books = db.invalidationTracker.createFlow("Account", "Category", "LedgerEntry", "Budget").map {
        db.withTransaction {
            with(db.dao()) { Books(accounts(), categories(), journal(), budgets(), totals()) }
        }
    }

    override suspend fun write(action: suspend AccountingDao.() -> Unit) =
        db.withTransaction { db.dao().action() }
}

// Rules.kt
internal val russian = Locale.forLanguageTag("ru-RU")
internal val dateFormat = DateTimeFormatter.ofPattern("dd.MM.uuuu", russian)
    .withResolverStyle(ResolverStyle.STRICT)

internal fun parseDay(input: String) = runCatching { LocalDate.parse(input, dateFormat) }
    .getOrNull()?.takeIf { it.year in 1..9999 }?.toString()

internal fun hasLeadingZero(input: String): Boolean {
    val digits = input.trim().removePrefix("-")
    return digits.length > 1 && digits[0] == '0' && digits[1] in '0'..'9'
}

/** Ввод в рублях без округления дробных копеек. */
internal fun parseMoney(input: String, opening: Boolean = false): Long? {
    if (hasLeadingZero(input)) return null
    val value = input.trim().replace(',', '.')
    if (!Regex("-?[0-9]{1,12}([.][0-9]{1,2})?").matches(value)) return null
    return BigDecimal(value).movePointRight(2).longValueExact().takeIf { opening || it > 0 }
}

internal fun Long.input() = BigDecimal.valueOf(this, 2).stripTrailingZeros().toPlainString().replace('.', ',')

internal fun balanceOf(opening: Long, rows: List<Entry>) =
    opening + rows.sumOf { if (it.kind == "I") it.row.amountKopecks else -it.row.amountKopecks }

internal fun remaining(limit: Long, spent: Long) = limit - spent
internal fun share(amount: Long, total: Long) = if (total == 0L) 0.0 else amount * 100.0 / total

internal data class Filters(
    val query: String = "", val account: Long = 0, val category: Long = 0,
    val month: String = "", val sort: Int = 0
) {
    fun applyTo(rows: List<Entry>): List<Entry> {
        val result = rows.filter {
            it.row.note.orEmpty().contains(query.trim(), ignoreCase = true) &&
                (account == 0L || account == it.row.accountId) &&
                (category == 0L || category == it.row.categoryId) &&
                it.row.bookedOn.startsWith(month)
        }
        return when (sort) {
            1 -> result.sortedBy { it.row.bookedOn }
            2 -> result.sortedByDescending { it.row.amountKopecks }
            3 -> result.sortedBy { it.row.amountKopecks }
            else -> result.sortedByDescending { it.row.bookedOn }
        }
    }
}
