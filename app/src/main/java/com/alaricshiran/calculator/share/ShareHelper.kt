package com.alaricshiran.calculator.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.alaricshiran.calculator.R

// Opens Android's share sheet with plain text (WhatsApp, Gmail, Notes, …). The other app does the sending.
fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text) // e.g. "12 × (3 + 4) = 84"
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_title)))
}

// Puts text on the clipboard. Android 13+ shows its own "Copied" bubble; older phones get a Toast.
// Uses the application context: some Android versions keep a reference to the context given to
// ClipboardManager or Toast, which would leak the screen (Activity) if we passed that instead.
fun copyText(context: Context, text: String) {
    val app = context.applicationContext
    val clipboard = app.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(app.getString(R.string.app_name), text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(app, R.string.copied, Toast.LENGTH_SHORT).show()
    }
}

// Reads the text on the clipboard, or null if there isn't any
fun readClipboardText(context: Context): String? {
    val app = context.applicationContext
    val clipboard = app.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(app)?.toString()
}

// Opens a web page in the phone's browser (the browser goes online; this app never does)
fun openWebPage(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context.applicationContext, R.string.no_browser, Toast.LENGTH_SHORT).show()
    }
}

// Writes text into a file the user picked with Android's "Save as" screen. Returns false if it failed.
fun writeTextToFile(context: Context, uri: Uri, text: String): Boolean =
    try {
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
    } catch (e: Exception) {
        false
    }
