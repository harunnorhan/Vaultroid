package io.github.harunnorhan.vaultroid.banking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.harunnorhan.vaultroid.core.financialui.FinancialGrant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Shared by the destinations of one protected root. No saved state or financial payload. */
internal class AmountVisibilityViewModel(grant: FinancialGrant) : ViewModel() {
    private var active: FinancialGrant? = grant
    private val mutableVisible = MutableStateFlow(grant.isActive())
    val visible = mutableVisible.asStateFlow()

    init {
        viewModelScope.launch {
            grant.awaitInvalidation()
            invalidate()
        }
    }

    fun canShow() = active?.isActive() == true && visible.value

    fun toggle() {
        viewModelScope.launch {
            val current = active ?: return@launch
            if (current.isCurrent() && active === current && current.isActive()) {
                mutableVisible.value = !mutableVisible.value
            } else {
                invalidate()
            }
        }
    }

    private fun invalidate() {
        active = null
        mutableVisible.value = false
    }

    override fun onCleared() = invalidate()
}
