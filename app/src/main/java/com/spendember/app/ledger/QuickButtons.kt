package com.spendember.app.ledger

import com.spendember.app.core.Money
import java.time.Instant
import java.time.temporal.ChronoUnit

// The user's own buttons on the Quick add widget, and what the app learns from past entries.
// Plain Kotlin only, like the rest of this package.

/** Without a [price] the amount is asked each time. */
data class QuickButton(
    val id: Long = 0,
    val name: String,
    val price: Money? = null,
    val categoryId: Long? = null,
    /** Null means cash. */
    val accountId: Long? = null,
    /** Buttons are shown from the lowest up. */
    val position: Int = 0,
)

/** What an entry was called. Long notes and spoken sentences are not names. */
fun nameOf(entry: Entry): String? {
    val payee = entry.payee?.trim().orEmpty()
    if (payee.isNotEmpty()) return payee
    val note = entry.note?.trim().orEmpty()
    return note.takeIf { it.isNotEmpty() && it.length <= 24 && it.none(Char::isDigit) && it.split(' ').size <= 3 }
}

private fun same(name: String) = name.trim().lowercase()

private const val LOOK_BACK_DAYS = 60L
private const val OFTEN = 3

/**
 * Spending that keeps coming back and has no button yet, the most frequent first. The price is
 * offered only when it is usually the same.
 */
fun buttonSuggestions(data: LedgerSnapshot, balances: Balances, now: Instant, most: Int = 3): List<QuickButton> {
    val known = (data.buttons.map { it.name } + data.repeating.map { it.name } + data.hiddenSuggestions).map(::same).toSet()
    val since = now.minus(LOOK_BACK_DAYS, ChronoUnit.DAYS)
    return balances.liveEntries
        .filter { it.occurredAt >= since && it.direction == Direction.OUT && it.accountId != null }
        .mapNotNull { entry ->
            val split = balances.splitsOf(entry.id).singleOrNull()?.takeIf { it.type == SplitType.EXPENSE }
            val name = nameOf(entry)
            if (split == null || name == null || same(name) in known) null else Triple(name, entry, split)
        }
        .groupBy { same(it.first) }.values
        .filter { it.size >= OFTEN }
        .sortedByDescending { it.size }
        .take(most)
        .map { times ->
            val (price, often) = times.groupingBy { it.second.amount }.eachCount().maxBy { it.value }
            QuickButton(
                name = times.first().first,
                price = price.takeIf { often * 2 > times.size },
                categoryId = usual(times.map { it.third.categoryId }),
                accountId = usual(times.map { it.second.accountId }),
            )
        }
}

private fun <T : Any> usual(values: List<T?>): T? =
    values.filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

/** The category this name was filed under before, the most often used one. */
fun usualCategory(balances: Balances, name: String): Long? = usual(
    balances.liveEntries.filter { it.direction == Direction.OUT && nameOf(it)?.let(::same) == same(name) }
        .flatMap { balances.splitsOf(it.id) }.filter { it.type == SplitType.EXPENSE }.map { it.categoryId },
)

/** The likeliest categories for [entry]: its payee's usual one, then the ones used most. */
fun likelyCategories(data: LedgerSnapshot, balances: Balances, entry: Entry, most: Int): List<Category> {
    val used = balances.liveEntries.asSequence().flatMap { balances.splitsOf(it.id) }
        .filter { it.type == SplitType.EXPENSE }.mapNotNull { it.categoryId }
        .groupingBy { it }.eachCount()
    val before = entry.payee?.let { usualCategory(balances, it) }
    val byUse = data.categories.sortedByDescending { used[it.id] ?: 0 }
    return (listOfNotNull(data.categories.firstOrNull { it.id == before }) + byUse).distinct().take(most)
}
