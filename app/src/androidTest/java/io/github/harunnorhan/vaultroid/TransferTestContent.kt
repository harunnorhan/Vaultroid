package io.github.harunnorhan.vaultroid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.EUR
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.feature.transfer.TransferAction
import io.github.harunnorhan.vaultroid.feature.transfer.TransferItem
import io.github.harunnorhan.vaultroid.feature.transfer.TransferScreen
import io.github.harunnorhan.vaultroid.feature.transfer.TransferSummary
import io.github.harunnorhan.vaultroid.feature.transfer.TransferUiState
import java.time.Instant

/** Synthetic presentation host. No connection to production accounts, protected windows or sessions. */
internal class TransferTestContent {
    val source = AccountRow(1, "Everyday", Money(81_300, TRY), Money(79_300, TRY))
    val destination = AccountRow(2, "Savings", Money(32_900, TRY), null)
    val travel = AccountRow(3, "Travel", Money(47_625, EUR), Money(45_625, EUR))
    val amount = Money(12_345, TRY)
    val summary = TransferSummary(source.label, destination.label, amount, Money.zero(TRY))
    val draft = TransferUiState.Draft(listOf(source, travel))
    val selected = draft.copy(source = source, destinations = listOf(destination))
    val entry = selected.copy(destination = destination, digits = "123.45", ready = true)
    val review = TransferUiState.Review(summary, prepared = false, revision = 1)
    val receipt = TransferUiState.Receipt(
        // Keep fractional seconds distinct from the zero fee searched in both semantics trees.
        summary, Instant.parse("2026-11-21T10:30:17.456Z"), "00000000-0000-4000-8000-000000000001",
    )
    val activity = TransferUiState.Activity(
        items = TransferStatus.entries.mapIndexed { i, status ->
            TransferItem(i.toLong(), amount, receipt.completedAt.minusSeconds(i * 3600L), status)
        },
        previous = false,
        more = false,
    )
    val actions = mutableListOf<TransferAction>()
    var state: TransferUiState by mutableStateOf(draft)
    var width by mutableStateOf(393)
    var available by mutableStateOf(393)
    var height by mutableStateOf(960)
    var scale by mutableStateOf(1f)
    var visible by mutableStateOf(true)

    private fun dispatch(action: TransferAction) {
        actions += action
        if (action == TransferAction.Toggle) visible = !visible
    }

    @Composable
    fun Render() {
        TestViewport(available.dp, height.dp, scale) {
            VaultroidTheme {
                TransferScreen(
                    state, vaultroidWidth(width.dp), visible, ::dispatch, modifier = Modifier.testTag("transfer_host"),
                )
            }
        }
    }
}
