package io.github.harunnorhan.vaultroid.banking

import io.github.harunnorhan.vaultroid.core.database.LedgerAccess
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DemoLedgerGateTest {
    @Test
    fun anAlreadyOpenRetainedLedgerNeedsNoDelayedShellReinstallation() = runTest {
        val gate = LedgerDecision(alreadyOpen = true)
        assertEquals(LedgerAccess.Ready, gate.state)
        gate.check(null) { error("Already open") }
    }

    @Test
    fun onlyAnExplicitCurrentChoiceCanContinueAPreviousLedger() = runTest {
        val gate = LedgerDecision()
        val opened = mutableListOf<Boolean>()
        gate.check(null) { opened.add(it); LedgerAccess.Unavailable }
        gate.check(LedgerAccess.DecisionRequired) { error("Stale choice") }
        gate.check(LedgerAccess.Unavailable) { opened.add(it); LedgerAccess.DecisionRequired }
        gate.check(LedgerAccess.DecisionRequired) { opened.add(it); LedgerAccess.Ready }
        gate.check(LedgerAccess.DecisionRequired) { error("Duplicate choice") }
        assertEquals(LedgerAccess.Ready, gate.state)
        assertEquals(listOf(false, false, true), opened)
        assertEquals(null, LedgerDecision().state)
    }
}
