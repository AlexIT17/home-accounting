package ru.nemov.homeaccounting

import org.junit.*
import org.junit.Assert.*
import ru.nemov.homeaccounting.data.*
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class UnitModelTest {
    @Test fun leadingZerosShowAnErrorInEveryAmountField() {
        val state = empty.copy(accounts = listOf(Account(1, "Карта", "CARD", 0)),
            categories = listOf(Category(1, "Дом", "E")))
        for ((page, field) in listOf(Screen.AccountForm to R.string.opening_rub,
            Screen.EntryForm to R.string.amount, Screen.BudgetForm to R.string.limit_rub)) {
            val form = FormViewModel()
            form.start(page, 0, state, "2026-12")
            form.name = "Тест"
            for (input in listOf("000000", "01234")) {
                form.amount = input
                assertNull(form.validate(page, 0, state))
                assertEquals(R.string.leading_zero, form.error(field))
                assertEquals(input, form.amount)
            }
            form.amount = "0,50"
            assertNotNull(form.validate(page, 0, state))
        }
    }

    private val empty = Books(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    private class FakeStore(initial: Books) : BookStore {
        override val books = MutableStateFlow(initial)
        var calls = 0
        override suspend fun write(action: suspend AccountingDao.() -> Unit) { calls++ }
        override fun close() {}
    }

    private val fake = FakeStore(empty)
    private val events = mutableListOf<Int>()
    private val main = StandardTestDispatcher()
    private lateinit var model: BooksViewModel

    @Before fun init() {
        Dispatchers.setMain(main)
        model = BooksViewModel(fake) { events.add(it) }
    }
    @After fun finish() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test fun observesStore() {
        main.scheduler.runCurrent()
        assertEquals(empty, model.books.value)
        val changed = empty.copy(accounts = listOf(Account(2, "Карта", "CARD", 500)))
        fake.books.value = changed
        main.scheduler.runCurrent()
        assertEquals(changed, model.books.value)
    }

    @Test fun doubleTapWritesOnce() {
        var completions = 0
        repeat(2) { model.write(7, { completions++ }) {} }
        assertTrue(model.busy)
        main.scheduler.runCurrent()
        assertFalse(model.busy)
        assertEquals(1, fake.calls)
        assertEquals(1, completions)
        assertEquals(listOf(7), events)
    }

    @Test fun incomeCategoryFromEntry() {
        val form = FormViewModel()
        form.start(Screen.IncomeCategory, 0, empty, "2026-12")
        assertEquals("I", form.kind)
    }

    @Test fun categoryIconsFollowNames() {
        assertEquals(R.drawable.ic_bus, symbol("Транспорт", false))
        assertEquals(R.drawable.ic_tag, symbol("Дом", false))
    }

    @Test fun nameBoundaries() {
        val form = FormViewModel()
        form.name = "Я".repeat(80)
        assertNotNull(form.validate(Screen.CategoryForm, 0, empty))
        form.name += "Я"
        assertNull(form.validate(Screen.CategoryForm, 0, empty))
    }

    @Test fun usedCategoryCannotBecomeIncome() {
        val data = empty.copy(categories = listOf(Category(1,"Дом","E")),
            budgets = listOf(Budget(1,1,"2026-12",100)))
        val form = FormViewModel()
        form.start(Screen.CategoryForm, 1, data, "2026-12")
        form.kind = "I"
        assertNull(form.validate(Screen.CategoryForm, 1, data))
        assertEquals(R.string.linked_category, form.reason)
    }
}
