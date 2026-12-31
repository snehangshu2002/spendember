package com.spendember.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.spendember.app.SpendemberApp
import com.spendember.app.backup.BackupController
import com.spendember.app.ledger.LedgerStore
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.ledger.PeriodKind
import com.spendember.app.report.ReportExporter
import com.spendember.app.ui.accounts.AccountEditScreen
import com.spendember.app.ui.accounts.AccountViewModel
import com.spendember.app.ui.accounts.AccountsScreen
import com.spendember.app.ui.accounts.CountCashScreen
import com.spendember.app.ui.accounts.CountCashViewModel
import com.spendember.app.ui.add.AddScreen
import com.spendember.app.ui.add.AddViewModel
import com.spendember.app.ui.backup.BackupScreen
import com.spendember.app.ui.backup.BackupViewModel
import com.spendember.app.ui.backup.RestoreScreen
import com.spendember.app.ui.entries.EntriesScreen
import com.spendember.app.ui.entries.EntryDetailScreen
import com.spendember.app.ui.home.HomeScreen
import com.spendember.app.ui.people.PeopleScreen
import com.spendember.app.ui.people.PersonScreen
import com.spendember.app.ui.plan.BudgetScreen
import com.spendember.app.ui.plan.ButtonScreen
import com.spendember.app.ui.plan.ButtonsScreen
import com.spendember.app.ui.plan.PlanScreen
import com.spendember.app.ui.plan.PlanViewModel
import com.spendember.app.ui.plan.RepeatScreen
import com.spendember.app.ui.plan.SalaryDayScreen
import com.spendember.app.ui.reports.ReportEntriesScreen
import com.spendember.app.ui.reports.ReportScreen
import com.spendember.app.ui.settings.SettingsScreen
import com.spendember.app.ui.settings.SettingsViewModel
import com.spendember.app.ui.theme.CardShape
import com.spendember.app.ui.theme.Ember
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.voice.SmartReader
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The sections, in the order they lie side by side. */
enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Home),
    ENTRIES("Entries", Icons.Entries),
    PLAN("Plan", Icons.Plan),
    PEOPLE("People", Icons.People),
    ACCOUNTS("Accounts", Icons.Accounts),
}

/** The one screen that holds all sections. */
private const val TABS = "tabs"

private const val ADD = "add?entryId={entryId}&personId={personId}&way={way}"

fun addRoute(entryId: Long = 0, personId: Long = 0, way: String = "in") =
    "add?entryId=$entryId&personId=$personId&way=$way"

fun entryRoute(id: Long) = "entry/$id"

const val BUTTONS_ROUTE = "buttons"
const val SETTINGS_ROUTE = "settings"

private const val BACKUP = "backup?save={save}&change={change}"
private const val RESTORE = "restore"
private const val REPORTS = "reports"

private fun backupRoute(save: Boolean = false, change: Boolean = false) = "backup?save=$save&change=$change"

private fun NavHostController.open(route: String) = navigate(route) { launchSingleTop = true }

private val SLIDE = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** 1 when a screen opens over the sections or another screen, -1 on the way back to the sections. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.way(): Int =
    if (targetState.destination.route == TABS) -1 else 1

/** Goes back once, even if two taps or a finished save both ask for it. */
private fun NavHostController.close(from: NavBackStackEntry) {
    if (currentBackStackEntry?.id == from.id) popBackStack()
}

