package com.spendember.app.report

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportPdfTest {
    private val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "report-test.pdf")

    @After
    fun tearDown() {
        file.delete()
    }

    @Test
    fun aLongListOfCategoriesFlowsOverPages() {
        val blocks = listOf(PdfBlock.Title("Spendember spending report"), PdfBlock.Heading("Categories")) +
            List(120) { PdfBlock.Line("Category $it with a very long name that has to wrap, বাজার ".repeat(3), "₹12,34,567.50") }

        file.outputStream().use { writeReportPdf(blocks, it) }

        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use {
            assertTrue("Only ${it.pageCount} pages", it.pageCount >= 3)
        }
    }
}
