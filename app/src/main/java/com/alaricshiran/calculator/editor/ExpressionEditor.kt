package com.alaricshiran.calculator.editor

// One snapshot of the expression: the tokens plus where the cursor sits
data class EditorState(
    val tokens: List<String> = emptyList(), // e.g. ["2", "×", "sin(", "3", "0", ")"]
    val cursor: Int = 0                     // cursor sits just BEFORE tokens[cursor]
)

// Holds the expression being typed, a cursor, and undo/redo history.
// Each key press adds one token, so "sin(" is deleted in one go.
// Simple mode always types at the end; Advanced mode lets you move the cursor.
class ExpressionEditor {
    var state = EditorState()
        private set
    private val undoStack = ArrayDeque<EditorState>() // older versions
    private val redoStack = ArrayDeque<EditorState>() // versions we stepped back from

    val tokens: List<String> get() = state.tokens
    val text: String get() = state.tokens.joinToString("")
    val lastToken: String? get() = state.tokens.getOrNull(state.cursor - 1) // token just left of the cursor
    val nextToken: String? get() = state.tokens.getOrNull(state.cursor)     // token just right of the cursor
    val isEmpty: Boolean get() = state.tokens.isEmpty()
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    // Insert a token at the cursor — works in the middle, not just the end
    fun insert(token: String) = change {
        val newTokens = state.tokens.toMutableList().apply { add(state.cursor, token) }
        EditorState(newTokens, state.cursor + 1)
    }

    // Delete the token just before the cursor
    fun backspace() {
        if (state.cursor == 0) return // nothing to the left of the cursor
        change {
            val newTokens = state.tokens.toMutableList().apply { removeAt(state.cursor - 1) }
            EditorState(newTokens, state.cursor - 1)
        }
    }

    // Replace everything (used by AC and "="), as one undoable step
    fun setTokens(newTokens: List<String>) {
        if (newTokens == state.tokens) return
        change { EditorState(newTokens, newTokens.size) }
    }

    fun clear() = setTokens(emptyList())

    // Load a saved expression when the app reopens; this isn't an edit, so no undo step
    fun restore(saved: List<String>) {
        state = EditorState(saved, saved.size)
        undoStack.clear()
        redoStack.clear()
    }

    // Moving the cursor isn't an edit, so it doesn't create an undo step
    fun moveCursor(to: Int) {
        state = state.copy(cursor = to.coerceIn(0, state.tokens.size))
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return // nothing to undo
        redoStack.addLast(state)
        state = previous
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return // nothing to redo
        undoStack.addLast(state)
        state = next
    }

    // Every edit goes through here so it can be undone later
    private fun change(edit: () -> EditorState) {
        undoStack.addLast(state)
        if (undoStack.size > MAX_UNDO) undoStack.removeFirst() // cap memory use
        redoStack.clear() // a new edit makes old redo steps invalid
        state = edit()
    }

    private companion object {
        const val MAX_UNDO = 100
    }
}
