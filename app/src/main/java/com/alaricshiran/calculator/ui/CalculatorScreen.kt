package com.alaricshiran.calculator.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alaricshiran.calculator.R
import com.alaricshiran.calculator.editor.CalcKey
import com.alaricshiran.calculator.engine.AngleMode
import com.alaricshiran.calculator.engine.CalcError
import com.alaricshiran.calculator.share.copyText
import com.alaricshiran.calculator.share.readClipboardText
import com.alaricshiran.calculator.ui.theme.CalculatorTheme
import kotlin.math.abs

// Everything the calculator screen can ask for, in one place (keeps the screen easy to preview)
class CalculatorActions(
    val onKey: (CalcKey) -> Unit,
    val onToggleAdvanced: () -> Unit,
    val onToggleSecond: () -> Unit,
    val onToggleFraction: () -> Unit,
    val onToggleAngle: () -> Unit,
    val onDismissTip: (advanced: Boolean) -> Unit,
    val onCopy: () -> Unit,
    val onPaste: () -> Unit,
    val onNavigate: (Screen) -> Unit,
    val onOpenHistory: (() -> Unit)?, // null on wide screens, where the history is always visible
)

// The calculator screen, connected to its ViewModel.
// Wide windows (tablets, open foldables): calculator and history side by side.
// Narrow windows (phones): the History button opens the history full screen.
@Composable
fun CalculatorScreen(viewModel: CalculatorViewModel, onNavigate: (Screen) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val historyRows by viewModel.history.collectAsStateWithLifecycle()
    var showingHistory by rememberSaveable { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    fun actions(onOpenHistory: (() -> Unit)?) = CalculatorActions(
        onKey = viewModel::onKey,
        onToggleAdvanced = viewModel::toggleAdvanced,
        onToggleSecond = viewModel::toggleSecond,
        onToggleFraction = viewModel::toggleFraction,
        onToggleAngle = viewModel::toggleAngle,
        onDismissTip = viewModel::dismissTip,
        onCopy = { copyText(context, viewModel.textToCopy()) },
        onPaste = { viewModel.paste(readClipboardText(context)) },
        onNavigate = onNavigate,
        onOpenHistory = onOpenHistory,
    )

    @Composable
    fun History(onBack: (() -> Unit)?, modifier: Modifier) = HistoryPanel(
        rows = historyRows,
        onUse = { item ->
            viewModel.useHistory(item)
            showingHistory = false
        },
        onDelete = viewModel::deleteHistory,
        onClear = viewModel::clearHistory,
        onRestore = viewModel::restoreHistory,
        onSearchFocusChanged = { searchFocused = it },
        onBack = onBack,
        modifier = modifier,
    )

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // safeDrawingPadding keeps everything clear of the notch, status bar and gesture bar
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            val wide = maxWidth >= 840.dp

            // A physical keyboard types into the calculator only while it's visible and no text box is in use
            val keysEnabled = if (wide) !searchFocused else !showingHistory
            DisposableEffect(keysEnabled) {
                viewModel.setHardwareKeysEnabled(keysEnabled)
                onDispose { viewModel.setHardwareKeysEnabled(false) }
            }

            when {
                wide -> Row(Modifier.fillMaxSize()) {
                    CalculatorContent(state, actions(onOpenHistory = null), Modifier.weight(1f).fillMaxHeight())
                    VerticalDivider()
                    History(onBack = null, modifier = Modifier.width(380.dp).fillMaxHeight())
                }

                showingHistory -> {
                    BackHandler { showingHistory = false } // the phone's Back gesture returns to the calculator
                    History(onBack = { showingHistory = false }, modifier = Modifier.fillMaxSize())
                }

                else -> CalculatorContent(state, actions(onOpenHistory = { showingHistory = true }), Modifier.fillMaxSize())
            }
        }
    }
}

