package com.alaricshiran.calculator.editor

import org.junit.Assert.assertEquals
import org.junit.Test

// Checks editing in the middle and undo/redo (used by Advanced mode)
class ExpressionEditorTest {

    @Test
    fun insertAndDeleteInTheMiddle() {
        val editor = ExpressionEditor()
        listOf("2", "×", "3").forEach(editor::insert)
        editor.moveCursor(1)            // between "2" and "×"
        editor.insert("0")              // 20×3
        assertEquals("20×3", editor.text)
        editor.backspace()              // removes the "0" again
        assertEquals("2×3", editor.text)
    }

    @Test
    fun undoAndRedo() {
        val editor = ExpressionEditor()
        editor.insert("5")
        editor.insert("+")
        editor.undo()
        assertEquals("5", editor.text)
        editor.redo()
        assertEquals("5+", editor.text)
    }

    @Test
    fun aNewEditClearsRedo() {
        val editor = ExpressionEditor()
        editor.insert("1")
        editor.undo()
        editor.insert("2")
        editor.redo() // nothing to redo any more
        assertEquals("2", editor.text)
    }
}
