package com.aipos.aipospm.security

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.VaultCustomField
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.OutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfExportOptions(
    val includePasswords: Boolean = true,
    val includeApiKeys: Boolean = true,
    val includePasskeySummary: Boolean = true,
    val includeNotes: Boolean = true,
    val includeCustomFields: Boolean = true,
    val includeTotpSecrets: Boolean = true,
    val includeTotpQrCodes: Boolean = true
) {
    val hasAnyContentSelected: Boolean
        get() = includePasswords || includeApiKeys || includePasskeySummary
}

data class PdfPasswordItem(
    val title: String,
    val categoryName: String?,
    val username: String,
    val password: String,
    val url: String,
    val notes: String,
    val totpSecret: String?,
    val email: String = "",
    val additionalUrls: List<String> = emptyList(),
    val customFields: List<VaultCustomField> = emptyList()
)

data class PdfApiKeyItem(
    val title: String,
    val service: String,
    val categoryName: String?,
    val apiKey: String,
    val notes: String,
    val customFields: List<VaultCustomField> = emptyList()
)

data class PdfPasskeySummaryItem(
    val rpId: String,
    val rpName: String,
    val userName: String,
    val userDisplayName: String,
    val createdAt: Long
)

data class PdfEmergencySheetData(
    val generatedAtMillis: Long,
    val passwords: List<PdfPasswordItem>,
    val apiKeys: List<PdfApiKeyItem>,
    val passkeys: List<PdfPasskeySummaryItem>
)

/**
 * Pure-JVM helpers for building and sanitizing [PdfEmergencySheetData] and `otpauth://` URIs
 * so core filtering and formatting logic is unit-testable without an Android runtime.
 */
object EmergencyPdfPayloadBuilder {

    fun filterForOptions(
        data: PdfEmergencySheetData,
        options: PdfExportOptions
    ): PdfEmergencySheetData {
        val passwords = if (options.includePasswords) {
            data.passwords.map { item ->
                item.copy(
                    notes = if (options.includeNotes) item.notes else "",
                    totpSecret = if (options.includeTotpSecrets) item.totpSecret?.takeIf { it.isNotBlank() } else null,
                    customFields = if (options.includeCustomFields) item.customFields else emptyList()
                )
            }
        } else {
            emptyList()
        }

        val apiKeys = if (options.includeApiKeys) {
            data.apiKeys.map { item ->
                item.copy(
                    notes = if (options.includeNotes) item.notes else "",
                    customFields = if (options.includeCustomFields) item.customFields else emptyList()
                )
            }
        } else {
            emptyList()
        }

        val passkeys = if (options.includePasskeySummary) data.passkeys else emptyList()

        return PdfEmergencySheetData(
            generatedAtMillis = data.generatedAtMillis,
            passwords = passwords,
            apiKeys = apiKeys,
            passkeys = passkeys
        )
    }

    /**
     * Builds a standard `otpauth://totp/` URI for scannable 2FA emergency QR codes.
     */
    fun buildTotpUri(title: String, username: String, base32Secret: String): String? {
        val trimmed = base32Secret.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("otpauth://", ignoreCase = true)) return trimmed
        val cleanSecret = trimmed.replace(" ", "").uppercase(Locale.ROOT)
        if (cleanSecret.isEmpty()) return null
        val issuer = title.trim().ifBlank { "AIPOS" }
        val account = username.trim().ifBlank { issuer }
        val encodedIssuer = URLEncoder.encode(issuer, "UTF-8").replace("+", "%20")
        val encodedAccount = URLEncoder.encode(account, "UTF-8").replace("+", "%20")
        return "otpauth://totp/$encodedIssuer:$encodedAccount?secret=$cleanSecret&issuer=$encodedIssuer"
    }
}

/**
 * 100% offline, zero-extra-dependency Printable PDF Emergency Backup generator (#31).
 *
 * Uses Android's built-in [PdfDocument] (A4 vector 595 x 842 pt) and vector-drawn ZXing QR
 * matrices so passwords, 2FA Base32 secrets, notes, and scannable 2FA QR codes print sharply
 * on monochrome or color printers.
 */
