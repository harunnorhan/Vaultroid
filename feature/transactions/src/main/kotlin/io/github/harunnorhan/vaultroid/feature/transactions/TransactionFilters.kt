package io.github.harunnorhan.vaultroid.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import io.github.harunnorhan.vaultroid.core.financialui.iconRes
import io.github.harunnorhan.vaultroid.core.financialui.labelRes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle

private fun DatePreset.labelRes() = when (this) {
    DatePreset.All -> R.string.transactions_all_dates
    DatePreset.LastSevenDays -> R.string.transactions_last_week
    DatePreset.LastMonth -> R.string.transactions_last_month
    DatePreset.Custom -> R.string.transactions_custom
}

@Composable
internal fun ActiveFilters(state: TransactionHistoryUiState, onAction: (TransactionsAction) -> Unit) {
    val filters = state.filters
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    @Composable
    fun Chip(label: String, cleared: HistoryFilters) {
        val description = stringResource(R.string.transactions_remove, label)
        Row(
            Modifier.heightIn(min = VaultroidSpacing.D48).clip(shape).background(colors.primary)
                .clickable(role = Role.Button) { onAction(TransactionsAction.Filter(cleared)) }
                .semantics {
                    contentDescription = description
                    selected = true
                }
                .padding(horizontal = VaultroidSpacing.D12, vertical = VaultroidSpacing.D8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        ) {
            Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = colors.onPrimary)
            Icon(painterResource(VaultroidIcons.Close), null, Modifier.size(VaultroidSpacing.D16), tint = colors.onPrimary)
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
        verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
    ) {
        if (!state.fixed) state.accounts.find { it.key == filters.accountKey }?.let {
            Chip(it.displayLabel(), filters.copy(accountKey = null))
        }
        filters.direction?.let { Chip(stringResource(it.labelRes()), filters.copy(direction = null)) }
        filters.category?.let { Chip(stringResource(it.labelRes()), filters.copy(category = null)) }
        filters.status?.let { Chip(stringResource(it.labelRes()), filters.copy(status = null)) }
        if (filters.preset != DatePreset.All) {
            val label = if (filters.preset == DatePreset.Custom && filters.start != null && filters.end != null) {
                val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0])
                stringResource(R.string.transactions_range, filters.start.format(formatter), filters.end.format(formatter))
            } else stringResource(filters.preset.labelRes())
            Chip(label, filters.copy(preset = DatePreset.All, start = null, end = null))
        }
        TextButton({ onAction(TransactionsAction.Reset) }, Modifier.heightIn(min = VaultroidSpacing.D48)) {
            Text(stringResource(R.string.transactions_reset))
        }
    }
}

@Composable
internal fun TransactionFilters(state: TransactionHistoryUiState, onAction: (TransactionsAction) -> Unit) {
    val draft = checkNotNull(state.draft)
    fun edit(next: HistoryFilters) = onAction(TransactionsAction.EditDraft(next))
    // Keep incomplete edits in memory even when the lazy list recycles a date field.
    var start by remember(draft.preset) { mutableStateOf(draft.start?.toString().orEmpty()) }
    var end by remember(draft.preset) { mutableStateOf(draft.end?.toString().orEmpty()) }
    val from = draft.start
    val until = draft.end
    val invalidRange = from != null && until != null && (until < from ||
        until.plusDays(1).atStartOfDay(state.zone) <= from.atStartOfDay(state.zone))
    val valid = draft.preset != DatePreset.Custom ||
        from != null && until != null && !invalidRange && from.toString() == start && until.toString() == end
    Column {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().testTag("transaction_filter_editor"),
            contentPadding = PaddingValues(vertical = VaultroidSpacing.D12),
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
        ) {
            item("heading") {
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TransactionHeading(R.string.transactions_filters)
                    TextButton({ edit(HistoryFilters()) }, Modifier.heightIn(min = VaultroidSpacing.D48)) {
                        Text(stringResource(R.string.transactions_reset))
                    }
                }
            }
            item("direction") {
                FilterGroup(R.string.transactions_direction) {
                    DirectionSelector(draft.direction) { edit(draft.copy(direction = it)) }
                }
            }
            item("account") {
                FilterGroup(R.string.transactions_account) {
                    if (state.fixed) {
                        state.accounts.singleOrNull()?.let { Text(it.displayLabel()) }
                    } else {
                        FilterOption("account_all", VaultroidIcons.Wallet, stringResource(R.string.transactions_all_accounts),
                            draft.accountKey == null) { edit(draft.copy(accountKey = null)) }
                        state.accounts.forEach { account ->
                            FilterOption("account_${account.key}", VaultroidIcons.Account, account.displayLabel(),
                                draft.accountKey == account.key) { edit(draft.copy(accountKey = account.key)) }
                        }
                    }
                }
            }
            item("category") {
                FilterGroup(R.string.transactions_category) {
                    FilterOption("category_all", VaultroidIcons.Coins, stringResource(R.string.transactions_all_categories),
                        draft.category == null) { edit(draft.copy(category = null)) }
                    TransactionCategory.entries.forEach { category ->
                        FilterOption("category_${category.name}", category.iconRes(), stringResource(category.labelRes()),
                            draft.category == category) { edit(draft.copy(category = category)) }
                    }
                }
            }
            item("status") {
                FilterGroup(R.string.transactions_status) {
                    FilterOption("status_all", VaultroidIcons.Grid, stringResource(R.string.transactions_all_statuses),
                        draft.status == null) { edit(draft.copy(status = null)) }
                    TransactionStatus.entries.forEach { status ->
                        val icon = when (status) {
                            TransactionStatus.Booked -> VaultroidIcons.Success
                            TransactionStatus.Pending -> VaultroidIcons.Pending
                            TransactionStatus.Unknown -> VaultroidIcons.Info
                        }
                        FilterOption("status_${status.name}", icon, stringResource(status.labelRes()),
                            draft.status == status) { edit(draft.copy(status = status)) }
                    }
                }
            }
            item("dates") {
                FilterGroup(R.string.transactions_date) {
                    DatePreset.entries.forEach { preset ->
                        FilterOption("date_${preset.name}", VaultroidIcons.Calendar, stringResource(preset.labelRes()),
                            draft.preset == preset) {
                            if (preset != draft.preset) edit(draft.copy(preset = preset, start = null, end = null))
                        }
                    }
                }
            }
            if (draft.preset == DatePreset.Custom) {
                item("start") {
                    DateField("filter_start", R.string.transactions_start, start) {
                        start = it
                        edit(draft.copy(start = it.asDate()))
                    }
                }
                item("end") {
                    DateField("filter_end", R.string.transactions_end, end, invalidRange) {
                        end = it
                        edit(draft.copy(end = it.asDate()))
                    }
                }
            }
        }
        VaultroidButton(
            stringResource(R.string.transactions_apply), { onAction(TransactionsAction.Apply) },
            Modifier.fillMaxWidth().padding(vertical = VaultroidSpacing.D12).testTag("apply_filters"),
            enabled = valid,
        )
    }
}

