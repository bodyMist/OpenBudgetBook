package com.bodymist.openbudgetbook

import android.app.Application

class OpenBudgetBookApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
