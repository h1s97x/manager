package com.zenkit.manager

import android.app.Application
import com.zenkit.manager.data.AppContainer

class ManagerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
