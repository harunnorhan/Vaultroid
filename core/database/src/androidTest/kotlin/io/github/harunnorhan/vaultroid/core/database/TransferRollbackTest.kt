package io.github.harunnorhan.vaultroid.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.harunnorhan.vaultroid.core.domain.banking.BankingResult.Failure
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.New
import io.github.harunnorhan.vaultroid.core.domain.banking.ConfirmationMode.ResumePrepared
import io.github.harunnorhan.vaultroid.core.domain.banking.TransferStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransferRollbackTest {
    @Test fun prepareFailureCannotExecuteAnUnrecordedRequest() = ledgerTest {
        sql.execSQL("""
            CREATE TRIGGER inject_failure AFTER INSERT ON transfer_operations
            BEGIN SELECT RAISE(ABORT, 'Preparation fault'); END
        """)
        val request = command()
        assertEquals(Failure.InvalidData, repository().confirm(request, New))
        assertEquals(Failure.NotFound, repository().operation(request.operationId))
        assertEquals(Failure.NotFound, repository().confirm(request, ResumePrepared))
        assertEquals(seed.transactions.toSet(), history().toSet())
        assertEquals(seed.accounts.toSet(), accounts().values.toSet())
    }

    @Test fun afterSourceDebit() = rollback("UPDATE ON accounts WHEN NEW.accountId = 'everyday'")
    @Test fun afterDestinationCredit() = rollback("UPDATE ON accounts WHEN NEW.accountId = 'savings'")
    @Test fun afterDebitEntry() = rollback("INSERT ON transactions WHEN NEW.amountMinor < 0")
    @Test fun afterCreditEntry() = rollback("INSERT ON transactions WHEN NEW.amountMinor > 0")
    @Test fun afterSuccessfulTransition() = rollback("UPDATE ON transfer_operations WHEN NEW.status = 'SUCCEEDED'")

    private fun rollback(point: String) = ledgerTest {
        val request = command()
        val before = accounts()
        val historyBefore = history()
        sql.execSQL("""
            CREATE TRIGGER inject_failure AFTER $point
            BEGIN SELECT RAISE(ABORT, 'Ledger fault'); END
        """)
        assertEquals(Failure.InvalidData, repository().confirm(request, New))
        sql.execSQL("DROP TRIGGER inject_failure")
        reopen()
        assertEquals(before, accounts())
        assertEquals(historyBefore, history())
        assertEquals(TransferStatus.Prepared, repository().operation(request.operationId).verified().status)
        assertEquals(TransferStatus.Prepared, execute(request, New).status)
        assertEquals(9, history().size)
        assertEquals(TransferStatus.Succeeded, execute(request, ResumePrepared).status)
        assertTrue(history().containsAll(historyBefore))
        assertEquals(11, history().size)
    }

    @Test fun successfulTransitionCannotCommitUnexpectedPostWriteBalances() = ledgerTest {
        sql.execSQL("""
            CREATE TRIGGER inject_interference AFTER UPDATE ON transfer_operations
            BEGIN UPDATE accounts SET availableMinor = 0 WHERE accountId = 'everyday'; END
        """)
        val request = command()
        assertEquals(Failure.InvalidData, repository().confirm(request, New))
        assertEquals(TransferStatus.Prepared, repository().operation(request.operationId).verified().status)
        assertEquals(seed.accounts.toSet(), accounts().values.toSet())
        assertEquals(seed.transactions.toSet(), history().toSet())
    }

    @Test fun missingConditionalDestinationUpdateRollsBackTheSource() = ledgerTest {
        // Test-only interference changes the expected destination balance after the source update.
        sql.execSQL("""
            CREATE TRIGGER inject_interference AFTER UPDATE ON accounts WHEN NEW.accountId = 'everyday'
            BEGIN UPDATE accounts SET bookedMinor = 0 WHERE accountId = 'savings'; END
        """)
        val request = command()
        assertEquals(Failure.InvalidData, repository().confirm(request, New))
        assertEquals(TransferStatus.Prepared, repository().operation(request.operationId).verified().status)
        assertEquals(seed.accounts.toSet(), accounts().values.toSet())
        assertEquals(seed.transactions.toSet(), history().toSet())
    }
}
