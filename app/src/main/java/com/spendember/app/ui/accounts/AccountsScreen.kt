package com.spendember.app.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ui.AccountFace
import com.spendember.app.ui.AccountItem
import com.spendember.app.ui.Art
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.CARD_GAP
import com.spendember.app.ui.CARD_RATIO
import com.spendember.app.ui.CardFinish
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.Overline
import com.spendember.app.ui.PictureCard
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.Slab
import com.spendember.app.ui.arrive
import com.spendember.app.ui.cardFinishes
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.rememberArrival
import com.spendember.app.ui.theme.PillShape
import com.spendember.app.ui.theme.Tone
import com.spendember.app.ui.touchable

@Composable
fun AccountsScreen(view: LedgerView, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    val clock = rememberArrival()
    val finishes = remember(view.accounts) { cardFinishes(view.accounts.map { it.account }) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 12.dp, bottom = LIST_END),
        verticalArrangement = Arrangement.spacedBy(CARD_GAP),
    ) {
        item {
            Column(
                Modifier.arrive(clock, 0).fillMaxWidth().padding(bottom = 12.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val count = view.accounts.size
                Overline(if (count == 1) "All your money, in 1 account" else "All your money, in $count accounts")
                BigAmount(view.balances.availableNow.format(), textAlign = TextAlign.Center, size = 40.sp)
            }
        }
        if (view.accounts.isEmpty()) {
            item {
                PictureCard(Art.WALLET) {
                    SectionTitle("No accounts yet")
                    Hint("Add your bank account and your cash to start.")
                }
            }
        }
        itemsIndexed(view.accounts, key = { _, item -> item.account.id }) { index, item ->
            AccountCard(view, item, finishes.getValue(item.account.id), onEdit, onCount, Modifier.arrive(clock, 1 + index))
        }
        item { PillButton("Add account", { onEdit(0) }, Modifier.fillMaxWidth(), icon = Icons.Plus) }
        item { Hint("Entries before an account's opening date are listed but do not change its balance.") }
    }
}

/** The card, and under it in the same block what can be done with it. */
@Composable
private fun AccountCard(
    view: LedgerView,
    item: AccountItem,
    finish: CardFinish,
    onEdit: (Long) -> Unit,
    onCount: (Long) -> Unit,
    modifier: Modifier,
) {
    val account = item.account
    // Large text makes the card higher than a real one.
    val large = LocalDensity.current.fontScale > 1.3f
    val shape = if (large) Modifier else Modifier.aspectRatio(CARD_RATIO)
    val opened = "Opened ${formatDate(account.openingAt.atZone(view.zone).toLocalDate())}"
    // The block's corners run around those of the card.
    Slab(modifier, shape = RoundedCornerShape(26.dp), padding = 6.dp, gap = 0.dp) {
        AccountFace(item, finish, Modifier.fillMaxWidth().then(shape).semantics(mergeDescendants = true) {})
        if (large) Hint(opened, Modifier.padding(start = 10.dp, top = 12.dp))
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (large) Spacer(Modifier.weight(1f)) else Hint(opened, Modifier.weight(1f))
            if (account.kind == AccountKind.CASH) {
                BarAction("Count cash", "Count cash in ${account.name}", { onCount(account.id) }, Tone.accentText)
            }
            BarAction("Edit", "Edit ${account.name}", { onEdit(account.id) }, Tone.text)
        }
    }
}

/** A quiet action in the bar under a card. */
@Composable
private fun BarAction(label: String, description: String, onClick: () -> Unit, ink: Color) = Box(
    Modifier.clip(PillShape).touchable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center,
) {
    Text(
        label,
        Modifier.semantics { contentDescription = description },
        style = MaterialTheme.typography.labelLarge,
        color = ink,
    )
}
