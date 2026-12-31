package io.github.harunnorhan.vaultroid.feature.cards

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.harunnorhan.vaultroid.core.designsystem.layout.vaultroidWidth
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.banking.CardStatus
import io.github.harunnorhan.vaultroid.core.domain.banking.CardType
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import java.time.Instant

private val time = Instant.parse("2026-12-01T10:00:00Z")
private val physical = CardUi(
    1, "Everyday Debit", "•••• 1042", CardType.Physical, CardStatus.Active, "Everyday", CurrencyCode.TRY, time,
)
private val virtual = CardUi(
    2, "Travel Virtual Debit", "•••• 7306", CardType.Virtual, CardStatus.Frozen, "Travel", CurrencyCode.EUR, time,
)
private val overview = CardsUiState(CardsContent.Ready, listOf(physical, virtual), physical.key)

@Preview(name = "My Cards", widthDp = 393, heightDp = 852)
@Preview(name = "Large text", widthDp = 320, heightDp = 900, fontScale = 2f)
@Composable
private fun PhysicalPreview() = PreviewCards(overview)

@Preview(name = "Frozen", widthDp = 393, heightDp = 852)
@Preview(name = "Card list and details", widthDp = 1120, heightDp = 800)
@Composable
private fun VirtualPreview() = PreviewCards(overview.copy(selectedKey = virtual.key))

@Preview(name = "Details", widthDp = 393, heightDp = 852)
@Composable
private fun DetailsPreview() = PreviewCards(overview.copy(details = true))

@Preview(name = "Freeze", widthDp = 393, heightDp = 852)
@Composable
private fun FreezePreview() = PreviewCards(overview.copy(action = CardAction.Confirming(CardStatus.Frozen, 1)))

@Preview(name = "Check status", widthDp = 393, heightDp = 852)
@Composable
private fun UnresolvedPreview() = PreviewCards(overview.copy(action = CardAction.Unresolved))

@Preview(name = "Loading", widthDp = 393, heightDp = 852)
@Composable
private fun LoadingPreview() = PreviewCards(CardsUiState())

@Preview(name = "Empty", widthDp = 393, heightDp = 852)
@Composable
private fun EmptyPreview() = PreviewCards(CardsUiState(CardsContent.Empty))

@Preview(name = "Error", widthDp = 393, heightDp = 852)
@Composable
private fun ErrorPreview() = PreviewCards(CardsUiState(CardsContent.Error))

@Composable
private fun PreviewCards(state: CardsUiState) {
    VaultroidTheme {
        BoxWithConstraints {
            CardsScreen(state, vaultroidWidth(maxWidth), {}, {}, {}, {}, {}, {}, {}, reduceMotion = true)
        }
    }
}
