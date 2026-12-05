package com.alaricshiran.calculator.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alaricshiran.calculator.BuildConfig
import com.alaricshiran.calculator.R
import com.alaricshiran.calculator.share.openWebPage

// Version, why the app exists, and links: report a problem, source code, privacy policy, terms, licences
@Composable
fun AboutScreen(onBack: () -> Unit, onOpenTerms: () -> Unit) {
    val context = LocalContext.current
    var showLicences by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
        ) {
            ScreenHeader(stringResource(R.string.about), onBack)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.about_purpose), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.about_links_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
            }
            HorizontalDivider()
            LinkRow(R.string.about_report) { openWebPage(context, Links.REPORT_PROBLEM) }
            LinkRow(R.string.about_source) { openWebPage(context, Links.SOURCE_CODE) }
            LinkRow(R.string.about_privacy) { openWebPage(context, Links.PRIVACY_POLICY) }
            LinkRow(R.string.menu_terms) { onOpenTerms() }
            LinkRow(R.string.about_licences) { showLicences = true }
            LinkRow(R.string.about_developer) { openWebPage(context, Links.DEVELOPER) }
        }
    }

    // The open-source licences of this app and the libraries it uses
    if (showLicences) {
        AlertDialog(
            onDismissRequest = { showLicences = false },
            title = { Text(stringResource(R.string.about_licences)) },
            text = {
                Text(
                    stringResource(R.string.licences_text),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { showLicences = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

@Composable
private fun LinkRow(@StringRes label: Int, onClick: () -> Unit) {
    Text(
        stringResource(label),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
    HorizontalDivider()
}
