package com.example.ui.screens

import android.Manifest
import android.os.Build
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.CorrectionEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    apiKeyMasked: String,
    apiTestStatus: String?,
    corrections: List<CorrectionEntity>,
    onSaveApiKey: (String) -> Unit,
    onTestApiKey: () -> Unit,
    onUpdateModel: (String) -> Unit,
    onToggleGrounding: (Boolean) -> Unit,
    onSaveHospitalProfile: (String, String, String) -> Unit,
    onSaveSignOffDefaults: (String, String) -> Unit,
    onSaveReminderSettings: (Boolean, Int, Int) -> Unit,
    onTestNotification: () -> Unit,
    onChangePin: (String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onDeleteCorrection: (CorrectionEntity) -> Unit,
    onBack: () -> Unit
) {
    var apiInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var modelInput by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }

    var hospName by remember(settings.hospitalName) { mutableStateOf(settings.hospitalName) }
    var provCode by remember(settings.providerCode) { mutableStateOf(settings.providerCode) }
    var hospAddr by remember(settings.hospitalAddress) { mutableStateOf(settings.hospitalAddress) }

    var signOffName by remember(settings.lastSignOffName) { mutableStateOf(settings.lastSignOffName) }
    var signOffDesig by remember(settings.lastSignOffDesignation) { mutableStateOf(settings.lastSignOffDesignation) }

    var remHour by remember(settings.reminderHour) { mutableIntStateOf(settings.reminderHour) }
    var remMin by remember(settings.reminderMinute) { mutableIntStateOf(settings.reminderMinute) }

    var newPin by remember { mutableStateOf("") }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onTestNotification()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Profile") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Gemini API Key (Encrypted on device)
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Gemini Vision API Key", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            if (settings.hasApiKey) "Stored securely with Android Keystore AES-256: $apiKeyMasked"
                            else "No key stored yet. Paste your own Gemini API key — never hardcoded, never backed up.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = apiInput,
                            onValueChange = { apiInput = it },
                            label = { Text("Paste Gemini API Key") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showApiKey = !showApiKey }) {
                                    Icon(if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show/hide key")
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onSaveApiKey(apiInput); apiInput = "" },
                                enabled = apiInput.isNotBlank(),
                                modifier = Modifier.weight(1f).testTag("settings_save_api_btn")
                            ) { Text("Save Encrypted") }
                            OutlinedButton(
                                onClick = onTestApiKey,
                                enabled = settings.hasApiKey,
                                modifier = Modifier.weight(1f).testTag("settings_test_api_btn")
                            ) { Text("Test Key") }
                        }
                        if (settings.hasApiKey) {
                            OutlinedButton(
                                onClick = { onSaveApiKey("") },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Clear Saved Key") }
                        }
                        apiTestStatus?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        }
                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = { modelInput = it; onUpdateModel(it) },
                            label = { Text("Gemini Model ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Privacy & Public Search Grounding
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Public Guideline Grounding", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Checks ICD-10 & drug equivalents online. Patient name, ID, and phone are NEVER sent.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(checked = settings.enableOnlineGrounding, onCheckedChange = onToggleGrounding)
                        }
                    }
                }
            }

            // Hospital Profile
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.LocalHospital, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Hospital Profile", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedTextField(value = hospName, onValueChange = { hospName = it }, label = { Text("Hospital Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = provCode, onValueChange = { provCode = it }, label = { Text("Provider Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = hospAddr, onValueChange = { hospAddr = it }, label = { Text("Hospital Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { onSaveHospitalProfile(hospName, provCode, hospAddr) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Save Hospital Profile")
                        }
                        OutlinedTextField(value = signOffName, onValueChange = { signOffName = it }, label = { Text("Last Sign-Off Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = signOffDesig, onValueChange = { signOffDesig = it }, label = { Text("Last Sign-Off Designation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = { onSaveSignOffDefaults(signOffName, signOffDesig) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Save Default Footer")
                        }
                    }
                }
            }

            // Reminders
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Claims Reminders", style = MaterialTheme.typography.titleMedium)
                            }
                            Switch(
                                checked = settings.remindersEnabled,
                                onCheckedChange = { onSaveReminderSettings(it, remHour, remMin) }
                            )
                        }
                        Text(
                            "25th Prepare • 28th Submit (counts missing PA/amount) • 1st Check • Expected Payment Date • Weekly Unpaid Follow-up",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = remHour.toString(),
                                onValueChange = { remHour = it.toIntOrNull()?.coerceIn(0, 23) ?: remHour },
                                label = { Text("Hour (0-23)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = remMin.toString(),
                                onValueChange = { remMin = it.toIntOrNull()?.coerceIn(0, 59) ?: remMin },
                                label = { Text("Minute (0-59)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onSaveReminderSettings(settings.remindersEnabled, remHour, remMin) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Set Time") }
                            OutlinedButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onTestNotification()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Test Alert") }
                        }
                    }
                }
            }

            // Security & Theme
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Security & Appearance", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newPin,
                                onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) newPin = it },
                                label = { Text("New 4-digit PIN") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onChangePin(newPin); newPin = "" },
                                enabled = newPin.length == 4
                            ) { Text("Update") }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Dark Theme", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = settings.darkMode, onCheckedChange = onToggleDarkMode)
                        }
                    }
                }
            }

            // Learned handwriting corrections
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Learned Handwriting Corrections (${corrections.size})", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (corrections.isEmpty()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No learned corrections yet. Editing a field on Confirm Reading and tapping 'Confirm & Learn' saves it per writing profile.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            } else {
                items(corrections, key = { it.id }) { c ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("[${c.profileName}] \"${c.originalWord}\" → \"${c.correctedWord}\"", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text("Field: ${c.fieldType} • Used ${c.usageCount}x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteCorrection(c) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete correction", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
