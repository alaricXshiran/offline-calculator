package com.alaricshiran.calculator

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alaricshiran.calculator.data.ThemeMode
import com.alaricshiran.calculator.share.copyText
import com.alaricshiran.calculator.share.readClipboardText
import com.alaricshiran.calculator.ui.AppRoot
import com.alaricshiran.calculator.ui.CalculatorViewModel
import com.alaricshiran.calculator.ui.theme.CalculatorTheme

// The app's only Activity. It hosts Compose, which draws every screen.
class MainActivity : ComponentActivity() {

    private val container get() = (application as CalculatorApp).container

    // The ViewModel survives screen rotation, so nothing typed is lost
    private val calculatorViewModel: CalculatorViewModel by viewModels {
        viewModelFactory { initializer { CalculatorViewModel(container.settings, container.history) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // draw behind the status/navigation bars; screens add inset padding themselves
        setContent {
            val themeMode by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val darkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            // Make the status-bar and navigation-bar icons follow the app's theme, so they stay visible
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { darkTheme },
                )
                onDispose {}
            }

            CalculatorTheme(darkTheme = darkTheme) {
                AppRoot(
                    settings = container.settings,
                    calculatorViewModel = calculatorViewModel,
                    onDecline = { finish() }, // declining the Terms closes the app
                )
            }
        }
    }

    // Physical keyboards (tablets, Chromebooks): numbers, + − * / ^ ( ) % !, Enter = equals,
    // Backspace, Esc = clear, arrows move the cursor, Ctrl+Z/Y = undo/redo, Ctrl+C/V = copy/paste
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val vm = calculatorViewModel
        if (event.action == KeyEvent.ACTION_DOWN && vm.hardwareKeysEnabled) {
            if (event.isCtrlPressed && event.keyCode == KeyEvent.KEYCODE_C) {
                copyText(this, vm.textToCopy())
                return true
            }
            if (event.isCtrlPressed && event.keyCode == KeyEvent.KEYCODE_V) {
                vm.paste(readClipboardText(this))
                return true
            }
            if (vm.onHardwareKey(event.keyCode, event.unicodeChar, event.isCtrlPressed)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object {
        // Faint backgrounds behind the 3-button navigation bar on older phones
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
