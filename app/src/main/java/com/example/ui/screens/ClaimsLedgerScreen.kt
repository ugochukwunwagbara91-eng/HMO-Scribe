package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.ClaimEntity
import com.example.data.local.HmoEntity
import com.example.data.repository.ClaimsSummary
import com.example.engine.CurrencyFormatter
import com.example.engine.PdfAndCsvEngine
import com.example.ui.components.ClaimStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MetricCard
import com.example.ui.theme.ConfidenceHighDot
import com.example.ui.theme.ConfidenceLowDot
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CLAIM_STATUSES = listOf("Draft", "Submitted", "Queried", "Approved", "Part-Paid", "Paid", "Overdue")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClaimsLedgerScreen(
    claims: List<ClaimEntity>,
    summary: ClaimsSummary,
    hmos: List<HmoEntity>,
    settings: AppSettings,
    onSaveClaim: (ClaimEntity) -> Unit,
    onRecordPayment: (ClaimEntity, Double, String) -> Unit,
    onDeleteClaim: (ClaimEntity) -> Unit,
    onNotify: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    var selectedMonth by remember { mutableStateOf("All") }
    var selectedHmo by remember { mutableStateOf("All") }

    var editingClaim by remember { mutableStateOf<ClaimEntity?>(null) }
    var showAddModal by remember { mutableStateOf(false) }
    var payingClaim by remember { mutableStateOf<ClaimEntity?>(null) }

    val availableMonths = remember(claims) { listOf("All") + claims.map { it.monthKey }.distinct().sortedDescending() }
    val filteredClaims = remember(claims, selectedMonth, selectedHmo) {
        claims.filter { c ->
            (selectedMonth == "All" || c.monthKey == selectedMonth) &&
                (selectedHmo == "All" || c.hmoName.equals(selectedHmo, ignoreCase = true))
        }
    }

    val filteredClaimed = filteredClaims.sumOf { it.amountClaimed }
    val filteredPaid = filteredClaims.sumOf { it.amountPaid }
    val filteredBalance = filteredClaims.sumOf { (it.amountClaimed - it.amountPaid).coerceAtLeast(0.0) }

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddModal = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("claims_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add manual claim")
            }
        }
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Claims Ledger", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Oldest unpaid listed first",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (filteredClaims.isEmpty()) {
                                    onNotify("No claims to export.")
                                    return@OutlinedButton
                                }
                                val label = if (selectedMonth == "All") "All_Months" else selectedMonth
                                val pdf = PdfAndCsvEngine.generateClaimsRegisterPdf(context, settings.hospitalName, label, filteredClaims)
                                PdfAndCsvEngine.shareFile(context, pdf, "application/pdf", "Claims Register $label")
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(48.dp).testTag("claims_export_pdf_btn")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export PDF", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                if (filteredClaims.isEmpty()) {
                                    onNotify("No claims to export.")
                                    return@OutlinedButton
                                }
                                val label = if (selectedMonth == "All") "All_Months" else selectedMonth
                                val csv = PdfAndCsvEngine.generateClaimsRegisterCsv(context, label, filteredClaims)
                                PdfAndCsvEngine.shareFile(context, csv, "text/csv", "Claims Register $label (Excel)")
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(48.dp).testTag("claims_export_csv_btn")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = "Export Excel CSV", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Excel")
                        }
                    }
                }
            }

            // Metrics row
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard("Claimed", CurrencyFormatter.formatNaira(filteredClaimed), modifier = Modifier.weight(1f))
                    MetricCard("Paid", CurrencyFormatter.formatNaira(filteredPaid), accent = ConfidenceHighDot, modifier = Modifier.weight(1f))
                    MetricCard("Balance", CurrencyFormatter.formatNaira(filteredBalance), accent = ConfidenceLowDot, modifier = Modifier.weight(1f))
                }
            }

            // Month filters
            if (availableMonths.size > 1) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableMonths) { m ->
                            FilterChip(selected = selectedMonth == m, onClick = { selectedMonth = m }, label = { Text(m) })
                        }
                    }
                }
            }

            // HMO filter chips
            if (summary.byHmo.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(selected = selectedHmo == "All", onClick = { selectedHmo = "All" }, label = { Text("All HMOs") }) }
                        items(summary.byHmo) { h ->
                            FilterChip(selected = selectedHmo == h.hmoName, onClick = { selectedHmo = h.hmoName }, label = { Text(h.hmoName) })
                        }
                    }
                }
            }

            if (filteredClaims.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = "No Claims Yet",
                            message = "Save a medical report to auto-log a claim, or tap + to enter a monthly HMO claim manually."
                        )
                    }
                }
            } else {
                items(filteredClaims, key = { it.id }) { claim ->
                    val balance = (claim.amountClaimed - claim.amountPaid).coerceAtLeast(0.0)
                    Card(
                        onClick = { editingClaim = claim },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${claim.hmoName} • ${claim.monthKey}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                ClaimStatusPill(claim.status)
                            }
                            Text(
                                claim.enrolleeName.ifBlank { "Enrollee" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "ID: ${claim.enrolleeId.ifBlank { "—" }} • PA: ${claim.paCode.ifBlank { "MISSING" }} • Due: ${claim.expectedPaymentDate.ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "Claimed: ${CurrencyFormatter.formatNaira(claim.amountClaimed)}  •  Paid: ${CurrencyFormatter.formatNaira(claim.amountPaid)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                                    )
                                    if (balance > 0.0) {
                                        Text(
                                            "Balance: ${CurrencyFormatter.formatNaira(balance)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Row {
                                    if (claim.status != "Paid") {
                                        IconButton(onClick = { payingClaim = claim }) {
                                            Icon(Icons.Rounded.Payments, contentDescription = "Record payment", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteClaim(claim) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete claim", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddModal || editingClaim != null) {
        ClaimEditorDialog(
            initial = editingClaim,
            hmos = hmos,
            onDismiss = { showAddModal = false; editingClaim = null },
            onSave = {
                onSaveClaim(it)
                showAddModal = false
                editingClaim = null
            }
        )
    }

    payingClaim?.let { claim ->
        var paidStr by remember(claim.id) { mutableStateOf(if (claim.amountPaid > 0) claim.amountPaid.toString() else claim.amountClaimed.toString()) }
        var datePaid by remember(claim.id) { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
        val entered = paidStr.toDoubleOrNull() ?: 0.0
        val autoBalance = (claim.amountClaimed - entered).coerceAtLeast(0.0)
        AlertDialog(
            onDismissRequest = { payingClaim = null },
            title = { Text("Record Payment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${claim.hmoName} • ${claim.enrolleeName}", style = MaterialTheme.typography.bodySmall)
                    Text("Claimed: ${CurrencyFormatter.formatNaira(claim.amountClaimed)}", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = paidStr,
                        onValueChange = { paidStr = it },
                        label = { Text("Amount Paid (₦)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = datePaid,
                        onValueChange = { datePaid = it },
                        label = { Text("Date Paid (YYYY-MM-DD)") },
                        singleLine = true
                    )
                    Text(
                        if (autoBalance > 0) "Part-Paid — Auto Balance: ${CurrencyFormatter.formatNaira(autoBalance)}"
                        else "Fully Paid — Balance: ₦0",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (autoBalance > 0) MaterialTheme.colorScheme.tertiary else ConfidenceHighDot,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onRecordPayment(claim, entered, datePaid); payingClaim = null }) {
                    Text(if (autoBalance > 0) "Save Part-Paid" else "Mark Paid")
                }
            },
            dismissButton = { TextButton(onClick = { payingClaim = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClaimEditorDialog(
    initial: ClaimEntity?,
    hmos: List<HmoEntity>,
    onDismiss: () -> Unit,
    onSave: (ClaimEntity) -> Unit
) {
    val defaultMonth = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    var monthKey by remember { mutableStateOf(initial?.monthKey ?: defaultMonth) }
    var hmoName by remember { mutableStateOf(initial?.hmoName ?: hmos.firstOrNull()?.name.orEmpty()) }
    var enrolleeName by remember { mutableStateOf(initial?.enrolleeName.orEmpty()) }
    var enrolleeId by remember { mutableStateOf(initial?.enrolleeId.orEmpty()) }
    var visitDate by remember { mutableStateOf(initial?.visitDate ?: todayIso) }
    var diagnosis by remember { mutableStateOf(initial?.diagnosis.orEmpty()) }
    var paCode by remember { mutableStateOf(initial?.paCode.orEmpty()) }
    var amountStr by remember { mutableStateOf(if ((initial?.amountClaimed ?: 0.0) > 0) initial?.amountClaimed.toString() else "") }
    var expectedDate by remember { mutableStateOf(initial?.expectedPaymentDate.orEmpty()) }
    var status by remember { mutableStateOf(initial?.status ?: "Draft") }
    var statusExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Monthly Claim" else "Edit Claim") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = monthKey, onValueChange = { monthKey = it }, label = { Text("Month (YYYY-MM)") }, singleLine = true)
                OutlinedTextField(value = hmoName, onValueChange = { hmoName = it }, label = { Text("HMO Name") }, singleLine = true)
                OutlinedTextField(value = enrolleeName, onValueChange = { enrolleeName = it }, label = { Text("Enrollee / Batch Name") }, singleLine = true)
                OutlinedTextField(value = enrolleeId, onValueChange = { enrolleeId = it }, label = { Text("Enrollee ID") }, singleLine = true)
                OutlinedTextField(value = visitDate, onValueChange = { visitDate = it }, label = { Text("Visit Date (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(value = diagnosis, onValueChange = { diagnosis = it }, label = { Text("Diagnosis (ICD-10)") }, singleLine = true)
                OutlinedTextField(value = paCode, onValueChange = { paCode = it }, label = { Text("PA / Auth Code") }, singleLine = true)
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Claim Amount (₦)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(value = expectedDate, onValueChange = { expectedDate = it }, label = { Text("Expected Payment (YYYY-MM-DD)") }, singleLine = true)
                ExposedDropdownMenuBox(expanded = statusExpanded, onExpandedChange = { statusExpanded = it }) {
                    OutlinedTextField(
                        value = status,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Status") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = statusExpanded, onDismissRequest = { statusExpanded = false }) {
                        CLAIM_STATUSES.forEach { st ->
                            DropdownMenuItem(text = { Text(st) }, onClick = { status = st; statusExpanded = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    val paid = initial?.amountPaid ?: 0.0
                    onSave(
                        (initial ?: ClaimEntity(monthKey = monthKey, hmoName = hmoName, enrolleeName = enrolleeName)).copy(
                            monthKey = monthKey.trim().ifBlank { defaultMonth },
                            hmoName = hmoName.trim().ifBlank { "Unspecified HMO" },
                            enrolleeName = enrolleeName.trim().ifBlank { "Monthly Batch" },
                            enrolleeId = enrolleeId.trim(),
                            visitDate = visitDate.trim(),
                            diagnosis = diagnosis.trim(),
                            paCode = paCode.trim(),
                            amountClaimed = amt,
                            expectedPaymentDate = expectedDate.trim(),
                            amountPaid = if (status == "Paid" && paid < amt) amt else paid,
                            status = status
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
