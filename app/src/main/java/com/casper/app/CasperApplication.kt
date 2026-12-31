package com.casper.app

import android.app.Application
import com.casper.app.monitor.CasperErrorLogger

class CasperApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            CasperErrorLogger.record(this, "uncaught thread=${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }
    }
}
