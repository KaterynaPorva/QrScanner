package com.example.qrscanner

import android.app.Application
import timber.log.Timber

class QrScannerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(object : Timber.DebugTree() {
                override fun createStackElementTag(element: StackTraceElement): String {
                    return "QRApp:${super.createStackElementTag(element)}:${element.lineNumber}"
                }
            })
        }
        Timber.i("Application started and Logger initialized")
    }
}