@Composable
private fun FilterGroup(title: Int, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8)) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun FilterOption(tag: String, icon: Int, label: String, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier.fillMaxWidth().heightIn(min = VaultroidSpacing.D48).testTag("filter_$tag")
            .clip(shape).background(if (selected) colors.primary.copy(alpha = 0.07f) else colors.surface)
            .border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = VaultroidSpacing.D16, vertical = VaultroidSpacing.D8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D12),
    ) {
        Icon(painterResource(icon), null, tint = if (selected) colors.primary else colors.onSurfaceVariant)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (selected) Icon(painterResource(VaultroidIcons.Success), null, tint = colors.primary)
    }
}

private fun String.asDate(): LocalDate? = if (length != 10) null else try {
    LocalDate.parse(this)
} catch (_: DateTimeParseException) {
    null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(tag: String, label: Int, value: String, reversed: Boolean = false, onValue: (String) -> Unit) {
    val parsed = value.asDate()
    val message = when {
        reversed -> stringResource(R.string.transactions_reverse_dates)
        value.isNotEmpty() && parsed == null -> stringResource(R.string.transactions_invalid_date)
        else -> null
    }
    val title = stringResource(label)
    var showCalendar by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val calendarFits = maxWidth >= 360.dp && LocalDensity.current.fontScale <= 1.3f
        Column {
            OutlinedTextField(
                value, onValue,
                Modifier.fillMaxWidth().testTag(tag).semantics { if (message != null) error(message) },
                label = { Text(title) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                isError = message != null,
                supportingText = { Text(message ?: stringResource(R.string.transactions_date_hint)) },
                trailingIcon = if (!calendarFits) null else {
                    {
                        IconButton({ showCalendar = !showCalendar }, Modifier.size(VaultroidSpacing.D48)) {
                            Icon(painterResource(VaultroidIcons.Calendar), stringResource(R.string.transactions_calendar, title))
                        }
                    }
                },
            )
            if (showCalendar && calendarFits) {
                val utc = ZoneOffset.UTC
                val initial = parsed?.takeIf { it.year in 1900..2100 }?.atStartOfDay(utc)?.toInstant()?.toEpochMilli()
                val picker = rememberDatePickerState(initialSelectedDateMillis = initial)
                DatePicker(picker, title = null, headline = null, showModeToggle = false)
                FlowRow(Modifier.align(Alignment.End)) {
                    TextButton({ showCalendar = false }, Modifier.heightIn(min = VaultroidSpacing.D48)) {
                        Text(stringResource(R.string.transactions_cancel))
                    }
                    TextButton(
                        {
                            picker.selectedDateMillis?.let { onValue(Instant.ofEpochMilli(it).atZone(utc).toLocalDate().toString()) }
                            showCalendar = false
                        },
                        Modifier.heightIn(min = VaultroidSpacing.D48), enabled = picker.selectedDateMillis != null,
                    ) { Text(stringResource(R.string.transactions_confirm)) }
                }
            }
        }
    }
}
