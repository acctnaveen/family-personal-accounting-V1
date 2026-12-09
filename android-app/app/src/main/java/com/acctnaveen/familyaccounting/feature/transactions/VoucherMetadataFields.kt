package com.acctnaveen.familyaccounting.feature.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Minimal optional references shared by Quick Add, loan, SMS and contra entry.
 * Legacy metadata parameters remain in the API for compatibility with existing
 * callers, but are intentionally not exposed in the entry UI.
 */
@Composable
fun VoucherMetadataFields(
    bookName: String,
    onBookNameChange: (String) -> Unit,
    referenceNumber: String,
    onReferenceNumberChange: (String) -> Unit,
    referenceDate: String,
    onReferenceDateChange: (String) -> Unit,
    bankReference: String,
    onBankReferenceChange: (String) -> Unit,
    preparedBy: String,
    onPreparedByChange: (String) -> Unit,
    approvedBy: String,
    onApprovedByChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (expanded) "Hide optional references" else "Add optional references")
        }
        if (expanded) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Optional references", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = referenceNumber,
                        onValueChange = onReferenceNumberChange,
                        label = { Text("Document reference") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bankReference,
                        onValueChange = onBankReferenceChange,
                        label = { Text("Bank / UTR reference") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }
    }
}