// The calculator itself: top bar, tip, display and keys. The layout depends on the window's shape and the mode.
@Composable
fun CalculatorContent(state: CalculatorUiState, actions: CalculatorActions, modifier: Modifier = Modifier) {
    Column(modifier) {
        TopBar(state, actions)
        if (state.showSimpleTip) TipCard(stringResource(R.string.tip_simple)) { actions.onDismissTip(false) }
        if (state.showAdvancedTip) TipCard(stringResource(R.string.tip_advanced)) { actions.onDismissTip(true) }

        // Maths always reads left to right, even when the phone is set to Arabic or Hebrew
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val landscape = maxWidth > maxHeight
                val keyFont = if (state.isAdvanced) 22.sp else 26.sp
                val sciFont = 16.sp
                when {
                    // Wide + Advanced: display and edit bar on the left; scientific keys and number pad on the right
                    landscape && state.isAdvanced -> Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Display(state, actions, Modifier.weight(1f).fillMaxWidth())
                            EditBar(state, actions)
                        }
                        Column(Modifier.weight(1.2f).fillMaxHeight()) {
                            KeyGrid(scientificRows(state), state, actions, sciFont, Modifier.weight(4f).fillMaxWidth())
                            KeyGrid(numberRows(state.decimalSeparator), state, actions, keyFont, Modifier.weight(5f).fillMaxWidth())
                        }
                    }

                    // Wide + Simple: display and number pad side by side
                    landscape -> Row(Modifier.fillMaxSize()) {
                        Display(state, actions, Modifier.weight(1f).fillMaxHeight())
                        KeyGrid(numberRows(state.decimalSeparator), state, actions, keyFont, Modifier.weight(1f).fillMaxHeight())
                    }

                    // Tall + Advanced: display, edit bar, scientific keys, number pad
                    state.isAdvanced -> Column(Modifier.fillMaxSize()) {
                        Display(state, actions, Modifier.weight(0.24f).fillMaxWidth())
                        EditBar(state, actions)
                        KeyGrid(scientificRows(state), state, actions, sciFont, Modifier.weight(0.34f).fillMaxWidth())
                        KeyGrid(numberRows(state.decimalSeparator), state, actions, keyFont, Modifier.weight(0.42f).fillMaxWidth())
                    }

                    // Tall + Simple: display on top, number pad below
                    else -> Column(Modifier.fillMaxSize()) {
                        Display(state, actions, Modifier.weight(0.4f).fillMaxWidth())
                        KeyGrid(numberRows(state.decimalSeparator), state, actions, keyFont, Modifier.weight(0.6f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

// History button, Simple ⇄ Advanced switch and the ⋮ menu
@Composable
private fun TopBar(state: CalculatorUiState, actions: CalculatorActions) {
    var menuOpen by remember { mutableStateOf(false) }
    val moreLabel = stringResource(R.string.menu_more)
    val switchLabel = stringResource(R.string.switch_mode)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.onOpenHistory?.let { open ->
            TextButton(onClick = open) { Text(stringResource(R.string.history)) }
        }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = actions.onToggleAdvanced,
            modifier = Modifier.semantics { contentDescription = switchLabel },
        ) {
            Text(stringResource(if (state.isAdvanced) R.string.mode_advanced else R.string.mode_simple) + " ⇄")
        }
        Box {
            TextButton(
                onClick = { menuOpen = true },
                modifier = Modifier.semantics { contentDescription = moreLabel },
            ) {
                Text("⋮", fontSize = 22.sp)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                MenuItem(R.string.copy) { menuOpen = false; actions.onCopy() }
                MenuItem(R.string.paste) { menuOpen = false; actions.onPaste() }
                HorizontalDivider()
                MenuItem(R.string.equations) { menuOpen = false; actions.onNavigate(Screen.Equations) }
                MenuItem(R.string.settings) { menuOpen = false; actions.onNavigate(Screen.Settings) }
                MenuItem(R.string.about) { menuOpen = false; actions.onNavigate(Screen.About) }
                MenuItem(R.string.menu_terms) { menuOpen = false; actions.onNavigate(Screen.Terms) }
            }
        }
    }
}

@Composable
private fun MenuItem(@StringRes label: Int, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

// A one-time hint with a "Got it" button
@Composable
private fun TipCard(text: String, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.got_it)) }
        }
    }
}

