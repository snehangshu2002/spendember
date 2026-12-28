package com.moneytrail.app.ui.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytrail.app.core.Money
import com.moneytrail.app.ledger.LedgerWriter
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

private const val AMOUNT = "counted"
private const val RESULT = "result"

class CountCashViewModel(
    private val saved: SavedStateHandle,
    private val writer: LedgerWriter,
) : ViewModel() {
    var amount by mutableStateOf(saved.get<String>(AMOUNT).orEmpty())
        private set
    var result by mutableStateOf(saved.get<String>(RESULT))
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    fun type(text: String) {
        amount = text
        saved[AMOUNT] = text
        error = null
    }

    fun save(accountId: Long) {
        if (saving || result != null) return
        val actual = Money.parse(amount)
        if (actual == null) {
            error = "Enter the cash you counted, for example 850. Enter 0 if there is none"
            return
        }
        saving = true
        viewModelScope.launch {
            try {
                val difference = withContext(Dispatchers.IO) { writer.countCash(accountId, actual, Instant.now()) }
                val text = when {
                    difference.paise == 0L -> "Your cash matches. Nothing to add."
                    difference.isPositive -> "${difference.format()} more than expected. Saved as Unexplained cash."
                    else -> "${(-difference).format()} less than expected. Saved as Unexplained cash."
                }
                result = text
                saved[RESULT] = text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not save the count. Try again."
            } finally {
                saving = false
            }
        }
    }
}
