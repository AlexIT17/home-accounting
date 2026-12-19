package ru.nemov.homeaccounting

import org.junit.*
import org.junit.Assert.*
import ru.nemov.homeaccounting.data.*
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: Repository
    private val card = Account(1, "Карта", "CARD", 500000)
    private val food = Category(1, "Продукты", "E")
    private val entry = LedgerEntry(1, 1, 1, "2026-12-01", 65000)
    private val limit = Budget(1, 1, "2026-12", 300000)

    @Before fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java).build()
        repo = Repository(db)
        repo.write { save(card); save(food) }
    }

    @After fun finish() = repo.close()

    private fun reject(sql: String) {
        assertThrows(SQLiteConstraintException::class.java) { db.openHelper.writableDatabase.execSQL(sql) }
    }

    @Test fun insertAndJoin() = runBlocking {
        repo.write { save(entry) }
        val row = repo.books.first().entries.single()
        assertEquals("Карта", row.account)
        assertEquals("Продукты", row.category)
    }

    @Test fun editAndRecalculate() = runBlocking {
        repo.write { save(entry); save(limit) }
        repo.write { save(entry.copy(amountKopecks = 85000)) }
        val state = repo.books.first()
        assertEquals(415000L, state.balance(card))
        assertEquals(215000L, remaining(limit.limitKopecks, state.spent(limit)))
    }

    @Test fun removeEntry() = runBlocking {
        repo.write { save(entry); delete(entry) }
        assertTrue(repo.books.first().entries.isEmpty())
    }

    @Test fun removeLimitKeepsHistory() = runBlocking {
        repo.write { save(entry); save(limit); delete(limit) }
        val state = repo.books.first()
        assertEquals(1, state.entries.size)
        assertTrue(state.budgets.isEmpty())
    }

    @Test fun monthlyTotals() = runBlocking {
        repo.write {
            save(limit); save(entry)
            save(entry.copy(id = 2, bookedOn = "2026-11-30"))
            save(entry.copy(id = 3, bookedOn = "2027-01-01"))
        }
        assertEquals(65000L, repo.books.first().spent(limit))
    }

    @Test fun categoryUnique() = reject("INSERT INTO Category(name,kind) VALUES('Продукты','E')")

    @Test fun budgetUnique() = runBlocking {
        repo.write { save(limit) }
        reject("INSERT INTO Budget(category_id,period,limit_kopecks) VALUES(1,'2026-12',10)")
    }

    @Test fun invalidForeignKey() =
        reject("INSERT INTO LedgerEntry(account_id,category_id,booked_on,amount_kopecks) VALUES(9,1,'2026-12-01',1)")

    @Test fun restrictParents() = runBlocking {
        repo.write { save(entry) }
        reject("DELETE FROM Account WHERE id=1")
        reject("DELETE FROM Category WHERE id=1")
    }

    @Test fun transactionRollback() = runBlocking {
        try {
            repo.write {
                save(entry)
                db.openHelper.writableDatabase.execSQL("INSERT INTO Category(name,kind) VALUES('Продукты','E')")
            }
            fail("Expected a constraint violation")
        } catch (_: SQLiteConstraintException) {
            assertTrue(repo.books.first().entries.isEmpty())
            assertEquals(1, repo.books.first().categories.size)
        }
    }

    @Test fun kopecksAndNull() = runBlocking {
        repo.write { save(entry.copy(amountKopecks = parseMoney("12,34")!!)) }
        assertEquals(1234L, db.dao().journal().single().row.amountKopecks)
        reject("INSERT INTO LedgerEntry(account_id,category_id,booked_on) VALUES(1,1,'2026-12-01')")
    }

    @Test fun renameKeepsLinks() = runBlocking {
        repo.write { save(entry); save(food.copy(name = "Еда")) }
        val row = repo.books.first().entries.single()
        assertEquals("Еда", row.category)
        assertEquals(food.id, row.row.categoryId)
    }
}
