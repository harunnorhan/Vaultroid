package io.github.harunnorhan.vaultroid.banking

import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AmountVisibilityViewModelTest {
    private class Grant : FinancialGrant {
        val revoked = CompletableDeferred<Unit>()
        var current = true
        override fun isActive() = !revoked.isCompleted
        override suspend fun isCurrent() = current && isActive()
        override suspend fun awaitInvalidation() = revoked.await()
        override fun owns(account: Account) = error("Visibility never reads accounts")
    }

    private val grant = Grant()
    private val owners = mutableListOf<AmountVisibilityViewModel>()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        owners.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun model(access: Grant = grant) = AmountVisibilityViewModel(access).also { owners.add(it) }

    @Test
    fun freshGrantNeverInheritsHiddenStateOrObsoleteCallbacks() = runTest {
        val old = model()
        assertTrue(old.canShow())
        old.toggle()
        runCurrent()
        assertFalse(old.visible.value)
        val callback = old::toggle
        grant.revoked.complete(Unit)
        val fresh = model(Grant())
        callback()
        runCurrent()
        assertFalse(old.canShow())
        assertFalse(old.visible.value)
        assertTrue(fresh.canShow())
    }

    @Test
    fun synchronousGuardClosesBeforeInvalidationWatcherAndWithoutCollectors() = runTest {
        val owner = model()
        runCurrent()
        grant.revoked.complete(Unit)
        assertFalse(owner.canShow())
        runCurrent()
        assertFalse(owner.visible.value)
    }

    @Test
    fun expiredGrantCannotRevealOrResume() = runTest {
        val owner = model()
        owner.toggle()
        runCurrent()
        grant.current = false
        owner.toggle()
        runCurrent()
        grant.current = true
        owner.toggle()
        runCurrent()
        assertFalse(owner.canShow())
    }
}
