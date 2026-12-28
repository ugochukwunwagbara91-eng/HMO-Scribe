package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ClaimEntity
import com.example.data.local.EncounterEntity
import com.example.data.local.TariffItemEntity
import com.example.engine.CurrencyFormatter
import com.example.ui.components.ClaimStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    query: String,
    encounters: List<EncounterEntity>,
    claims: List<ClaimEntity>,
    tariffs: List<TariffItemEntity>,
    onQueryChange: (String) -> Unit,
    onOpenEncounter: (EncounterEntity) -> Unit,
    onOpenClaims: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search Records") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text("Patient, enrollee ID, PA code, HMO, or drug") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("global_search_input")
            )

            if (query.isBlank()) {
                EmptyStatePanel(
                    icon = Icons.Rounded.Search,
                    title = "Instant Offline Search",
                    message = "Search across saved encounters, enrollee IDs, PA authorization codes, claims, and HMO tariff equivalents."
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (encounters.isNotEmpty()) {
                        item { SectionHeader("Visits (${encounters.size})") }
                        items(encounters, key = { "e_${it.id}" }) { enc ->
                            Card(
                                onClick = { onOpenEncounter(enc) },
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(enc.enrolleeName.ifBlank { "Enrollee" }, style = MaterialTheme.typography.titleSmall)
                                        Text("${enc.hmoName} • ID: ${enc.enrolleeId} • ${enc.visitDateText}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    ClaimStatusPill(enc.status)
                                }
                            }
                        }
                    }

                    if (claims.isNotEmpty()) {
                        item { SectionHeader("Claims (${claims.size})") }
                        items(claims, key = { "c_${it.id}" }) { c ->
                            Card(
                                onClick = onOpenClaims,
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${c.enrolleeName} (${c.hmoName})", style = MaterialTheme.typography.titleSmall)
                                        Text("PA: ${c.paCode.ifBlank { "MISSING" }} • ${CurrencyFormatter.formatNaira(c.amountClaimed)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    ClaimStatusPill(c.status)
                                }
                            }
                        }
                    }

                    if (tariffs.isNotEmpty()) {
                        item { SectionHeader("Tariffs & Equivalents (${tariffs.size})") }
                        items(tariffs.take(25), key = { "t_${it.id}" }) { t ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(t.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text("${t.hmoName} • ${t.itemType} • Eq: ${t.equivalentsCsv}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(CurrencyFormatter.formatNaira(t.priceNaira), style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    if (encounters.isEmpty() && claims.isEmpty() && tariffs.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Search,
                                title = "No Matches Found",
                                message = "Try another enrollee name, ID number, PA code, drug name, or brand equivalent."
                            )
                        }
                    }
                }
            }
        }
    }
}
