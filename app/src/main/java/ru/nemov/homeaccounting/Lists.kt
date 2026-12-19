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

private fun symbol(index: Int, income: Boolean) = when {
    income -> R.drawable.ic_cash
    index == 0 -> R.drawable.ic_cart
    index == 1 -> R.drawable.ic_bus
    else -> R.drawable.ic_tag
}

@Composable
internal fun Home(data: Books, go: Go) = Page {
    val balances = remember(data) { data.accounts.associateWith { data.balance(it) } }
    Hero(s(R.string.total), balances.values.sum(), s(R.string.all), R.drawable.ic_cash)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Heading(s(R.string.accounts))
        TextButton({ go(Screen.AccountForm, 0) }) { Text(s(R.string.add_account)) }
    }
    if (balances.isEmpty()) Caption(s(R.string.no_accounts))
    balances.forEach { (account, balance) ->
        val card = account.kind == "CARD"
        Tile(if (card) R.drawable.ic_card else R.drawable.ic_cash, account.name,
            s(if (card) R.string.card else R.string.cash), money(balance)) { go(Screen.AccountCard, account.id) }
    }
    Action(s(R.string.categories) + "  〉", mint) { go(Screen.Categories, 0) }
}

@Composable
internal fun Categories(data: Books, go: Go) = Page {
    data.categories.forEachIndexed { index, c ->
        Tile(symbol(index, c.kind == "I"), c.name, s(if (c.kind == "I") R.string.income else R.string.expense)) {
            go(Screen.CategoryCard, c.id)
        }
    }
    Action(s(R.string.add_category)) { go(Screen.CategoryForm, 0) }
}

private val sorts = listOf(R.string.new_first, R.string.old_first, R.string.higher, R.string.lower)

@Composable
internal fun Journal(data: Books, vm: BooksViewModel, go: Go) {
    val f = vm.filters
    val entries = remember(data, f) { f.applyTo(data.entries) }
    val month = if (f.month.isBlank()) s(R.string.all_months) else monthName(f.month)
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 98.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Field(R.string.search, f.query, hint = R.string.hint) { vm.filters = f.copy(query = it) }
        }
        item {
            Action(s(R.string.parts, month, s(sorts[f.sort])), mint) { go(Screen.FiltersPage, 0) }
        }
        if (entries.isEmpty()) item {
            Heading(s(if (data.entries.isEmpty()) R.string.no_entries else R.string.no_matches))
            TextButton({ vm.filters = Filters() }) { Text(s(R.string.reset)) }
        }
        items(entries, key = { it.row.id }) { e ->
            val income = e.kind == "I"
            val icon = symbol(data.categories.indexOfFirst { it.id == e.row.categoryId }, income)
            val date = LocalDate.parse(e.row.bookedOn).format(dateFormat)
            val details = listOfNotNull(s(if (income) R.string.income else R.string.expense), date, e.row.note).joinToString(" · ")
            Tile(icon, e.category, details, s(if (income) R.string.signed_income else R.string.signed_expense,
                money(e.row.amountKopecks)), income) { go(Screen.EntryCard, e.row.id) }
        }
    }
}

@Composable
internal fun FilterForm(data: Books, vm: BooksViewModel, back: () -> Unit) = Page {
    var account by rememberSaveable { mutableLongStateOf(vm.filters.account) }
    var category by rememberSaveable { mutableLongStateOf(vm.filters.category) }
    var month by rememberSaveable { mutableStateOf(vm.filters.month) }
    var order by rememberSaveable { mutableIntStateOf(vm.filters.sort) }
    Pick(R.string.account, account, mapOf(0L to s(R.string.all_accounts)) + data.accounts.associate { it.id to it.name }) { account = it }
    Pick(R.string.category, category, mapOf(0L to s(R.string.all_categories)) + data.categories.associate {
        it.id to s(R.string.parts, it.name, s(if (it.kind == "I") R.string.income else R.string.expense))
    }) { category = it }
    val periods = (data.entries.map { it.row.bookedOn.take(7) } + vm.period + month)
        .filter { it.isNotBlank() }.distinct().sortedDescending()
    Pick(R.string.month, month, mapOf("" to s(R.string.all_months)) + periods.associateWith(::monthName)) { month = it }
    Pick(R.string.sort, order, sorts.indices.associateWith { s(sorts[it]) }) { order = it }
    Action(s(R.string.apply_filters)) {
        vm.filters = Filters(vm.filters.query, account, category, month, order)
        back()
    }
    Action(s(R.string.reset), Color.White) { vm.filters = Filters(); back() }
}

@Composable
internal fun Progress(spent: Long, limit: Long) {
    LinearProgressIndicator(progress = { (spent.toFloat() / limit).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(9.dp).clip(panelShape),
        color = if (spent > limit) red else green, trackColor = line, gapSize = 0.dp, drawStopIndicator = {})
}

@Composable
internal fun Budgets(data: Books, vm: BooksViewModel, go: Go) = Page {
    Period(vm.period) { vm.period = it }
    val items = data.budgets.filter { it.period == vm.period }
    if (items.isEmpty()) Heading(s(R.string.no_budgets))
    items.forEach { b ->
        val spent = data.spent(b)
        val left = remaining(b.limitKopecks, spent)
        Panel({ go(Screen.BudgetCard, b.id) }) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Box(Modifier.weight(1f)) { Heading(data.name(b.categoryId)) }
                Glyph(R.drawable.ic_next)
            }
            Progress(spent, b.limitKopecks)
            Caption(s(R.string.progress, money(spent), money(b.limitKopecks)))
            if (left < 0) Heading(s(R.string.over, money(-left)), red)
            else Heading(s(R.string.left_amount, money(left)))
        }
    }
}

@Composable
internal fun Report(data: Books, vm: BooksViewModel) = Page {
    Period(vm.period) { vm.period = it }
    val totals = data.totals.filter { it.month == vm.period }
    val income = totals.filter { it.kind == "I" }.sumOf { it.amount }
    val costs = totals.filter { it.kind == "E" }
    val spent = costs.sumOf { it.amount }
    Hero(s(R.string.difference), income - spent, s(R.string.summary, money(income), money(spent)), R.drawable.ic_chart)
    Panel {
        Heading(s(R.string.structure))
        if (spent == 0L) Caption(s(R.string.no_expenses)) else Chart(data, costs, spent)
    }
}

@Composable
private fun ColumnScope.Chart(data: Books, costs: List<Total>, spent: Long) {
    val colors = listOf(green, Color(0xFFED965B), Color(0xFF6A60AE), Color(0xFF487DB2), Color(0xFF98594D))
    Box(Modifier.size(156.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            var start = -90f
            costs.forEachIndexed { i, total ->
                val angle = (share(total.amount, spent) * 3.6).toFloat()
                drawArc(colors[i % colors.size], start, angle, false, style = Stroke(20.dp.toPx()))
                start += angle
            }
        }
        Box(Modifier.widthIn(max = 110.dp)) { Text(money(spent), fontWeight = SemiBold) }
    }
    costs.forEachIndexed { i, total ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(12.dp).background(colors[i % colors.size], panelShape))
            Text(data.name(total.categoryId), Modifier.weight(1f), fontSize = 15.sp)
            Text(String.format(russian, s(R.string.percent), money(total.amount), share(total.amount, spent)), fontSize = 14.sp, fontWeight = SemiBold)
        }
        if (i < costs.lastIndex) HorizontalDivider(color = line)
    }
}

