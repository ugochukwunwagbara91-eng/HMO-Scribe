package com.example.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.local.ClaimEntity
import com.example.data.local.TariffItemEntity
import com.example.data.model.ExtractedField
import com.example.data.model.ReportLineItem
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.NumberFormat
import java.util.Locale

object CurrencyFormatter {
    fun formatNaira(amount: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale("en", "NG")).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
        return "₦${nf.format(amount)}"
    }
}

object PdfAndCsvEngine {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    /**
     * Generates a clean, professional A4 (595 x 842 pt) Hospital HMO Authorization Letter PDF.
     * STRICT ending rule: ONLY `Name: [manual]` and `Designation: [manual]`. No doctor name, no signature/stamp line.
     */
    fun generateReportPdf(
        context: Context,
        hospitalName: String,
        providerCode: String,
        hospitalAddress: String,
        fields: List<ExtractedField>,
        items: List<ReportLineItem>,
        totalClaimNaira: Double,
        signOffName: String,
        signOffDesignation: String
    ): File {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 42
        val contentWidth = pageWidth - margin * 2

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 46f

        val emerald = Color.rgb(10, 92, 78)
        val darkInk = Color.rgb(15, 31, 28)
        val mutedInk = Color.rgb(80, 98, 94)
        val lineGray = Color.rgb(208, 220, 217)
        val lightTint = Color.rgb(240, 248, 245)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emerald
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emerald
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val borderPaint = Paint().apply {
            color = lineGray
            strokeWidth = 1f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 48) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
        }

        // Letterhead
        canvas.drawRect(margin.toFloat(), y - 14f, (pageWidth - margin).toFloat(), y - 10f, Paint().apply { color = emerald })
        y += 8f
        canvas.drawText(hospitalName.ifBlank { "HOSPITAL HMO AUTHORIZATION UNIT" }.uppercase(), margin.toFloat(), y, titlePaint)
        y += 15f
        val metaLine = buildString {
            if (providerCode.isNotBlank()) append("Provider Code: $providerCode")
            if (hospitalAddress.isNotBlank()) {
                if (isNotEmpty()) append("  |  ")
                append(hospitalAddress)
            }
        }
        if (metaLine.isNotBlank()) {
            canvas.drawText(metaLine, margin.toFloat(), y, subtitlePaint)
            y += 13f
        }
        canvas.drawLine(margin.toFloat(), y, (pageWidth - margin).toFloat(), y, borderPaint)
        y += 18f

        // Document title bar
        canvas.drawRect(margin.toFloat(), y - 12f, (pageWidth - margin).toFloat(), y + 10f, Paint().apply { color = lightTint })
        canvas.drawText("HMO MEDICAL AUTHORIZATION & CLAIMS REPORT", (margin + 8).toFloat(), y + 3f, sectionPaint)
        y += 24f

        // Ordered fields in exact sequence
        fields.forEach { field ->
            val valueText = field.value.ifBlank { "Not documented" }
            val valLayout = StaticLayout.Builder.obtain(valueText, 0, valueText.length, valuePaint, contentWidth - 175)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1f)
                .build()
            val lblLayout = StaticLayout.Builder.obtain(field.label, 0, field.label.length, labelPaint, 165)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()
            val rowH = maxOf(valLayout.height, lblLayout.height).toFloat() + 10f
            ensureSpace(rowH)

            canvas.save()
            canvas.translate(margin.toFloat(), y)
            lblLayout.draw(canvas)
            canvas.restore()

            canvas.save()
            canvas.translate((margin + 175).toFloat(), y)
            valLayout.draw(canvas)
            canvas.restore()

