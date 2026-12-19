package ru.nemov.homeaccounting

import android.app.Application
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource as s
import androidx.compose.ui.text.font.FontWeight.Companion.SemiBold
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import ru.nemov.homeaccounting.data.*
import java.time.*
import java.time.format.DateTimeFormatter

/** Черновик принадлежит конкретному экрану навигации и переживает поворот. */
internal class FormViewModel : ViewModel() {
    var initialized = false
    var name by mutableStateOf("")
    var kind by mutableStateOf("E")
    var amount by mutableStateOf("")
    var account by mutableLongStateOf(0)
    var category by mutableLongStateOf(0)
    var day by mutableStateOf(LocalDate.now().format(dateFormat))
    var note by mutableStateOf("")
    var month by mutableStateOf("")
    var invalid by mutableStateOf(0)
    var reason by mutableStateOf(0)

    fun start(page: Screen, id: Long, data: Books, period: String) {
        if (initialized) return
        initialized = true
        month = period
        when (page) {
            Screen.AccountForm -> {
                val a = data.accounts.find { it.id == id }
                name = a?.name.orEmpty()
                kind = a?.kind ?: "CARD"
                amount = a?.openingKopecks?.input() ?: "0"
            }
            Screen.CategoryForm -> data.categories.find { it.id == id }?.let {
                name = it.name
                kind = it.kind
            }
            Screen.EntryForm -> {
                val e = data.entries.find { it.row.id == id }
                kind = e?.kind ?: "E"
                account = e?.row?.accountId ?: data.accounts.firstOrNull()?.id ?: 0
                category = e?.row?.categoryId ?: data.categories.firstOrNull { it.kind == kind }?.id ?: 0
                amount = e?.row?.amountKopecks?.input().orEmpty()
                day = e?.row?.bookedOn?.let { LocalDate.parse(it).format(dateFormat) } ?: day
                note = e?.row?.note.orEmpty()
            }
            else -> {
                val b = data.budgets.find { it.id == id }
                category = b?.categoryId ?: data.categories.firstOrNull { it.kind == "E" }?.id ?: 0
                amount = b?.limitKopecks?.input().orEmpty()
                month = b?.period ?: period
            }
        }
    }

    fun error(field: Int) = if (invalid == field) reason else 0
    fun clear() { invalid = 0 }
    private fun reject(field: Int, message: Int): Nothing? {
        invalid = field
        reason = message
        return null
    }

    fun validate(page: Screen, id: Long, data: Books): (suspend AccountingDao.() -> Unit)? {
        val title = name.trim()
        if (page == Screen.AccountForm || page == Screen.CategoryForm) {
            if (title.length !in 1..80) return reject(R.string.name, R.string.bad_name)
        }
        return when (page) {
            Screen.AccountForm -> {
                if (data.accounts.any { it.id != id && it.name.equals(title, true) }) return reject(R.string.name, R.string.duplicate)
                val value = parseMoney(amount, true) ?: return reject(R.string.opening_rub, R.string.bad_opening)
                val a = Account(id, title, kind, value)
                return { save(a) }
            }
            Screen.CategoryForm -> {
                if (data.categories.any { it.id != id && it.name.equals(title, true) && it.kind == kind })
                    return reject(R.string.name, R.string.duplicate)
                if (data.categories.any { it.id == id && it.kind != kind && data.used(it) })
                    return reject(R.string.category_type, R.string.linked_category)
                val c = Category(id, title, kind)
                return { save(c) }
            }
            Screen.EntryForm -> entry(id, data)
            else -> budget(id, data)
        }
    }

    private fun entry(id: Long, data: Books): (suspend AccountingDao.() -> Unit)? {
        val value = parseMoney(amount) ?: return reject(R.string.amount, R.string.bad_amount)
        if (data.accounts.none { it.id == account }) return reject(R.string.account, R.string.required)
        if (data.categories.none { it.id == category && it.kind == kind }) return reject(R.string.category, R.string.required)
        val date = parseDay(day) ?: return reject(R.string.date_field, R.string.bad_date)
        if (note.length > 250) return reject(R.string.optional, R.string.bad_note)
        val e = LedgerEntry(id, account, category, date, value, note.trim().ifEmpty { null })
        return { save(e) }
    }