/** [opens] is a screen to go to at once, for example from a widget. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpendemberRoot(
    store: LedgerStore,
    writer: LedgerWriter,
    onVoice: () -> Unit,
    smartReader: SmartReader,
    backup: BackupController,
    exporter: ReportExporter,
    opens: String? = null,
    onOpened: () -> Unit = {},
) {
    val ledger = viewModel<LedgerViewModel> { LedgerViewModel(store, writer, smartReader) }
    val app = LocalContext.current.applicationContext as SpendemberApp
    val state = ledger.state.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val onTab = route == TABS
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    fun go(tab: Tab) {
        scope.launch { pager.animateScrollToPage(tab.ordinal, animationSpec = tween(420, easing = SLIDE)) }
    }
    // Where the finger is between the sections: 1.5 is halfway from Entries to Plan.
    val position = { pager.currentPage + pager.currentPageOffsetFraction }

    // Waits for the first screen, because there is nothing to navigate from before it.
    val started = backStack != null
    LaunchedEffect(opens, started) {
        if (opens != null && started) {
            // Settings may be on the screen already. The others start afresh each time.
            nav.navigate(opens) { launchSingleTop = opens == SETTINGS_ROUTE }
            onOpened()
        }
    }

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

    val exported = exporter.result
    LaunchedEffect(exported) {
        if (exported != null) {
            snackbar.showSnackbar(exported.message, withDismissAction = true, duration = SnackbarDuration.Long)
            exporter.toldResult()
        }
    }

    fun openEntry(id: Long) {
        ledger.clearDeleteError()
        nav.open(entryRoute(id))
    }

    Scaffold(
        containerColor = Tone.surface,
        snackbarHost = { SnackbarHost(snackbar) { Message(it) } },
        bottomBar = { if (onTab) BottomBar(pager.currentPage, position, onSelect = { go(it) }) },
        floatingActionButton = {
            if (onTab) {
                AddButtons(onVoice, onAdd = { nav.open(addRoute()) })
            }
        },
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = TABS,
            // What opens comes closer, and what it covers sinks back.
            enterTransition = {
                slideInHorizontally(tween(340, easing = SLIDE)) { it / 6 * way() } +
                    scaleIn(tween(340, easing = SLIDE), if (way() > 0) 1f else 0.93f) + fadeIn(tween(220))
            },
            exitTransition = {
                slideOutHorizontally(tween(340, easing = SLIDE)) { -it / 6 * way() } +
                    scaleOut(tween(340, easing = SLIDE), if (way() > 0) 0.93f else 1f) + fadeOut(tween(160))
            },
            // The sections run on behind the floating bar.
            modifier = (if (onTab) Modifier.padding(top = inner.calculateTopPadding()) else Modifier.padding(inner))
                .consumeWindowInsets(inner).imePadding(),
        ) {
            composable(TABS) {
                // Back goes to Home first, then out of the app.
                BackHandler(enabled = pager.currentPage != 0) { go(Tab.HOME) }
                // The header belongs to the sections, so that it leaves with them when a screen opens.
                Column {
                    AppHeader(position, onSettings = { nav.open(SETTINGS_ROUTE) })
                    HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), key = { Tab.entries[it] }) { page ->
                        when (Tab.entries[page]) {
                            Tab.HOME -> WhenReady(state.value) { view ->
                                HomeScreen(
                                    view = view,
                                    model = ledger,
                                    onEntry = { openEntry(it) },
                                    onPeople = { go(Tab.PEOPLE) },
                                    onPerson = { nav.open("person/$it") },
                                    onPlan = { go(Tab.PLAN) },
                                    onReports = { nav.open(REPORTS) },
                                    onAccounts = { go(Tab.ACCOUNTS) },
                                    onUnclear = {
                                        ledger.query = ""
                                        ledger.filter = EntryKind.UNCLEAR
                                        go(Tab.ENTRIES)
                                    },
                                    onAddAccount = { nav.open("account?accountId=0") },
                                    backup = backup,
                                    onBackUp = { nav.open(backupRoute(save = true)) },
                                    onRestore = { nav.open(RESTORE) },
                                )
                            }
                            Tab.ENTRIES -> WhenReady(state.value) { view ->
                                EntriesScreen(view, ledger, onEntry = { openEntry(it) })
                            }
                            Tab.PLAN -> WhenReady(state.value) { view ->
                                PlanScreen(
                                    view = view,
                                    onSalaryDay = { nav.open("salary") },
                                    onBudget = { nav.open("budget/$it") },
                                    onRepeat = { nav.open("repeat/$it") },
                                    onButtons = { nav.open(BUTTONS_ROUTE) },
                                )
                            }
                            Tab.PEOPLE -> WhenReady(state.value) { view ->
                                PeopleScreen(view, onPerson = { nav.open("person/$it") })
                            }
                            Tab.ACCOUNTS -> WhenReady(state.value) { view ->
                                AccountsScreen(
                                    view = view,
                                    onEdit = { nav.open("account?accountId=$it") },
                                    onCount = { nav.open("count/$it") },
                                )
                            }
                        }
                    }
                }
            }
            composable(BUTTONS_ROUTE) { screen ->
                WhenReady(state.value) { view ->
                    ButtonsScreen(
                        view = view,
                        onButton = { nav.open("button/$it") },
                        onAccept = { ledger.saveButton(it) },
                        onHide = { ledger.hideSuggestion(it.name) },
                        onClose = { nav.close(screen) },
                    )
                }
            }
            composable(SETTINGS_ROUTE) { screen ->
                SettingsScreen(
                    model = viewModel { SettingsViewModel(smartReader, app.graph.speechModel, app.scope) },
                    backup = backup,
                    onBackUp = { nav.open(backupRoute(save = true)) },
                    onRestore = { nav.open(RESTORE) },
                    onChangeLock = { nav.open(backupRoute(change = true)) },
                    onClose = { nav.close(screen) },
                )
            }
            composable(
                BACKUP,
                arguments = listOf(
                    navArgument("save") { type = NavType.BoolType; defaultValue = false },
                    navArgument("change") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { screen ->
                BackupScreen(
                    controller = backup,
                    model = viewModel { BackupViewModel() },
                    saveNow = screen.arguments?.getBoolean("save") == true,
                    change = screen.arguments?.getBoolean("change") == true,
                    onClose = { nav.close(screen) },
                )
            }
            composable(RESTORE) { screen ->
                val model = viewModel { BackupViewModel() }
                WhenReady(state.value) { view ->
                    RestoreScreen(backup, model, view.data, lostKey = false, onClose = { nav.close(screen) })
                }
            }
            composable("button/{id}", listOf(navArgument("id") { type = NavType.LongType })) { screen ->
                val form = viewModel<PlanViewModel> { PlanViewModel(writer) }
                val id = screen.arguments?.getLong("id") ?: 0L
                WhenReady(state.value) { view ->
                    ButtonScreen(form, view, id, onMove = { ledger.moveButton(id, it) }, onClose = { nav.close(screen) })
                }
            }
            composable(REPORTS) { screen ->
                WhenReady(state.value) { view ->
                    ReportScreen(
                        view = view,
                        exporter = exporter,
                        onLine = { kind, start, line -> nav.open("$REPORTS/$kind/$start/$line") },
                        onSalaryDay = { nav.open("salary") },
                        onClose = { nav.close(screen) },
                    )
                }
            }
            composable("$REPORTS/{kind}/{start}/{line}") { screen ->
                val kind = PeriodKind.valueOf(screen.arguments?.getString("kind") ?: PeriodKind.MONTH.name)
                val start = YearMonth.parse(screen.arguments?.getString("start"))
                val line = screen.arguments?.getString("line").orEmpty()
                WhenReady(state.value) { view ->
                    ReportEntriesScreen(view, kind, start, line, onEntry = { openEntry(it) }, onClose = { nav.close(screen) })
                }
            }
            composable("salary") { screen ->
                WhenReady(state.value) { view ->
                    SalaryDayScreen(view, onPick = { ledger.setSalaryDay(it) }, onClose = { nav.close(screen) })
                }
            }
            composable("budget/{id}", listOf(navArgument("id") { type = NavType.LongType })) { screen ->
                val form = viewModel<PlanViewModel> { PlanViewModel(writer) }
                WhenReady(state.value) { view ->
                    BudgetScreen(form, view, screen.arguments?.getLong("id") ?: 0L, onClose = { nav.close(screen) })
                }
            }
            composable("repeat/{id}", listOf(navArgument("id") { type = NavType.LongType })) { screen ->
                val form = viewModel<PlanViewModel> { PlanViewModel(writer) }
                WhenReady(state.value) { view ->
                    RepeatScreen(form, view, screen.arguments?.getLong("id") ?: 0L, onClose = { nav.close(screen) })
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

/** How much wider the open tab is than a closed one. */
private const val OPEN = 1.35f

