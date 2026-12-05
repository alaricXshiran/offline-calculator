package com.alaricshiran.calculator.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alaricshiran.calculator.R

// FirstRun = must agree before using the app; ReadOnly = opened later from the menu
enum class TermsMode { FirstRun, ReadOnly }

@Composable
fun TermsScreen(
    mode: TermsMode,
    onAgree: () -> Unit = {},
    onDecline: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val context = LocalContext.current
    // Load the full Terms once from res/raw/terms_of_use.txt
    val termsText = remember {
        context.resources.openRawResource(R.raw.terms_of_use).bufferedReader().use { it.readText() }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // safeDrawingPadding keeps content clear of the notch, status bar and gesture bar
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp)
        ) {
            Text(stringResource(R.string.terms_title), style = MaterialTheme.typography.headlineSmall)
            if (mode == TermsMode.FirstRun) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.terms_intro), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))

            // The full text, scrollable, filling the space between the title and the buttons
            Card(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Text(
                    text = termsText,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (mode == TermsMode.FirstRun) {
                    TextButton(onClick = onDecline) { Text(stringResource(R.string.terms_decline)) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onAgree) { Text(stringResource(R.string.terms_agree)) }
                } else {
                    Button(onClick = onClose) { Text(stringResource(R.string.close)) }
                }
            }
        }
    }
}
