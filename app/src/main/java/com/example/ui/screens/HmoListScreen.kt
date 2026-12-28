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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.HmoEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HmoListScreen(
    hmos: List<HmoEntity>,
    onSaveHmo: (HmoEntity) -> Unit,
    onDeleteHmo: (HmoEntity) -> Unit,
    onBack: () -> Unit
) {
    var editing by remember { mutableStateOf<HmoEntity?>(null) }
    var adding by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("HMO Directory") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Rounded.Add, contentDescription = "Add HMO")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(hmos, key = { it.id }) { hmo ->
                Card(
                    onClick = { editing = hmo },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(hmo.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Payment cycle: ${hmo.defaultPaymentDays} days • Plans: ${hmo.plansCsv}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hmo.providerCode.isNotBlank() || hmo.contactEmail.isNotBlank()) {
                                Text(
                                    listOfNotNull(
                                        hmo.providerCode.takeIf { it.isNotBlank() }?.let { "Code: $it" },
                                        hmo.contactEmail.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteHmo(hmo) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete HMO")
                        }
                    }
                }
            }
        }
    }

    if (adding || editing != null) {
        var name by remember { mutableStateOf(editing?.name.orEmpty()) }
        var providerCode by remember { mutableStateOf(editing?.providerCode.orEmpty()) }
        var plans by remember { mutableStateOf(editing?.plansCsv ?: "Classic, Standard, Executive") }
        var payDays by remember { mutableStateOf((editing?.defaultPaymentDays ?: 30).toString()) }
        var email by remember { mutableStateOf(editing?.contactEmail.orEmpty()) }
        var phone by remember { mutableStateOf(editing?.contactPhone.orEmpty()) }

        AlertDialog(
            onDismissRequest = { adding = false; editing = null },
            title = { Text(if (editing == null) "Add HMO" else "Edit HMO") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("HMO Name") }, singleLine = true)
                    OutlinedTextField(value = providerCode, onValueChange = { providerCode = it }, label = { Text("Provider Code") }, singleLine = true)
                    OutlinedTextField(value = plans, onValueChange = { plans = it }, label = { Text("Plans (comma separated)") }, singleLine = true)
                    OutlinedTextField(
                        value = payDays,
                        onValueChange = { payDays = it },
                        label = { Text("Payment Cycle (Days)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Claims Email") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone / Desk") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveHmo(
                            (editing ?: HmoEntity(name = name)).copy(
                                name = name.trim(),
                                providerCode = providerCode.trim(),
                                plansCsv = plans.trim(),
                                defaultPaymentDays = payDays.toIntOrNull()?.coerceIn(1, 180) ?: 30,
                                contactEmail = email.trim(),
                                contactPhone = phone.trim()
                            )
                        )
                        adding = false
                        editing = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { adding = false; editing = null }) { Text("Cancel") } }
        )
    }
}