            y += rowH
            canvas.drawLine(margin.toFloat(), y - 4f, (pageWidth - margin).toFloat(), y - 4f, borderPaint)
        }

        // Itemised tariff table
        y += 10f
        ensureSpace(50f)
        canvas.drawText("ITEMISED TARIFF BREAKDOWN", margin.toFloat(), y, sectionPaint)
        y += 14f

        val headerBg = Paint().apply { color = emerald }
        canvas.drawRect(margin.toFloat(), y - 10f, (pageWidth - margin).toFloat(), y + 8f, headerBg)
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("TYPE", (margin + 4).toFloat(), y + 2f, thPaint)
        canvas.drawText("ITEM / CODE", (margin + 72).toFloat(), y + 2f, thPaint)
        canvas.drawText("QTY", (pageWidth - margin - 135).toFloat(), y + 2f, thPaint)
        canvas.drawText("AMOUNT (₦)", (pageWidth - margin - 82).toFloat(), y + 2f, thPaint)
        y += 18f

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkInk; textSize = 9f }
        if (items.isEmpty()) {
            canvas.drawText("No itemised tariff lines attached.", (margin + 4).toFloat(), y, subtitlePaint)
            y += 16f
        } else {
            items.forEachIndexed { idx, item ->
                ensureSpace(22f)
                if (idx % 2 == 1) {
                    canvas.drawRect(margin.toFloat(), y - 10f, (pageWidth - margin).toFloat(), y + 8f, Paint().apply { color = Color.rgb(248, 250, 249) })
                }
                canvas.drawText(item.itemType.take(10), (margin + 4).toFloat(), y + 2f, cellPaint)
                val label = if (item.code.isNotBlank()) "${item.name.take(40)} [${item.code}]" else item.name.take(48)
                canvas.drawText(label, (margin + 72).toFloat(), y + 2f, cellPaint)
                canvas.drawText(item.qty.toString(), (pageWidth - margin - 130).toFloat(), y + 2f, cellPaint)
                canvas.drawText(CurrencyFormatter.formatNaira(item.totalNaira), (pageWidth - margin - 82).toFloat(), y + 2f, cellPaint)
                y += 18f
            }
        }

        // Total Claim Row
        ensureSpace(70f)
        y += 6f
        canvas.drawRect(margin.toFloat(), y - 11f, (pageWidth - margin).toFloat(), y + 13f, Paint().apply { color = lightTint })
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emerald
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("TOTAL CLAIM AMOUNT", (margin + 8).toFloat(), y + 5f, totalPaint)
        canvas.drawText(CurrencyFormatter.formatNaira(totalClaimNaira), (pageWidth - margin - 100).toFloat(), y + 5f, totalPaint)
        y += 38f

        // STRICT ending ONLY: Name and Designation. NO doctor name, NO signature/stamp line.
        val endPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("Name: ${signOffName.ifBlank { "_________________________" }}", margin.toFloat(), y, endPaint)
        y += 18f
        canvas.drawText("Designation: ${signOffDesignation.ifBlank { "_________________________" }}", margin.toFloat(), y, endPaint)

        doc.finishPage(page)
        val outFile = File(exportsDir(context), "HMO_Report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    /**
     * Builds plain-text HMO report matching exact field order & strict footer rule.
     */
    fun buildReportPlainText(
        fields: List<ExtractedField>,
        items: List<ReportLineItem>,
        totalClaimNaira: Double,
        signOffName: String,
        signOffDesignation: String
    ): String = buildString {
        appendLine("HMO MEDICAL AUTHORIZATION REPORT")
        appendLine("=".repeat(36))
        fields.forEach { f ->
            appendLine("${f.label}: ${f.value.ifBlank { "N/A" }}")
        }
        appendLine()
        appendLine("ITEMISED TARIFF:")
        if (items.isEmpty()) {
            appendLine("- None")
        } else {
            items.forEach { item ->
                val codeTxt = if (item.code.isNotBlank()) " [${item.code}]" else ""
                appendLine("- (${item.itemType}) ${item.name}$codeTxt x${item.qty}: ${CurrencyFormatter.formatNaira(item.totalNaira)}")
            }
        }
        appendLine()
        appendLine("TOTAL CLAIM AMOUNT: ${CurrencyFormatter.formatNaira(totalClaimNaira)}")
        appendLine()
        appendLine("Name: $signOffName")
        append("Designation: $signOffDesignation")
    }

    /**
     * Generates monthly Claims Register PDF (Landscape A4: 842 x 595 pt).
     * NO doctor or hospital department fields included.
     */
    fun generateClaimsRegisterPdf(
        context: Context,
        hospitalName: String,
        monthLabel: String,
        claims: List<ClaimEntity>
    ): File {
        val doc = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val margin = 28
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 38f

        val emerald = Color.rgb(10, 92, 78)
        val darkInk = Color.rgb(15, 31, 28)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emerald
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(75, 92, 88); textSize = 9f }
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 7.5f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val tdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkInk; textSize = 7.5f }

        val cols = listOf(
            "Enrollee Name" to 105f,
            "ID" to 72f,
            "Visit Date" to 62f,
            "Diagnosis" to 105f,
            "PA Code" to 75f,
            "Claimed" to 70f,
            "Exp. Date" to 62f,
            "Paid" to 70f,
            "Balance" to 70f,
            "Status" to 65f
        )

        fun drawHeader() {
            canvas.drawRect(margin.toFloat(), y - 10f, (pageWidth - margin).toFloat(), y + 8f, Paint().apply { color = emerald })
            var cx = margin + 4f
            cols.forEach { (title, w) ->
                canvas.drawText(title, cx, y + 2f, thPaint)
                cx += w
            }
            y += 16f
        }

        canvas.drawText("${hospitalName.ifBlank { "HMO SCRIBE" }.uppercase()} — CLAIMS REGISTER ($monthLabel)", margin.toFloat(), y, titlePaint)
        y += 14f
        val totalClaimed = claims.sumOf { it.amountClaimed }
        val totalPaid = claims.sumOf { it.amountPaid }
        val totalBal = (totalClaimed - totalPaid).coerceAtLeast(0.0)
        canvas.drawText(
            "Total Claims: ${claims.size}  |  Claimed: ${CurrencyFormatter.formatNaira(totalClaimed)}  |  Paid: ${CurrencyFormatter.formatNaira(totalPaid)}  |  Outstanding: ${CurrencyFormatter.formatNaira(totalBal)}",
            margin.toFloat(),
            y,
            subPaint
        )
        y += 18f
        drawHeader()

        claims.forEachIndexed { idx, c ->
            if (y > pageHeight - 40) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 38f
                drawHeader()
            }
            if (idx % 2 == 1) {
                canvas.drawRect(margin.toFloat(), y - 9f, (pageWidth - margin).toFloat(), y + 7f, Paint().apply { color = Color.rgb(245, 248, 247) })
            }
            val bal = (c.amountClaimed - c.amountPaid).coerceAtLeast(0.0)
            val values = listOf(
                c.enrolleeName.take(18),
                c.enrolleeId.take(13),
                c.visitDate.take(10),
                c.diagnosis.take(18),
                c.paCode.ifBlank { "MISSING" }.take(13),
                CurrencyFormatter.formatNaira(c.amountClaimed),
                c.expectedPaymentDate.take(10),
                CurrencyFormatter.formatNaira(c.amountPaid),
                CurrencyFormatter.formatNaira(bal),
                c.status
            )
            var cx = margin + 4f
            values.forEachIndexed { i, text ->
                canvas.drawText(text, cx, y + 2f, tdPaint)
                cx += cols[i].second
            }
            y += 16f
        }

        doc.finishPage(page)
        val file = File(exportsDir(context), "Claims_Register_${monthLabel.replace(" ", "_")}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Generates Excel-compatible UTF-8 BOM CSV for monthly Claims Register.
     * NO doctor or hospital department columns.
     */
    fun generateClaimsRegisterCsv(context: Context, monthLabel: String, claims: List<ClaimEntity>): File {
        val file = File(exportsDir(context), "Claims_Register_${monthLabel.replace(" ", "_")}_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM for clean Excel display of ₦
        sb.appendLine("Month,HMO Name,Enrollee Name,ID Number,Visit Date,Diagnosis,PA Code,Amount Claimed,Expected Payment Date,Amount Paid,Date Paid,Balance,Status")
        claims.forEach { c ->
            val bal = (c.amountClaimed - c.amountPaid).coerceAtLeast(0.0)
            sb.appendLine(
                listOf(
                    c.monthKey,
                    c.hmoName,
                    c.enrolleeName,
                    c.enrolleeId,
                    c.visitDate,
                    c.diagnosis,
                    c.paCode,
                    String.format(Locale.US, "%.2f", c.amountClaimed),
                    c.expectedPaymentDate,
                    String.format(Locale.US, "%.2f", c.amountPaid),
                    c.datePaid,
                    String.format(Locale.US, "%.2f", bal),
                    c.status
                ).joinToString(",") { csvEscape(it) }
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    /**
     * Parses CSV (or semicolon-delimited Excel CSV) tariff file into TariffItemEntity rows.
     */
    fun parseTariffCsv(context: Context, uri: Uri, hmoName: String): List<TariffItemEntity> {
        val items = mutableListOf<TariffItemEntity>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                val rawLines = reader.readLines().filter { it.isNotBlank() }
                if (rawLines.isEmpty()) return emptyList()
                val delimiter = if (rawLines.first().count { it == ';' } > rawLines.first().count { it == ',' }) ';' else ','
                val firstCols = splitCsvLine(rawLines.first(), delimiter).map { it.lowercase().trim() }
                val hasHeader = firstCols.any { it.contains("name") || it.contains("price") || it.contains("amount") || it.contains("type") }
                val startIdx = if (hasHeader) 1 else 0

                val typeIdx = if (hasHeader) firstCols.indexOfFirst { it.contains("type") || it.contains("category") }.takeIf { it >= 0 } ?: 0 else 0
                val nameIdx = if (hasHeader) firstCols.indexOfFirst { it.contains("name") || it.contains("item") || it.contains("desc") }.takeIf { it >= 0 } ?: 1 else 1
                val codeIdx = if (hasHeader) firstCols.indexOfFirst { it.contains("code") }.takeIf { it >= 0 } ?: 2 else 2
                val priceIdx = if (hasHeader) firstCols.indexOfFirst { it.contains("price") || it.contains("amount") || it.contains("tariff") || it.contains("rate") }.takeIf { it >= 0 } ?: 3 else 3
                val equivIdx = if (hasHeader) firstCols.indexOfFirst { it.contains("equiv") || it.contains("brand") || it.contains("alias") }.takeIf { it >= 0 } ?: 4 else 4

                for (i in startIdx until rawLines.size) {
                    val cols = splitCsvLine(rawLines[i], delimiter)
                    val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val rawType = cols.getOrNull(typeIdx)?.trim()?.uppercase().orEmpty()
                    val normType = when {
                        rawType.contains("DRUG") || rawType.contains("PHARM") || rawType.contains("MED") -> "DRUG"
                        rawType.contains("LAB") || rawType.contains("RAD") || rawType.contains("INV") || rawType.contains("TEST") -> "LAB"
                        rawType.contains("CONS") -> "CONSUMABLE"
                        else -> "SERVICE"
                    }
                    val code = cols.getOrNull(codeIdx)?.trim().orEmpty()
                    val priceRaw = cols.getOrNull(priceIdx)?.replace("₦", "")?.replace("NGN", "", true)?.replace(",", "")?.trim().orEmpty()
                    val price = priceRaw.toDoubleOrNull() ?: 0.0
                    val equivs = cols.getOrNull(equivIdx)?.trim().orEmpty()
                    items.add(
                        TariffItemEntity(
                            hmoName = hmoName,
                            itemType = normType,
                            name = name,
                            code = code,
                            priceNaira = price,
                            equivalentsCsv = equivs
                        )
                    )
                }
            }
        }
        return items
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(sb.toString().removePrefix("\uFEFF"))
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        result.add(sb.toString().removePrefix("\uFEFF"))
        return result
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) "\"$clean\"" else clean
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareFile(context: Context, file: File, mimeType: String, subject: String, text: String = "", preferWhatsApp: Boolean = false) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (preferWhatsApp) {
                `package` = "com.whatsapp"
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            if (preferWhatsApp) {
                intent.`package` = null
                context.startActivity(Intent.createChooser(intent, "Share Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    fun shareText(context: Context, subject: String, text: String, preferWhatsApp: Boolean = false) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
            if (preferWhatsApp) `package` = "com.whatsapp"
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            intent.`package` = null
            context.startActivity(Intent.createChooser(intent, "Share Text").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
