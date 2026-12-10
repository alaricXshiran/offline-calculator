package com.alaricshiran.calculator.ui

import android.view.KeyEvent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alaricshiran.calculator.data.HistoryItem
import com.alaricshiran.calculator.data.HistoryRepository
import com.alaricshiran.calculator.data.SettingsRepository
import com.alaricshiran.calculator.data.ThemeMode
import com.alaricshiran.calculator.editor.CalcKey
import com.alaricshiran.calculator.editor.Calculator
import com.alaricshiran.calculator.engine.AngleMode
import com.alaricshiran.calculator.engine.CalcError
import com.alaricshiran.calculator.engine.Fractions
import com.alaricshiran.calculator.engine.NumberFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

// Everything the calculator and settings screens need to draw themselves
data class CalculatorUiState(
    val expression: String = "",            // big line: what you typed, or the answer after "="
    val preview: String = "",               // small grey live answer
    val previousExpression: String = "",    // after "=": the calculation, shown above the answer
    val error: CalcError? = null,           // shown instead of the preview when "=" fails
    val decimalSeparator: Char = '.',       // "." or "," depending on the phone's region
    val isAdvanced: Boolean = false,        // Simple or Advanced mode
    val isSecond: Boolean = false,          // 2nd key is on: scientific keys show their second function
    val fractionMode: Boolean = false,      // S⇔D is on: answers show as fractions when possible
    val angleMode: AngleMode = AngleMode.DEG,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val cursorOffset: Int = 0,              // where the cursor is drawn in `expression` (Advanced mode)
    val boundaryOffsets: List<Int> = listOf(0), // screen position of every gap between tokens (for taps)
    // Settings
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val decimalPlaces: Int? = null,         // null = automatic
    val haptics: Boolean = true,
    val saveHistory: Boolean = true,
    // One-time tips
    val showSimpleTip: Boolean = false,
    val showAdvancedTip: Boolean = false,
)

// One history row, ready to show
data class HistoryRow(val item: HistoryItem, val expression: String, val result: String) {
    val shareText: String get() = "$expression = $result"
}

