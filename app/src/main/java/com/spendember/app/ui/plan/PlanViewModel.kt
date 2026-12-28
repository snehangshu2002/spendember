package com.spendember.app.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendember.app.ledger.LedgerWriter
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves one budget or repeating entry. What was typed lives in its screen. */
class PlanViewModel(private val writer: LedgerWriter) : ViewModel() {
    var error by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    fun save(block: suspend (LedgerWriter) -> Unit) {
        if (saving || done) return
        saving = true
        error = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block(writer) }
                done = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not save. Try again."
            } finally {
                saving = false
            }
        }
    }
}
