package com.moneytrail.app.widget

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.moneytrail.app.MoneyTrailApp
import com.moneytrail.app.ledger.Account
import com.moneytrail.app.ledger.AccountKind
import com.moneytrail.app.ledger.Balances
import com.moneytrail.app.ledger.LedgerError
import com.moneytrail.app.ledger.LedgerSnapshot
import com.moneytrail.app.ledger.PostResult
import com.moneytrail.app.ui.asInput
import java.time.Instant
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

/** Accounts a repayment can come into. */
fun repaymentAccounts(data: LedgerSnapshot): List<Account> = data.accounts.filter {
    it.archivedAt == null && (it.kind == AccountKind.CASH || it.kind == AccountKind.BANK)
}

class QuickEntryViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    /** Set when the pop-up was opened from Dues. */
    val personId: Long? = saved.get<Long>(QuickEntryActivity.EXTRA_PERSON_ID)

    private val graph = (app as MoneyTrailApp).graph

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
        categoryId = if (categoryId == id) null else id
        saved[CATEGORY] = categoryId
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
            val cash = cashAccount(snapshot) ?: return
            cashExpense(cash.id, money, categoryId, key, now)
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
                    is PostResult.Posted, is PostResult.Duplicate -> done = true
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
}