// Connects the screens to the Calculator "brain", the history and the settings.
// Like a React store: screens send actions in and redraw from `state` and `history`.
class CalculatorViewModel(
    private val settings: SettingsRepository,
    private val historyRepository: HistoryRepository,
) : ViewModel() {

    private val calculator = Calculator()
    private var isAdvanced = false
    private var isSecond = false
    private var fractionMode = false
    private var themeMode = ThemeMode.SYSTEM
    private var decimalPlaces: Int? = null
    private var haptics = true
    private var saveHistory = true
    private var simpleTipSeen = true   // assume seen until the settings file says otherwise
    private var advancedTipSeen = true

    // True while the calculator is on screen and no text box is focused (physical keyboard input)
    var hardwareKeysEnabled = false
        private set

    private val _state = MutableStateFlow(CalculatorUiState())
    val state: StateFlow<CalculatorUiState> = _state.asStateFlow()

    // The saved calculations, formatted for this phone's region and the decimal-places setting.
    // Formatted in the background (flowOn), so a long history can't stutter the screen after "="
    val history: StateFlow<List<HistoryRow>> = combine(historyRepository.items, settings.decimalPlaces) { items, places ->
        val symbols = currentSymbols()
        items.map { item ->
            HistoryRow(
                item = item,
                expression = NumberFormatter.formatExpression(item.tokens.joinToString(""), symbols),
                result = NumberFormatter.formatResult(item.result, symbols, places),
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        publish()
        viewModelScope.launch {
            // Bring back the mode, angle unit and unfinished calculation from last time
            isAdvanced = settings.advancedMode.first()
            calculator.angleMode = settings.angleMode.first()
            val saved = settings.draftTokens.first()
            if (calculator.editor.isEmpty && saved.isNotEmpty()) calculator.restore(saved)
            if (!isAdvanced) calculator.moveCursorToEnd()
            publish()
        }
        viewModelScope.launch { historyRepository.load() }
        // Keep the screen in step with every setting
        watch(settings.themeMode) { themeMode = it }
        watch(settings.decimalPlaces) { decimalPlaces = it }
        watch(settings.haptics) { haptics = it }
        watch(settings.saveHistory) { saveHistory = it }
        watch(settings.simpleTipSeen) { simpleTipSeen = it }
        watch(settings.advancedTipSeen) { advancedTipSeen = it }
    }

    private fun <T> watch(flow: Flow<T>, apply: (T) -> Unit) {
        viewModelScope.launch {
            flow.collect { value ->
                apply(value)
                publish()
            }
        }
    }

    fun onKey(key: CalcKey) {
        calculator.press(key)
        // The 2nd key only applies to the next scientific key
        if (key is CalcKey.Function || key is CalcKey.Prefix || key is CalcKey.Constant ||
            key is CalcKey.Postfix || key is CalcKey.Operator
        ) {
            isSecond = false
        }
        // After a successful "=", save the calculation to the history (if that setting is on)
        calculator.takeCompleted()?.let { done ->
            if (saveHistory) viewModelScope.launch { historyRepository.add(done.tokens, done.result) }
        }
        publish()
        saveDraft()
    }

    fun toggleAdvanced() {
        isAdvanced = !isAdvanced
        isSecond = false
        if (!isAdvanced) calculator.moveCursorToEnd() // Simple mode always types at the end
        publish()
        viewModelScope.launch { settings.setAdvancedMode(isAdvanced) }
    }

    fun toggleSecond() {
        isSecond = !isSecond
        publish()
    }

    // S⇔D: show answers as fractions (1/2) or decimals (0.5)
    fun toggleFraction() {
        fractionMode = !fractionMode
        publish()
    }

    fun toggleAngle() {
        calculator.angleMode = if (calculator.angleMode == AngleMode.DEG) AngleMode.RAD else AngleMode.DEG
        publish() // the live answer may change, e.g. sin(30)
        viewModelScope.launch { settings.setAngleMode(calculator.angleMode) }
    }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { settings.setThemeMode(mode) } }
    fun setDecimalPlaces(places: Int?) { viewModelScope.launch { settings.setDecimalPlaces(places) } }
    fun setHaptics(on: Boolean) { viewModelScope.launch { settings.setHaptics(on) } }
    fun setSaveHistory(on: Boolean) { viewModelScope.launch { settings.setSaveHistory(on) } }
    fun dismissTip(advanced: Boolean) { viewModelScope.launch { settings.markTipSeen(advanced) } }

    // Tap on a history row: load it into the editor to reuse or change it
    fun useHistory(item: HistoryItem) {
        calculator.load(item.tokens)
        publish()
        saveDraft()
    }

    suspend fun deleteHistory(item: HistoryItem) = historyRepository.delete(item)
    suspend fun clearHistory(): List<HistoryItem> = historyRepository.clearAll()
    suspend fun restoreHistory(items: List<HistoryItem>) = historyRepository.restore(items)

    fun paste(text: String?) {
        val symbols = currentSymbols()
        calculator.paste(text.orEmpty(), symbols.decimalSeparator, symbols.groupingSeparator)
        publish()
        saveDraft()
    }

    // What "Copy" copies: the answer if there is one, otherwise what's on the main line
    fun textToCopy(): String = state.value.let { if (it.preview.isNotEmpty()) it.preview else it.expression }

    fun setHardwareKeysEnabled(enabled: Boolean) {
        hardwareKeysEnabled = enabled
    }

    // A key on a physical keyboard (tablets, Chromebooks). Returns true if it was used.
    fun onHardwareKey(keyCode: Int, char: Int, ctrl: Boolean): Boolean {
        if (!hardwareKeysEnabled) return false
        val key: CalcKey? = when {
            ctrl && keyCode == KeyEvent.KEYCODE_Z -> CalcKey.Undo
            ctrl && keyCode == KeyEvent.KEYCODE_Y -> CalcKey.Redo
            ctrl -> null
            keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER -> CalcKey.Equals
            keyCode == KeyEvent.KEYCODE_DEL -> CalcKey.Backspace
            keyCode == KeyEvent.KEYCODE_ESCAPE -> CalcKey.Clear
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT && isAdvanced -> CalcKey.CursorLeft
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && isAdvanced -> CalcKey.CursorRight
            else -> when (val c = char.toChar()) {
                in '0'..'9' -> CalcKey.Digit(c)
                '.', ',' -> CalcKey.Decimal
                '+' -> CalcKey.Operator("+")
                '-' -> CalcKey.Operator("−")
                '*', 'x', 'X' -> CalcKey.Operator("×")
                '/' -> CalcKey.Operator("÷")
                '^' -> CalcKey.Operator("^")
                '%' -> CalcKey.Percent
                '(' -> CalcKey.OpenBracket
                ')' -> CalcKey.CloseBracket
                '!' -> CalcKey.Postfix("!")
                '=' -> CalcKey.Equals
                else -> null
            }
        }
        if (key == null) return false
        onKey(key)
        return true
    }

    private fun saveDraft() {
        val tokens = calculator.editor.tokens
        viewModelScope.launch { settings.saveDraft(tokens) } // saved straight away, so closing the app loses nothing
    }

    private fun currentSymbols(): DecimalFormatSymbols = DecimalFormatSymbols.getInstance(Locale.getDefault())

    // An answer as text: a fraction when S⇔D is on and one fits, otherwise a decimal
    private fun answerText(value: BigDecimal, symbols: DecimalFormatSymbols): String {
        if (fractionMode) {
            Fractions.toFraction(value)?.let { return NumberFormatter.formatFraction(it, symbols) }
        }
        return NumberFormatter.formatResult(value, symbols, decimalPlaces)
    }

    // Turns the Calculator's current state into display text for this phone's region
    private fun publish() {
        val symbols = currentSymbols()
        val tokens = calculator.editor.tokens
        val formatted = NumberFormatter.formatExpressionWithOffsets(calculator.editor.text, symbols)

        // Screen position of each gap between tokens: 0 = before the first token
        val boundaries = ArrayList<Int>(tokens.size + 1)
        var rawPosition = 0
        boundaries += formatted.offsets[0]
        for (token in tokens) {
            rawPosition += token.length
            boundaries += formatted.offsets[rawPosition]
        }

        var expression = formatted.text
        var boundaryOffsets: List<Int> = boundaries
        val answer = calculator.answer
        if (answer != null) {
            // After "=": the big line shows the answer, honouring S⇔D and the decimal-places setting
            expression = answerText(answer, symbols)
            boundaryOffsets = listOf(0, expression.length)
        }

        _state.value = CalculatorUiState(
            expression = expression,
            preview = calculator.preview()?.let { answerText(it, symbols) } ?: "",
            previousExpression = NumberFormatter.formatExpression(calculator.previousExpression, symbols),
            error = calculator.error,
            decimalSeparator = symbols.decimalSeparator,
            isAdvanced = isAdvanced,
            isSecond = isSecond,
            fractionMode = fractionMode,
            angleMode = calculator.angleMode,
            canUndo = calculator.canUndo,
            canRedo = calculator.canRedo,
            cursorOffset = boundaryOffsets[calculator.cursor.coerceIn(0, boundaryOffsets.size - 1)],
            boundaryOffsets = boundaryOffsets,
            themeMode = themeMode,
            decimalPlaces = decimalPlaces,
            haptics = haptics,
            saveHistory = saveHistory,
            showSimpleTip = !isAdvanced && !simpleTipSeen,
            showAdvancedTip = isAdvanced && !advancedTipSeen,
        )
    }
}
