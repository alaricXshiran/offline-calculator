package com.alaricshiran.calculator.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaricshiran.calculator.R

// The app's screens (besides the first-run Terms screen)
enum class Screen { Calculator, Terms, Settings, About, Equations }

// Web links shown on the About screen. They open in the phone's browser; the app itself never goes online.
object Links {
    const val SOURCE_CODE = "https://github.com/alaricXshiran/offline-calculator"
    const val REPORT_PROBLEM = "https://github.com/alaricXshiran/offline-calculator/issues"
    const val PRIVACY_POLICY = "https://alaricxshiran.github.io/offline-calculator/privacy.html"
    const val DEVELOPER = "https://alaricxshiran.github.io/"
}

// A title row with a back arrow, used at the top of Settings, About and Equations
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    val backLabel = stringResource(R.string.back)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = backLabel }) {
            Text("←", fontSize = 22.sp)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        )
    }
}
