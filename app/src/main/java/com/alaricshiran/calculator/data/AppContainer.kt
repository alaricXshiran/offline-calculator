package com.alaricshiran.calculator.data

import android.content.Context

// Creates the app's shared objects in one place (simple "manual dependency injection")
class AppContainer(context: Context) {
    val settings = SettingsRepository(context.applicationContext)
    val history = HistoryRepository(context.applicationContext)
}
