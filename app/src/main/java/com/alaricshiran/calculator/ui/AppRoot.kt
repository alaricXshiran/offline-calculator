package com.alaricshiran.calculator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alaricshiran.calculator.data.SettingsRepository
import com.alaricshiran.calculator.legal.TERMS_VERSION
import kotlinx.coroutines.launch

// Decides which screen to show: the Terms on first launch, otherwise the calculator and the
// screens it opens (Settings, About, Equations, Terms). Back always returns to the calculator.
@Composable
fun AppRoot(
    settings: SettingsRepository,
    calculatorViewModel: CalculatorViewModel,
    onDecline: () -> Unit,
) {
    val acceptedVersion: Int? by settings.acceptedTermsVersion.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var screen by rememberSaveable { mutableStateOf(Screen.Calculator) }
    val accepted = acceptedVersion
    val backToCalculator = { screen = Screen.Calculator }

    when {
        // Still reading the settings file (takes a few milliseconds): draw nothing yet
        accepted == null -> Unit

        // First launch, or the Terms changed: the user must agree before using the app
        accepted < TERMS_VERSION -> TermsScreen(
            mode = TermsMode.FirstRun,
            onAgree = { scope.launch { settings.acceptTerms(TERMS_VERSION) } },
            onDecline = onDecline,
        )

        else -> {
            // The phone's Back gesture closes any screen opened from the calculator
            if (screen != Screen.Calculator) BackHandler(onBack = backToCalculator)
            when (screen) {
                Screen.Calculator -> CalculatorScreen(
                    viewModel = calculatorViewModel,
                    onNavigate = { screen = it },
                )
                Screen.Terms -> TermsScreen(mode = TermsMode.ReadOnly, onClose = backToCalculator)
                Screen.Settings -> SettingsScreen(viewModel = calculatorViewModel, onBack = backToCalculator)
                Screen.About -> AboutScreen(onBack = backToCalculator, onOpenTerms = { screen = Screen.Terms })
                Screen.Equations -> EquationsScreen(onBack = backToCalculator)
            }
        }
    }
}