// Advanced mode only: undo/redo, move the cursor, and the DEG/RAD switch
@Composable
private fun EditBar(state: CalculatorUiState, actions: CalculatorActions) {
    val undo = stringResource(R.string.undo)
    val redo = stringResource(R.string.redo)
    val left = stringResource(R.string.cursor_left)
    val right = stringResource(R.string.cursor_right)
    val angle = stringResource(R.string.angle_toggle)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = { actions.onKey(CalcKey.Undo) },
            enabled = state.canUndo,
            modifier = Modifier.semantics { contentDescription = undo },
        ) { Text("↶", fontSize = 22.sp) }
        TextButton(
            onClick = { actions.onKey(CalcKey.Redo) },
            enabled = state.canRedo,
            modifier = Modifier.semantics { contentDescription = redo },
        ) { Text("↷", fontSize = 22.sp) }
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = { actions.onKey(CalcKey.CursorLeft) },
            modifier = Modifier.semantics { contentDescription = left },
        ) { Text("◀") }
        TextButton(
            onClick = { actions.onKey(CalcKey.CursorRight) },
            modifier = Modifier.semantics { contentDescription = right },
        ) { Text("▶") }
        TextButton(
            onClick = actions.onToggleAngle,
            modifier = Modifier.semantics { contentDescription = angle },
        ) { Text(if (state.angleMode == AngleMode.DEG) "DEG" else "RAD") }
    }
}

// Three right-aligned lines: previous calculation (after "="), the expression, and the live answer or error
@Composable
private fun Display(state: CalculatorUiState, actions: CalculatorActions, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.End,
    ) {
        if (state.previousExpression.isNotEmpty()) {
            OneLine("${state.previousExpression} =", 20.sp, colors.onSurfaceVariant)
        }
        ExpressionLine(
            text = state.expression.ifEmpty { "0" },
            fontSize = expressionSize(state.expression, state.isAdvanced),
            color = colors.onSurface,
            // In Advanced mode, show a cursor and let a tap move it
            cursorOffset = if (state.isAdvanced && state.expression.isNotEmpty()) state.cursorOffset else null,
            boundaryOffsets = if (state.isAdvanced) state.boundaryOffsets else emptyList(),
            onTapGap = { gap -> actions.onKey(CalcKey.MoveCursor(gap)) },
        )
        val bottomLine = state.error?.let { errorText(it) } ?: state.preview
        OneLine(bottomLine, 26.sp, if (state.error != null) colors.error else colors.onSurfaceVariant)
    }
}

// One line of text that never wraps. If it's too long you can swipe it sideways; it starts at the end.
@Composable
private fun OneLine(text: String, fontSize: TextUnit, color: Color) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text = text,
            modifier = Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = true),
            color = color,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
        )
    }
}

// The main line. Draws the cursor and turns a tap into "move the cursor to the nearest gap between tokens".
@Composable
private fun ExpressionLine(
    text: String,
    fontSize: TextUnit,
    color: Color,
    cursorOffset: Int?,
    boundaryOffsets: List<Int>,
    onTapGap: (Int) -> Unit,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cursorColor = MaterialTheme.colorScheme.primary
    val currentOnTapGap by rememberUpdatedState(onTapGap)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text = text,
            modifier = Modifier
                .horizontalScroll(rememberScrollState(), reverseScrolling = true)
                .pointerInput(boundaryOffsets) {
                    if (boundaryOffsets.isEmpty()) return@pointerInput // Simple mode: no cursor
                    detectTapGestures { position ->
                        val tapped = layout?.getOffsetForPosition(position) ?: return@detectTapGestures
                        val nearest = boundaryOffsets.indices.minByOrNull { abs(boundaryOffsets[it] - tapped) }
                        if (nearest != null) currentOnTapGap(nearest)
                    }
                }
                .drawWithContent {
                    drawContent()
                    val l = layout
                    if (cursorOffset != null && l != null) {
                        val rect = l.getCursorRect(cursorOffset.coerceIn(0, text.length))
                        drawLine(
                            color = cursorColor,
                            start = Offset(rect.left, rect.top),
                            end = Offset(rect.left, rect.bottom),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                },
            color = color,
            fontSize = fontSize,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { layout = it },
        )
    }
}

