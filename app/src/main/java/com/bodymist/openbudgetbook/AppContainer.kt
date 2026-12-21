package com.bodymist.openbudgetbook

import android.content.Context
import com.bodymist.openbudgetbook.data.db.BudgetDatabase
import com.bodymist.openbudgetbook.data.preferences.SettingsRepository
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.data.seed.DatabaseSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container, created once by [OpenBudgetBookApp].
 * Compose screens get it through `ui.common.LocalAppContainer`; services and receivers
 * through [Context.appContainer].
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Lives as long as the process; use for work that must outlive a screen. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: BudgetDatabase by lazy { BudgetDatabase.build(appContext) }

    val budgetRepository: BudgetRepository by lazy { BudgetRepository(database) }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }

    val databaseSeeder: DatabaseSeeder by lazy { DatabaseSeeder(database) }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as OpenBudgetBookApp).container
