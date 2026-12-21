package com.bodymist.openbudgetbook

import android.app.Application
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class OpenBudgetBookApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch {
            // An uncaught failure here would crash the process on cold start; the app still works
            // without defaults (users can add accounts/categories, or restore a backup).
            try {
                container.databaseSeeder.seedIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("OpenBudgetBookApp", "Default data seeding failed", e)
            }
        }
    }
}