// Long expressions get smaller text so more of them fits
private fun expressionSize(text: String, advanced: Boolean): TextUnit {
    val size = when {
        text.length <= 9 -> 56
        text.length <= 14 -> 44
        text.length <= 20 -> 36
        else -> 30
    }
    return (if (advanced) minOf(size, 44) else size).sp
}

@Composable
private fun errorText(error: CalcError): String = stringResource(
    when (error) {
        CalcError.DIVIDE_BY_ZERO -> R.string.error_divide_by_zero
        CalcError.INVALID_INPUT -> R.string.error_invalid_input
        CalcError.TOO_LARGE -> R.string.error_too_large
        CalcError.SYNTAX -> R.string.error_format
    }
)

// ---------- Keys ----------

private enum class KeyStyle { Number, Operator, Function, Clear, Equals }

// Keys that don't type anything but switch a mode
private enum class Special { NONE, SECOND, FRACTION }

// One key: what it shows, what it does, how it looks, and what TalkBack says
private data class KeySpec(
    val label: String,
    val key: CalcKey?,
    val style: KeyStyle,
    @StringRes val description: Int? = null,
    val special: Special = Special.NONE,
)

private fun digit(d: Char) = KeySpec(d.toString(), CalcKey.Digit(d), KeyStyle.Number)

// The number pad, used in both modes. The decimal key shows "." or "," for the phone's region.
private fun numberRows(decimal: Char): List<List<KeySpec>> = listOf(
    listOf(
        KeySpec("AC", CalcKey.Clear, KeyStyle.Clear, R.string.key_clear),
        KeySpec("( )", CalcKey.Brackets, KeyStyle.Operator, R.string.key_brackets),
        KeySpec("%", CalcKey.Percent, KeyStyle.Operator, R.string.key_percent),
        KeySpec("÷", CalcKey.Operator("÷"), KeyStyle.Operator, R.string.key_divide),
    ),
    listOf(digit('7'), digit('8'), digit('9'), KeySpec("×", CalcKey.Operator("×"), KeyStyle.Operator, R.string.key_multiply)),
    listOf(digit('4'), digit('5'), digit('6'), KeySpec("−", CalcKey.Operator("−"), KeyStyle.Operator, R.string.key_minus)),
    listOf(digit('1'), digit('2'), digit('3'), KeySpec("+", CalcKey.Operator("+"), KeyStyle.Operator, R.string.key_plus)),
    listOf(
        digit('0'),
        KeySpec(decimal.toString(), CalcKey.Decimal, KeyStyle.Number, R.string.key_decimal),
        KeySpec("⌫", CalcKey.Backspace, KeyStyle.Number, R.string.key_backspace),
        KeySpec("=", CalcKey.Equals, KeyStyle.Equals, R.string.key_equals),
    ),
)

