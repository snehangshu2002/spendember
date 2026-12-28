package com.spendember.app.ui.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendember.app.core.Money
import com.spendember.app.ledger.Account
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.asInput
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Serializable
import java.time.LocalDate

data class AccountForm(
    val accountId: Long,
    val name: String,
    val kind: AccountKind,
    val last4: String,
    val opening: String,
    /** ISO date, such as 2026-12-28. */
    val openingDate: String,
) : Serializable

private const val FORM = "account"

class AccountViewModel(
    private val saved: SavedStateHandle,
    private val writer: LedgerWriter,
) : ViewModel() {
    var form by mutableStateOf(saved.get<AccountForm>(FORM))
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    fun start(view: LedgerView, accountId: Long) {
        if (form != null) return
        val account = view.data.accounts.firstOrNull { it.id == accountId }
        put(
            if (account == null) {
                AccountForm(0, "", AccountKind.BANK, "", "", view.today.toString())
            } else {
                AccountForm(
                    accountId = account.id,
                    name = account.name,
                    kind = account.kind,
                    last4 = account.last4.orEmpty(),
                    opening = account.opening.asInput(),
                    openingDate = account.openingAt.atZone(view.zone).toLocalDate().toString(),
                )
            },
        )
    }

    fun update(change: (AccountForm) -> AccountForm) {
        val current = form ?: return
        error = null
        put(change(current))
    }

    private fun put(next: AccountForm) {
        form = next
        saved[FORM] = next
    }

    fun save(view: LedgerView) {
        val current = form ?: return
        if (saving || done) return
        val original = view.data.accounts.firstOrNull { it.id == current.accountId }
        val name = current.name.trim()
        val last4 = if (current.kind == AccountKind.CASH) "" else current.last4
        val opening = when {
            // Unchanged, including a negative balance that could not be typed again.
            original != null && current.opening == original.opening.asInput() -> original.opening
            current.opening.isBlank() -> Money.ZERO
            else -> Money.parse(current.opening)
        }
        val problem = when {
            name.isEmpty() -> "Enter a name"
            last4.isNotEmpty() && last4.length != 4 -> "Enter all 4 digits, or leave it empty"
            opening == null -> "Enter the opening balance in numbers, for example 1500 or 1500.50"
            else -> null
        }
        if (problem != null || opening == null) {
            error = problem
            return
        }
        // Keep the exact opening time unless another date was picked.
        val date = LocalDate.parse(current.openingDate)
        if (date > view.today) {
            error = "The opening date cannot be in the future"
            return
        }
        val openingAt = original?.openingAt?.takeIf { it.atZone(view.zone).toLocalDate() == date }
            ?: date.atStartOfDay(view.zone).toInstant()
        val account = Account(
            id = current.accountId,
            name = name,
            kind = current.kind,
            last4 = last4.ifEmpty { null },
            opening = opening,
            openingAt = openingAt,
            archivedAt = original?.archivedAt,
        )
        saving = true
        error = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { writer.saveAccount(account) }
                done = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not save the account. Try again."
            } finally {
                saving = false
            }
        }
    }
}
