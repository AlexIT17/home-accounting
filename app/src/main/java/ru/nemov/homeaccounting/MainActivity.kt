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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** Точка входа в локальную бухгалтерию. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.light(0, 0))
        setContent {
            MaterialTheme(lightColorScheme(primary = green, secondaryContainer = mint, background = paper,
                surface = Color.White, onBackground = ink, onSurface = ink, error = red)) { Accounting() }
        }
    }
}

internal enum class Screen(val title: Int, val icon: Int = 0) {
    Home(R.string.home, R.drawable.ic_card), Journal(R.string.journal, R.drawable.ic_journal),
    Budgets(R.string.budgets, R.drawable.ic_cash), Report(R.string.report, R.drawable.ic_chart),
    Categories(R.string.categories), FiltersPage(R.string.filters), Exit(R.string.exit),
    AccountCard(R.string.account), CategoryCard(R.string.category), EntryCard(R.string.operation), BudgetCard(R.string.budget),
    AccountForm(R.string.new_account), CategoryForm(R.string.new_category), EntryForm(R.string.new_operation), BudgetForm(R.string.new_budget)
}

internal typealias Go = (Screen, Long) -> Unit

/** Общее состояние разделов и последовательная запись изменений. */
internal class BooksViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.open(app)
    private val repo = Repository(db)
    val books = repo.books.catch { error = true }.stateIn<Books?>(viewModelScope, SharingStarted.Eagerly, null)
    var error by mutableStateOf(false)
    var filters by mutableStateOf(Filters())
    var period by mutableStateOf(YearMonth.now().toString())
    var busy by mutableStateOf(false)

    fun message(id: Int) = Toast.makeText(getApplication<Application>(), id, Toast.LENGTH_SHORT).show()

    fun write(messageId: Int, done: () -> Unit, action: suspend AccountingDao.() -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repo.write(action)
                message(messageId)
                busy = false
                done()
            } catch (e: android.database.SQLException) {
                message(R.string.write_error)
            } finally { busy = false }
        }
    }

    override fun onCleared() = db.close()
}

@Composable
private fun Accounting(vm: BooksViewModel = viewModel()) {
    val books by vm.books.collectAsState()
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route?.substringBefore('/') ?: "Home"
    val active = Screen.valueOf(route)
    val go: Go = { page, id ->
        nav.navigate(page.name + "/" + id) {
            if (page.icon != 0) popUpTo("Home/{id}") { inclusive = page == Screen.Home }
            launchSingleTop = true
        }
    }
    Scaffold(bottomBar = { if (active.icon != 0) Tabs(active, go) },
        floatingActionButton = { AddButton(active, go) }) { padding ->
        NavHost(nav, "Home/0", Modifier.padding(padding)) {
            Screen.entries.forEach { screen ->
                composable(screen.name + "/{id}") { entry ->
                    val id = entry.arguments?.getString("id")?.toLongOrNull() ?: 0L
                    val back: () -> Unit = { if (!vm.busy) nav.popBackStack() }
                    Column(Modifier.fillMaxSize().widthIn(max = 680.dp)) {
                        if (screen != Screen.Exit) Header(screen, id, go, back)
                        val data = books
                        if (data == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(s(if (vm.error) R.string.load_error else R.string.loading))
                        } else Content(screen, id, data, vm, go, back)
                    }
                }
            }
        }
    }
}

@Composable
private fun Content(screen: Screen, id: Long, data: Books, vm: BooksViewModel, go: Go, back: () -> Unit) {
    BackHandler(vm.busy) {}
    when (screen) {
        Screen.Home -> Home(data, go)
        Screen.Categories -> Categories(data, go)
        Screen.Journal -> Journal(data, vm, go)
        Screen.FiltersPage -> FilterForm(data, vm, back)
        Screen.Budgets -> Budgets(data, vm, go)
        Screen.Report -> Report(data, vm)
        Screen.Exit -> Column(Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Heading(s(R.string.done))
            Text(s(R.string.stored))
            Action(s(R.string.again), click = back)
            val activity = LocalContext.current as? android.app.Activity
            BackHandler { activity?.finish() }
        }
        Screen.AccountCard, Screen.CategoryCard, Screen.EntryCard, Screen.BudgetCard ->
            CardPage(screen, id, data, vm, go, back)
        else -> EditForm(screen, id, data, vm, go, back)
    }
}

@Composable
private fun Tabs(active: Screen, go: Go) {
    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
        Screen.entries.filter { it.icon != 0 }.forEach { page ->
            val selected = active == page
            NavigationBarItem(selected, { if (!selected) go(page, 0) },
                icon = { Glyph(page.icon, color = if (selected) green else muted) },
                label = { Text(s(if (page == Screen.Home) R.string.accounts else page.title),
                    fontSize = 13.sp, color = if (selected) green else muted) })
        }
    }
}

@Composable
private fun AddButton(page: Screen, go: Go) {
    val budget = page == Screen.Budgets
    if (budget || page == Screen.Home || page == Screen.Journal) {
        ExtendedFloatingActionButton(
            text = { Text(s(if (budget) R.string.budget else R.string.operation), fontSize = 16.sp) },
            icon = { Glyph(R.drawable.ic_plus, color = Color.White) },
            onClick = { go(if (budget) Screen.BudgetForm else Screen.EntryForm, 0) },
            containerColor = green, contentColor = Color.White)
    }
}

@Composable
private fun Header(page: Screen, id: Long, go: Go, back: () -> Unit) {
    val title = if (id == 0L) page.title else when (page) {
        Screen.AccountForm -> R.string.edit_account
        Screen.CategoryForm -> R.string.edit_category
        Screen.BudgetForm -> R.string.edit_budget
        Screen.EntryForm -> R.string.edit_operation
        else -> page.title
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (page.icon == 0) IconButton(back) { Glyph(R.drawable.ic_back, s(R.string.back)) }
        else Spacer(Modifier.width(10.dp))
        Text(s(title), Modifier.weight(1f), fontSize = 23.sp, fontWeight = SemiBold)
        if (page == Screen.Home) IconButton({ go(Screen.Exit, 0) }) { Glyph(R.drawable.ic_exit, s(R.string.exit)) }
        if (page == Screen.Journal) IconButton({ go(Screen.FiltersPage, 0) }) { Glyph(R.drawable.ic_filters, s(R.string.filters)) }
    }
}


