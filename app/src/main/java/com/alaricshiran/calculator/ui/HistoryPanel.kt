package com.alaricshiran.calculator.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaricshiran.calculator.R
import com.alaricshiran.calculator.data.HistoryItem
import com.alaricshiran.calculator.share.copyText
import com.alaricshiran.calculator.share.shareText
import com.alaricshiran.calculator.share.writeTextToFile
import kotlinx.coroutines.launch

// A list entry: either a day heading ("Today") or a calculation
private sealed interface HistoryEntry {
    data class Day(val label: String) : HistoryEntry
    data class Calc(val row: HistoryRow) : HistoryEntry
}

// The history list with Share all, Export and Clear. Tap a row to reuse it; ⋮ on a row for Copy/Share/Delete.
@Composable
fun HistoryPanel(
    rows: List<HistoryRow>,
    onUse: (HistoryItem) -> Unit,
    onDelete: suspend (HistoryItem) -> Unit,
    onClear: suspend () -> List<HistoryItem>,
    onRestore: suspend (List<HistoryItem>) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
    onBack: (() -> Unit)?, // null when shown beside the calculator on wide screens
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Rows matching the search box (all rows when it's empty)
    val shown = remember(rows, query) {
        if (query.isBlank()) rows
        else rows.filter { it.expression.contains(query.trim(), ignoreCase = true) || it.result.contains(query.trim()) }
    }

    // Text used by Share all and Export: newest first, one calculation per line
    val allText = remember(rows) {
        context.getString(R.string.history_share_header) + "\n\n" + rows.joinToString("\n") { it.shareText }
    }

    // Android's "Save as" screen; the user picks where the .txt file goes
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val ok = writeTextToFile(context, uri, allText)
            scope.launch {
                snackbar.showSnackbar(context.getString(if (ok) R.string.history_exported else R.string.history_export_failed))
            }
        }
    }

    // Shows "… · Undo" for a few seconds; Undo puts the removed items back
    fun offerUndo(message: String, removed: List<HistoryItem>) {
        scope.launch {
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = context.getString(R.string.undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onRestore(removed)
        }
    }

    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            // Title row
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    val backLabel = stringResource(R.string.back)
                    TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = backLabel }) {
                        Text("←", fontSize = 22.sp)
                    }
                }
                Text(
                    stringResource(R.string.history),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }

            // Actions row (only when there's something to act on)
            if (rows.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TextButton(onClick = { shareText(context, allText) }) { Text(stringResource(R.string.history_share_all)) }
                    TextButton(onClick = { exportLauncher.launch("calculator-history.txt") }) {
                        Text(stringResource(R.string.history_export))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.history_clear)) }
                }
            }
            if (rows.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.history_search)) },
                    singleLine = true,
                    trailingIcon = {
                        if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("✕") }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .onFocusChanged { onSearchFocusChanged(it.isFocused) },
                )
            }
            HorizontalDivider()

            if (rows.isEmpty()) {
                Text(
                    stringResource(R.string.history_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                val entries = remember(shown) { groupByDay(context, shown) }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(entries, key = { entry ->
                        when (entry) {
                            is HistoryEntry.Day -> "day-${entry.label}"
                            is HistoryEntry.Calc -> entry.row.item.id
                        }
                    }) { entry ->
                        when (entry) {
                            is HistoryEntry.Day -> Text(
                                entry.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                            )
                            is HistoryEntry.Calc -> HistoryRowItem(
                                row = entry.row,
                                onUse = { onUse(entry.row.item) },
                                onCopy = { copyText(context, entry.row.shareText) },
                                onShare = { shareText(context, entry.row.shareText) },
                                onDelete = {
                                    scope.launch {
                                        onDelete(entry.row.item)
                                        offerUndo(context.getString(R.string.history_deleted), listOf(entry.row.item))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    // "Clear all history?" — Cancel keeps it, Clear removes it (with Undo for a few seconds)
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        val removed = onClear()
                        offerUndo(context.getString(R.string.history_cleared), removed)
                    }
                }) { Text(stringResource(R.string.history_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

// One calculation: the expression small, the answer big, the time, and a ⋮ menu
@Composable
private fun HistoryRowItem(
    row: HistoryRow,
    onUse: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val moreLabel = stringResource(R.string.menu_more)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onUse)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.expression,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text("= ${row.result}", style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                DateUtils.formatDateTime(context, row.item.createdAt, DateUtils.FORMAT_SHOW_TIME),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            TextButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = moreLabel }) {
                Text("⋮", fontSize = 20.sp)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.copy)) }, onClick = { menuOpen = false; onCopy() })
                DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { menuOpen = false; onShare() })
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menuOpen = false; onDelete() })
            }
        }
    }
    HorizontalDivider()
}

// Adds "Today", "Yesterday" or a date above each day's calculations
// Each day's label is worked out once, not once per row: formatting a date is slow, and this
// runs again on every letter typed in the search box
private fun groupByDay(context: Context, rows: List<HistoryRow>): List<HistoryEntry> {
    val entries = mutableListOf<HistoryEntry>()
    var lastLabel: String? = null
    val labels = HashMap<Long, String>()
    val zone = java.util.TimeZone.getDefault()
    for (row in rows) {
        val time = row.item.createdAt
        val day = (time + zone.getOffset(time)) / DateUtils.DAY_IN_MILLIS // the calendar day, in local time
        val label = labels.getOrPut(day) {
            when {
                DateUtils.isToday(time) -> context.getString(R.string.today)
                DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> context.getString(R.string.yesterday)
                else -> DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
            }
        }
        if (label != lastLabel) {
            entries += HistoryEntry.Day(label)
            lastLabel = label
        }
        entries += HistoryEntry.Calc(row)
    }
    return entries
}
