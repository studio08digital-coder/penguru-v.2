package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import com.example.ui.GradebookSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfPaperSize(
    val label: String,
    val shortLabel: String,
    val dimensionsLabel: String,
    val widthPt: Int,
    val heightPt: Int,
    val mediaSize: PrintAttributes.MediaSize
) {
    A4(
        label = "Kertas A4",
        shortLabel = "A4",
        dimensionsLabel = "210 × 297 mm",
        widthPt = 595,
        heightPt = 842,
        mediaSize = PrintAttributes.MediaSize.ISO_A4
    ),
    F4(
        label = "Kertas F4 (Folio)",
        shortLabel = "F4",
        dimensionsLabel = "215 × 330 mm",
        widthPt = 610,
        heightPt = 935,
        mediaSize = PrintAttributes.MediaSize("ISO_F4", "F4 / Folio", 8465, 12992)
    )
}

object JournalPdfGenerator {
    private const val MARGIN_H = 36f
    private const val MARGIN_TOP = 34f
    private const val MARGIN_BOTTOM = 38f
    private const val FOOTER_HEIGHT = 20f

    private val colorPrimary = Color.parseColor("#1B3A4B")
    private val colorPrimaryLight = Color.parseColor("#E8F2F7")
    private val colorSecondary = Color.parseColor("#0F766E")
    private val colorBorder = Color.parseColor("#CBD5E1")
    private val colorTextPrimary = Color.parseColor("#0F172A")
    private val colorTextSecondary = Color.parseColor("#475569")
    private val colorSurfaceMuted = Color.parseColor("#F8FAFC")

    private val colorHadirBg = Color.parseColor("#D1FAE5")
    private val colorHadirFg = Color.parseColor("#065F46")
    private val colorTelatBg = Color.parseColor("#FEF3C7")
    private val colorTelatFg = Color.parseColor("#92400E")
    private val colorIzinBg = Color.parseColor("#DBEAFE")
    private val colorIzinFg = Color.parseColor("#1E40AF")
    private val colorSakitBg = Color.parseColor("#EDE9FE")
    private val colorSakitFg = Color.parseColor("#5B21B6")
    private val colorAlphaBg = Color.parseColor("#FFE4E6")
    private val colorAlphaFg = Color.parseColor("#9F1239")

