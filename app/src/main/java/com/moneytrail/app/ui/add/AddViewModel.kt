package com.moneytrail.app.ui.add

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytrail.app.ledger.LedgerWriter
import com.moneytrail.app.ledger.PostResult
import com.moneytrail.app.ui.LedgerView
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FORM = "form"

class AddViewModel(
    private val saved: SavedStateHandle,
    private val writer: LedgerWriter,
) : ViewModel() {
    var form by mutableStateOf(saved.get<AddForm>(FORM))
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var done by mutableStateOf(false)
        private set

    fun start(initial: () -> AddForm) {
        if (form == null) put(initial())
    }

    fun update(change: (AddForm) -> AddForm) {
        val current = form ?: return
        error = null
        put(change(current))
    }

    private fun put(next: AddForm) {
        form = next
        saved[FORM] = next
    }

    fun save(view: LedgerView) {
        val current = form ?: return
        if (saving || done) return
        val request = buildRequest(current, view)
        if (request is FormRequest.Invalid) {
            error = request.message
            return
        }
        saving = true
        error = null
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    when (request) {
                        is FormRequest.Move -> writer.postTransfer(request.transfer)
                        is FormRequest.Post ->
                            if (current.entryId == 0L) writer.post(request.candidate)
                            else writer.edit(current.entryId, request.candidate)
                        is FormRequest.Invalid -> throw IllegalStateException("Checked before saving")
                    }
                }
                when (result) {
                    // A duplicate means this form was already saved.
                    is PostResult.Posted, is PostResult.Duplicate -> done = true
                    is PostResult.Rejected -> error = result.error.message
                }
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