    private fun budget(id: Long, data: Books): (suspend AccountingDao.() -> Unit)? {
        if (data.categories.none { it.id == category && it.kind == "E" }) return reject(R.string.expense_category, R.string.required)
        if (data.budgets.any { it.id != id && it.categoryId == category && it.period == month })
            return reject(R.string.expense_category, R.string.duplicate_budget)
        val value = parseMoney(amount) ?: return reject(R.string.limit_rub, R.string.bad_amount)
        val b = Budget(id, category, month, value)
        return { save(b) }
    }
}

@Composable
internal fun EditForm(page: Screen, id: Long, data: Books, vm: BooksViewModel,
                      go: Go, back: () -> Unit, form: FormViewModel = viewModel()) = Page {
    form.start(page, id, data, vm.period)
    when (page) {
        Screen.AccountForm, Screen.CategoryForm -> NameFields(form, page == Screen.AccountForm)
        Screen.EntryForm -> EntryFields(form, data, go)
        else -> {
            CategoryPick(form, data, go, R.string.expense_category)
            Period(form.month, R.string.month) { form.month = it; form.clear() }
            Amount(form, R.string.limit_rub)
        }
    }
    Action(s(R.string.save), enabled = !vm.busy) {
        val command = form.validate(page, id, data) ?: return@Action
        vm.write(if (id == 0L) R.string.added else R.string.saved, {
            if (page == Screen.BudgetForm) vm.period = form.month
            if (page == Screen.EntryForm && id == 0L) {
                val period = parseDay(form.day)!!.take(7)
                vm.period = period
                vm.filters = Filters(month = period)
                go(Screen.Journal, 0)
            } else back()
        }, command)
    }
    Action(s(R.string.cancel), Color.White, !vm.busy, back)
}

@Composable
private fun Amount(f: FormViewModel, label: Int) {
    Field(label, f.amount, f.error(label), keyboard = if (label == R.string.opening_rub)
        KeyboardType.Text else KeyboardType.Decimal) { f.amount = it; f.clear() }
}

@Composable
private fun NameFields(f: FormViewModel, account: Boolean) {
    Field(R.string.name, f.name, f.error(R.string.name)) { f.name = it; f.clear() }
    val label = if (account) R.string.account_type else R.string.category_type
    val options = if (account) mapOf("CARD" to s(R.string.card), "CASH" to s(R.string.cash))
        else mapOf("E" to s(R.string.expense), "I" to s(R.string.income))
    Pick(label, f.kind, options, f.error(label)) { f.kind = it; f.clear() }
    if (account) Amount(f, R.string.opening_rub)
}

@Composable
private fun CategoryPick(f: FormViewModel, data: Books, go: Go, label: Int) {
    val options = data.categories.filter { it.kind == f.kind }.associate { it.id to it.name }
    if (options.isEmpty()) Action(s(R.string.no_categories), mint) { go(Screen.CategoryForm, 0) }
    else {
        LaunchedEffect(options) { if (f.category !in options) f.category = options.keys.first() }
        Pick(label, f.category, options, f.error(label)) { f.category = it; f.clear() }
    }
}

@Composable
private fun EntryFields(f: FormViewModel, data: Books, go: Go) {
    Row(Modifier.fillMaxWidth().clip(panelShape).border(1.dp, line, panelShape)) {
        listOf("E", "I").forEach { kind ->
            Box(Modifier.weight(1f).background(if (kind == f.kind) mint else paper)
                .clickable {
                    f.kind = kind
                    f.category = data.categories.firstOrNull { it.kind == kind }?.id ?: 0
                    f.clear()
                }.height(48.dp), contentAlignment = Alignment.Center) {
                Text(s(if (kind == "E") R.string.expense else R.string.income), fontWeight = SemiBold,
                    color = if (kind == f.kind) green else ink)
            }
        }
    }
    Amount(f, R.string.amount)
    if (data.accounts.isEmpty()) Action(s(R.string.no_accounts), mint) { go(Screen.AccountForm, 0) }
    else {
        LaunchedEffect(data.accounts) { if (f.account == 0L) f.account = data.accounts.first().id }
        Pick(R.string.account, f.account, data.accounts.associate { it.id to it.name }, f.error(R.string.account)) {
            f.account = it; f.clear()
        }
    }
    CategoryPick(f, data, go, R.string.category)
    Field(R.string.date_field, f.day, f.error(R.string.date_field)) { f.day = it; f.clear() }
    Field(R.string.optional, f.note, f.error(R.string.optional)) { f.note = it; f.clear() }
}