    fun suggestedFileName(classFilterLabel: String, paperSize: PdfPaperSize): String {
        val dateKey = JournalPhotoCodec.toDateKey(System.currentTimeMillis())
        val safeClass = classFilterLabel
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "Semua_Kelas" }
        return "Jurnal_Guru_${safeClass}_${paperSize.shortLabel}_$dateKey.pdf"
    }

    fun generatePdf(
        teacherName: String,
        classFilterLabel: String,
        journals: List<TeacherJournal>,
        snapshot: GradebookSnapshot,
        paperSize: PdfPaperSize
    ): PdfDocument {
        val document = PdfDocument()
        val pageWidth = paperSize.widthPt
        val pageHeight = paperSize.heightPt
        val contentWidth = pageWidth - MARGIN_H * 2f
        val maxY = pageHeight - MARGIN_BOTTOM - FOOTER_HEIGHT

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorPrimary
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorTextSecondary
            textSize = 9.5f
        }
        val sectionHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorPrimary
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorTextPrimary
            textSize = 9.5f
        }
        val bodyBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorTextPrimary
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val smallMutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorTextSecondary
            textSize = 8.5f
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            color = colorBorder
        }

        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var cursorY = MARGIN_TOP

        fun drawFooter(c: Canvas, num: Int) {
            val lineY = pageHeight - MARGIN_BOTTOM - 6f
            strokePaint.color = colorBorder
            strokePaint.strokeWidth = 0.7f
            c.drawLine(MARGIN_H, lineY, pageWidth - MARGIN_H, lineY, strokePaint)
            val footerY = pageHeight - MARGIN_BOTTOM + 7f
            c.drawText(
                "PenGuru • Jurnal Mengajar & Rekap Absensi (${paperSize.label} — ${paperSize.dimensionsLabel})",
                MARGIN_H,
                footerY,
                smallMutedPaint
            )
            val pageText = "Halaman $num"
            val pageTextWidth = smallMutedPaint.measureText(pageText)
            c.drawText(pageText, pageWidth - MARGIN_H - pageTextWidth, footerY, smallMutedPaint)
        }

        fun startNewPage() {
            currentPage?.let { page ->
                canvas?.let { drawFooter(it, pageNumber) }
                document.finishPage(page)
            }
            pageNumber += 1
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            currentPage = document.startPage(pageInfo)
            canvas = currentPage!!.canvas
            cursorY = MARGIN_TOP
        }

        fun ensureSpace(requiredHeight: Float) {
            if (cursorY + requiredHeight > maxY) {
                startNewPage()
            }
        }

        fun drawWrappedText(
            text: String,
            paint: TextPaint,
            x: Float,
            width: Float,
            lineSpacingMult: Float = 1.22f
        ): Float {
            val safeWidth = width.roundToInt().coerceAtLeast(40)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, lineSpacingMult)
                .setIncludePad(false)
                .build()
            ensureSpace(layout.height.toFloat() + 4f)
            val c = canvas!!
            c.save()
            c.translate(x, cursorY)
            layout.draw(c)
            c.restore()
            cursorY += layout.height.toFloat()
            return layout.height.toFloat()
        }

        fun drawPhotoRow(base64Photos: List<String>, captionPrefix: String) {
            if (base64Photos.isEmpty()) return
            val bitmaps = base64Photos.mapNotNull { decodeBase64Bitmap(it) }
            if (bitmaps.isEmpty()) return

            try {
                val gap = 10f
                val maxPhotoHeight = 118f
                val slotWidth = (contentWidth - 16f - gap) / 2f
                ensureSpace(maxPhotoHeight + 18f)

                val c = canvas!!
                var xPos = MARGIN_H + 8f
                var tallestDrawn = 0f
                bitmaps.take(2).forEachIndexed { idx, bmp ->
                    val scale = min(slotWidth / bmp.width.toFloat(), maxPhotoHeight / bmp.height.toFloat())
                    val drawW = (bmp.width * scale).coerceAtLeast(36f)
                    val drawH = (bmp.height * scale).coerceAtLeast(36f)
                    tallestDrawn = maxOf(tallestDrawn, drawH)

                    val destRect = RectF(xPos, cursorY, xPos + drawW, cursorY + drawH)
                    val srcRect = Rect(0, 0, bmp.width, bmp.height)
                    c.drawBitmap(bmp, srcRect, destRect, null)
                    strokePaint.color = colorBorder
                    strokePaint.strokeWidth = 0.8f
                    c.drawRect(destRect, strokePaint)
                    c.drawText("$captionPrefix ${idx + 1}", xPos, cursorY + drawH + 10f, smallMutedPaint)
                    xPos += slotWidth + gap
                }
                cursorY += tallestDrawn + 16f
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }

        val general = snapshot.generalSettings
        val resolvedTeacherName = general.resolvedTeacherName(teacherName).ifBlank { "Guru Pengampu" }

        // Start Page 1 and draw document header (with optional formal Madrasah Kop Surat)
        startNewPage()
        run {
            val c = canvas!!

            if (general.hasMadrasahHeader) {
                val kopTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorPrimary
                    textSize = 13.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val kopSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorTextPrimary
                    textSize = 8.8f
                }
                val kopStartY = cursorY
                val logoBmp = decodeBase64Bitmap(general.logoBase64)
                val logoBoxSize = 48f
                var logoRightEdge = MARGIN_H

                if (logoBmp != null) {
                    try {
                        val scale = min(logoBoxSize / logoBmp.width.toFloat(), logoBoxSize / logoBmp.height.toFloat())
                        val drawW = (logoBmp.width * scale).coerceAtLeast(24f)
                        val drawH = (logoBmp.height * scale).coerceAtLeast(24f)
                        val left = MARGIN_H + (logoBoxSize - drawW) / 2f
                        val top = kopStartY + (logoBoxSize - drawH) / 2f
                        c.drawBitmap(
                            logoBmp,
                            Rect(0, 0, logoBmp.width, logoBmp.height),
                            RectF(left, top, left + drawW, top + drawH),
                            null
                        )
                        logoRightEdge = MARGIN_H + logoBoxSize + 10f
                    } finally {
                        if (!logoBmp.isRecycled) logoBmp.recycle()
                    }
                }

                val textAreaWidth = (pageWidth - MARGIN_H - logoRightEdge).roundToInt().coerceAtLeast(120)
                val textStartX = logoRightEdge
                var textY = kopStartY + 2f

                fun drawKopLine(text: String, paint: TextPaint, extraGap: Float = 2f) {
                    if (text.isBlank()) return
                    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textAreaWidth)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setLineSpacing(0f, 1.15f)
                        .setIncludePad(false)
                        .build()
                    c.save()
                    c.translate(textStartX, textY)
                    layout.draw(c)
                    c.restore()
                    textY += layout.height.toFloat() + extraGap
                }

                if (general.schoolName.isNotBlank()) {
                    drawKopLine(general.schoolName.uppercase(), kopTitlePaint, 3f)
                }
                if (general.schoolIdentifier.isNotBlank()) {
                    drawKopLine("NPSN / NSM: ${general.schoolIdentifier}", kopSubPaint, 2f)
                }
                if (general.schoolAddress.isNotBlank()) {
                    drawKopLine(general.schoolAddress, smallMutedPaint, 2f)
                }

                val kopBottomY = maxOf(textY + 4f, if (logoRightEdge > MARGIN_H) kopStartY + logoBoxSize + 4f else textY + 4f)
                strokePaint.color = colorPrimary
                strokePaint.strokeWidth = 1.8f
                c.drawLine(MARGIN_H, kopBottomY, pageWidth - MARGIN_H, kopBottomY, strokePaint)
                strokePaint.strokeWidth = 0.6f
                c.drawLine(MARGIN_H, kopBottomY + 2.6f, pageWidth - MARGIN_H, kopBottomY + 2.6f, strokePaint)
                cursorY = kopBottomY + 14f
            } else {
                // Top accent bar when Kop Surat is not yet configured
                fillPaint.color = colorPrimary
                c.drawRect(MARGIN_H, cursorY, pageWidth - MARGIN_H, cursorY + 4f, fillPaint)
                cursorY += 16f
            }

            c.drawText("JURNAL MENGAJAR GURU & REKAP ABSENSI", MARGIN_H, cursorY, titlePaint)
            cursorY += 14f
            val periodSubtitle = general.displayAcademicPeriod
            c.drawText(
                if (periodSubtitle.isNotBlank()) {
                    "$periodSubtitle • Laporan terintegrasi pembelajaran & kehadiran siswa"
                } else {
                    "Laporan terintegrasi kegiatan pembelajaran dan kehadiran siswa"
                },
                MARGIN_H,
                cursorY,
                subtitlePaint
            )
            cursorY += 10f

            // Metadata card
            val subjectSummary = general.displaySubjectsSummary
            val classesSummary = general.displayClassesSummary
            val hasExtraMetaRow = subjectSummary.isNotBlank() || general.teacherNip.isNotBlank()
            val metaBoxHeight = if (hasExtraMetaRow) 56f else 42f
            val metaRect = RectF(MARGIN_H, cursorY, pageWidth - MARGIN_H, cursorY + metaBoxHeight)
            fillPaint.color = colorSurfaceMuted
            c.drawRoundRect(metaRect, 6f, 6f, fillPaint)
            strokePaint.color = colorBorder
            strokePaint.strokeWidth = 0.8f
            c.drawRoundRect(metaRect, 6f, 6f, strokePaint)

            val col2X = MARGIN_H + contentWidth * 0.54f
            val printedDate = JournalPhotoCodec.formatFullDate(System.currentTimeMillis())
            val resolvedClassLabel = if (
                classFilterLabel.equals("Semua Kelas", ignoreCase = true) &&
                classesSummary.isNotBlank()
            ) {
                classesSummary
            } else {
                classFilterLabel
            }

            c.drawText("Guru: $resolvedTeacherName", MARGIN_H + 10f, cursorY + 15f, bodyBoldPaint)
            if (hasExtraMetaRow) {
                val mapelText = subjectSummary.ifBlank { "-" }
                c.drawText("Mapel: $mapelText", MARGIN_H + 10f, cursorY + 30f, bodyPaint)
                c.drawText("Kelas: $resolvedClassLabel", MARGIN_H + 10f, cursorY + 45f, bodyPaint)
                val nipLabel = if (general.teacherNip.isNotBlank()) "NIP Guru: ${general.teacherNip}" else "Dicetak: $printedDate"
                c.drawText(nipLabel, col2X, cursorY + 15f, bodyPaint)
                c.drawText(
                    if (general.teacherNip.isNotBlank()) "Dicetak: $printedDate" else "Total Entri: ${journals.size} jurnal • ${paperSize.shortLabel}",
                    col2X,
                    cursorY + 30f,
                    bodyPaint
                )
                if (general.teacherNip.isNotBlank()) {
                    c.drawText("Total Entri: ${journals.size} jurnal • ${paperSize.shortLabel}", col2X, cursorY + 45f, bodyPaint)
                }
            } else {
                c.drawText("Kelas: $resolvedClassLabel", MARGIN_H + 10f, cursorY + 31f, bodyPaint)
                c.drawText("Dicetak: $printedDate", col2X, cursorY + 15f, bodyPaint)
                c.drawText("Total Entri: ${journals.size} jurnal • ${paperSize.shortLabel}", col2X, cursorY + 31f, bodyPaint)
            }

            cursorY += metaBoxHeight + 12f
        }

        if (journals.isEmpty()) {
            drawWrappedText(
                text = "Belum ada data jurnal guru pada filter kelas ini.",
                paint = subtitlePaint,
                x = MARGIN_H,
                width = contentWidth
            )
        } else {
            journals.forEachIndexed { idx, journal ->
                val summary = snapshot.attendanceSummaryFor(journal.dateMillis, journal.className)
                // Ensure enough space for at least the entry banner + material + attendance strip
                ensureSpace(150f)

                val c = canvas!!
                // Entry Banner
                val bannerHeight = 24f
                val bannerRect = RectF(MARGIN_H, cursorY, pageWidth - MARGIN_H, cursorY + bannerHeight)
                fillPaint.color = colorPrimaryLight
                c.drawRoundRect(bannerRect, 5f, 5f, fillPaint)
                strokePaint.color = colorPrimary
                strokePaint.strokeWidth = 0.9f
                c.drawRoundRect(bannerRect, 5f, 5f, strokePaint)

                val headerLeft = "#${idx + 1}  ${JournalPhotoCodec.formatFullDate(journal.dateMillis)}"
                val headerRight = "${journal.className}  •  Jam ke- ${journal.lessonHour}"
                c.drawText(headerLeft, MARGIN_H + 8f, cursorY + 15.5f, sectionHeaderPaint)
                val rightWidth = sectionHeaderPaint.measureText(headerRight)
                c.drawText(headerRight, pageWidth - MARGIN_H - 8f - rightWidth, cursorY + 15.5f, sectionHeaderPaint)
                cursorY += bannerHeight + 8f

                // Materi Pembelajaran
                drawWrappedText(
                    text = "Materi: ${journal.material}",
                    paint = bodyBoldPaint,
                    x = MARGIN_H + 4f,
                    width = contentWidth - 8f
                )
                cursorY += 5f

                // Kegiatan Pembelajaran
                val activityText = journal.activity.ifBlank { "-" }
                drawWrappedText(
                    text = "Kegiatan: $activityText",
                    paint = bodyPaint,
                    x = MARGIN_H + 4f,
                    width = contentWidth - 8f
                )
                cursorY += 5f
                if (journal.activityPhotos.isNotEmpty()) {
                    drawPhotoRow(journal.activityPhotos, "Lampiran Kegiatan")
                }

                // Synced Attendance Summary Box
                ensureSpace(64f)
                val attCanvas = canvas!!
                val attTitle = if (summary.hasData) {
                    "Rekap Absensi Tersinkron (${summary.recordedCount}/${summary.totalStudents} siswa tercatat):"
                } else {
                    "Rekap Absensi Tersinkron: Belum ada data absensi untuk kelas & tanggal ini."
                }
                val attTitlePaint = TextPaint(sectionHeaderPaint).apply {
                    color = colorSecondary
                    textSize = 9f
                }
                attCanvas.drawText(attTitle, MARGIN_H + 4f, cursorY + 9f, attTitlePaint)
                cursorY += 14f

                if (summary.hasData) {
                    val boxH = 30f
                    val colW = (contentWidth - 8f) / 5f
                    val cells = listOf(
                        Triple("Hadir", summary.hadirCount, colorHadirBg to colorHadirFg),
                        Triple("Terlambat", summary.terlambatCount, colorTelatBg to colorTelatFg),
                        Triple("Izin", summary.izinCount, colorIzinBg to colorIzinFg),
                        Triple("Sakit", summary.sakitCount, colorSakitBg to colorSakitFg),
                        Triple("Alpha", summary.alphaCount, colorAlphaBg to colorAlphaFg)
                    )
                    cells.forEachIndexed { cellIdx, (label, count, colors) ->
                        val left = MARGIN_H + 4f + cellIdx * colW
                        val rect = RectF(left + 1.5f, cursorY, left + colW - 1.5f, cursorY + boxH)
                        fillPaint.color = colors.first
                        attCanvas.drawRoundRect(rect, 4f, 4f, fillPaint)
                        strokePaint.color = colors.second
                        strokePaint.strokeWidth = 0.5f
                        attCanvas.drawRoundRect(rect, 4f, 4f, strokePaint)

                        val lblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = colors.second
                            textSize = 7.8f
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = colors.second
                            textSize = 11f
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        }
                        val lblW = lblPaint.measureText(label)
                        val valText = count.toString()
                        val valW = valPaint.measureText(valText)
                        attCanvas.drawText(label, rect.centerX() - lblW / 2f, cursorY + 11f, lblPaint)
                        attCanvas.drawText(valText, rect.centerX() - valW / 2f, cursorY + 24.5f, valPaint)
                    }
                    cursorY += boxH + 6f

                    val highlights = summary.highlightDetails
                    if (highlights.isNotEmpty()) {
                        val detailLines = highlights.joinToString("\n") { rec ->
                            val noteSuffix = if (rec.notes.isNotBlank()) " — Catatan: ${rec.notes}" else ""
                            "• ${rec.studentName} (${rec.statusEnum.label})$noteSuffix"
                        }
                        drawWrappedText(
                            text = "Rincian Ketidakhadiran / Catatan Siswa:\n$detailLines",
                            paint = smallMutedPaint,
                            x = MARGIN_H + 8f,
                            width = contentWidth - 16f,
                            lineSpacingMult = 1.18f
                        )
                        cursorY += 4f
                    } else {
                        drawWrappedText(
                            text = "Seluruh siswa tercatat hadir tanpa catatan khusus.",
                            paint = smallMutedPaint,
                            x = MARGIN_H + 8f,
                            width = contentWidth - 16f
                        )
                        cursorY += 4f
                    }
                } else {
                    cursorY += 2f
                }

                // Catatan Guru
                if (journal.notes.isNotBlank() || journal.notesPhotos.isNotEmpty()) {
                    if (journal.notes.isNotBlank()) {
                        drawWrappedText(
                            text = "Catatan Guru: ${journal.notes}",
                            paint = bodyPaint,
                            x = MARGIN_H + 4f,
                            width = contentWidth - 8f
                        )
                        cursorY += 5f
                    }
                    if (journal.notesPhotos.isNotEmpty()) {
                        drawPhotoRow(journal.notesPhotos, "Lampiran Catatan")
                    }
                }

                // Entry separator
                cursorY += 4f
                val sepCanvas = canvas!!
                strokePaint.color = colorBorder
                strokePaint.strokeWidth = 0.6f
                sepCanvas.drawLine(MARGIN_H, cursorY, pageWidth - MARGIN_H, cursorY, strokePaint)
                cursorY += 12f
            }
        }

        // Formal Signature Block at the end
        ensureSpace(110f)
        run {
            val c = canvas!!
            cursorY += 8f
            val leftCenter = MARGIN_H + contentWidth * 0.24f
            val rightCenter = MARGIN_H + contentWidth * 0.76f
            val todayText = JournalPhotoCodec.formatFullDate(System.currentTimeMillis())

            fun drawCentered(text: String, centerX: Float, y: Float, paint: TextPaint) {
                val w = paint.measureText(text)
                c.drawText(text, centerX - w / 2f, y, paint)
            }

            val principalDisplay = general.principalName.ifBlank { "( __________________________ )" }
            val singleOrSummarySubject = general.displaySubjectsSummary
            val teacherRoleLabel = if (singleOrSummarySubject.isNotBlank() && singleOrSummarySubject.length <= 28) {
                "Guru $singleOrSummarySubject"
            } else {
                "Guru Mata Pelajaran"
            }

            drawCentered("Mengetahui,", leftCenter, cursorY, bodyPaint)
            drawCentered("Kepala Madrasah", leftCenter, cursorY + 13f, bodyBoldPaint)
            drawCentered(principalDisplay, leftCenter, cursorY + 62f, if (general.principalName.isNotBlank()) bodyBoldPaint else bodyPaint)
            if (general.principalNip.isNotBlank()) {
                drawCentered("NIP. ${general.principalNip}", leftCenter, cursorY + 75f, smallMutedPaint)
            }

            drawCentered(todayText, rightCenter, cursorY, bodyPaint)
            drawCentered(teacherRoleLabel, rightCenter, cursorY + 13f, bodyBoldPaint)
            drawCentered(resolvedTeacherName, rightCenter, cursorY + 62f, bodyBoldPaint)
            if (general.teacherNip.isNotBlank()) {
                drawCentered("NIP. ${general.teacherNip}", rightCenter, cursorY + 75f, smallMutedPaint)
            }
        }

        currentPage?.let { page ->
            canvas?.let { drawFooter(it, pageNumber) }
            document.finishPage(page)
        }

        return document
    }

    suspend fun writePdfToUri(
        context: Context,
        uri: Uri,
        teacherName: String,
        classFilterLabel: String,
        journals: List<TeacherJournal>,
        snapshot: GradebookSnapshot,
        paperSize: PdfPaperSize
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val pdf = generatePdf(
                teacherName = teacherName,
                classFilterLabel = classFilterLabel,
                journals = journals,
                snapshot = snapshot,
                paperSize = paperSize
            )
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    pdf.writeTo(out)
                    out.flush()
                } ?: error("Tidak dapat membuka file tujuan untuk menyimpan PDF.")
            } finally {
                pdf.close()
            }
        }
    }

    fun printJournalPdf(
        context: Context,
        jobName: String,
        teacherName: String,
        classFilterLabel: String,
        journals: List<TeacherJournal>,
        snapshot: GradebookSnapshot,
        paperSize: PdfPaperSize
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Layanan cetak Android tidak tersedia di perangkat ini.")

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(suggestedFileName(classFilterLabel, paperSize))
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (cancellationSignal?.isCanceled == true || destination == null) {
                    callback?.onWriteCancelled()
                    return
                }
                val pdf = generatePdf(
                    teacherName = teacherName,
                    classFilterLabel = classFilterLabel,
                    journals = journals,
                    snapshot = snapshot,
                    paperSize = paperSize
                )
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdf.writeTo(out)
                        out.flush()
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.localizedMessage ?: "Gagal menulis dokumen PDF")
                } finally {
                    pdf.close()
                }
            }
        }

        val attributes = PrintAttributes.Builder()
            .setMediaSize(paperSize.mediaSize)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        printManager.print(jobName, adapter, attributes)
    }

    private fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}
