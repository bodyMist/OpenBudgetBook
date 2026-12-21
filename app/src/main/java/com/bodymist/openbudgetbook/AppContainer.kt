package com.bodymist.openbudgetbook

import android.content.Context
import android.util.Log
import com.bodymist.openbudgetbook.data.db.BudgetDatabase
import com.bodymist.openbudgetbook.data.preferences.SettingsRepository
import com.bodymist.openbudgetbook.data.repository.BudgetRepository
import com.bodymist.openbudgetbook.data.seed.DatabaseSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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

    // Both the activity and notification listener must wait for the same initial transaction.
    val initialization = applicationScope.launch {
        try {
            databaseSeeder.seedIfNeeded()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Allow access to backup restore if defaults couldn't be written.
            Log.e("OpenBudgetBookApp", "Default data seeding failed", e)
        }
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as OpenBudgetBookApp).container