// The scientific panel. With 2nd on, keys switch to their second function (sin → sin⁻¹, nCr → nPr, …).
private fun scientificRows(state: CalculatorUiState): List<List<KeySpec>> {
    val second = state.isSecond
    fun fn(label: String, token: String, @StringRes description: Int) =
        KeySpec(label, CalcKey.Function(token), KeyStyle.Function, description)
    fun key(label: String, key: CalcKey, @StringRes description: Int) =
        KeySpec(label, key, KeyStyle.Function, description)
    // Regions that write decimals with "," use ";" between values: mean(2;4;6)
    val listSeparator = if (state.decimalSeparator == ',') ";" else ","

    return listOf(
        listOf(
            KeySpec("2nd", null, if (second) KeyStyle.Equals else KeyStyle.Function, R.string.key_second, Special.SECOND),
            if (second) fn("sin⁻¹", "sin⁻¹(", R.string.key_asin) else fn("sin", "sin(", R.string.key_sin),
            if (second) fn("cos⁻¹", "cos⁻¹(", R.string.key_acos) else fn("cos", "cos(", R.string.key_cos),
            if (second) fn("tan⁻¹", "tan⁻¹(", R.string.key_atan) else fn("tan", "tan(", R.string.key_tan),
            key("π", CalcKey.Constant("π"), R.string.key_pi),
        ),
        listOf(
            if (second) fn("eˣ", "e^(", R.string.key_exp) else fn("ln", "ln(", R.string.key_ln),
            if (second) fn("10ˣ", "10^(", R.string.key_ten_power) else fn("log", "log(", R.string.key_log),
            if (second) key("∛", CalcKey.Prefix("∛"), R.string.key_cube_root) else key("√", CalcKey.Prefix("√"), R.string.key_square_root),
            if (second) key("mod", CalcKey.Operator(" mod "), R.string.key_mod) else key("xʸ", CalcKey.Operator("^"), R.string.key_power),
            if (second) fn("|x|", "abs(", R.string.key_abs) else key("e", CalcKey.Constant("e"), R.string.key_e),
        ),
        listOf(
            if (second) key("1/x", CalcKey.Postfix("⁻¹"), R.string.key_reciprocal) else key("x²", CalcKey.Postfix("²"), R.string.key_square),
            if (second) key("x³", CalcKey.Postfix("³"), R.string.key_cube) else key("x!", CalcKey.Postfix("!"), R.string.key_factorial),
            key("(", CalcKey.OpenBracket, R.string.key_open_bracket),
            key(")", CalcKey.CloseBracket, R.string.key_close_bracket),
            key("Ans", CalcKey.Constant("Ans"), R.string.key_ans),
        ),
        listOf(
            if (second) key("nPr", CalcKey.Operator("P"), R.string.key_npr) else key("nCr", CalcKey.Operator("C"), R.string.key_ncr),
            if (second) fn("σx", "σx(", R.string.key_population_sd) else fn("x̄", "mean(", R.string.key_mean),
            if (second) fn("Σx", "sum(", R.string.key_sum) else fn("sx", "sx(", R.string.key_sample_sd),
            key(listSeparator, CalcKey.Comma, R.string.key_list_separator),
            KeySpec(
                "S⇔D", null, if (state.fractionMode) KeyStyle.Equals else KeyStyle.Function,
                R.string.key_fraction, Special.FRACTION,
            ),
        ),
    )
}

// A grid of keys. Every key stretches (weight) to fill the space, so it fits any screen.
@Composable
private fun KeyGrid(
    rows: List<List<KeySpec>>,
    state: CalculatorUiState,
    actions: CalculatorActions,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Column(modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        for (row in rows) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                for (spec in row) {
                    CalcButton(
                        spec = spec,
                        fontSize = fontSize,
                        onClick = {
                            // A short tick under the finger (follows the phone's touch-feedback setting)
                            if (state.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            when (spec.special) {
                                Special.SECOND -> actions.onToggleSecond()
                                Special.FRACTION -> actions.onToggleFraction()
                                Special.NONE -> spec.key?.let(actions.onKey)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalcButton(spec: KeySpec, fontSize: TextUnit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val (background, textColor) = when (spec.style) {
        KeyStyle.Number -> c.surfaceVariant to c.onSurfaceVariant
        KeyStyle.Operator -> c.primaryContainer to c.onPrimaryContainer
        KeyStyle.Function -> c.secondaryContainer to c.onSecondaryContainer
        KeyStyle.Clear -> c.tertiaryContainer to c.onTertiaryContainer
        KeyStyle.Equals -> c.primary to c.onPrimary
    }
    val description = spec.description?.let { stringResource(it) }
    Button(
        onClick = onClick,
        modifier = if (description != null) modifier.semantics { contentDescription = description } else modifier,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = textColor),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(spec.label, fontSize = fontSize, maxLines = 1)
    }
}

// ---------- Previews (Android Studio's Preview pane; not part of the app) ----------

private val previewActions = CalculatorActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun SimplePreview() {
    CalculatorTheme {
        CalculatorContent(CalculatorUiState(expression = "12+7×3", preview = "33", showSimpleTip = true), previewActions)
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun AdvancedPreview() {
    CalculatorTheme(darkTheme = true) {
        Surface {
            CalculatorContent(
                CalculatorUiState(expression = "2×sin(30)+√16", preview = "5", isAdvanced = true, cursorOffset = 8),
                previewActions,
            )
        }
    }
}
