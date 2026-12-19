package ru.nemov.homeaccounting

import org.junit.*
import org.junit.Assert.*
import ru.nemov.homeaccounting.data.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JourneyTest {
    private val ui = createAndroidComposeRule<MainActivity>()
    private val fresh = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            check(context.packageName == "ru.nemov.homeaccounting.testing")
            context.deleteDatabase("home_accounting.db")
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fresh).around(ui)

    private fun await(text: String) {
        ui.waitUntil(15000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        if (text == "Операция" || text == "Бюджет") {
            await(if (text == "Операция") "Основная карта" else "Период")
            ui.onNodeWithTag("addRecord").performClick()
            ui.waitForIdle()
            return
        }
        await(text)
        ui.onAllNodesWithText(text).onLast().performClick()
        ui.waitForIdle()
    }

    private fun type(value: String) {
        ui.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(value)
    }

    private fun persist(expected: String, table: String) {
        await(expected)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val path = context.getDatabasePath("home_accounting.db")
        android.database.sqlite.SQLiteDatabase.openDatabase(path.path, null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT COUNT(*) FROM $table", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
        }
    }

    @Test fun newAccount() {
        tap("+ Новый счёт")
        type("Резерв")
        tap("Сохранить")
        persist("Резерв", "Account WHERE name='Резерв'")
    }

    @Test fun newCategory() {
        tap("Категории  〉")
        tap("+ Категория")
        type("Книги")
        tap("Сохранить")
        persist("Книги", "Category WHERE name='Книги' AND kind='E'")
    }

    @Test fun expenseInJournal() {
        tap("Операция")
        await("Сумма, ₽")
        type("650")
        tap("Сохранить")
        persist("−650 ₽", "LedgerEntry WHERE amount_kopecks=65000")
    }

    @Test fun incomeInReport() {
        tap("Операция")
        tap("Доход")
        type("500")
        tap("Сохранить")
        await("Поиск по комментарию")
        tap("Отчёт")
        persist("500 ₽", "LedgerEntry e JOIN Category c ON e.category_id=c.id WHERE c.kind='I' AND e.amount_kopecks=50000")
    }

    @Test fun monthlyBudget() {
        tap("Бюджеты")
        tap("Бюджет")
        await("Лимит, ₽")
        type("900")
        tap("Сохранить")
        persist("Осталось 900 ₽", "Budget WHERE limit_kopecks=90000")
    }

    @Test fun repeatKindKeepsSelectedCategory() {
        tap("Операция")
        tap("Продукты")
        tap("Транспорт")
        tap("Расход")
        type("45")
        tap("Сохранить")
        await("Поиск по комментарию")
        persist("Транспорт", "LedgerEntry e JOIN Category c ON e.category_id=c.id WHERE c.name='Транспорт'")
    }
}
