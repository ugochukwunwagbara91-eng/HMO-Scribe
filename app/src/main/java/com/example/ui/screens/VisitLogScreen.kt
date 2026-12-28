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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.EncounterEntity
import com.example.engine.CurrencyFormatter
import com.example.ui.components.ClaimStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.MonoFontFamily

@Composable
fun VisitLogScreen(
    encounters: List<EncounterEntity>,
    onOpenEncounter: (EncounterEntity) -> Unit,
    onDeleteEncounter: (EncounterEntity) -> Unit,
    onNewScan: () -> Unit,
    contentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Text("Visit Log", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Auto-logged encounter dates & times (${encounters.size} total)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (encounters.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "No Visits Logged",
                        message = "Every scanned or manually entered encounter is automatically date/time stamped here.",
                        action = {
                            Button(onClick = onNewScan, modifier = Modifier.testTag("visits_scan_btn")) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Text("  Scan First Note")
                            }
                        }
                    )
                }
            }
        } else {
            items(encounters, key = { it.id }) { enc ->
                Card(
                    onClick = { onOpenEncounter(enc) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    enc.enrolleeName.ifBlank { "Pending Enrollee" },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                ClaimStatusPill(enc.status)
                            }
                            Text(
                                "${enc.hmoName.ifBlank { "HMO Pending" }} • ID: ${enc.enrolleeId.ifBlank { "—" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${enc.visitDateText} at ${enc.visitTimeText} • ${enc.diagnosisSummary.ifBlank { "No diagnosis yet" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (enc.totalClaimNaira > 0) {
                                Text(
                                    CurrencyFormatter.formatNaira(enc.totalClaimNaira),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteEncounter(enc) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete visit", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
