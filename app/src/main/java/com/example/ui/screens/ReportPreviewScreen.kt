package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.EncounterEntity
import com.example.data.local.TariffItemEntity
import com.example.data.model.EncounterJsonCodec
import com.example.data.model.ExtractedField
import com.example.data.model.ReportFieldKeys
import com.example.data.model.ReportLineItem
import com.example.engine.CurrencyFormatter
import com.example.engine.PdfAndCsvEngine
import com.example.ui.theme.MonoFontFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportPreviewScreen(
    encounter: EncounterEntity?,
    settings: AppSettings,
    availableTariffs: List<TariffItemEntity>,
    onSaveAndSync: (EncounterEntity, List<ReportLineItem>, String, String, String, String?, Boolean) -> Unit,
    onExportPdf: (EncounterEntity, List<ExtractedField>, List<ReportLineItem>, String, String, (File) -> Unit) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    if (encounter == null) {
        Scaffold(topBar = { TopAppBar(title = { Text("Report Preview") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }) }) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) { Text("Report not found.") }
        }
        return
    }

    val fields = remember(encounter.id, encounter.fieldsJson) { EncounterJsonCodec.decodeFields(encounter.fieldsJson) }
    val lineItems = remember(encounter.id) { mutableStateListOf<ReportLineItem>() }
    LaunchedEffect(encounter.id, encounter.reportItemsJson) {
        if (lineItems.isEmpty()) lineItems.addAll(EncounterJsonCodec.decodeItems(encounter.reportItemsJson))
    }

    var signOffName by remember(encounter.id) { mutableStateOf(encounter.signOffName.ifBlank { settings.lastSignOffName }) }
    var signOffDesignation by remember(encounter.id) { mutableStateOf(encounter.signOffDesignation.ifBlank { settings.lastSignOffDesignation }) }
    var paCode by remember(encounter.id) { mutableStateOf(encounter.paCode) }

    var showAddDialog by remember { mutableStateOf(false) }
    var tariffSearchQuery by remember { mutableStateOf("") }
    var manualItemName by remember { mutableStateOf("") }
    var manualItemPrice by remember { mutableStateOf("") }
    var manualItemType by remember { mutableStateOf("DRUG") }

    val totalAmount = lineItems.sumOf { it.totalNaira }
    val hmoName = fields.find { it.key == ReportFieldKeys.HMO_NAME }?.value ?: encounter.hmoName
    val hospitalName = fields.find { it.key == ReportFieldKeys.HOSPITAL_NAME }?.value?.ifBlank { settings.hospitalName } ?: settings.hospitalName
    val providerCode = fields.find { it.key == ReportFieldKeys.PROVIDER_CODE }?.value?.ifBlank { settings.providerCode } ?: settings.providerCode

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("A4 Report Preview") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("report_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val txt = PdfAndCsvEngine.buildReportPlainText(fields, lineItems.toList(), totalAmount, signOffName, signOffDesignation)
                            PdfAndCsvEngine.copyToClipboard(context, "HMO Report", txt)
                            onNotify("Report copied to clipboard.")
                        },
                        modifier = Modifier.testTag("report_copy_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy report text")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Professional A4 Letterhead Preview Card
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            hospitalName.ifBlank { "HOSPITAL HMO AUTHORIZATION UNIT" }.uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (providerCode.isNotBlank() || settings.hospitalAddress.isNotBlank()) {
                            Text(
                                listOfNotNull(
                                    providerCode.takeIf { it.isNotBlank() }?.let { "Provider Code: $it" },
                                    settings.hospitalAddress.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.primary, thickness = 2.dp)
                        Text(
                            "HMO MEDICAL AUTHORIZATION REPORT",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        fields.forEach { field ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(field.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    field.value.ifBlank { "Not documented" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }

            // Itemised Tariff Breakdown
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Itemised Tariff ($hmoName)", style = MaterialTheme.typography.titleMedium)
                        Text("Matches uploaded tariff & equivalents", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("report_add_item_btn")) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Item")
                    }
                }
            }

            if (lineItems.isEmpty()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No tariff items yet. Tap 'Add Item' to search your uploaded HMO tariff or enter a custom item.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(lineItems.size) { idx ->
                    val item = lineItems[idx]
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                val meta = buildString {
                                    append(item.itemType)
                                    if (item.code.isNotBlank()) append(" • ${item.code}")
                                    if (item.matchedFromEquivalent.isNotBlank()) append(" • via ${item.matchedFromEquivalent}")
                                    if (!item.tariffMatched) append(" • manual/unmatched")
                                }
                                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                CurrencyFormatter.formatNaira(item.totalNaira),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { lineItems.removeAt(idx) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove item", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Total Claim Banner
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TOTAL CLAIM AMOUNT", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            CurrencyFormatter.formatNaira(totalAmount),
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // PA Code & STRICT Report Ending (ONLY Name and Designation — no doctor, no signature/stamp line)
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Authorization & Report Ending", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = paCode,
                            onValueChange = { paCode = it },
                            label = { Text("Authorization / PA Code (for Claims Ledger)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("report_pa_input")
                        )
                        OutlinedTextField(
                            value = signOffName,
                            onValueChange = { signOffName = it },
                            label = { Text("Name:") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("report_signoff_name")
                        )
                        OutlinedTextField(
                            value = signOffDesignation,
                            onValueChange = { signOffDesignation = it },
                            label = { Text("Designation:") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("report_signoff_designation")
                        )
                        Text(
                            "Report footer ends strictly with Name and Designation only.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Export & Share Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onSaveAndSync(encounter, lineItems.toList(), signOffName, signOffDesignation, paCode, null, true)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("report_save_claim_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Report & Log Claim")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                onExportPdf(encounter, fields, lineItems.toList(), signOffName, signOffDesignation) { pdf ->
                                    PdfAndCsvEngine.shareFile(context, pdf, "application/pdf", "HMO Report - ${encounter.enrolleeName}")
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("report_pdf_btn")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                onExportPdf(encounter, fields, lineItems.toList(), signOffName, signOffDesignation) { pdf ->
                                    PdfAndCsvEngine.shareFile(
                                        context,
                                        pdf,
                                        "application/pdf",
                                        "HMO Report - ${encounter.enrolleeName}",
                                        preferWhatsApp = true
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("report_whatsapp_btn")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp")
                        }
                        OutlinedButton(
                            onClick = {
                                val txt = PdfAndCsvEngine.buildReportPlainText(fields, lineItems.toList(), totalAmount, signOffName, signOffDesignation)
                                PdfAndCsvEngine.shareText(context, "HMO Report - ${encounter.enrolleeName}", txt)
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("report_email_btn")
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Email")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val matches = availableTariffs.filter {
            tariffSearchQuery.isBlank() ||
                it.name.contains(tariffSearchQuery, true) ||
                it.equivalentsCsv.contains(tariffSearchQuery, true) ||
                it.code.contains(tariffSearchQuery, true)
        }.take(20)

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Tariff / Line Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tariffSearchQuery,
                        onValueChange = { tariffSearchQuery = it },
                        label = { Text("Search tariff or equivalent") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (matches.isNotEmpty()) {
                        LazyColumn(modifier = Modifier.height(150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(matches) { t ->
                                Surface(
                                    onClick = {
                                        lineItems.add(
                                            ReportLineItem(
                                                itemType = t.itemType,
                                                name = t.name,
                                                code = t.code,
                                                qty = 1,
                                                unitPriceNaira = t.priceNaira,
                                                tariffMatched = true
                                            )
                                        )
                                        showAddDialog = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(t.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text("${t.itemType} ${t.code}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(CurrencyFormatter.formatNaira(t.priceNaira), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Or add custom item:", style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(value = manualItemName, onValueChange = { manualItemName = it }, label = { Text("Item name") }, singleLine = true)
                    OutlinedTextField(
                        value = manualItemPrice,
                        onValueChange = { manualItemPrice = it },
                        label = { Text("Price (₦)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (manualItemName.isNotBlank()) {
                            lineItems.add(
                                ReportLineItem(
                                    itemType = manualItemType,
                                    name = manualItemName.trim(),
                                    qty = 1,
                                    unitPriceNaira = manualItemPrice.toDoubleOrNull() ?: 0.0,
                                    tariffMatched = false
                                )
                            )
                            manualItemName = ""
                            manualItemPrice = ""
                            showAddDialog = false
                        }
                    }
                ) { Text("Add Custom") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Close") } }
        )
    }
}
