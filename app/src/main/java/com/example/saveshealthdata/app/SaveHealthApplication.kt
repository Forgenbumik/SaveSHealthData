package com.example.saveshealthdata.app

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class SaveHealthApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@SaveHealthApplication)
            modules(dataModule, domainModule, presentationModule)
        }
    }
}