object EmergencyPdfExporter {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points (72 dpi)
    private const val MARGIN_X = 36f
    private const val MARGIN_TOP = 36f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2f)
    private const val QR_SIZE_PT = 74f

    fun exportToPdf(
        rawData: PdfEmergencySheetData,
        options: PdfExportOptions,
        outputStream: OutputStream
    ) {
        val data = EmergencyPdfPayloadBuilder.filterForOptions(rawData, options)
        val document = PdfDocument()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 17, 17)
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 17, 17)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val itemTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 17, 17)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(85, 85, 85)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 25, 25)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(17, 17, 17)
            textSize = 9.2f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val warningPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(130, 24, 24)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 110, 110)
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(248, 248, 248)
            style = Paint.Style.FILL
        }
        val warningBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(253, 238, 238)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(205, 205, 205)
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
        }
        val warningBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(190, 60, 60)
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 180, 180)
            strokeWidth = 0.8f
        }
        val qrDarkPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val generatedStr = dateFormat.format(Date(data.generatedAtMillis))

        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var cursorY = MARGIN_TOP

        fun startNewPage() {
            currentPage?.let { page ->
                // Draw footer before finishing page
                val c = page.canvas
                c.drawLine(MARGIN_X, PAGE_HEIGHT - 30f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 30f, dividerPaint)
                c.drawText(
                    "AIPOS Password Manager Emergency Backup • Generated $generatedStr • KEEP OFFLINE & SECURE",
                    MARGIN_X,
                    PAGE_HEIGHT - 17f,
                    footerPaint
                )
                val pageLabel = "Page $pageNumber"
                val labelWidth = footerPaint.measureText(pageLabel)
                c.drawText(pageLabel, PAGE_WIDTH - MARGIN_X - labelWidth, PAGE_HEIGHT - 17f, footerPaint)
                document.finishPage(page)
            }
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val newPage = document.startPage(pageInfo)
            currentPage = newPage
            canvas = newPage.canvas
            cursorY = MARGIN_TOP
        }

        fun ensureSpace(neededHeight: Float) {
            if (canvas == null || cursorY + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                startNewPage()
            }
        }

        fun buildLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
            val safeWidth = width.coerceAtLeast(40)
            return StaticLayout.Builder
                .obtain(text, 0, text.length, paint, safeWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1f)
                .setIncludePad(false)
                .build()
        }

        fun drawLayout(c: Canvas, layout: StaticLayout, x: Float, y: Float) {
            c.save()
            c.translate(x, y)
            layout.draw(c)
            c.restore()
        }

        fun drawSectionHeader(title: String, count: Int) {
            ensureSpace(34f)
            val c = canvas!!
            cursorY += 6f
            c.drawText("$title ($count)", MARGIN_X, cursorY + 12f, sectionPaint)
            cursorY += 18f
            c.drawLine(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY, dividerPaint)
            cursorY += 10f
        }

        try {
            startNewPage()
            val firstCanvas = canvas!!

            // Document Header Banner
            firstCanvas.drawText("AIPOS PASSWORD MANAGER — EMERGENCY BACKUP", MARGIN_X, cursorY + 14f, titlePaint)
            cursorY += 22f
            val summaryText = "Generated: $generatedStr   •   Passwords: ${data.passwords.size}   •   API Keys: ${data.apiKeys.size}   •   Passkeys: ${data.passkeys.size}"
            firstCanvas.drawText(summaryText, MARGIN_X, cursorY + 10f, labelPaint)
            cursorY += 18f

            val warningText = "UNENCRYPTED PAPER BACKUP: Store printed sheets in a locked safe or secure physical location. " +
                "Permanently delete this PDF file from your phone, computer, and Trash immediately after printing."
            val warningLayout = buildLayout(warningText, warningPaint, (CONTENT_WIDTH - 16f).toInt())
            val warningBoxHeight = warningLayout.height + 14f
            val warningRect = RectF(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY + warningBoxHeight)
            firstCanvas.drawRoundRect(warningRect, 4f, 4f, warningBgPaint)
            firstCanvas.drawRoundRect(warningRect, 4f, 4f, warningBorderPaint)
            drawLayout(firstCanvas, warningLayout, MARGIN_X + 8f, cursorY + 7f)
            cursorY += warningBoxHeight + 12f

            // 1. Passwords & Logins
            if (options.includePasswords) {
                drawSectionHeader("Passwords & Logins", data.passwords.size)
                if (data.passwords.isEmpty()) {
                    ensureSpace(22f)
                    canvas!!.drawText("No password entries in vault.", MARGIN_X, cursorY + 11f, bodyPaint)
                    cursorY += 20f
                } else {
                    for (entry in data.passwords) {
                        val qrAccount = entry.username.ifBlank { entry.email }
                        val qrUri = if (options.includeTotpSecrets && options.includeTotpQrCodes && !entry.totpSecret.isNullOrBlank()) {
                            EmergencyPdfPayloadBuilder.buildTotpUri(entry.title, qrAccount, entry.totpSecret)
                        } else {
                            null
                        }
                        val hasQr = qrUri != null
                        val innerPad = 8f
                        val textColWidth = if (hasQr) {
                            (CONTENT_WIDTH - innerPad * 2f - QR_SIZE_PT - 12f).toInt()
                        } else {
                            (CONTENT_WIDTH - innerPad * 2f).toInt()
                        }

                        val headerLine = if (!entry.categoryName.isNullOrBlank()) {
                            "${entry.title}   [${entry.categoryName}]"
                        } else {
                            entry.title
                        }
                        val titleLayout = buildLayout(headerLine, itemTitlePaint, textColWidth)

                        val fieldLayouts = mutableListOf<Pair<String, StaticLayout>>()
                        if (entry.username.isNotBlank()) {
                            fieldLayouts.add("Username" to buildLayout(entry.username, bodyPaint, textColWidth - 66))
                        }
                        if (entry.email.isNotBlank()) {
                            fieldLayouts.add("Email" to buildLayout(entry.email, bodyPaint, textColWidth - 66))
                        }
                        if (entry.password.isNotEmpty()) {
                            fieldLayouts.add("Password" to buildLayout(entry.password, monoPaint, textColWidth - 66))
                        }
                        val allUrls = buildList {
                            if (entry.url.isNotBlank()) add(entry.url.trim())
                            entry.additionalUrls.map { it.trim() }.filter { it.isNotEmpty() }.forEach { extra ->
                                if (none { it.equals(extra, ignoreCase = true) }) add(extra)
                            }
                        }
                        if (allUrls.isNotEmpty()) {
                            fieldLayouts.add(
                                (if (allUrls.size > 1) "Websites" else "URL") to
                                    buildLayout(allUrls.joinToString("\n"), bodyPaint, textColWidth - 66)
                            )
                        }
                        if (!entry.totpSecret.isNullOrBlank()) {
                            fieldLayouts.add("2FA Secret" to buildLayout(entry.totpSecret, monoPaint, textColWidth - 66))
                        }
                        if (entry.customFields.isNotEmpty()) {
                            for (cf in entry.customFields) {
                                val paint = if (cf.type == CustomFieldType.HIDDEN) monoPaint else bodyPaint
                                val labelText = cf.label.trim().take(12).ifEmpty { "Field" }
                                fieldLayouts.add(labelText to buildLayout(cf.value, paint, textColWidth - 66))
                            }
                        }
                        val notesLayout = if (entry.notes.isNotBlank()) {
                            buildLayout(entry.notes, bodyPaint, (CONTENT_WIDTH - innerPad * 2f).toInt())
                        } else {
                            null
                        }

                        var topSectionHeight = titleLayout.height.toFloat() + 6f
                        for ((_, layout) in fieldLayouts) {
                            topSectionHeight += layout.height.toFloat() + 4f
                        }
                        if (hasQr) {
                            topSectionHeight = maxOf(topSectionHeight, QR_SIZE_PT + 12f)
                        }

                        val notesFitInSingleCard = notesLayout != null &&
                            (innerPad * 2f + topSectionHeight + notesLayout.height + 18f) <= (PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM)

                        val cardHeight = if (notesFitInSingleCard) {
                            innerPad * 2f + topSectionHeight + notesLayout.height + 18f
                        } else {
                            innerPad * 2f + topSectionHeight
                        }

                        ensureSpace(minOf(cardHeight + 8f, PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM))

                        val c = canvas!!
                        val cardTop = cursorY
                        val drawHeight = minOf(cardHeight, PAGE_HEIGHT - MARGIN_BOTTOM - cardTop)
                        val cardRect = RectF(MARGIN_X, cardTop, PAGE_WIDTH - MARGIN_X, cardTop + drawHeight)
                        c.drawRoundRect(cardRect, 4f, 4f, cardFillPaint)
                        c.drawRoundRect(cardRect, 4f, 4f, borderPaint)

                        var y = cardTop + innerPad
                        drawLayout(c, titleLayout, MARGIN_X + innerPad, y)
                        y += titleLayout.height + 6f

                        for ((label, layout) in fieldLayouts) {
                            c.drawText("$label:", MARGIN_X + innerPad, y + 9f, labelPaint)
                            drawLayout(c, layout, MARGIN_X + innerPad + 64f, y)
                            y += layout.height + 4f
                        }

                        if (qrUri != null) {
                            val qrX = PAGE_WIDTH - MARGIN_X - innerPad - QR_SIZE_PT
                            val qrY = cardTop + innerPad
                            drawVectorQrCode(c, qrUri, qrX, qrY, QR_SIZE_PT, qrDarkPaint)
                            val caption = "2FA QR"
                            val cw = footerPaint.measureText(caption)
                            c.drawText(caption, qrX + (QR_SIZE_PT - cw) / 2f, qrY + QR_SIZE_PT + 9f, footerPaint)
                        }

                        if (notesFitInSingleCard) {
                            val notesStartY = maxOf(y, cardTop + innerPad + if (hasQr) QR_SIZE_PT + 12f else 0f)
                            c.drawText("Notes:", MARGIN_X + innerPad, notesStartY + 9f, labelPaint)
                            drawLayout(c, notesLayout, MARGIN_X + innerPad, notesStartY + 13f)
                            cursorY = cardTop + drawHeight + 8f
                        } else if (notesLayout != null) {
                            // Card closes cleanly above; long notes continue paginated below without truncation
                            cursorY = cardTop + drawHeight + 6f
                            ensureSpace(24f)
                            canvas!!.drawText("Notes (${entry.title}):", MARGIN_X + innerPad, cursorY + 9f, labelPaint)
                            cursorY += 14f
                            drawPaginatedNotes(
                                notes = entry.notes,
                                paint = bodyPaint,
                                width = (CONTENT_WIDTH - innerPad * 2f).toInt(),
                                ensureSpace = ::ensureSpace,
                                getCanvas = { canvas!! },
                                getCursorY = { cursorY },
                                setCursorY = { cursorY = it },
                                buildLayout = ::buildLayout,
                                drawLayout = ::drawLayout,
                                leftX = MARGIN_X + innerPad
                            )
                            cursorY += 8f
                        } else {
                            cursorY = cardTop + drawHeight + 8f
                        }
                    }
                }
            }

            // 2. API Keys
            if (options.includeApiKeys) {
                drawSectionHeader("API Keys & Tokens", data.apiKeys.size)
                if (data.apiKeys.isEmpty()) {
                    ensureSpace(22f)
                    canvas!!.drawText("No API keys in vault.", MARGIN_X, cursorY + 11f, bodyPaint)
                    cursorY += 20f
                } else {
                    for (key in data.apiKeys) {
                        val innerPad = 8f
                        val textWidth = (CONTENT_WIDTH - innerPad * 2f).toInt()
                        val headerLine = buildString {
                            append(key.title)
                            if (key.service.isNotBlank()) append(" — ${key.service}")
                            if (!key.categoryName.isNullOrBlank()) append("   [${key.categoryName}]")
                        }
                        val titleLayout = buildLayout(headerLine, itemTitlePaint, textWidth)
                        val keyLayout = buildLayout(key.apiKey, monoPaint, textWidth - 66)
                        val customFieldLayouts = key.customFields.map { cf ->
                            val paint = if (cf.type == CustomFieldType.HIDDEN) monoPaint else bodyPaint
                            val labelText = cf.label.trim().take(12).ifEmpty { "Field" }
                            labelText to buildLayout(cf.value, paint, textWidth - 66)
                        }
                        val notesLayout = if (key.notes.isNotBlank()) {
                            buildLayout(key.notes, bodyPaint, textWidth)
                        } else null

                        var baseHeight = innerPad * 2f + titleLayout.height + 6f + keyLayout.height + 4f
                        for ((_, cfLayout) in customFieldLayouts) {
                            baseHeight += cfLayout.height + 4f
                        }
                        val notesFitInCard = notesLayout != null &&
                            (baseHeight + notesLayout.height + 16f) <= (PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM)
                        val cardHeight = if (notesFitInCard) {
                            baseHeight + notesLayout.height + 16f
                        } else {
                            baseHeight
                        }

                        ensureSpace(minOf(cardHeight + 8f, PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM))
                        val c = canvas!!
                        val cardTop = cursorY
                        val drawHeight = minOf(cardHeight, PAGE_HEIGHT - MARGIN_BOTTOM - cardTop)
                        val cardRect = RectF(MARGIN_X, cardTop, PAGE_WIDTH - MARGIN_X, cardTop + drawHeight)
                        c.drawRoundRect(cardRect, 4f, 4f, cardFillPaint)
                        c.drawRoundRect(cardRect, 4f, 4f, borderPaint)

                        var y = cardTop + innerPad
                        drawLayout(c, titleLayout, MARGIN_X + innerPad, y)
                        y += titleLayout.height + 6f
                        c.drawText("API Key:", MARGIN_X + innerPad, y + 9f, labelPaint)
                        drawLayout(c, keyLayout, MARGIN_X + innerPad + 64f, y)
                        y += keyLayout.height + 4f
                        for ((cfLabel, cfLayout) in customFieldLayouts) {
                            c.drawText("$cfLabel:", MARGIN_X + innerPad, y + 9f, labelPaint)
                            drawLayout(c, cfLayout, MARGIN_X + innerPad + 64f, y)
                            y += cfLayout.height + 4f
                        }

                        if (notesFitInCard) {
                            c.drawText("Notes:", MARGIN_X + innerPad, y + 9f, labelPaint)
                            drawLayout(c, notesLayout, MARGIN_X + innerPad, y + 13f)
                            cursorY = cardTop + drawHeight + 8f
                        } else if (notesLayout != null) {
                            cursorY = cardTop + drawHeight + 6f
                            ensureSpace(24f)
                            canvas!!.drawText("Notes (${key.title}):", MARGIN_X + innerPad, cursorY + 9f, labelPaint)
                            cursorY += 14f
                            drawPaginatedNotes(
                                notes = key.notes,
                                paint = bodyPaint,
                                width = textWidth,
                                ensureSpace = ::ensureSpace,
                                getCanvas = { canvas!! },
                                getCursorY = { cursorY },
                                setCursorY = { cursorY = it },
                                buildLayout = ::buildLayout,
                                drawLayout = ::drawLayout,
                                leftX = MARGIN_X + innerPad
                            )
                            cursorY += 8f
                        } else {
                            cursorY = cardTop + drawHeight + 8f
                        }
                    }
                }
            }

            // 3. Passkeys Inventory (Metadata only — private keys are never printed)
            if (options.includePasskeySummary) {
                drawSectionHeader("Passkeys Inventory (Metadata Only)", data.passkeys.size)
                val infoLayout = buildLayout(
                    "Note: WebAuthn passkey private keys are intentionally excluded from paper sheets. " +
                        "Use encrypted .bin backups to transfer passkeys between devices, and keep site recovery codes in Notes.",
                    labelPaint,
                    CONTENT_WIDTH.toInt()
                )
                ensureSpace(infoLayout.height + 10f)
                drawLayout(canvas!!, infoLayout, MARGIN_X, cursorY)
                cursorY += infoLayout.height + 8f

                if (data.passkeys.isEmpty()) {
                    ensureSpace(22f)
                    canvas!!.drawText("No passkeys in vault.", MARGIN_X, cursorY + 11f, bodyPaint)
                    cursorY += 20f
                } else {
                    val shortDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    for (pk in data.passkeys) {
                        val line = "${pk.rpName} (${pk.rpId})  —  ${pk.userName.ifBlank { pk.userDisplayName }}  •  Created ${shortDate.format(Date(pk.createdAt))}"
                        val layout = buildLayout(line, bodyPaint, (CONTENT_WIDTH - 12f).toInt())
                        ensureSpace(layout.height + 8f)
                        drawLayout(canvas!!, layout, MARGIN_X + 6f, cursorY)
                        cursorY += layout.height + 6f
                    }
                }
            }

            // Finish final page with footer
            currentPage?.let { page ->
                val c = page.canvas
                c.drawLine(MARGIN_X, PAGE_HEIGHT - 30f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 30f, dividerPaint)
                c.drawText(
                    "AIPOS Password Manager Emergency Backup • Generated $generatedStr • KEEP OFFLINE & SECURE",
                    MARGIN_X,
                    PAGE_HEIGHT - 17f,
                    footerPaint
                )
                val pageLabel = "Page $pageNumber"
                val labelWidth = footerPaint.measureText(pageLabel)
                c.drawText(pageLabel, PAGE_WIDTH - MARGIN_X - labelWidth, PAGE_HEIGHT - 17f, footerPaint)
                document.finishPage(page)
                currentPage = null
            }

            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            currentPage?.let { runCatching { document.finishPage(it) } }
            document.close()
        }
    }

    private fun drawPaginatedNotes(
        notes: String,
        paint: TextPaint,
        width: Int,
        ensureSpace: (Float) -> Unit,
        getCanvas: () -> Canvas,
        getCursorY: () -> Float,
        setCursorY: (Float) -> Unit,
        buildLayout: (String, TextPaint, Int) -> StaticLayout,
        drawLayout: (Canvas, StaticLayout, Float, Float) -> Unit,
        leftX: Float
    ) {
        val paragraphs = notes.split('\n')
        for (paragraph in paragraphs) {
            val lineText = paragraph.ifEmpty { " " }
            val layout = buildLayout(lineText, paint, width)
            ensureSpace(layout.height + 4f)
            drawLayout(getCanvas(), layout, leftX, getCursorY())
            setCursorY(getCursorY() + layout.height + 2f)
        }
    }

    private fun drawVectorQrCode(
        canvas: Canvas,
        payload: String,
        left: Float,
        top: Float,
        sizePt: Float,
        darkPaint: Paint
    ) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
            val cols = matrix.width
            val rows = matrix.height
            if (cols <= 0 || rows <= 0) return
            val cellW = sizePt / cols.toFloat()
            val cellH = sizePt / rows.toFloat()
            for (y in 0 until rows) {
                for (x in 0 until cols) {
                    if (matrix.get(x, y)) {
                        canvas.drawRect(
                            left + x * cellW,
                            top + y * cellH,
                            left + (x + 1) * cellW + 0.15f,
                            top + (y + 1) * cellH + 0.15f,
                            darkPaint
                        )
                    }
                }
            }
        }
    }
}

