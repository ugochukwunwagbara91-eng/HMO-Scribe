package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.HmoEntity
import com.example.data.local.TariffItemEntity
import com.example.engine.CurrencyFormatter
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TariffUploadScreen(
    tariffs: List<TariffItemEntity>,
    hmos: List<HmoEntity>,
    onImportCsv: (android.net.Uri, String, Boolean) -> Unit,
    onSaveItem: (TariffItemEntity) -> Unit,
    onDeleteItem: (TariffItemEntity) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues = PaddingValues()
) {
    val hmoNames = remember(hmos, tariffs) {
        (listOf("Default Sample") + hmos.map { it.name } + tariffs.map { it.hmoName }).distinct()
    }
    var selectedHmo by remember { mutableStateOf(hmoNames.firstOrNull() ?: "Default Sample") }
    var replaceExisting by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var hmoExpanded by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onImportCsv(uri, selectedHmo, replaceExisting)
        }
    }

    val filtered = remember(tariffs, selectedHmo, searchQuery, typeFilter) {
        tariffs.filter { item ->
            item.hmoName.equals(selectedHmo, ignoreCase = true) &&
                (typeFilter == "ALL" || item.itemType.equals(typeFilter, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    item.name.contains(searchQuery, true) ||
                    item.code.contains(searchQuery, true) ||
                    item.equivalentsCsv.contains(searchQuery, true))
        }
    }

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        topBar = {
            TopAppBar(
                title = { Text("HMO Tariff Lists") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Rounded.Add, contentDescription = "Add tariff item")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Import CSV / Excel Tariff Sheet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Columns: type (DRUG/LAB/CONSUMABLE/SERVICE), name, code, price, equivalents. Stored offline for auto-matching.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ExposedDropdownMenuBox(expanded = hmoExpanded, onExpandedChange = { hmoExpanded = it }) {
                            OutlinedTextField(
                                value = selectedHmo,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Target HMO") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = hmoExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = hmoExpanded, onDismissRequest = { hmoExpanded = false }) {
                                hmoNames.forEach { h ->
                                    DropdownMenuItem(text = { Text(h) }, onClick = { selectedHmo = h; hmoExpanded = false })
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Replace existing items for this HMO", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                        }
                        Button(
                            onClick = {
                                csvLauncher.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/vnd.ms-excel",
                                        "text/plain"
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tariff_upload_csv_btn")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Upload Tariff CSV")
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Search name, code, or brand equivalent") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("ALL", "DRUG", "LAB", "CONSUMABLE", "SERVICE")) { t ->
                        FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(t) })
                    }
                }
            }

            item {
                Text(
                    "${filtered.size} tariff item(s) under $selectedHmo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(filtered, key = { it.id }) { item ->
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            val sub = buildString {
                                append(item.itemType)
                                if (item.code.isNotBlank()) append(" • ${item.code}")
                                if (item.equivalentsCsv.isNotBlank()) append(" • Eq: ${item.equivalentsCsv}")
                            }
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                CurrencyFormatter.formatNaira(item.priceNaira),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = { onDeleteItem(item) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete tariff item", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var price by remember { mutableStateOf("") }
        var equiv by remember { mutableStateOf("") }
        var itemType by remember { mutableStateOf("DRUG") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Tariff Item ($selectedHmo)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("DRUG", "LAB", "CONSUMABLE", "SERVICE")) { t ->
                            FilterChip(selected = itemType == t, onClick = { itemType = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name") }, singleLine = true)
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, singleLine = true)
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it },
                        label = { Text("Price (₦)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(value = equiv, onValueChange = { equiv = it }, label = { Text("Brand Equivalents (comma separated)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveItem(
                            TariffItemEntity(
                                hmoName = selectedHmo,
                                itemType = itemType,
                                name = name.trim(),
                                code = code.trim(),
                                priceNaira = price.toDoubleOrNull() ?: 0.0,
                                equivalentsCsv = equiv.trim()
                            )
                        )
                        showAddDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
