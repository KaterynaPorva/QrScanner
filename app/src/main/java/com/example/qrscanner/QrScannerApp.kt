package com.example.qrscanner

import android.app.Application
import android.util.Log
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
        } else {
            Timber.plant(ReleaseTree())
        }
        Timber.i("Application started and Logger initialized")
    }

    /** Release builds keep only warnings and errors so diagnostic noise doesn't reach logcat. */
    private class ReleaseTree : Timber.Tree() {
        override fun isLoggable(tag: String?, priority: Int): Boolean = priority >= Log.WARN

        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            Log.println(priority, tag ?: RELEASE_TAG, message)
        }
    }

    private companion object {
        const val RELEASE_TAG = "QRApp"
    }
}
