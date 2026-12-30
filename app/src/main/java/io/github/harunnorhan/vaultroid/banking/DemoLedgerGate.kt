package io.github.harunnorhan.vaultroid.banking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.R
import io.github.harunnorhan.vaultroid.core.database.LedgerAccess
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.feature.auth.DemoSession
import kotlinx.coroutines.launch

/** A choice belongs to the current protected composition and never survives a new grant. */
internal class LedgerDecision(alreadyOpen: Boolean = false) {
    var state by mutableStateOf(if (alreadyOpen) LedgerAccess.Ready else null)
        private set

    suspend fun check(expected: LedgerAccess?, open: suspend (Boolean) -> LedgerAccess) {
        if (expected != state || state == LedgerAccess.Ready) return
        state = null
        state = open(expected == LedgerAccess.DecisionRequired)
    }
}

@Composable
internal fun DemoLedgerGate(
    factory: BankingViewModelFactory?,
    session: DemoSession,
    interact: () -> Boolean,
    onLogout: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (factory == null) return content() // Existing shell-only host has no banking repositories.
    // Restore the host and its Back dispatcher in the first composition on recreation.
    // A cold or closing generation always goes through the full, suspending opener.
    val decision = remember(session) { LedgerDecision(factory.hasOpenLedger(session)) }
    val scope = rememberCoroutineScope()
    suspend fun check(expected: LedgerAccess?) = decision.check(expected) { resume ->
        factory.openLedger(session, resume)
    }
    LaunchedEffect(decision) { check(null) }
    val state = decision.state
    if (state == LedgerAccess.Ready) return content()
    val previous = state == LedgerAccess.DecisionRequired
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(VaultroidSpacing.D24),
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D16),
        ) {
            if (state == null) {
                Text(stringResource(R.string.ledger_opening))
                return@Column
            }
            Text(
                stringResource(if (previous) R.string.ledger_previous else R.string.ledger_unavailable),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(stringResource(if (previous) R.string.ledger_explanation else R.string.ledger_retry_hint))
            VaultroidButton(
                stringResource(if (previous) R.string.ledger_continue else R.string.startup_retry),
                onClick = { if (interact()) scope.launch { check(state) } },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ledger_logout_reset))
            }
        }
    }
}
