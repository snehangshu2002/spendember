package com.moneytrail.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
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
import com.moneytrail.app.ui.theme.Square
import com.moneytrail.app.ui.theme.Term

private val TABS = listOf("home", "entries", "people", "accounts")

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

/** [editEntryId] opens that entry for editing, for example from a widget. Zero means none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoneyTrailRoot(store: LedgerStore, writer: LedgerWriter, editEntryId: Long = 0, onEditOpened: () -> Unit = {}) {
    val ledger = viewModel<LedgerViewModel> { LedgerViewModel(store, writer) }
    val state = ledger.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val onTab = route in TABS

    // Waits for the first screen, because there is nothing to navigate from before it.
    val started = backStack != null
    LaunchedEffect(editEntryId, started) {
        if (editEntryId != 0L && started) {
            nav.navigate(addRoute(entryId = editEntryId))
            onEditOpened()
        }
    }

    val undo = ledger.undoEntryId
    LaunchedEffect(undo) {
        if (undo != null) {
            val result = snackbar.showSnackbar(
                message = "entry deleted",
                actionLabel = "undo",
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
        containerColor = Term.surface,
        topBar = { if (onTab) Box(Modifier.background(Term.surface).statusBarsPadding()) { PromptHeader() } },
        snackbarHost = { SnackbarHost(snackbar) { Message(it) } },
        bottomBar = { if (onTab) BottomBar(route, onSelect = { nav.openTab(it) }) },
        floatingActionButton = {
            if (onTab) {
                TermButton("+ add", { nav.open(addRoute()) }, kind = ButtonKind.PRIMARY, description = "Add entry")
            }
        },
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = "home",
            enterTransition = { fadeIn(tween(80)) },
            exitTransition = { fadeOut(tween(80)) },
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
        is LedgerState.Failed -> ErrorText(state.message, Modifier.padding(16.dp))
        is LedgerState.Ready -> content(state.view)
    }
}

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Term.panel)
            .drawBehind { drawRect(Term.border, size = Size(size.width, 1.dp.toPx())) }
            .navigationBarsPadding().selectableGroup(),
    ) {
        TABS.forEach { tab ->
            val active = tab == current
            Box(
                Modifier.weight(1f).heightIn(min = 52.dp)
                    .selectable(active, role = Role.Tab) { onSelect(tab) }
                    .drawBehind { if (active) drawRect(Term.green, size = Size(size.width, 2.dp.toPx())) }
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Four tabs share one row, so a long name shrinks to fit when the font is set large.
                BasicText(
                    if (active) "[$tab]" else tab,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (active) Term.green else Term.muted,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp),
                    modifier = Modifier.clearAndSetSemantics { contentDescription = tab },
                )
            }
        }
    }
}

/** The line at the bottom, such as "entry deleted [ undo ]". */
@Composable
private fun Message(data: SnackbarData) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Term.panel, Square).border(1.dp, Term.border, Square)
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        data.visuals.actionLabel?.let { TermButton(it, { data.performAction() }, kind = ButtonKind.ACCENT) }
        TermButton("x", { data.dismiss() }, description = "Dismiss")
    }
}
