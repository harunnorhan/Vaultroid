package io.github.harunnorhan.vaultroid.feature.transactions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harunnorhan.vaultroid.core.designsystem.layout.VaultroidWidth
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.financialui.labelRes
import java.time.ZoneId

@Composable
fun TransactionsRoute(
    viewModel: TransactionsViewModel,
    width: VaultroidWidth,
    destination: TransactionsDestination,
    amountsVisible: Boolean,
    onToggleAmounts: () -> Unit,
    onInteraction: () -> Boolean,
    onTransaction: (TransactionId) -> Unit,
    onBack: () -> Unit,
) {
    val collected by viewModel.state.collectAsStateWithLifecycle()
    val snapshot = collected
    if (!viewModel.canRender(destination, snapshot)) return
    val context = LocalContext.current
    val labels = TransactionCategory.entries.associateWith { stringResource(it.labelRes()) }
    DisposableEffect(viewModel, context, labels) {
        fun update() = viewModel.environment(ZoneId.systemDefault(), labels)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = update()
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_TIMEZONE_CHANGED))
        update()
        onDispose { context.unregisterReceiver(receiver) }
    }

    val generation = snapshot.history.generation
    val list = remember(viewModel, generation) {
        val (index, offset) = viewModel.anchor
        LazyListState(index, offset)
    }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            viewModel.rememberScroll(generation, index, offset)
        }
    }

    TransactionsScreen(
        state = snapshot,
        width = width,
        amountsVisible = amountsVisible,
        historyListState = list,
        onAction = handle@{ action ->
            // Multiple IME edits can arrive before Compose renders the preceding keystroke.
            val owner = if (action is TransactionsAction.Search) viewModel.state.value else snapshot
            if (!viewModel.canRender(destination, owner)) return@handle
            // Automatic pagination is not user activity and cannot extend an inactivity deadline.
            if (action != TransactionsAction.Append && !onInteraction()) return@handle
            when (action) {
                TransactionsAction.Back -> if (snapshot.history.draft != null) viewModel.dismissFilters(snapshot) else onBack()
                TransactionsAction.ToggleAmounts -> onToggleAmounts()
                is TransactionsAction.Select -> {
                    viewModel.transactionFor(action.key)?.takeUnless { it == destination.transactionId }?.let(onTransaction)
                }
                else -> {
                    viewModel.act(action, owner)
                    if (destination.details && destination.history &&
                        (action is TransactionsAction.Filter || action is TransactionsAction.Search ||
                            action == TransactionsAction.Reset || action == TransactionsAction.Apply) &&
                        viewModel.state.value.history.draft == null
                    ) onBack()
                }
            }
        },
    )
}
