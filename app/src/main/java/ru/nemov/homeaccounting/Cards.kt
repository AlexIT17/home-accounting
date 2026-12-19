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

private data class DeleteInfo(val title: Int, val text: String, val edit: Screen,
    val blocked: Int = 0, val action: suspend AccountingDao.() -> Unit)

@Composable
internal fun CardPage(page: Screen, id: Long, data: Books, vm: BooksViewModel, go: Go, back: () -> Unit) = Page {
    var confirm by rememberSaveable { mutableStateOf(false) }
    val info = when (page) {
        Screen.AccountCard -> AccountDetails(data, id)
        Screen.CategoryCard -> CategoryDetails(data, id)
        Screen.EntryCard -> EntryDetails(data, id)
        else -> BudgetDetails(data, id)
    } ?: return@Page
    Action(s(R.string.edit), enabled = !vm.busy) { go(info.edit, id) }
    TextButton({ if (info.blocked != 0) vm.message(info.blocked) else confirm = true },
        Modifier.fillMaxWidth(), enabled = !vm.busy) { Text(s(R.string.delete), color = red) }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text(s(info.title)) },
        text = { Text(info.text) }, containerColor = Color.White,
        dismissButton = { OutlinedButton({ confirm = false }) { Text(s(R.string.cancel)) } },
        confirmButton = {
            TextButton({
                confirm = false
                vm.write(R.string.deleted, {
                    if (page == Screen.AccountCard && vm.filters.account == id) vm.filters = vm.filters.copy(account = 0)
                    if (page == Screen.CategoryCard && vm.filters.category == id) vm.filters = vm.filters.copy(category = 0)
                    back()
                }, info.action)
            }) { Text(s(R.string.delete), color = red) }
        })
}

@Composable
private fun AccountDetails(data: Books, id: Long): DeleteInfo? {
    val a = data.accounts.find { it.id == id } ?: return null
    val balance = data.balance(a)
    Hero(a.name, balance, s(R.string.balance))
    Panel {
        Detail(R.string.type, s(if (a.kind == "CARD") R.string.card else R.string.cash))
        HorizontalDivider(color = line)
        Detail(R.string.opening, money(a.openingKopecks))
        HorizontalDivider(color = line)
        Detail(R.string.change, money(balance - a.openingKopecks))
    }
    val blocked = if (data.entries.any { it.row.accountId == id }) R.string.linked_account else 0
    return DeleteInfo(R.string.delete_account, s(R.string.irreversible, a.name), Screen.AccountForm, blocked) { delete(a) }
}

@Composable
private fun CategoryDetails(data: Books, id: Long): DeleteInfo? {
    val c = data.categories.find { it.id == id } ?: return null
    Panel {
        Heading(c.name)
        Detail(R.string.kind, s(if (c.kind == "I") R.string.income else R.string.expense))
        Detail(R.string.operations_count, data.entries.count { it.row.categoryId == id }.toString())
        Detail(R.string.budgets_count, data.budgets.count { it.categoryId == id }.toString())
    }
    return DeleteInfo(R.string.delete_category, s(R.string.irreversible, c.name), Screen.CategoryForm,
        if (data.used(c)) R.string.linked_category else 0) { delete(c) }
}

@Composable
private fun EntryDetails(data: Books, id: Long): DeleteInfo? {
    val e = data.entries.find { it.row.id == id } ?: return null
    Hero(s(if (e.kind == "I") R.string.income else R.string.expense), e.row.amountKopecks, e.category)
    Panel {
        Detail(R.string.account, e.account)
        Detail(R.string.date, LocalDate.parse(e.row.bookedOn).format(dateFormat))
        Detail(R.string.note, e.row.note ?: s(R.string.dash))
    }
    return DeleteInfo(R.string.delete_operation, s(R.string.recalc, s(R.string.parts, e.category, money(e.row.amountKopecks))),
        Screen.EntryForm) { delete(e.row) }
}

@Composable
private fun BudgetDetails(data: Books, id: Long): DeleteInfo? {
    val b = data.budgets.find { it.id == id } ?: return null
    val spent = data.spent(b)
    val description = s(R.string.parts, data.name(b.categoryId), monthName(b.period))
    Hero(s(R.string.left), remaining(b.limitKopecks, spent), description)
    Panel {
        Detail(R.string.limit, money(b.limitKopecks))
        Detail(R.string.spent, money(spent))
        Progress(spent, b.limitKopecks)
    }
    return DeleteInfo(R.string.delete_budget, s(R.string.keep_entries, description), Screen.BudgetForm) { delete(b) }
}
