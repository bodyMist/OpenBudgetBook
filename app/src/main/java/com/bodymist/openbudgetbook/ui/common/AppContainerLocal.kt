package com.bodymist.openbudgetbook.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bodymist.openbudgetbook.AppContainer
import com.bodymist.openbudgetbook.data.repository.BudgetRepository

/** Month-based screens share one accounting period, including drilldowns and budgets. */
val LocalPeriodRepository = staticCompositionLocalOf<BudgetRepository> {
    error("LocalPeriodRepository not provided")
}

/** Provided by MainActivity so any screen can reach repositories without a DI framework. */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("LocalAppContainer not provided")
}

/**
 * Creates a ViewModel with access to the [AppContainer]:
 * `val vm = appViewModel { LedgerViewModel(it.budgetRepository, it.settingsRepository) }`
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    val factory: ViewModelProvider.Factory = viewModelFactory { initializer { create(container) } }
    return viewModel(key = key, factory = factory)
}
