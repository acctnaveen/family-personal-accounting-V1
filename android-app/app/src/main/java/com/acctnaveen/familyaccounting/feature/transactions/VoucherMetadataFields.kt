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
import java.time.LocalDate

/**
 * Optional header metadata shared by Quick Add, personal-loan and other voucher
 * entry workflows. Core transaction fields stay visible; secondary references
 * are kept behind one disclosure to avoid overwhelming mobile users.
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
    val referenceDateValid = referenceDate.isBlank() ||
        runCatching { LocalDate.parse(referenceDate.trim()) }.isSuccess

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (expanded) "Hide additional voucher details" else "Add additional voucher details")
        }
        if (expanded) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Voucher references and audit details", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = bookName,
                        onValueChange = onBookNameChange,
                        label = { Text("Book / Family Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = referenceNumber,
                        onValueChange = onReferenceNumberChange,
                        label = { Text("Document / Invoice / Cheque Reference") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = referenceDate,
                        onValueChange = onReferenceDateChange,
                        label = { Text("Reference Date (YYYY-MM-DD)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = !referenceDateValid,
                        supportingText = if (!referenceDateValid) {
                            { Text("Use YYYY-MM-DD, or leave this field blank.") }
                        } else null
                    )
                    OutlinedTextField(
                        value = bankReference,
                        onValueChange = onBankReferenceChange,
                        label = { Text("Bank / UTR Reference") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = preparedBy,
                        onValueChange = onPreparedByChange,
                        label = { Text("Prepared By") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = approvedBy,
                        onValueChange = onApprovedByChange,
                        label = { Text("Approved By") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }
    }
}
