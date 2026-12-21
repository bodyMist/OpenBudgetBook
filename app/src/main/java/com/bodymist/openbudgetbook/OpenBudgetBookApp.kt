package com.bodymist.openbudgetbook

import android.app.Application
import kotlinx.coroutines.launch

class OpenBudgetBookApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch {
            container.databaseSeeder.seedIfNeeded()
        }
    }
}
