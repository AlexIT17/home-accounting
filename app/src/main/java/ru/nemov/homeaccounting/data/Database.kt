package ru.nemov.homeaccounting.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.map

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

