package io.github.harunnorhan.vaultroid.feature.transfer

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode.TRY
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import java.time.Instant

private val source = AccountRow(1, "Everyday", Money(81_300, TRY), Money(79_300, TRY))
private val destination = AccountRow(2, "Savings", Money(32_900, TRY), null)
private val amount = Money(12_345, TRY)
private val summary = TransferSummary(source.label, destination.label, amount, Money.zero(TRY))
private val draft = TransferUiState.Draft(listOf(source), source, listOf(destination), destination, "123.45", ready = true)
private val review = TransferUiState.Review(summary, prepared = false, revision = 1)
private val completed = Instant.parse("2026-11-21T10:30:00.002Z")

@Composable
private fun Example(state: TransferUiState, visible: Boolean = true) {
    VaultroidTheme {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            TransferScreen(state, vaultroidWidth(maxWidth), visible, {})
        }
    }
}

@Preview(name = "Source selection", widthDp = 393, heightDp = 852)
@Composable
fun SourcePreview() = Example(TransferUiState.Draft(listOf(source)))

@Preview(name = "Preselection", widthDp = 393, heightDp = 852)
@Composable
fun DestinationPreview() = Example(TransferUiState.Draft(listOf(source), source, listOf(destination)))

@Preview(name = "Unknown available balance", widthDp = 393, heightDp = 852)
@Composable
fun UnknownBalancePreview() = Example(TransferUiState.Draft(
    listOf(source), destination, problem = TransferFailure.UnknownAvailableBalance,
))

@Preview(name = "Amount", widthDp = 393, heightDp = 960)
@Preview(name = "Tablet", widthDp = 1024, heightDp = 832)
@Preview(name = "Medium", widthDp = 600, heightDp = 1024, fontScale = 1.3f)
@Preview(name = "Large text", widthDp = 320, heightDp = 960, fontScale = 2f)
@Composable
fun AmountPreview() = Example(draft)

@Preview(name = "Invalid input", widthDp = 393, heightDp = 1080)
@Composable
fun InvalidPreview() = Example(draft.copy(problem = TransferFailure.UnsupportedPrecision, ready = false))

@Preview(name = "Insufficient", widthDp = 393, heightDp = 1080)
@Composable
fun InsufficientPreview() = Example(draft.copy(digits = "800", problem = TransferFailure.InsufficientAvailableFunds, ready = false))

@Preview(name = "Review", widthDp = 393, heightDp = 852)
@Composable
fun ReviewPreview() = Example(review)

@Preview(name = "Hidden", widthDp = 393, heightDp = 852)
@Composable
fun HiddenPreview() = Example(review, visible = false)

@Preview(name = "Recovery", widthDp = 393, heightDp = 852)
@Composable
fun RecoveryPreview() = Example(review.copy(prepared = true))

@Preview(name = "Submitting", widthDp = 393, heightDp = 852)
@Composable
fun SubmittingPreview() = Example(TransferUiState.Submitting)

@Preview(name = "Success", widthDp = 393, heightDp = 852)
@Composable
fun SuccessPreview() = Example(TransferUiState.Success(amount))

@Preview(name = "Rejected", widthDp = 393, heightDp = 852)
@Composable
fun RejectedPreview() = Example(TransferUiState.Rejected(TransferFailure.InsufficientAvailableFunds))

@Preview(name = "Uncertain", widthDp = 393, heightDp = 852)
@Composable
fun UncertainPreview() = Example(TransferUiState.Uncertain)

@Preview(name = "Activity", widthDp = 393, heightDp = 852)
@Composable
fun ActivityPreview() = Example(TransferUiState.Activity(
    TransferStatus.entries.mapIndexed { i, status -> TransferItem(i.toLong(), amount, completed, status) }, false, false,
))

@Preview(name = "Receipt", widthDp = 393, heightDp = 960)
@Composable
fun ReceiptPreview() = Example(TransferUiState.Receipt(summary, completed, "00000000-0000-4000-8000-000000000001"))
