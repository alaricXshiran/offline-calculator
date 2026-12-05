package com.alaricshiran.calculator.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.math.BigDecimal

// One saved calculation
data class HistoryItem(
    val id: Long,
    val tokens: List<String>, // what was typed, so it can be loaded back and edited
    val result: BigDecimal,   // the full-precision answer
    val createdAt: Long,      // when it was calculated, in milliseconds
)

// The history table, stored on the phone with Android's built-in SQLite.
// (No extra libraries or build plugins needed, which keeps the app small and the build simple.)
private class HistoryDatabase(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE history (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "tokens TEXT NOT NULL, " +
                "result TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit // no new versions yet
}

// Saves, lists and deletes calculations. The screen watches `items` and redraws when it changes.
class HistoryRepository(context: Context) {

    private val db = HistoryDatabase(context.applicationContext)
    private val _items = MutableStateFlow<List<HistoryItem>>(emptyList())
    val items: StateFlow<List<HistoryItem>> = _items.asStateFlow() // newest first

    suspend fun load() = withContext(Dispatchers.IO) { reload() }

    suspend fun add(tokens: List<String>, result: BigDecimal) = withContext(Dispatchers.IO) {
        val w = db.writableDatabase
        w.insert("history", null, values(tokens, result, System.currentTimeMillis()))
        // Keep only the newest MAX_ITEMS, so memory and storage stay small even after years of use
        w.execSQL(
            "DELETE FROM history WHERE id NOT IN " +
                "(SELECT id FROM history ORDER BY created_at DESC, id DESC LIMIT $MAX_ITEMS)"
        )
        reload()
    }

    suspend fun delete(item: HistoryItem) = withContext(Dispatchers.IO) {
        db.writableDatabase.delete("history", "id = ?", arrayOf(item.id.toString()))
        reload()
    }

    // Removes everything and returns what was removed, so "Undo" can put it back
    suspend fun clearAll(): List<HistoryItem> = withContext(Dispatchers.IO) {
        val removed = _items.value
        db.writableDatabase.delete("history", null, null)
        reload()
        removed
    }

    // Puts deleted items back exactly as they were (same id and time)
    suspend fun restore(items: List<HistoryItem>) = withContext(Dispatchers.IO) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            for (item in items) {
                val row = values(item.tokens, item.result, item.createdAt).apply { put("id", item.id) }
                w.insertWithOnConflict("history", null, row, SQLiteDatabase.CONFLICT_REPLACE)
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        reload()
    }

    private fun values(tokens: List<String>, result: BigDecimal, createdAt: Long) = ContentValues().apply {
        put("tokens", tokens.joinToString(SEPARATOR))
        put("result", result.toString())
        put("created_at", createdAt)
    }

    // Reads the whole table again (newest first) and publishes it to `items`
    private fun reload() {
        val list = mutableListOf<HistoryItem>()
        db.readableDatabase.query(
            "history", arrayOf("id", "tokens", "result", "created_at"),
            null, null, null, null, "created_at DESC, id DESC",
        ).use { c ->
            while (c.moveToNext()) {
                val result = c.getString(2).toBigDecimalOrNull() ?: continue // skip a damaged row
                list += HistoryItem(
                    id = c.getLong(0),
                    tokens = c.getString(1).split(SEPARATOR).filter { it.isNotEmpty() },
                    result = result,
                    createdAt = c.getLong(3),
                )
            }
        }
        _items.value = list
    }

    private companion object {
        const val SEPARATOR = "\n" // no token ever contains a line break
        const val MAX_ITEMS = 1000
    }
}
