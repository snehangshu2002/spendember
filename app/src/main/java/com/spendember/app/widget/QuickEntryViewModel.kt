package com.spendember.app.widget

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.spendember.app.SpendemberApp
import com.spendember.app.core.Money
import com.spendember.app.ledger.lastUsedAccount
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.AccountRef
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerError
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.usualCategory
import com.spendember.app.ui.asInput
import com.spendember.app.ui.buildLedgerView
import com.spendember.app.ui.voice.sorted
import com.spendember.app.voice.Spoken
import com.spendember.app.voice.VoiceParser
import com.spendember.app.voice.categoryOf
import com.spendember.app.voice.events
import com.spendember.app.voice.isPlainSpending
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KEY = "key"
private const val AMOUNT = "amount"
private const val REPLACE = "replace"
private const val CATEGORY = "category"
private const val ACCOUNT = "account"
private const val NAME = "name"
private const val KEEP = "keep"
private const val FIXED = "fixed"
private const val STARTED = "started"
private const val PICKED = "picked"

/** Accounts a repayment can come into. */
fun repaymentAccounts(data: LedgerSnapshot): List<Account> = data.accounts.filter {
    it.archivedAt == null && (it.kind == AccountKind.CASH || it.kind == AccountKind.BANK)
}

class QuickEntryViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    /** Set when the pop-up was opened from Dues. */
    val personId: Long? = saved.get<Long>(QuickEntryActivity.EXTRA_PERSON_ID)

    /** Set when it was opened from a button that has no price. */
    private val buttonId: Long = saved.get<Long>(QuickEntryActivity.EXTRA_BUTTON_ID) ?: 0

    private val graph = (app as SpendemberApp).graph

    /** One per opened pop-up, so that saving twice saves once. */
    private val key: String = saved.get<String>(KEY) ?: "popup:${UUID.randomUUID()}".also { saved[KEY] = it }

    var data by mutableStateOf<LedgerSnapshot?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    var amount by mutableStateOf(saved.get<String>(AMOUNT).orEmpty())
        private set
    var categoryId by mutableStateOf(saved.get<Long>(CATEGORY))
        private set
    private var accountId by mutableStateOf(saved.get<Long>(ACCOUNT))
    var name by mutableStateOf(saved.get<String>(NAME).orEmpty())
        private set

    /** Also makes a widget button of this. */
    var keep by mutableStateOf(saved.get<Boolean>(KEEP) == true)
        private set

    /** Whether that button always has this price. */
    var fixedPrice by mutableStateOf(saved.get<Boolean>(FIXED) != false)
        private set

    /** One typed line that fills in the rest. */
    var line by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            try {
                graph.ensureReady()
                graph.store.snapshot.collect {
                    fillInDue(it)
                    startWith(it)
                    data = it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
        }
    }

    /** A repayment starts with everything that is due, once. */
    private fun fillInDue(snapshot: LedgerSnapshot) {
        if (personId == null || saved.contains(AMOUNT)) return
        val due = receivables(Balances(snapshot)).firstOrNull { it.personId == personId } ?: return
        put(due.amount.asInput())
        saved[REPLACE] = true
    }

    /** Spending starts with the account used last, or cash, and with what the tapped button knows. */
    private fun startWith(snapshot: LedgerSnapshot) {
        if (personId != null || saved.contains(STARTED)) return
        saved[STARTED] = true
        snapshot.buttons.firstOrNull { it.id == buttonId }?.let { choose(it, snapshot) }
        if (accountId == null) (lastUsedAccount(snapshot) ?: cashAccount(snapshot))?.let { chooseAccount(it.id) }
    }

    /** Fills in everything a saved button stands for. */
    fun choose(button: QuickButton, snapshot: LedgerSnapshot) {
        rename(button.name)
        put(button.price?.asInput().orEmpty())
        saved[REPLACE] = true
        setCategory(button.categoryId, picked = button.categoryId != null)
        accountOf(button, snapshot)?.let { chooseAccount(it.id) }
        error = null
    }

    /** What was typed or said in one line. What it did not name stays as it is. */
    fun fill(spoken: Spoken) {
        spoken.amount?.let {
            put(it.asInput())
            saved[REPLACE] = true
        }
        spoken.name?.let { rename(it) }
        spoken.categoryId?.let { setCategory(it, picked = true) }
        spoken.accountId?.let { chooseAccount(it) }
        on = spoken.on
        line = ""
        error = if (spoken.amount == null) "The amount was not clear. Enter it." else null
    }

    /** The day named in the line. Null means now. */
    private var on: LocalDate? = null

    /** Reads [line]. Calls [tooMuch] when it says more than this box can show, such as a loan. */
    fun read(tooMuch: (String) -> Unit) {
        val snapshot = data ?: return
        val words = line.trim()
        if (words.isEmpty() || reading) return
        reading = true
        viewModelScope.launch {
            try {
                val zone = ZoneId.systemDefault()
                val view = withContext(Dispatchers.Default) { buildLedgerView(snapshot, LocalDate.now(zone), zone) }
                val parser = VoiceParser(
                    snapshot.people.map { it.name }, view.accounts.map { it.account }, view.categories, view.today,
                )
                val only = parser.events(words).singleOrNull()
                    ?.takeIf { it.isPlainSpending || it.kind == null && it.person == null }
                if (only == null) {
                    line = ""
                    tooMuch(words)
                    return@launch
                }
                fill(only.copy(categoryId = null))
                // A provider takes a moment, so the category comes when it is known.
                val found = graph.smartReader.sorted(only, view).categoryId
                if (found != null && !done && name == only.name) {
                    if (saved.get<Boolean>(PICKED) != true) setCategory(found, picked = false)
                }
            } finally {
                reading = false
            }
        }
    }

    var reading by mutableStateOf(false)
        private set

    /** Everything is saved already, by the voice box. */
    fun savedElsewhere() {
        done = true
    }

    fun rename(text: String) {
        name = text
        saved[NAME] = text
        error = null
        val snapshot = data ?: return
        if (saved.get<Boolean>(PICKED) == true) return
        setCategory(usualCategory(Balances(snapshot), text) ?: categoryOf(text, snapshot.categories)?.id, picked = false)
    }

    fun keepAsButton(on: Boolean) {
        keep = on
        saved[KEEP] = on
        error = null
    }

    fun fixPrice(on: Boolean) {
        fixedPrice = on
        saved[FIXED] = on
    }

    private fun put(text: String) {
        amount = text
        saved[AMOUNT] = text
    }

    fun press(padKey: String) {
        if (saving) return
        put(padPress(amount, padKey, replace = saved.get<Boolean>(REPLACE) == true))
        saved[REPLACE] = false
        error = null
    }

    /** Tapping the chosen category again clears it. */
    fun chooseCategory(id: Long) {
        setCategory(if (categoryId == id) null else id, picked = true)
    }

    /** A category that was tapped or belongs to a button stays, whatever the name becomes. */
    private fun setCategory(id: Long?, picked: Boolean) {
        categoryId = id
        saved[CATEGORY] = id
        saved[PICKED] = picked
    }

    fun chooseAccount(id: Long) {
        accountId = id
        saved[ACCOUNT] = id
        error = null
    }

    /** The chosen account, or the only one there is. */
    fun chosenAccount(accounts: List<Account>): Account? =
        accounts.firstOrNull { it.id == accountId } ?: accounts.singleOrNull()

    fun save() {
        if (saving || done) return
        val snapshot = data ?: return
        val money = typedAmount(amount)
        if (money == null) {
            error = LedgerError.AMOUNT_NOT_POSITIVE.message
            return
        }
        val now = Instant.now()
        val candidate = if (personId == null) {
            val account = chosenAccount(spendingAccounts(snapshot))
            if (account == null) {
                error = LedgerError.ACCOUNT_NOT_FOUND.message
                return
            }
            if (keep && name.isBlank()) {
                error = "Enter a name for the button"
                return
            }
            val zone = ZoneId.systemDefault()
            val at = on?.atTime(now.atZone(zone).toLocalTime())?.atZone(zone)?.toInstant() ?: now
            quickExpense(account.id, money, categoryId, key, at, name.trim().ifEmpty { null })
        } else {
            val person = snapshot.people.firstOrNull { it.id == personId } ?: return
            val account = chosenAccount(repaymentAccounts(snapshot))
            if (account == null) {
                error = LedgerError.ACCOUNT_NOT_FOUND.message
                return
            }
            repayment(account.id, person.id, person.name, money, key, now)
        }
        saving = true
        error = null
        viewModelScope.launch {
            try {
                when (val result = withContext(Dispatchers.IO) { graph.writer.post(candidate) }) {
                    // A duplicate means this pop-up was already saved.
                    is PostResult.Posted, is PostResult.Duplicate -> {
                        if (personId == null && keep) keepButton(snapshot, money, candidate.account)
                        done = true
                    }
                    is PostResult.Rejected -> {
                        error = result.error.message
                        saving = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not save. Try again."
                saving = false
            }
        }
    }

    /** A button of the same name is changed instead of adding a second one. */
    private suspend fun keepButton(snapshot: LedgerSnapshot, money: Money, account: AccountRef) = withContext(Dispatchers.IO) {
        val old = snapshot.buttons.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
        graph.writer.saveButton(
            QuickButton(
                id = old?.id ?: 0,
                name = name.trim(),
                price = money.takeIf { fixedPrice },
                categoryId = categoryId,
                accountId = (account as? AccountRef.ById)?.id,
            ),
        )
    }
}
