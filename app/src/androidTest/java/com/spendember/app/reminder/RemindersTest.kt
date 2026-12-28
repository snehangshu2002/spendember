package com.spendember.app.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendember.app.core.Money
import com.spendember.app.ledger.Direction
import com.spendember.app.ledger.Due
import com.spendember.app.ledger.DueDirection
import com.spendember.app.ledger.Entry
import com.spendember.app.ledger.Every
import com.spendember.app.ledger.LedgerSnapshot
import com.spendember.app.ledger.Person
import com.spendember.app.ledger.Repeating
import com.spendember.app.ledger.Source
import com.spendember.app.ledger.Split
import com.spendember.app.ledger.SplitType
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RemindersTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val today = LocalDate.of(2026, 12, 28)

    private val data = LedgerSnapshot(
        entries = listOf(
            Entry(
                id = 1, accountId = 1, occurredAt = Instant.EPOCH, amount = Money.rupees(777), direction = Direction.OUT,
                source = Source.MANUAL, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
            ),
        ),
        splits = listOf(Split(id = 1, entryId = 1, amount = Money.rupees(777), type = SplitType.LENT, personId = 1)),
        people = listOf(Person(1, "Rahul")),
        dues = listOf(Due(1, 1, DueDirection.TO_RECEIVE, Money.rupees(777), today.minusDays(1), originSplitId = 1)),
        repeating = listOf(Repeating(1, "Recharge", Money.rupees(299), every = Every.MONTH, startOn = today)),
    )

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        clean()
    }

    @After
    fun clean() {
        manager.cancelAll()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { clear() }
    }

    /** Notifications are posted by another process, so they take a moment. */
    private fun shown(): List<Notification> {
        repeat(20) {
            val all = manager.activeNotifications.map { it.notification }
            if (all.isNotEmpty()) return all
            Thread.sleep(100)
        }
        return emptyList()
    }

    private fun Notification.words(): String =
        listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT)
            .mapNotNull { extras.getCharSequence(it) }.joinToString("\n")

    @Test
    fun namesWhatIsDueButNeverTheAmount() {
        remind(context, data, today)

        val words = shown().single().words()
        assertTrue(words, words.contains("Rahul is late paying you back"))
        assertTrue(words, words.contains("Recharge is due"))
        assertFalse(words, words.contains("777") || words.contains("299"))
    }

    @Test
    fun aLockedScreenShowsNoNames() {
        remind(context, data, today)

        val notification = shown().single()
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals("Spendember\nSomething is due", notification.publicVersion.words())
    }

    @Test
    fun theSameThingIsNotMentionedAgain() {
        remind(context, data, today)
        assertEquals(1, shown().size)
        manager.cancelAll()
        // Clearing takes a moment too, and what is left must not look like a new notification.
        repeat(50) { if (manager.activeNotifications.isNotEmpty()) Thread.sleep(100) }
        assertTrue(manager.activeNotifications.isEmpty())

        remind(context, data, today.plusDays(1))

        assertTrue(shown().isEmpty())
    }
}
