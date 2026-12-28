package com.spendember.app.report

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spendember.app.backup.isOutOfSpace
import com.spendember.app.ledger.Balances
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.PeriodKind
import com.spendember.app.ledger.reportCsv
import com.spendember.app.ledger.reportFor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How an export ended, to be told once. */
data class ExportResult(val message: String)

/**
 * Saves a report as a file. One for the whole app, so that writing goes on when the screen is left.
 * Everything here is Compose state and is called on the main thread.
 */
class ReportExporter(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var saving by mutableStateOf(false)
        private set

    var result by mutableStateOf<ExportResult?>(null)
        private set

    fun toldResult() {
        result = null
    }

    fun save(
        target: Uri,
        format: ReportFormat,
        data: LedgerSnapshot,
        kind: PeriodKind,
        start: YearMonth,
        zone: ZoneId,
    ) {
        if (saving) return
        saving = true
        result = null
        scope.launch {
            result = try {
                withContext(Dispatchers.IO) { write(target) { contents(format, data, kind, start, zone) } }
                ExportResult("Report saved as ${format.label}.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ExportResult(
                    if (e.isOutOfSpace()) "Not saved. There is not enough free space. Make room and try again."
                    else "Not saved. The file could not be written. Try again, or save it somewhere else.",
                )
            } finally {
                saving = false
            }
        }
    }

    /** On a failure the file the picker made is removed, so that no broken report is left. */
    private fun write(target: Uri, bytes: () -> ByteArray) {
        var saved = false
        try {
            val content = bytes()
            (context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write there"))
                .use { it.write(content) }
            saved = true
        } finally {
            if (!saved) remove(target)
        }
    }

    /** Made whole in memory first, so that only the writing itself can leave half a file. */
    private fun contents(
        format: ReportFormat,
        data: LedgerSnapshot,
        kind: PeriodKind,
        start: YearMonth,
        zone: ZoneId,
    ): ByteArray {
        val balances = Balances(data)
        val today = LocalDate.now(zone)
        val report = reportFor(data, balances, kind, start, today, zone)
        return when (format) {
            ReportFormat.CSV -> reportCsv(data, balances, report.period, zone).toByteArray(Charsets.UTF_8)
            ReportFormat.PDF -> ByteArrayOutputStream().also { writeReportPdf(pdfBlocks(report, today), it) }.toByteArray()
        }
    }

    private fun remove(target: Uri) {
        runCatching {
            if (target.scheme == "file") File(target.path!!).delete()
            else DocumentsContract.deleteDocument(context.contentResolver, target)
        }
    }
}
