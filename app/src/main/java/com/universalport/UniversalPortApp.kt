package com.universalport

import android.app.Application
import com.universalport.diagnostics.CrashReporter

class UniversalPortApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
