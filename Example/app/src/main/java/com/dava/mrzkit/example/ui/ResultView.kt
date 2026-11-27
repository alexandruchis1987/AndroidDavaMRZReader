package com.dava.mrzkit.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dava.mrzkit.MRZDate
import com.dava.mrzkit.MRZResult
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val Good = Color(0xFF2E7D32)
private val Warning = Color(0xFFE08600)
private val Bad = Color(0xFFC62828)

/** Shows the fields read from a document's MRZ. */
@Composable
fun ResultView(result: MRZResult) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Section(null) {
                Status(
                    if (result.isValid) "All checks passed" else "Some checks failed — verify the data",
                    if (result.isValid) Good else Warning,
                    if (result.isValid) "✓" else "⚠",
                )
                if (!result.hasWellFormedNames) {
                    Status("The name line was hard to read — check the names", Warning, "⚠")
                }
            }
        }
        item {
            Section("Holder") {
                Field("Surname", result.surname)
                Field("Given names", result.givenNames)
                Field("Nationality", result.nationality)
                Field("Date of birth", format(result.birthDate))
                Field("Sex", result.sex.label, last = true)
            }
        }
        item {
            Section("Document") {
                Field("Type", result.documentType)
                Field("Format", result.format.label)
                Field("Number", result.documentNumber, monospaced = true)
                val hasOptional = result.optionalData.isNotEmpty() || result.optionalData2.isNotEmpty()
                val isFrench = result.format == MRZResult.Format.FRENCH_ID
                Field("Issuing country", result.issuingCountry, last = isFrench && !hasOptional)
                if (!isFrench) {
                    Field(
                        "Date of expiry", format(result.expiryDate),
                        badge = if (isExpired(result.expiryDate)) "Expired" else null, last = !hasOptional,
                    )
                }
                if (result.optionalData.isNotEmpty()) {
                    Field(
                        if (isFrench) "Issuing office" else "Optional data", result.optionalData,
                        monospaced = true, last = result.optionalData2.isEmpty(),
                    )
                }
                if (result.optionalData2.isNotEmpty()) {
                    Field("Optional data 2", result.optionalData2, monospaced = true, last = true)
                }
            }
        }
        item {
            Section("Checks") {
                result.checks.forEachIndexed { index, check ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(check.kind.label, modifier = Modifier.weight(1f))
                        Text(
                            if (check.isValid) "✓" else "✕",
                            color = if (check.isValid) Good else Bad,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { contentDescription = if (check.isValid) "Valid" else "Invalid" },
                        )
                    }
                    if (index < result.checks.lastIndex) HorizontalDivider()
                }
            }
        }
        item {
            Section("Machine readable zone") {
                SelectionContainer {
                    Text(
                        result.rawLines.joinToString("\n"),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Card(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun Status(text: String, color: Color, symbol: String) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(symbol, color = color, fontWeight = FontWeight.Bold)
        Text(text, color = color, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Field(title: String, value: String, monospaced: Boolean = false, badge: String? = null, last: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (badge != null) {
                Text(
                    badge,
                    color = Bad,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(Bad.copy(alpha = 0.15f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            SelectionContainer {
                Text(
                    value.ifEmpty { "—" },
                    fontFamily = if (monospaced) FontFamily.Monospace else null,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
    if (!last) HorizontalDivider()
}

/** MRZ dates are only range-checked (day 1–31), so a date like 31 February is shown as read. */
private fun localDate(date: MRZDate?): LocalDate? = try {
    date?.let { LocalDate.of(it.year, it.month, it.day) }
} catch (e: Exception) {
    null
}

private fun format(date: MRZDate?): String {
    if (date == null) return "—"
    return localDate(date)?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)) ?: date.isoString
}

private fun isExpired(date: MRZDate?): Boolean = localDate(date)?.isBefore(LocalDate.now()) ?: false
