package com.spendember.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendember.app.ledger.LedgerError
import com.spendember.app.ledger.LedgerStore
import com.spendember.app.ledger.LedgerWriter
import com.spendember.app.ledger.PostResult
import com.spendember.app.ledger.QuickButton
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.SUMMARY_INSTRUCTIONS
import com.spendember.app.ledger.Summary
import com.spendember.app.ledger.checkedSummary
import com.spendember.app.voice.SmartReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LedgerState {
    data object Loading : LedgerState
    data class Ready(val view: LedgerView) : LedgerState
    data class Failed(val message: String) : LedgerState
}

class LedgerViewModel(
    private val store: LedgerStore,
    private val writer: LedgerWriter,
    private val smartReader: SmartReader? = null,
) : ViewModel() {
    // Moves "today" and "this month" on when the date or the phone's time zone changes.
    private val clock = flow {
        while (true) {
            val zone = ZoneId.systemDefault()
            emit(LocalDate.now(zone) to zone)
            delay(60_000)
        }
    }.distinctUntilChanged()

    val state: StateFlow<LedgerState> =
        combine(store.snapshot, clock) { data, (today, zone) ->
            LedgerState.Ready(buildLedgerView(data, today, zone)) as LedgerState
        }
            .flowOn(Dispatchers.Default)
            .catch { emit(LedgerState.Failed("Your ledger could not be read. Nothing was deleted. Close the app and open it again.")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerState.Loading)

    // Search and filter on the Entries screen.
    var query by mutableStateOf("")
    var filter by mutableStateOf<EntryKind?>(null)

    /** The entry that can be brought back with Undo. */
    var undoEntryId by mutableStateOf<Long?>(null)
        private set

    /** Why the last delete of an entry failed, with that entry's id. */
    var deleteError by mutableStateOf<Pair<Long, String>?>(null)
        private set

    /** A message for the snackbar. */
    var notice by mutableStateOf<String?>(null)
        private set

    var deleting by mutableStateOf(false)
        private set

    fun delete(entryId: Long) {
        if (deleting) return
        deleting = true
        deleteError = null
        viewModelScope.launch {
            try {
                val error = withContext(Dispatchers.IO) { writer.delete(entryId) }
                if (error == null) undoEntryId = entryId else deleteError = entryId to error.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deleteError = entryId to "Could not delete. Try again."
            } finally {
                deleting = false
            }
        }
    }

    fun restore(entryId: Long) {
        undoEntryId = null
        viewModelScope.launch {
            try {
                val error = withContext(Dispatchers.IO) { writer.restore(entryId) }
                if (error != null) notice = error.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = "Could not bring the entry back."
            }
        }
    }

    /** Saves a suggested repeating entry. The date stops a second tap from saving the next one. */
    fun confirmRepeat(item: Repeating, accountId: Long) = act {
        when (val result = writer.confirmRepeating(item.id, item.nextOn, accountId, Instant.now())) {
            is PostResult.Posted, is PostResult.Duplicate -> null
            is PostResult.Rejected -> result.error
        }
    }

    fun skipRepeat(item: Repeating) = act { writer.skipRepeating(item.id, item.nextOn) }

    fun setSalaryDay(day: Int?) = act {
        writer.setSalaryDay(day)
        null
    }

    fun saveButton(button: QuickButton) = act {
        writer.saveButton(button)
        null
    }

    fun moveButton(id: Long, earlier: Boolean) = act {
        writer.moveButton(id, earlier)
        null
    }

    fun hideSuggestion(name: String) = act {
        writer.hideSuggestion(name)
        null
    }

    fun closeSummary(id: String) = act {
        writer.closeSummary(id)
        null
    }

    private var writing: String? = null

    /** Lets the chosen model put a new summary into words, once. Without one the card keeps the app's own sentences. */
    fun writeSummary(summary: Summary) {
        val reader = smartReader?.takeIf { it.isOn } ?: return
        if (writing == summary.id) return
        writing = summary.id
        viewModelScope.launch {
            try {
                if (store.snapshot.first().summaries.writtenFor == summary.id) return@launch
                val text = checkedSummary(reader.askOnce(SUMMARY_INSTRUCTIONS, summary.facts.joinToString("\n")), summary.facts)
                if (text != null) withContext(Dispatchers.IO) { writer.saveSummary(summary.id, text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The figures are on the card already.
            }
        }
    }

    private fun act(block: suspend () -> LedgerError?) {
        viewModelScope.launch {
            try {
                val error = withContext(Dispatchers.IO) { block() }
                if (error != null) notice = error.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = "Could not save. Try again."
            }
        }
    }

    fun clearDeleteError() {
        deleteError = null
    }

    fun clearUndo() {
        undoEntryId = null
    }

    fun clearNotice() {
        notice = null
    }
}
