package com.spendember.app.ui.voice

import com.spendember.app.ledger.usualCategory
import com.spendember.app.ui.LedgerView
import com.spendember.app.voice.SmartReader
import com.spendember.app.voice.Spoken
import com.spendember.app.voice.SpokenKind
import com.spendember.app.voice.categoryFrom
import com.spendember.app.voice.categoryInstructions

/**
 * Finds the category of spending: the one this thing had before, then the one the rules know, then
 * the guess of a provider, if one was chosen. The card shows it, so a wrong one can be changed before saving.
 */
suspend fun SmartReader.sorted(spoken: Spoken, view: LedgerView): Spoken {
    val name = spoken.name
    if (spoken.kind != SpokenKind.SPENT || name == null) return spoken
    usualCategory(view.balances, name)?.let { return spoken.copy(categoryId = it) }
    if (spoken.categoryId != null || view.categories.isEmpty()) return spoken
    val answer = ask(categoryInstructions(view.categories), spoken.words.take(300)) ?: return spoken
    return spoken.copy(categoryId = categoryFrom(answer, view.categories)?.id)
}
