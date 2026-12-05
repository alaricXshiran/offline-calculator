package com.alaricshiran.calculator

import android.app.Application
import com.alaricshiran.calculator.data.AppContainer

// Runs once when the app starts, before any screen. Creates the shared objects.
class CalculatorApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