/** The sections as a floating bar. The one in use opens to show its name, and follows the finger that moves the page. */
@Composable
private fun BottomBar(current: Int, position: () -> Float, onSelect: (Tab) -> Unit) {
    val page = Tone.surface
    val count = Tab.entries.size
    fun openness(index: Int) = (1f - abs(index - position())).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.3f to page.copy(alpha = 0.85f), 0.55f to page))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
    ) {
        Layout(
            content = {
                Tab.entries.forEachIndexed { index, tab ->
                    val active = index == current
                    Row(
                        Modifier.clip(PillShape)
                            .selectable(active, interactionSource = null, indication = null, role = Role.Tab) { onSelect(tab) }
                            .clearAndSetSemantics {
                                contentDescription = tab.label
                                selected = active
                                role = Role.Tab
                                onClick { onSelect(tab); true }
                            }
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(tab.icon, null, Modifier.size(22.dp), tint = if (active) Tone.onAccent else Tone.muted)
                        if (active) {
                            BasicText(
                                tab.label,
                                Modifier.weight(1f, fill = false).padding(start = 7.dp).graphicsLayer { alpha = openness(index) },
                                style = MaterialTheme.typography.labelMedium.copy(color = Tone.onAccent, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                softWrap = false,
                                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp),
                            )
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().lit(PillShape, 16.dp)
                .background(Brush.verticalGradient(listOf(Tone.panelTop, Tone.panel))).padding(6.dp)
                .drawBehind {
                    val unit = size.width / (count + OPEN)
                    val wide = unit * (1f + OPEN)
                    val at = position().coerceIn(0f, count - 1f)
                    translate(left = at * unit) {
                        drawRoundRect(Ember, size = Size(wide, size.height), cornerRadius = CornerRadius(size.height / 2))
                    }
                }
                .selectableGroup(),
        ) { tabs, room ->
            val unit = room.maxWidth / (count + OPEN)
            val high = 52.dp.roundToPx()
            val wide = tabs.indices.map { unit * (1f + OPEN * openness(it)) }
            val placed = tabs.mapIndexed { index, tab -> tab.measure(Constraints.fixed(wide[index].toInt(), high)) }
            layout(room.maxWidth, high) {
                var x = 0f
                placed.forEachIndexed { index, tab ->
                    tab.place(x.toInt(), 0)
                    x += wide[index]
                }
            }
        }
    }
}

/** The line at the bottom, such as "Entry deleted" with Undo. */
@Composable
private fun Message(data: SnackbarData) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .lit(CardShape).background(Tone.field)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        data.visuals.actionLabel?.let { PillButton(it, { data.performAction() }, kind = ButtonKind.ACCENT) }
        IconButton(Icons.Close, "Dismiss", { data.dismiss() })
    }
}
