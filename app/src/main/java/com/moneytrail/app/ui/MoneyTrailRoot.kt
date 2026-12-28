package com.moneytrail.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moneytrail.app.R
import com.moneytrail.app.ledger.LedgerStore
import com.moneytrail.app.ledger.LedgerWriter
import com.moneytrail.app.ui.accounts.AccountEditScreen
import com.moneytrail.app.ui.accounts.AccountViewModel
import com.moneytrail.app.ui.accounts.AccountsScreen
import com.moneytrail.app.ui.accounts.CountCashScreen
import com.moneytrail.app.ui.accounts.CountCashViewModel
import com.moneytrail.app.ui.add.AddScreen
import com.moneytrail.app.ui.add.AddViewModel
import com.moneytrail.app.ui.entries.EntriesScreen
import com.moneytrail.app.ui.entries.EntryDetailScreen
import com.moneytrail.app.ui.home.HomeScreen
import com.moneytrail.app.ui.people.PeopleScreen
import com.moneytrail.app.ui.people.PersonScreen
import kotlin.math.min

private data class Tab(val route: String, val label: String, val icon: Int)

private val TABS = listOf(
    Tab("home", "Home", R.drawable.ic_home),
    Tab("entries", "Entries", R.drawable.ic_entries),
    Tab("people", "People", R.drawable.ic_people),
    Tab("accounts", "Accounts", R.drawable.ic_accounts),
)

private const val ADD = "add?entryId={entryId}&personId={personId}&way={way}"

private fun addRoute(entryId: Long = 0, personId: Long = 0, way: String = "in") =
    "add?entryId=$entryId&personId=$personId&way=$way"

private fun NavHostController.openTab(route: String) {
    val start = graph.findStartDestination().id
    navigate(route) {
        popUpTo(start) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.open(route: String) = navigate(route) { launchSingleTop = true }

/** Goes back once, even if two taps or a finished save both ask for it. */
private fun NavHostController.close(from: NavBackStackEntry) {
    if (currentBackStackEntry?.id == from.id) popBackStack()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoneyTrailRoot(store: LedgerStore, writer: LedgerWriter) {
    val ledger = viewModel<LedgerViewModel> { LedgerViewModel(store, writer) }
    val state = ledger.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val onTab = TABS.any { it.route == route }

    val undo = ledger.undoEntryId
    LaunchedEffect(undo) {
        if (undo != null) {
            val result = snackbar.showSnackbar(
                message = "Entry deleted",
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) ledger.restore(undo) else ledger.clearUndo()
        }
    }
    val notice = ledger.notice
    LaunchedEffect(notice) {
        if (notice != null) {
            snackbar.showSnackbar(notice, withDismissAction = true, duration = SnackbarDuration.Long)
            ledger.clearNotice()
        }
    }

    fun openEntry(id: Long) {
        ledger.clearDeleteError()
        nav.open("entry/$id")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (onTab) BottomBar(route, onSelect = { nav.openTab(it) }) },
        floatingActionButton = {
            if (onTab) {
                ExtendedFloatingActionButton(
                    onClick = { nav.open(addRoute()) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add entry")
                }
            }
        },
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(inner).consumeWindowInsets(inner).imePadding(),
        ) {
            composable("home") {
                WhenReady(state.value) { view ->
                    HomeScreen(
                        view = view,
                        onEntry = { openEntry(it) },
                        onPeople = { nav.openTab("people") },
                        onUnclear = {
                            ledger.query = ""
                            ledger.filter = EntryKind.UNCLEAR
                            nav.openTab("entries")
                        },
                        onAddAccount = { nav.open("account?accountId=0") },
                    )
                }
            }
            composable("entries") {
                WhenReady(state.value) { view ->
                    EntriesScreen(view, ledger, onEntry = { openEntry(it) })
                }
            }
            composable("people") {
                WhenReady(state.value) { view ->
                    PeopleScreen(view, onPerson = { nav.open("person/$it") })
                }
            }
            composable("accounts") {
                WhenReady(state.value) { view ->
                    AccountsScreen(
                        view = view,
                        onEdit = { nav.open("account?accountId=$it") },
                        onCount = { nav.open("count/$it") },
                    )
                }
            }
            composable(
                ADD,
                arguments = listOf(
                    navArgument("entryId") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("personId") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("way") { type = NavType.StringType; defaultValue = "in" },
                ),
            ) { screen ->
                val form = viewModel<AddViewModel> { AddViewModel(createSavedStateHandle(), writer) }
                WhenReady(state.value) { view ->
                    AddScreen(
                        model = form,
                        view = view,
                        entryId = screen.arguments?.getLong("entryId") ?: 0L,
                        personId = screen.arguments?.getLong("personId") ?: 0L,
                        way = screen.arguments?.getString("way") ?: "in",
                        onClose = { nav.close(screen) },
                        onAddAccount = { nav.open("account?accountId=0") },
                    )
                }
            }
            composable(
                "entry/{entryId}",
                arguments = listOf(navArgument("entryId") { type = NavType.LongType }),
            ) { screen ->
                val id = screen.arguments?.getLong("entryId") ?: 0L
                WhenReady(state.value) { view ->
                    EntryDetailScreen(
                        view = view,
                        entryId = id,
                        error = ledger.deleteError?.takeIf { it.first == view.entry(id)?.entry?.id }?.second,
                        deleting = ledger.deleting,
                        onBack = { nav.close(screen) },
                        onEdit = { nav.open(addRoute(entryId = it)) },
                        onDelete = { ledger.delete(it) },
                    )
                }
            }
            composable(
                "person/{personId}",
                arguments = listOf(navArgument("personId") { type = NavType.LongType }),
            ) { screen ->
                val id = screen.arguments?.getLong("personId") ?: 0L
                WhenReady(state.value) { view ->
                    PersonScreen(
                        view = view,
                        personId = id,
                        onBack = { nav.close(screen) },
                        onEntry = { openEntry(it) },
                        onPaidBack = { way -> nav.open(addRoute(personId = id, way = way)) },
                    )
                }
            }
            composable(
                "account?accountId={accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.LongType; defaultValue = 0L }),
            ) { screen ->
                val form = viewModel<AccountViewModel> { AccountViewModel(createSavedStateHandle(), writer) }
                WhenReady(state.value) { view ->
                    AccountEditScreen(
                        model = form,
                        view = view,
                        accountId = screen.arguments?.getLong("accountId") ?: 0L,
                        onClose = { nav.close(screen) },
                    )
                }
            }
            composable(
                "count/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
            ) { screen ->
                val form = viewModel<CountCashViewModel> { CountCashViewModel(createSavedStateHandle(), writer) }
                WhenReady(state.value) { view ->
                    CountCashScreen(
                        model = form,
                        view = view,
                        accountId = screen.arguments?.getLong("accountId") ?: 0L,
                        onClose = { nav.close(screen) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WhenReady(state: LedgerState, content: @Composable (LedgerView) -> Unit) {
    when (state) {
        LedgerState.Loading -> Loading()
        is LedgerState.Failed -> ErrorText(state.message, Modifier.padding(24.dp))
        is LedgerState.Ready -> content(state.view)
    }
}

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    // Four labels must share one row, so they stop growing at 1.3 times. The system bars do the same.
    val fontScale = LocalDensity.current.fontScale
    val size = (12f * min(fontScale, 1.3f) / fontScale).sp
    NavigationBar {
        TABS.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = { onSelect(tab.route) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(tab.label, fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}
