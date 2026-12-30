package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionHistoryQuery
import io.github.harunnorhan.vaultroid.core.financialui.TransactionItem
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.first

@Composable
internal fun TransactionHistoryScreen(
    state: TransactionHistoryUiState,
    selection: Long?,
    visible: Boolean,
    onAction: (TransactionsAction) -> Unit,
    reduceMotion: Boolean,
    list: LazyListState,
    modifier: Modifier,
) {
    val dispatch by rememberUpdatedState(onAction)
    if (state.status == HistoryStatus.Content && state.append == AppendStatus.Idle) {
        LaunchedEffect(list, state.generation, state.items.size) {
            // Match real row keys, not the old layout's item count during an append or a query change.
            val threshold = state.items.takeLast(4).map { it.row.key }
            snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.key in threshold } }.first { it }
            dispatch(TransactionsAction.Append)
        }
    }
    LazyColumn(
        modifier.fillMaxSize().testTag("transaction_history"),
        state = list,
        contentPadding = PaddingValues(vertical = VaultroidSpacing.D12),
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
    ) {
        item("title") {
            Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
                TransactionHeading(R.string.transactions_title)
                if (state.fixed) state.accounts.singleOrNull()?.let {
                    Text(it.displayLabel(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (state.status != HistoryStatus.Restricted) {
            item("direction") {
                DirectionSelector(state.filters.direction) {
                    onAction(TransactionsAction.Filter(state.filters.copy(direction = it)))
                }
            }
            item("search") { HistorySearch(state, onAction) }
            if (state.filters != HistoryFilters() || state.search.isNotEmpty()) {
                item("filters") { ActiveFilters(state, onAction) }
            }
        }
        if (state.status != HistoryStatus.Content) {
            item("notice") {
                when (state.status) {
                    HistoryStatus.Loading -> TransactionLoading(reduceMotion)
                    HistoryStatus.Empty -> TransactionNotice(
                        VaultroidIcons.Receipt, R.string.transactions_empty, R.string.transactions_empty_hint,
                    )
                    HistoryStatus.NoMatches -> if (!state.invalidSearch) TransactionNotice(
                        VaultroidIcons.Search, R.string.transactions_no_matches, R.string.transactions_no_matches_hint,
                    )
                    HistoryStatus.Unavailable -> TransactionNotice(
                        VaultroidIcons.Warning, R.string.transactions_unavailable, R.string.transactions_unavailable_hint,
                        stringResource(R.string.transactions_retry),
                    ) { onAction(TransactionsAction.Retry) }
                    HistoryStatus.Restricted -> TransactionNotice(
                        VaultroidIcons.Info, R.string.transactions_unavailable, R.string.transactions_restricted_hint,
                        if (!state.fixed && state.filters.accountKey != null) stringResource(R.string.transactions_reset) else null,
                    ) { onAction(TransactionsAction.Reset) }
                    HistoryStatus.Content, HistoryStatus.Invalidated -> Unit
                }
            }
            return@LazyColumn
        }
        itemsIndexed(state.items, key = { _, item -> item.row.key }) { index, entry ->
            val row = entry.row
            val previous = state.items.getOrNull(index - 1)?.row?.bookedAt
            val date = remember(row.bookedAt, state.zone) { row.bookedAt.localDate(state.zone) }
            if (index == 0 || date != previous.localDate(state.zone) || row.bookedAt != null && date == null) {
                DateHeading(date, row.bookedAt, state.zone)
            }
            TransactionItem(
                row, visible, Modifier.testTag("history_transaction"),
                accountLabel = entry.account.label.takeUnless { state.fixed },
                selected = selection == row.key, historyZone = state.zone,
            ) { onAction(TransactionsAction.Select(row.key)) }
        }
        item("footer") { HistoryFooter(state.append, onAction, reduceMotion) }
    }
}

private fun Instant?.localDate(zone: ZoneId): LocalDate? = try {
    this?.atZone(zone)?.toLocalDate()
} catch (_: DateTimeException) {
    null
}

@Composable
private fun DateHeading(date: LocalDate?, instant: Instant?, zone: ZoneId) {
    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now(zone)
    val label = when (date) {
        null -> instant?.toString()?.substringBefore('T') ?: stringResource(R.string.transactions_undated)
        today -> stringResource(R.string.transactions_today)
        today.minusDays(1) -> stringResource(R.string.transactions_yesterday)
        else -> remember(date, locale) { date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) }
    }
    Text(
        label, Modifier.padding(top = VaultroidSpacing.D8, bottom = VaultroidSpacing.D12).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun HistorySearch(state: TransactionHistoryUiState, onAction: (TransactionsAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.transactions_search)
    val message = if (state.invalidSearch) {
        stringResource(R.string.transactions_invalid_search, TransactionHistoryQuery.MAX_SEARCH_CODE_POINTS)
    } else null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val above = maxWidth < 294.dp * LocalDensity.current.fontScale
        Column(verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D4)) {
            if (above) Text(label, style = MaterialTheme.typography.bodyMedium)
            Row(
                Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            ) {
                OutlinedTextField(
                    value = state.search,
                    onValueChange = { onAction(TransactionsAction.Search(it)) },
                    modifier = Modifier.weight(1f).testTag("transaction_search").semantics {
                        contentDescription = label
                        if (message != null) error(message)
                    },
                    singleLine = true,
                    isError = message != null,
                    placeholder = if (above) null else { { Text(label, style = MaterialTheme.typography.bodyMedium) } },
                    leadingIcon = { Icon(painterResource(VaultroidIcons.Search), null) },
                    trailingIcon = if (state.search.isEmpty()) null else {
                        {
                            IconButton({ onAction(TransactionsAction.Search("")) }, Modifier.size(VaultroidSpacing.D48)) {
                                Icon(painterResource(VaultroidIcons.Close), stringResource(R.string.transactions_clear_search))
                            }
                        }
                    },
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
                        unfocusedBorderColor = colors.outlineVariant,
                    ),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focus.clearFocus()
                        onAction(TransactionsAction.SubmitSearch)
                    }),
                )
                IconButton(
                    onClick = {
                        focus.clearFocus()
                        onAction(TransactionsAction.OpenFilters)
                    },
                    modifier = Modifier.size(VaultroidSpacing.D48).testTag("transaction_filters")
                        .background(colors.surface, MaterialTheme.shapes.large),
                ) {
                    Icon(painterResource(VaultroidIcons.Filter), stringResource(R.string.transactions_filters), tint = colors.primary)
                }
            }
            if (message != null) {
                Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun HistoryFooter(append: AppendStatus, onAction: (TransactionsAction) -> Unit, reduceMotion: Boolean) {
    Column(
        Modifier.fillMaxWidth().testTag("history_append").semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
    ) {
        when (append) {
            AppendStatus.Idle -> TextButton(
                { onAction(TransactionsAction.Append) }, Modifier.heightIn(min = VaultroidSpacing.D48),
            ) { Text(stringResource(R.string.transactions_load_more)) }
            AppendStatus.Loading -> VaultroidButton(
                stringResource(R.string.transactions_loading_more), {}, loading = true, reduceMotion = reduceMotion,
            )
            AppendStatus.Failed -> {
                Text(stringResource(R.string.transactions_append_error))
                VaultroidButton(stringResource(R.string.transactions_retry), { onAction(TransactionsAction.RetryAppend) })
            }
            AppendStatus.EndReached -> Text(
                stringResource(R.string.transactions_history_end),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
