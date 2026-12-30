package io.github.harunnorhan.vaultroid.feature.transfer

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidState
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferFailure
import io.github.harunnorhan.vaultroid.core.financialui.AccountCard
import io.github.harunnorhan.vaultroid.core.financialui.AccountRow
import io.github.harunnorhan.vaultroid.core.financialui.Amount
import io.github.harunnorhan.vaultroid.core.financialui.balanceWave

@Composable
internal fun TransferDraftScreen(
    state: TransferUiState.Draft,
    expanded: Boolean,
    visible: Boolean,
    onAction: (TransferAction) -> Unit,
) {
    Column(Modifier.fillMaxWidth().balanceWave()) {
        TransferTitle(R.string.transfer_title)
        TextButton(
            { onAction(TransferAction.Activity) },
            Modifier.heightIn(min = VaultroidSpacing.D48).testTag("transfer_activity"),
        ) {
            Icon(painterResource(VaultroidIcons.Receipt), null, Modifier.size(VaultroidSpacing.D20))
            Spacer(Modifier.size(VaultroidSpacing.D8))
            Text(stringResource(R.string.transfer_activity))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = VaultroidSpacing.D24
        val split = expanded && maxWidth - gap >= maxOf(672.dp, 508.dp * LocalDensity.current.fontScale)
        val showInput = state.source != null && state.destination != null
        val selection: @Composable () -> Unit = { AccountSelection(state, visible, onAction) }
        val amount: @Composable () -> Unit = {
            if (showInput) {
                if (visible) AmountEditor(state, onAction) else RevealAmounts(onAction)
            } else if (split) {
                TransferNotice(R.string.transfer_select_info)
            }
        }
        if (split) {
            Row(
                Modifier.fillMaxWidth().testTag("transfer_split"),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                val pane = Modifier.weight(1f).semantics { isTraversalGroup = true }
                Column(pane) { selection() }
                Column(pane, horizontalAlignment = Alignment.CenterHorizontally) { amount() }
            }
        } else {
            Column(
                Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
            ) {
                selection()
                amount()
            }
        }
    }
}

@Composable
private fun AccountSelection(state: TransferUiState.Draft, visible: Boolean, onAction: (TransferAction) -> Unit) {
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12)) {
        val from = state.source
        if (from == null) {
            if (state.problem == TransferFailure.MissingAccount) TransferNotice(state.problem.message(), error = true)
            if (state.sources.isEmpty()) {
                VaultroidState(stringResource(R.string.transfer_no_source), stringResource(R.string.transfer_no_source_info))
            } else {
                Text(
                    stringResource(R.string.transfer_select_source), Modifier.semantics { heading() },
                    style = type.titleMedium,
                )
                state.sources.forEach { row ->
                    AccountCard(row, visible, Modifier.testTag("transfer_source"), onClick = {
                        onAction(TransferAction.SelectSource(row.key))
                    })
                }
            }
            return@Column
        }
        ChosenAccount(from, visible, true) { onAction(TransferAction.SelectSource(null)) }
        val to = state.destination
        when {
            to != null -> ChosenAccount(to, visible, false) { onAction(TransferAction.SelectDestination(null)) }
            state.destinations.isEmpty() && state.problem != null -> TransferNotice(state.problem.message(), error = true)
            state.destinations.isEmpty() -> VaultroidState(
                stringResource(R.string.transfer_no_destination),
                stringResource(R.string.transfer_no_destination_info),
            )
            else -> {
                if (state.problem == TransferFailure.MissingAccount) TransferNotice(state.problem.message(), error = true)
                Text(
                    stringResource(R.string.transfer_select_destination), Modifier.semantics { heading() },
                    style = type.titleMedium,
                )
                state.destinations.forEach { row ->
                    AccountCard(row, visible, Modifier.testTag("transfer_destination"), onClick = {
                        onAction(TransferAction.SelectDestination(row.key))
                    })
                }
            }
        }
    }
}

