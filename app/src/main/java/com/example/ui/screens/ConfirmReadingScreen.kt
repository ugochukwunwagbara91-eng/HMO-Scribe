package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.EncounterEntity
import com.example.data.model.ConfidenceLevel
import com.example.data.model.EncounterJsonCodec
import com.example.data.model.ExtractedField
import com.example.ui.components.ConfidenceBadge
import com.example.ui.theme.ConfidenceLowBg
import com.example.ui.theme.ConfidenceLowDot
import com.example.ui.theme.ConfidenceLowFg
import com.example.ui.theme.ConfidenceMediumBg
import com.example.ui.theme.ConfidenceMediumFg
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConfirmReadingScreen(
    encounter: EncounterEntity?,
    onSaveFields: (EncounterEntity, List<ExtractedField>, ExtractedField?) -> Unit,
    onGenerateReport: (Long) -> Unit,
    onBack: () -> Unit
) {
    if (encounter == null) {
        Scaffold(topBar = { TopAppBar(title = { Text("Confirm Reading") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }) }) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) {
                Text("Encounter not found.")
            }
        }
        return
    }

    val fieldsState = remember(encounter.id) { mutableStateListOf<ExtractedField>() }
    LaunchedEffect(encounter.id, encounter.fieldsJson) {
        if (fieldsState.isEmpty()) {
            fieldsState.addAll(EncounterJsonCodec.decodeFields(encounter.fieldsJson))
        }
    }

    val imagePaths = remember(encounter.imagePathsJson) { EncounterJsonCodec.decodeStrings(encounter.imagePathsJson) }
    val warnings = remember(encounter.validationNotesJson) { EncounterJsonCodec.decodeStrings(encounter.validationNotesJson) }
    var activePhotoIdx by remember { mutableIntStateOf(0) }
    var showRawPasses by remember { mutableStateOf(false) }

    val unconfirmedRedCount = fieldsState.count { it.confidence == ConfidenceLevel.LOW && !it.confirmed }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Confirm Reading", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Profile: ${encounter.handwritingProfile} • ${encounter.visitDateText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("confirm_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (unconfirmedRedCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = ConfidenceLowFg, modifier = Modifier.size(16.dp))
                            Text(
                                "Confirm $unconfirmedRedCount red/uncertain field(s) before generating report.",
                                style = MaterialTheme.typography.labelSmall,
                                color = ConfidenceLowFg,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onSaveFields(encounter, fieldsState.toList(), null)
                            onGenerateReport(encounter.id)
                        },
                        enabled = unconfirmedRedCount == 0,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_generate_report_btn")
                    ) {
                        Text(if (unconfirmedRedCount == 0) "Generate Report Preview" else "Locked — Confirm Red Fields")
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Zoomable original document photo viewer
            if (imagePaths.isNotEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("Original Capture (Pinch to Zoom)", style = MaterialTheme.typography.labelMedium)
                                }
                                if (zoomScale > 1.05f) {
                                    TextButton(onClick = { zoomScale = 1f; panOffset = Offset.Zero }) {
                                        Text("Reset")
                                    }
                                }
                            }
                            val currentPath = imagePaths.getOrNull(activePhotoIdx).orEmpty()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0E1D1A))
                                    .pointerInput(activePhotoIdx) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                            zoomScale = newScale
                                            panOffset = if (newScale > 1f) panOffset + pan else Offset.Zero
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (currentPath.endsWith(".pdf", true)) {
                                    Text("PDF page attached (${File(currentPath).name})", color = Color.White, style = MaterialTheme.typography.bodySmall)
                                } else {
                                    AsyncImage(
                                        model = File(currentPath),
                                        contentDescription = "Captured clinical document",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(
                                                scaleX = zoomScale,
                                                scaleY = zoomScale,
                                                translationX = panOffset.x,
                                                translationY = panOffset.y
                                            )
                                    )
                                }
                            }
                            if (imagePaths.size > 1) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    imagePaths.forEachIndexed { idx, _ ->
                                        FilterChip(
                                            selected = idx == activePhotoIdx,
                                            onClick = { activePhotoIdx = idx; zoomScale = 1f; panOffset = Offset.Zero },
                                            label = { Text("Page ${idx + 1}") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pass 4 Clinical Logic Warnings
            if (warnings.isNotEmpty()) {
                item {
                    Surface(color = ConfidenceMediumBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = ConfidenceMediumFg, modifier = Modifier.size(18.dp))
                                Text("Pass 4 Clinical Logic Checks", style = MaterialTheme.typography.titleSmall, color = ConfidenceMediumFg)
                            }
                            warnings.forEach { w ->
                                Text("• $w", style = MaterialTheme.typography.bodySmall, color = ConfidenceMediumFg)
                            }
                        }
                    }
                }
            }

            // Grounding note (PII-scrubbed public guidelines)
            if (encounter.groundingNote.isNotBlank()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(encounter.groundingNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }

            // Collapsible Pass 1 & Pass 2 raw text
            item {
                Card(
                    onClick = { showRawPasses = !showRawPasses },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Pass 1 Verbatim & Pass 2 Expanded Text", style = MaterialTheme.typography.titleSmall)
                            Icon(if (showRawPasses) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                        }
                        AnimatedVisibility(visible = showRawPasses) {
                            Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Pass 1 (As Written):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(encounter.rawTranscription.ifBlank { "No raw transcript." }, style = MaterialTheme.typography.bodySmall)
                                Text("Pass 2 (Abbreviations Expanded):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(encounter.expandedText.ifBlank { "No expanded text." }, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // Ordered extracted fields with confidence gating & learned corrections
            itemsIndexed(fieldsState, key = { _, f -> f.key }) { idx, field ->
                val isRedPending = field.confidence == ConfidenceLevel.LOW && !field.confirmed
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRedPending) ConfidenceLowBg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isRedPending) Modifier.border(1.5.dp, ConfidenceLowDot, RoundedCornerShape(14.dp)) else Modifier)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}. ${field.label}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            ConfidenceBadge(field.confidence, confirmed = field.confirmed)
                        }

                        OutlinedTextField(
                            value = field.value,
                            onValueChange = { newVal ->
                                fieldsState[idx] = field.copy(value = newVal)
                            },
                            minLines = if (field.key in listOf("presenting_complaint", "drugs", "treatment_plan", "investigations", "examination_vitals")) 2 else 1,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth().testTag("field_input_${field.key}")
                        )

                        if (field.note.isNotBlank()) {
                            Text(field.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // Top 3 candidate readings for quick tap
                        if (field.candidates.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Top readings:", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterVertically))
                                field.candidates.take(3).forEach { cand ->
                                    SuggestionChip(
                                        onClick = {
                                            val updated = field.copy(value = cand, confirmed = true)
                                            fieldsState[idx] = updated
                                            onSaveFields(encounter, fieldsState.toList(), updated)
                                        },
                                        label = { Text(cand, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        // Confirm / Learn button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val modified = field.originalAiValue.isNotBlank() && !field.originalAiValue.equals(field.value, ignoreCase = true)
                            if (modified) {
                                TextButton(
                                    onClick = {
                                        val updated = field.copy(confirmed = true)
                                        fieldsState[idx] = updated
                                        onSaveFields(encounter, fieldsState.toList(), updated)
                                    },
                                    modifier = Modifier.testTag("learn_field_${field.key}")
                                ) {
                                    Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Confirm & Learn")
                                }
                            } else if (!field.confirmed) {
                                TextButton(
                                    onClick = {
                                        val updated = field.copy(confirmed = true)
                                        fieldsState[idx] = updated
                                        onSaveFields(encounter, fieldsState.toList(), null)
                                    },
                                    modifier = Modifier.testTag("confirm_field_${field.key}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Confirm Reading")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
