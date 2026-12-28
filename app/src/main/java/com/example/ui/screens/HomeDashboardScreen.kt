package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.EncounterEntity
import com.example.data.repository.ClaimsSummary
import com.example.engine.CurrencyFormatter
import com.example.ui.components.ClaimStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ConfidenceHighDot
import com.example.ui.theme.ConfidenceLowBg
import com.example.ui.theme.ConfidenceLowDot
import com.example.ui.theme.ConfidenceLowFg
import com.example.ui.theme.ConfidenceMediumBg
import com.example.ui.theme.ConfidenceMediumDot
import com.example.ui.theme.ConfidenceMediumFg
import com.example.ui.theme.MonoFontFamily

@Composable
fun HomeDashboardScreen(
    settings: AppSettings,
    summary: ClaimsSummary,
    recentEncounters: List<EncounterEntity>,
    onNewScan: () -> Unit,
    onManualEncounter: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTariffs: () -> Unit,
    onOpenHmos: () -> Unit,
    onOpenClaims: () -> Unit,
    onOpenVisits: () -> Unit,
    onOpenEncounter: (EncounterEntity) -> Unit,
    onLockApp: () -> Unit,
    contentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.hospitalName.ifBlank { "HMO Scribe" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (settings.providerCode.isNotBlank()) "Code: ${settings.providerCode} • Offline Ready"
                        else "Nigerian Hospital HMO Desk • Offline Ready",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onOpenSearch, modifier = Modifier.testTag("home_search_btn")) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search patients or PA codes")
                    }
                    IconButton(onClick = onLockApp, modifier = Modifier.testTag("home_lock_btn")) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock app")
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("home_settings_btn")) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            }
        }

        // Hero action banner card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    Color(0xFF0E7462)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(99.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text("4-Pass AI Scribe", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Scan Handwritten Note",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Snap doctor notes, prescriptions, labs & HMO cards. Auto-verify confidence and generate A4 authorization reports.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onNewScan,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_scan_btn")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Note", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = onManualEncounter,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.18f),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("home_manual_btn")
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Manual", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // API key setup nudge if not configured yet
        if (!settings.hasApiKey) {
            item {
                Surface(
                    onClick = onOpenSettings,
                    color = ConfidenceMediumBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("home_apikey_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = ConfidenceMediumFg)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Add Gemini API Key in Settings", style = MaterialTheme.typography.titleSmall, color = ConfidenceMediumFg)
                            Text("Required for handwriting Vision OCR. Stored encrypted on device.", style = MaterialTheme.typography.bodySmall, color = ConfidenceMediumFg.copy(alpha = 0.85f))
                        }
                    }
                }
            }
        }

        // Claims financial summary grid
        item {
            SectionHeader(title = "Claims Overview", trailing = "₦ NGN")
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard(
                        title = "Total Claimed",
                        value = CurrencyFormatter.formatNaira(summary.totalClaimed),
                        subtitle = "${summary.byHmo.sumOf { it.count }} claim(s)",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).clickable { onOpenClaims() }
                    )
                    MetricCard(
                        title = "Total Paid",
                        value = CurrencyFormatter.formatNaira(summary.totalPaid),
                        subtitle = "Settled",
                        accent = ConfidenceHighDot,
                        modifier = Modifier.weight(1f).clickable { onOpenClaims() }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard(
                        title = "Outstanding",
                        value = CurrencyFormatter.formatNaira(summary.totalOutstanding),
                        subtitle = if (summary.overdueCount > 0) "${summary.overdueCount} overdue" else "Active balance",
                        accent = if (summary.overdueCount > 0) ConfidenceLowDot else ConfidenceMediumDot,
                        modifier = Modifier.weight(1f).clickable { onOpenClaims() }
                    )
                    MetricCard(
                        title = "Missing PA / Amt",
                        value = summary.missingPaCount.toString(),
                        subtitle = "Check before 28th",
                        accent = if (summary.missingPaCount > 0) ConfidenceMediumDot else ConfidenceHighDot,
                        modifier = Modifier.weight(1f).clickable { onOpenClaims() }
                    )
                }
            }
        }

        // Oldest unpaid alert
        summary.oldestUnpaid?.let { oldest ->
            item {
                Surface(
                    onClick = onOpenClaims,
                    shape = RoundedCornerShape(14.dp),
                    color = ConfidenceLowBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = ConfidenceLowFg)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Oldest Unpaid: ${oldest.hmoName} • ${oldest.enrolleeName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = ConfidenceLowFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Due ${oldest.expectedPaymentDate.ifBlank { "TBD" }} • Balance ${CurrencyFormatter.formatNaira((oldest.amountClaimed - oldest.amountPaid).coerceAtLeast(0.0))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ConfidenceLowFg.copy(alpha = 0.85f)
                            )
                        }
                        ClaimStatusPill(oldest.status)
                    }
                }
            }
        }

        // Quick Workspace Tools
        item {
            SectionHeader(title = "Hospital Desk Tools")
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickToolCard(
                    icon = Icons.Rounded.UploadFile,
                    label = "Tariffs",
                    onClick = onOpenTariffs,
                    modifier = Modifier.weight(1f).testTag("quick_tariffs")
                )
                QuickToolCard(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    label = "HMOs",
                    onClick = onOpenHmos,
                    modifier = Modifier.weight(1f).testTag("quick_hmos")
                )
                QuickToolCard(
                    icon = Icons.Rounded.ReceiptLong,
                    label = "Visits",
                    onClick = onOpenVisits,
                    modifier = Modifier.weight(1f).testTag("quick_visits")
                )
                QuickToolCard(
                    icon = Icons.Rounded.NotificationsActive,
                    label = "Alerts",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f).testTag("quick_alerts")
                )
            }
        }

        // Per-HMO outstanding breakdown
        if (summary.byHmo.isNotEmpty()) {
            item {
                SectionHeader(title = "Outstanding by HMO", trailing = "Tap Claims for full register")
            }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val maxVal = summary.byHmo.maxOf { it.claimed }.coerceAtLeast(1.0)
                        summary.byHmo.take(5).forEach { row ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(row.hmoName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        CurrencyFormatter.formatNaira(row.outstanding),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    progress = { (row.outstanding / maxVal).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(7.dp),
                                    strokeCap = StrokeCap.Round,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Reminder schedule pill
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Month-End Reminder Cycle", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(
                            if (settings.remindersEnabled) "Active at %02d:%02d • 25th prepare • 28th submit • 1st check • Due date • Weekly overdue".format(settings.reminderHour, settings.reminderMinute)
                            else "Paused — enable in Settings",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Recent Encounters
        item {
            SectionHeader(title = "Recent Encounters", trailing = if (recentEncounters.isNotEmpty()) "${recentEncounters.size} logged" else null)
        }
        if (recentEncounters.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.CameraAlt,
                        title = "No Encounters Logged Yet",
                        message = "Tap Scan Note to capture a doctor's handwritten note, prescription, lab request, or HMO card."
                    )
                }
            }
        } else {
            items(recentEncounters.take(5), key = { it.id }) { enc ->
                Card(
                    onClick = { onOpenEncounter(enc) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    enc.enrolleeName.take(1).ifBlank { "E" }.uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                enc.enrolleeName.ifBlank { "Unconfirmed Enrollee" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${enc.hmoName.ifBlank { "HMO Pending" }} • ${enc.visitDateText} ${enc.visitTimeText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            ClaimStatusPill(enc.status)
                            if (enc.totalClaimNaira > 0) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    CurrencyFormatter.formatNaira(enc.totalClaimNaira),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickToolCard(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shadowElevation = 1.dp,
        modifier = modifier.height(74.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}