@Composable
private fun ChosenAccount(row: AccountRow, visible: Boolean, source: Boolean, change: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val label = stringResource(if (source) R.string.transfer_change_source else R.string.transfer_change_destination)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.primary, shape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = change)
            .heightIn(min = VaultroidSpacing.D48).padding(VaultroidSpacing.D12),
        horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (source) VaultroidIcons.Send else VaultroidIcons.Receive), null,
            Modifier.size(VaultroidSpacing.D24), tint = colors.primary,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
            Text(
                stringResource(if (source) R.string.transfer_from else R.string.transfer_to),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
            Text(row.label, style = MaterialTheme.typography.titleMedium)
            if (source && row.available == null) {
                Text(stringResource(R.string.transfer_unavailable_balance), style = MaterialTheme.typography.bodyMedium)
            } else {
                val value = if (source) requireNotNull(row.available) else row.booked
                val caption = stringResource(if (source) R.string.transfer_available else R.string.transfer_booked)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                    Text(caption, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Amount(value, visible, MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Icon(painterResource(VaultroidIcons.Edit), null, Modifier.size(VaultroidSpacing.D20), tint = colors.primary)
    }
}

@Composable
private fun AmountEditor(state: TransferUiState.Draft, onAction: (TransferAction) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val currency = requireNotNull(state.source).booked.currency
    val palette = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val prompt = stringResource(R.string.transfer_amount_empty, currency.name)
    val issue = state.problem?.let { stringResource(it.message()) }
    var focused by remember { mutableStateOf(false) }
    fun enter(key: Char) = onAction(TransferAction.Input(key, locale))

    Column(
        Modifier.widthIn(max = 480.dp).fillMaxWidth().onPreviewKeyEvent {
            val key = it.nativeKeyEvent
            if (key.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
            when {
                key.keyCode == KeyEvent.KEYCODE_DEL || key.keyCode == KeyEvent.KEYCODE_FORWARD_DEL ->
                    onAction(TransferAction.Delete)
                focused && (key.keyCode == KeyEvent.KEYCODE_ENTER || key.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) ->
                    if (state.ready && key.repeatCount == 0) onAction(TransferAction.Review) else Unit
                key.isCtrlPressed || key.isAltPressed || key.isMetaPressed -> return@onPreviewKeyEvent false
                // A space typed into the amount must not collapse a grouped value into valid digits.
                // On a focused button it remains the standard keyboard activation gesture.
                focused && key.keyCode == KeyEvent.KEYCODE_SPACE -> enter(' ')
                key.isPrintingKey && key.keyCode != KeyEvent.KEYCODE_SPACE -> enter(key.unicodeChar.toChar())
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
    ) {
        Text(stringResource(R.string.transfer_enter_amount), style = type.bodyMedium, color = palette.onSurfaceVariant)
        val digits = TransferAmountInput.localize(state.digits, locale)
        Text(
            text = if (digits.isEmpty()) currency.name + " —" else currency.name + " " + digits,
            modifier = Modifier.fillMaxWidth().testTag("transfer_amount").onFocusChanged { focused = it.isFocused }
                .focusable().semantics {
                    liveRegion = LiveRegionMode.Polite
                    if (digits.isEmpty()) stateDescription = prompt
                    if (issue != null) error(issue)
                },
            style = if (digits.length > 12 || LocalDensity.current.fontScale > 1.3f) type.headlineSmall else type.displaySmall,
        )
        HorizontalDivider(color = when {
            issue != null -> palette.error
            focused -> palette.primary
            else -> palette.outline
        })
        if (state.problem != null) TransferNotice(state.problem.message(), error = true)
        val shape = MaterialTheme.shapes.medium
        for (keys in listOf("123", "456", "789", ".0x")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
                for (key in keys) {
                    if (key == '.' && currency.exponent == 0) {
                        Spacer(Modifier.weight(1f))
                        continue
                    }
                    val label = if (key == 'x') stringResource(R.string.transfer_delete)
                    else TransferAmountInput.localize(key.toString(), locale)
                    val description = if (key == '.') stringResource(R.string.transfer_decimal) else null
                    Text(
                        label, textAlign = TextAlign.Center, style = if (key == 'x') type.labelLarge else type.titleLarge,
                        modifier = Modifier.weight(1f).clip(shape).background(palette.surface)
                            .clickable(role = Role.Button) {
                                if (key == 'x') onAction(TransferAction.Delete) else enter(label.single())
                            }.semantics { if (description != null) contentDescription = description }
                            .heightIn(min = VaultroidSpacing.D48).padding(vertical = VaultroidSpacing.D12),
                    )
                }
            }
        }
        VaultroidButton(
            stringResource(R.string.transfer_review), { onAction(TransferAction.Review) },
            Modifier.fillMaxWidth().testTag("transfer_review"), enabled = state.ready,
            trailingIcon = { Icon(painterResource(VaultroidIcons.Forward), null) },
        )
    }
}
