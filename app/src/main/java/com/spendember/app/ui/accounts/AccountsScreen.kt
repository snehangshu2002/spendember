package com.spendember.app.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendember.app.ledger.AccountKind
import com.spendember.app.ui.AccountFace
import com.spendember.app.ui.AccountItem
import com.spendember.app.ui.Art
import com.spendember.app.ui.BigAmount
import com.spendember.app.ui.ButtonKind
import com.spendember.app.ui.CardColors
import com.spendember.app.ui.Hint
import com.spendember.app.ui.Icons
import com.spendember.app.ui.LIST_END
import com.spendember.app.ui.LedgerView
import com.spendember.app.ui.PictureCard
import com.spendember.app.ui.PillButton
import com.spendember.app.ui.SIDE
import com.spendember.app.ui.SectionTitle
import com.spendember.app.ui.cardColors
import com.spendember.app.ui.formatDate
import com.spendember.app.ui.rememberTilt
import com.spendember.app.ui.theme.Tone

@Composable
fun AccountsScreen(view: LedgerView, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    val colors = remember(view.accounts) { cardColors(view.accounts.map { it.account }) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 12.dp, bottom = LIST_END),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val count = view.accounts.size
                Text(
                    if (count == 1) "All your money, in 1 account" else "All your money, in $count accounts",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Tone.muted,
                )
                BigAmount(view.balances.availableNow.format(), textAlign = TextAlign.Center, size = 56.sp)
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
        items(view.accounts, key = { it.account.id }) { item ->
            AccountCard(view, item, colors.getValue(item.account.id), onEdit, onCount)
        }
        item { PillButton("Add account", { onEdit(0) }, Modifier.fillMaxWidth(), icon = Icons.Plus) }
        item { Hint("Entries before an account's opening date are listed but do not change its balance.") }
    }
}

/** The card itself, which leans with the phone and opens the account, and what can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(view: LedgerView, item: AccountItem, colors: CardColors, onEdit: (Long) -> Unit, onCount: (Long) -> Unit) {
    val account = item.account
    val tilt by rememberTilt()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AccountFace(
            item,
            colors,
            Modifier.fillMaxWidth().graphicsLayer {
                rotationY = tilt.x * 6f
                rotationX = -tilt.y * 6f
                cameraDistance = 12f * density
            }.semantics(mergeDescendants = true) {},
            shine = { tilt.x },
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Hint("Opened ${formatDate(account.openingAt.atZone(view.zone).toLocalDate())}", Modifier.weight(1f))
            PillButton("Edit", { onEdit(account.id) }, description = "Edit ${account.name}")
            if (account.kind == AccountKind.CASH) {
                PillButton(
                    "Count cash",
                    { onCount(account.id) },
                    kind = ButtonKind.ACCENT,
                    description = "Count cash in ${account.name}",
                )
            }
        }
    }
}
