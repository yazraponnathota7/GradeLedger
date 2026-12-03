package com.example.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.AcademicYearWithSemesters
import com.example.data.SemesterWithSubjects
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater
import kotlin.math.max

object AcademicPdfExporter {

    private const val A4_SHORT = 595
    private const val A4_LONG = 842

    private const val colorYellowHeader = 0xFFFEF9C3.toInt()
    private const val colorSubHeader = 0xFFE2E8F0.toInt()
    private const val colorLimeSubject = 0xFFDCFCE7.toInt()
    private const val colorWhite = 0xFFFFFFFF.toInt()
    private const val colorIndigo = 0xFF4F46E5.toInt()
    private const val colorIndigoSoft = 0xFFEEF2FF.toInt()
    private const val colorSlate900 = 0xFF0F172A.toInt()
    private const val colorSlate600 = 0xFF475569.toInt()
    private const val colorSlate400 = 0xFF94A3B8.toInt()
    private const val colorBorder = 0xFF475569.toInt()
    private const val colorEmeraldDark = 0xFF047857.toInt()
    private const val colorAmberBg = 0xFFFEF3C7.toInt()
    private const val colorAmberText = 0xFFB45309.toInt()

    fun exportSingleSemester(
        yearTitle: String,
        semester: SemesterWithSubjects
    ): ByteArray {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(A4_SHORT, A4_LONG, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val margin = 34f
        val contentWidth = A4_SHORT - margin * 2

        // Top-right Academic Year title
        val rightTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorSlate600
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(yearTitle, A4_SHORT - margin, margin + 12f, rightTitlePaint)

        val leftTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorIndigo
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText("ACADEMIC REPORT", margin, margin + 12f, leftTitlePaint)

        drawSemesterBlock(
            canvas = canvas,
            semester = semester,
            x = margin,
            y = margin + 28f,
            width = contentWidth,
            alignedTheoryCount = max(1, semester.theorySubjects.size),
            rowHeight = 23f
        )

        doc.finishPage(page)
        return writePdf(doc)
    }

    fun exportAcademicYear(year: AcademicYearWithSemesters): ByteArray {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(A4_LONG, A4_SHORT, 1).create()
        val page = doc.startPage(pageInfo)

        renderYearLandscapePage(
            canvas = page.canvas,
            year = year,
            cgpaBanner = null,
            pageNumber = 1,
            totalPages = 1
        )

        doc.finishPage(page)
        return writePdf(doc)
    }

    fun exportAllAcademicYears(
        years: List<AcademicYearWithSemesters>,
        cgpa: Double?
    ): ByteArray {
        val doc = PdfDocument()
        val totalPages = max(1, years.size)

        if (years.isEmpty()) {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_LONG, A4_SHORT, 1).create()
            val page = doc.startPage(pageInfo)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorSlate900
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            page.canvas.drawText("ACADEMIC PERFORMANCE", A4_LONG / 2f, 120f, paint)
            doc.finishPage(page)
            return writePdf(doc)
        }

        years.forEachIndexed { idx, ay ->
            val pageInfo = PdfDocument.PageInfo.Builder(A4_LONG, A4_SHORT, idx + 1).create()
            val page = doc.startPage(pageInfo)
            val cgpaText = cgpa?.let { formatGpa(it) } ?: "—"
            renderYearLandscapePage(
                canvas = page.canvas,
                year = ay,
                cgpaBanner = if (idx == 0) "OVERALL CGPA: $cgpaText" else "Overall CGPA: $cgpaText",
                pageNumber = idx + 1,
                totalPages = totalPages
            )
            doc.finishPage(page)
        }

        return writePdf(doc)
    }

    private fun renderYearLandscapePage(
        canvas: Canvas,
        year: AcademicYearWithSemesters,
        cgpaBanner: String?,
        pageNumber: Int,
        totalPages: Int
    ) {
        val margin = 26f
        val pageWidth = A4_LONG.toFloat()
        val pageHeight = A4_SHORT.toFloat()

        // Centered top banner ACADEMIC PERFORMANCE + AY subtitle
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorIndigoSoft
            style = Paint.Style.FILL
        }
        val bannerRect = RectF(margin, margin, pageWidth - margin, margin + 46f)
        canvas.drawRoundRect(bannerRect, 6f, 6f, bannerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorSlate900
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("ACADEMIC PERFORMANCE", pageWidth / 2f, margin + 20f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorIndigo
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(year.year.title, pageWidth / 2f, margin + 37f, subtitlePaint)

        if (cgpaBanner != null) {
            val cgpaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorEmeraldDark
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(cgpaBanner, pageWidth - margin - 12f, margin + 27f, cgpaPaint)
        }

        val gap = 18f
        val blockWidth = (pageWidth - margin * 2 - gap) / 2f
        val contentTop = margin + 58f
        val availableHeight = pageHeight - contentTop - 26f

        val maxTheory = maxOf(1, year.sem1.theorySubjects.size, year.sem2.theorySubjects.size)
        val maxLabs = max(year.sem1.labSubjects.size, year.sem2.labSubjects.size)
        val totalRowsNeeded = 2 + maxTheory + 1 + 1 + 2 + maxTheory + maxLabs // headers + mid + total + spacer + results
        val rowHeight = (availableHeight / totalRowsNeeded.toFloat()).coerceIn(14f, 21f)

        drawSemesterBlock(
            canvas = canvas,
            semester = year.sem1,
            x = margin,
            y = contentTop,
            width = blockWidth,
            alignedTheoryCount = maxTheory,
            rowHeight = rowHeight
        )

        drawSemesterBlock(
            canvas = canvas,
            semester = year.sem2,
            x = margin + blockWidth + gap,
            y = contentTop,
            width = blockWidth,
            alignedTheoryCount = maxTheory,
            rowHeight = rowHeight
        )

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorSlate400
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Page $pageNumber of $totalPages", pageWidth - margin, pageHeight - 10f, footerPaint)
    }

    private fun drawSemesterBlock(
        canvas: Canvas,
        semester: SemesterWithSubjects,
        x: Float,
        y: Float,
        width: Float,
        alignedTheoryCount: Int,
        rowHeight: Float
    ) {
        val wSub = width * 0.42f
        val wMid = width * 0.135f
        val wSgpa = width - wSub - (wMid * 3f)

        val colX = floatArrayOf(
            x,
            x + wSub,
            x + wSub + wMid,
            x + wSub + wMid * 2f,
            x + wSub + wMid * 3f
        )
        val colW = floatArrayOf(wSub, wMid, wMid, wMid, wSgpa)

        val semLabel = semester.semester.label
        val fontSize = (rowHeight * 0.46f).coerceIn(7.5f, 10f)

        var curY = y

        // 1. Soft yellow merged header bar (#FEF9C3) spanning across exam columns
        drawCell(
            canvas = canvas,
            x = colX[1],
            y = curY,
            w = wMid * 3f + wSgpa,
            h = rowHeight,
            bgColor = colorYellowHeader,
            text = semLabel,
            textColor = colorSlate900,
            textSize = fontSize + 1f,
            bold = true,
            align = Paint.Align.CENTER,
            borderWidth = 1.1f
        )
        curY += rowHeight

        // 2. Gray-blue sub-header row (#E2E8F0): [Blank] | MID-1 | MID-2 | MID-3 | SEM-1
        val subHeaders = arrayOf("", "MID-1", "MID-2", "MID-3", semLabel)
        for (c in 0..4) {
            drawCell(
                canvas = canvas,
                x = colX[c],
                y = curY,
                w = colW[c],
                h = rowHeight,
                bgColor = colorSubHeader,
                text = subHeaders[c],
                textColor = colorSlate900,
                textSize = fontSize,
                bold = true,
                align = Paint.Align.CENTER,
                borderWidth = 0.8f
            )
        }
        curY += rowHeight

        // 3. Theory subject rows + vertically merged SGPA cell
        val theoryTopY = curY
        val theory = semester.theorySubjects
        for (i in 0 until alignedTheoryCount) {
            val subj = theory.getOrNull(i)
            if (subj != null) {
                drawCell(
                    canvas = canvas,
                    x = colX[0],
                    y = curY,
                    w = colW[0],
                    h = rowHeight,
                    bgColor = colorLimeSubject,
                    text = subj.name.uppercase(),
                    textColor = colorSlate900,
                    textSize = fontSize,
                    bold = true,
                    align = Paint.Align.LEFT,
                    borderWidth = 0.8f
                )
                drawMarkCell(canvas, colX[1], curY, colW[1], rowHeight, subj.mid1, fontSize)
                drawMarkCell(canvas, colX[2], curY, colW[2], rowHeight, subj.mid2, fontSize)
                drawMarkCell(canvas, colX[3], curY, colW[3], rowHeight, subj.mid3, fontSize)
            } else {
                for (c in 0..3) {
                    drawCell(
                        canvas = canvas,
                        x = colX[c],
                        y = curY,
                        w = colW[c],
                        h = rowHeight,
                        bgColor = colorWhite,
                        text = "",
                        textColor = colorSlate900,
                        textSize = fontSize,
                        bold = false,
                        align = Paint.Align.CENTER,
                        borderWidth = 0.8f
                    )
                }
            }
            curY += rowHeight
        }

        // Vertically merged SGPA cell
        val sgpaText = semester.semester.sgpa?.let { formatGpa(it) } ?: "—"
        drawCell(
            canvas = canvas,
            x = colX[4],
            y = theoryTopY,
            w = colW[4],
            h = rowHeight * alignedTheoryCount,
            bgColor = colorWhite,
            text = sgpaText,
            textColor = colorEmeraldDark,
            textSize = (fontSize + 5f).coerceAtMost(16f),
            bold = true,
            align = Paint.Align.CENTER,
            borderWidth = 1.2f
        )

        // 4. TOTAL row
        drawCell(
            canvas = canvas,
            x = colX[0],
            y = curY,
            w = colW[0],
            h = rowHeight,
            bgColor = colorSubHeader,
            text = "TOTAL",
            textColor = colorSlate900,
            textSize = fontSize + 0.5f,
            bold = true,
            align = Paint.Align.LEFT,
            borderWidth = 1.1f
        )
        for (midIdx in 1..3) {
            drawCell(
                canvas = canvas,
                x = colX[midIdx],
                y = curY,
                w = colW[midIdx],
                h = rowHeight,
                bgColor = colorSubHeader,
                text = formatNumberClean(semester.midTotal(midIdx)),
                textColor = colorSlate900,
                textSize = fontSize + 0.5f,
                bold = true,
                align = Paint.Align.CENTER,
                borderWidth = 1.1f
            )
        }
        drawCell(
            canvas = canvas,
            x = colX[4],
            y = curY,
            w = colW[4],
            h = rowHeight,
            bgColor = colorSubHeader,
            text = "",
            textColor = colorSlate900,
            textSize = fontSize,
            bold = true,
            align = Paint.Align.CENTER,
            borderWidth = 1.1f
        )
        curY += rowHeight + (rowHeight * 0.45f)

        // 5. Semester Exam Results table
        drawCell(
            canvas = canvas,
            x = x,
            y = curY,
            w = width,
            h = rowHeight,
            bgColor = colorYellowHeader,
            text = "SEMESTER EXAM RESULTS",
            textColor = colorSlate900,
            textSize = fontSize,
            bold = true,
            align = Paint.Align.CENTER,
            borderWidth = 0.8f
        )
        curY += rowHeight

        val resSubjectW = wSub + wMid * 2f
        val resMarksW = wMid
        val resGradeW = wSgpa
        drawCell(canvas, x, curY, resSubjectW, rowHeight, colorSubHeader, "SUBJECT", colorSlate900, fontSize, true, Paint.Align.LEFT, 0.8f)
        drawCell(canvas, x + resSubjectW, curY, resMarksW, rowHeight, colorSubHeader, "SEM MARKS", colorSlate900, fontSize, true, Paint.Align.CENTER, 0.8f)
        drawCell(canvas, x + resSubjectW + resMarksW, curY, resGradeW, rowHeight, colorSubHeader, "GRADE", colorSlate900, fontSize, true, Paint.Align.CENTER, 0.8f)
        curY += rowHeight

        theory.forEach { subj ->
            val marksDisplay = subj.semMarks.trim().ifBlank { "—" }
            val gradeDisplay = subj.grade.trim().ifBlank { "—" }
            drawCell(canvas, x, curY, resSubjectW, rowHeight, colorLimeSubject, subj.name.uppercase(), colorSlate900, fontSize, true, Paint.Align.LEFT, 0.8f)
            drawCell(
                canvas,
                x + resSubjectW,
                curY,
                resMarksW,
                rowHeight,
                colorWhite,
                marksDisplay,
                if (marksDisplay == "—") colorSlate400 else colorSlate900,
                fontSize,
                false,
                Paint.Align.CENTER,
                0.8f
            )
            drawCell(
                canvas,
                x + resSubjectW + resMarksW,
                curY,
                resGradeW,
                rowHeight,
                colorWhite,
                gradeDisplay,
                if (gradeDisplay == "—") colorSlate400 else colorIndigo,
                fontSize,
                gradeDisplay != "—",
                Paint.Align.CENTER,
                0.8f
            )
            curY += rowHeight
        }

        semester.labSubjects.forEach { lab ->
            val gradeDisplay = lab.grade.trim().ifBlank { "—" }
            drawCell(canvas, x, curY, resSubjectW, rowHeight, colorLimeSubject, "${lab.name.uppercase()} (LAB)", colorSlate900, fontSize, true, Paint.Align.LEFT, 0.8f)
            drawCell(canvas, x + resSubjectW, curY, resMarksW, rowHeight, colorWhite, "—", colorSlate400, fontSize, false, Paint.Align.CENTER, 0.8f)
            drawCell(
                canvas,
                x + resSubjectW + resMarksW,
                curY,
                resGradeW,
                rowHeight,
                colorWhite,
                gradeDisplay,
                if (gradeDisplay == "—") colorSlate400 else colorIndigo,
                fontSize,
                gradeDisplay != "—",
                Paint.Align.CENTER,
                0.8f
            )
            curY += rowHeight
        }
    }

    private fun drawMarkCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        raw: String,
        fontSize: Float
    ) {
        val clean = raw.trim()
        when {
            clean.equals("AB", ignoreCase = true) -> {
                drawCell(canvas, x, y, w, h, colorAmberBg, "AB", colorAmberText, fontSize, true, Paint.Align.CENTER, 0.8f)
            }
            clean.isNotEmpty() -> {
                drawCell(canvas, x, y, w, h, colorWhite, clean, colorSlate900, fontSize, false, Paint.Align.CENTER, 0.8f)
            }
            else -> {
                drawCell(canvas, x, y, w, h, colorWhite, "—", colorSlate400, fontSize, false, Paint.Align.CENTER, 0.8f)
            }
        }
    }

    private fun drawCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        bgColor: Int,
        text: String,
        textColor: Int,
        textSize: Float,
        bold: Boolean,
        align: Paint.Align,
        borderWidth: Float
    ) {
        val fillPaint = Paint().apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(x, y, x + w, y + h, fillPaint)

        val strokePaint = Paint().apply {
            color = colorBorder
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
        }
        canvas.drawRect(x, y, x + w, y + h, strokePaint)

        if (text.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                this.textSize = textSize
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                textAlign = align
            }
            val fm = textPaint.fontMetrics
            val baseline = y + (h / 2f) - ((fm.ascent + fm.descent) / 2f)

            val pad = 5f
            val maxTextWidth = (w - pad * 2).coerceAtLeast(10f)
            var display = text
            if (textPaint.measureText(display) > maxTextWidth) {
                while (display.length > 3 && textPaint.measureText("$display…") > maxTextWidth) {
                    display = display.dropLast(1)
                }
                display = "$display…"
            }

            val textX = when (align) {
                Paint.Align.LEFT -> x + pad
                Paint.Align.RIGHT -> x + w - pad
                Paint.Align.CENTER -> x + w / 2f
            }
            canvas.drawText(display, textX, baseline, textPaint)
        }
    }

    private fun writePdf(doc: PdfDocument): ByteArray {
        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        return baos.toByteArray()
    }

    // =========================================================================
    // Compact Built-In Helvetica PDF 1.4 Export (for EmailJS < 50 KB Budget)
    // =========================================================================

    fun exportCompactSingleSemester(
        yearTitle: String,
        semester: SemesterWithSubjects
    ): ByteArray {
        val stream = CompactPdfStream(A4_SHORT.toFloat(), A4_LONG.toFloat())
        val margin = 34f
        val contentWidth = A4_SHORT - margin * 2

        stream.drawText("ACADEMIC REPORT", margin, margin + 12f, 13f, colorIndigo, bold = true, PdfAlign.LEFT)
        stream.drawText(yearTitle, A4_SHORT - margin, margin + 12f, 11f, colorSlate600, bold = true, PdfAlign.RIGHT)

        drawCompactSemesterBlock(
            stream = stream,
            semester = semester,
            x = margin,
            y = margin + 28f,
            width = contentWidth,
            alignedTheoryCount = max(1, semester.theorySubjects.size),
            rowHeight = 23f
        )

        return buildCompactPdfDocument(
            pageWidth = A4_SHORT,
            pageHeight = A4_LONG,
            pageStreams = listOf(stream.toCompressedBytes())
        )
    }

    fun exportCompactAcademicYear(year: AcademicYearWithSemesters): ByteArray {
        val stream = CompactPdfStream(A4_LONG.toFloat(), A4_SHORT.toFloat())
        renderCompactYearLandscapePage(
            stream = stream,
            year = year,
            cgpaBanner = null,
            pageNumber = 1,
            totalPages = 1
        )
        return buildCompactPdfDocument(
            pageWidth = A4_LONG,
            pageHeight = A4_SHORT,
            pageStreams = listOf(stream.toCompressedBytes())
        )
    }

    fun exportCompactAllAcademicYears(
        years: List<AcademicYearWithSemesters>,
        cgpa: Double?
    ): ByteArray {
        if (years.isEmpty()) {
            val emptyStream = CompactPdfStream(A4_LONG.toFloat(), A4_SHORT.toFloat())
            emptyStream.drawText("ACADEMIC PERFORMANCE", A4_LONG / 2f, 120f, 16f, colorSlate900, bold = true, PdfAlign.CENTER)
            emptyStream.drawText("No academic records found.", A4_LONG / 2f, 148f, 11f, colorSlate600, bold = false, PdfAlign.CENTER)
            return buildCompactPdfDocument(
                pageWidth = A4_LONG,
                pageHeight = A4_SHORT,
                pageStreams = listOf(emptyStream.toCompressedBytes())
            )
        }

        val totalPages = years.size
        val cgpaText = cgpa?.let { formatGpa(it) } ?: "0.00"
        val streams = years.mapIndexed { idx, ay ->
            val pageStream = CompactPdfStream(A4_LONG.toFloat(), A4_SHORT.toFloat())
            renderCompactYearLandscapePage(
                stream = pageStream,
                year = ay,
                cgpaBanner = if (idx == 0) "OVERALL CGPA: $cgpaText" else "Overall CGPA: $cgpaText",
                pageNumber = idx + 1,
                totalPages = totalPages
            )
            pageStream.toCompressedBytes()
        }

        return buildCompactPdfDocument(
            pageWidth = A4_LONG,
            pageHeight = A4_SHORT,
            pageStreams = streams
        )
    }

    private fun renderCompactYearLandscapePage(
        stream: CompactPdfStream,
        year: AcademicYearWithSemesters,
        cgpaBanner: String?,
        pageNumber: Int,
        totalPages: Int
    ) {
        val margin = 26f
        val pageWidth = A4_LONG.toFloat()
        val pageHeight = A4_SHORT.toFloat()

        stream.fillRect(margin, margin, pageWidth - margin * 2, 46f, colorIndigoSoft)
        stream.drawText("ACADEMIC PERFORMANCE", pageWidth / 2f, margin + 20f, 14.5f, colorSlate900, bold = true, PdfAlign.CENTER)
        stream.drawText(year.year.title, pageWidth / 2f, margin + 37f, 11f, colorIndigo, bold = true, PdfAlign.CENTER)

        if (cgpaBanner != null) {
            stream.drawText(cgpaBanner, pageWidth - margin - 12f, margin + 27f, 11f, colorEmeraldDark, bold = true, PdfAlign.RIGHT)
        }

        val gap = 18f
        val blockWidth = (pageWidth - margin * 2 - gap) / 2f
        val contentTop = margin + 58f
        val availableHeight = pageHeight - contentTop - 26f

        val maxTheory = maxOf(1, year.sem1.theorySubjects.size, year.sem2.theorySubjects.size)
        val maxLabs = max(year.sem1.labSubjects.size, year.sem2.labSubjects.size)
        val totalRowsNeeded = 2 + maxTheory + 1 + 1 + 2 + maxTheory + maxLabs
        val rowHeight = (availableHeight / totalRowsNeeded.toFloat()).coerceIn(14f, 21f)

        drawCompactSemesterBlock(
            stream = stream,
            semester = year.sem1,
            x = margin,
            y = contentTop,
            width = blockWidth,
            alignedTheoryCount = maxTheory,
            rowHeight = rowHeight
        )
        drawCompactSemesterBlock(
            stream = stream,
            semester = year.sem2,
            x = margin + blockWidth + gap,
            y = contentTop,
            width = blockWidth,
            alignedTheoryCount = maxTheory,
            rowHeight = rowHeight
        )

        stream.drawText(
            "Page $pageNumber of $totalPages",
            pageWidth - margin,
            pageHeight - 10f,
            8.5f,
            colorSlate400,
            bold = false,
            PdfAlign.RIGHT
        )
    }

    private fun drawCompactSemesterBlock(
        stream: CompactPdfStream,
        semester: SemesterWithSubjects,
        x: Float,
        y: Float,
        width: Float,
        alignedTheoryCount: Int,
        rowHeight: Float
    ) {
        val wSub = width * 0.42f
        val wMid = width * 0.135f
        val wSgpa = width - wSub - (wMid * 3f)

        val colX = floatArrayOf(
            x,
            x + wSub,
            x + wSub + wMid,
            x + wSub + wMid * 2f,
            x + wSub + wMid * 3f
        )
        val colW = floatArrayOf(wSub, wMid, wMid, wMid, wSgpa)
        val semLabel = semester.semester.label
        val fontSize = (rowHeight * 0.46f).coerceIn(7.5f, 10f)
        var curY = y

        stream.drawCell(colX[1], curY, wMid * 3f + wSgpa, rowHeight, colorYellowHeader, semLabel, colorSlate900, fontSize + 1f, true, PdfAlign.CENTER, 1.1f)
        curY += rowHeight

        val subHeaders = arrayOf("", "MID-1", "MID-2", "MID-3", semLabel)
        for (c in 0..4) {
            stream.drawCell(colX[c], curY, colW[c], rowHeight, colorSubHeader, subHeaders[c], colorSlate900, fontSize, true, PdfAlign.CENTER, 0.8f)
        }
        curY += rowHeight

        val theoryTopY = curY
        val theory = semester.theorySubjects
        for (i in 0 until alignedTheoryCount) {
            val subj = theory.getOrNull(i)
            if (subj != null) {
                stream.drawCell(colX[0], curY, colW[0], rowHeight, colorLimeSubject, subj.name.uppercase(), colorSlate900, fontSize, true, PdfAlign.LEFT, 0.8f)
                drawCompactMarkCell(stream, colX[1], curY, colW[1], rowHeight, subj.mid1, fontSize)
                drawCompactMarkCell(stream, colX[2], curY, colW[2], rowHeight, subj.mid2, fontSize)
                drawCompactMarkCell(stream, colX[3], curY, colW[3], rowHeight, subj.mid3, fontSize)
            } else {
                for (c in 0..3) {
                    stream.drawCell(colX[c], curY, colW[c], rowHeight, colorWhite, "", colorSlate900, fontSize, false, PdfAlign.CENTER, 0.8f)
                }
            }
            curY += rowHeight
        }

        val sgpaText = semester.semester.sgpa?.let { formatGpa(it) } ?: "-"
        stream.drawCell(colX[4], theoryTopY, colW[4], rowHeight * alignedTheoryCount, colorWhite, sgpaText, colorEmeraldDark, (fontSize + 5f).coerceAtMost(16f), true, PdfAlign.CENTER, 1.2f)

        stream.drawCell(colX[0], curY, colW[0], rowHeight, colorSubHeader, "TOTAL", colorSlate900, fontSize + 0.5f, true, PdfAlign.LEFT, 1.1f)
        for (midIdx in 1..3) {
            stream.drawCell(colX[midIdx], curY, colW[midIdx], rowHeight, colorSubHeader, formatNumberClean(semester.midTotal(midIdx)), colorSlate900, fontSize + 0.5f, true, PdfAlign.CENTER, 1.1f)
        }
        stream.drawCell(colX[4], curY, colW[4], rowHeight, colorSubHeader, "", colorSlate900, fontSize, true, PdfAlign.CENTER, 1.1f)
        curY += rowHeight + (rowHeight * 0.45f)

        stream.drawCell(x, curY, width, rowHeight, colorYellowHeader, "SEMESTER EXAM RESULTS", colorSlate900, fontSize, true, PdfAlign.CENTER, 0.8f)
        curY += rowHeight

        val resSubjectW = wSub + wMid * 2f
        val resMarksW = wMid
        val resGradeW = wSgpa
        stream.drawCell(x, curY, resSubjectW, rowHeight, colorSubHeader, "SUBJECT", colorSlate900, fontSize, true, PdfAlign.LEFT, 0.8f)
        stream.drawCell(x + resSubjectW, curY, resMarksW, rowHeight, colorSubHeader, "SEM MARKS", colorSlate900, fontSize, true, PdfAlign.CENTER, 0.8f)
        stream.drawCell(x + resSubjectW + resMarksW, curY, resGradeW, rowHeight, colorSubHeader, "GRADE", colorSlate900, fontSize, true, PdfAlign.CENTER, 0.8f)
        curY += rowHeight

        theory.forEach { subj ->
            val marksDisplay = subj.semMarks.trim().ifBlank { "-" }
            val gradeDisplay = subj.grade.trim().ifBlank { "-" }
            stream.drawCell(x, curY, resSubjectW, rowHeight, colorLimeSubject, subj.name.uppercase(), colorSlate900, fontSize, true, PdfAlign.LEFT, 0.8f)
            stream.drawCell(x + resSubjectW, curY, resMarksW, rowHeight, colorWhite, marksDisplay, if (marksDisplay == "-") colorSlate400 else colorSlate900, fontSize, false, PdfAlign.CENTER, 0.8f)
            stream.drawCell(x + resSubjectW + resMarksW, curY, resGradeW, rowHeight, colorWhite, gradeDisplay, if (gradeDisplay == "-") colorSlate400 else colorIndigo, fontSize, gradeDisplay != "-", PdfAlign.CENTER, 0.8f)
            curY += rowHeight
        }

        semester.labSubjects.forEach { lab ->
            val gradeDisplay = lab.grade.trim().ifBlank { "-" }
            stream.drawCell(x, curY, resSubjectW, rowHeight, colorLimeSubject, "${lab.name.uppercase()} (LAB)", colorSlate900, fontSize, true, PdfAlign.LEFT, 0.8f)
            stream.drawCell(x + resSubjectW, curY, resMarksW, rowHeight, colorWhite, "-", colorSlate400, fontSize, false, PdfAlign.CENTER, 0.8f)
            stream.drawCell(x + resSubjectW + resMarksW, curY, resGradeW, rowHeight, colorWhite, gradeDisplay, if (gradeDisplay == "-") colorSlate400 else colorIndigo, fontSize, gradeDisplay != "-", PdfAlign.CENTER, 0.8f)
            curY += rowHeight
        }
    }

    private fun drawCompactMarkCell(
        stream: CompactPdfStream,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        raw: String,
        fontSize: Float
    ) {
        val clean = raw.trim()
        when {
            clean.equals("AB", ignoreCase = true) -> {
                stream.drawCell(x, y, w, h, colorAmberBg, "AB", colorAmberText, fontSize, true, PdfAlign.CENTER, 0.8f)
            }
            clean.isNotEmpty() -> {
                stream.drawCell(x, y, w, h, colorWhite, clean, colorSlate900, fontSize, false, PdfAlign.CENTER, 0.8f)
            }
            else -> {
                stream.drawCell(x, y, w, h, colorWhite, "-", colorSlate400, fontSize, false, PdfAlign.CENTER, 0.8f)
            }
        }
    }

    private enum class PdfAlign { LEFT, CENTER, RIGHT }

    private class CompactPdfStream(
        private val pageWidth: Float,
        private val pageHeight: Float
    ) {
        private val ops = StringBuilder()

        fun fillRect(x: Float, topY: Float, w: Float, h: Float, bgColor: Int) {
            val yBottom = pageHeight - topY - h
            ops.append(rgbFill(bgColor))
                .append(fmt(x)).append(' ').append(fmt(yBottom)).append(' ')
                .append(fmt(w)).append(' ').append(fmt(h)).append(" re f\n")
        }

        fun drawCell(
            x: Float,
            topY: Float,
            w: Float,
            h: Float,
            bgColor: Int,
            text: String,
            textColor: Int,
            textSize: Float,
            bold: Boolean,
            align: PdfAlign,
            borderWidth: Float
        ) {
            val yBottom = pageHeight - topY - h
            ops.append(rgbFill(bgColor))
                .append(rgbStroke(colorBorder))
                .append(fmt(borderWidth)).append(" w\n")
                .append(fmt(x)).append(' ').append(fmt(yBottom)).append(' ')
                .append(fmt(w)).append(' ').append(fmt(h)).append(" re B\n")

            if (text.isNotEmpty()) {
                val pad = 5f
                val maxW = (w - pad * 2f).coerceAtLeast(10f)
                val fitted = fitText(text, textSize, bold, maxW)
                val estWidth = estimateTextWidth(fitted, textSize, bold)
                val textX = when (align) {
                    PdfAlign.LEFT -> x + pad
                    PdfAlign.CENTER -> x + (w - estWidth) / 2f
                    PdfAlign.RIGHT -> x + w - pad - estWidth
                }
                val baseline = topY + (h / 2f) + (textSize * 0.34f)
                drawText(fitted, textX, baseline, textSize, textColor, bold, PdfAlign.LEFT)
            }
        }

        fun drawText(
            text: String,
            x: Float,
            baselineTopY: Float,
            textSize: Float,
            textColor: Int,
            bold: Boolean,
            align: PdfAlign
        ) {
            val sanitized = sanitizePdfText(text)
            if (sanitized.isEmpty()) return
            val estWidth = estimateTextWidth(sanitized, textSize, bold)
            val startX = when (align) {
                PdfAlign.LEFT -> x
                PdfAlign.CENTER -> x - estWidth / 2f
                PdfAlign.RIGHT -> x - estWidth
            }
            val pdfBaselineY = pageHeight - baselineTopY
            val fontRef = if (bold) "/F2" else "/F1"
            ops.append("BT\n")
                .append(fontRef).append(' ').append(fmt(textSize)).append(" Tf\n")
                .append(rgbFill(textColor))
                .append("1 0 0 1 ").append(fmt(startX)).append(' ').append(fmt(pdfBaselineY)).append(" Tm\n")
                .append('(').append(escapePdfLiteral(sanitized)).append(") Tj\n")
                .append("ET\n")
        }

        fun toCompressedBytes(): ByteArray {
            val raw = ops.toString().toByteArray(Charsets.ISO_8859_1)
            val deflater = Deflater(Deflater.BEST_COMPRESSION)
            deflater.setInput(raw)
            deflater.finish()
            val out = ByteArrayOutputStream(raw.size / 2 + 32)
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) out.write(buf, 0, n)
            }
            deflater.end()
            return out.toByteArray()
        }

        private fun fitText(raw: String, fontSize: Float, bold: Boolean, maxWidth: Float): String {
            var s = sanitizePdfText(raw)
            if (estimateTextWidth(s, fontSize, bold) <= maxWidth) return s
            while (s.length > 3 && estimateTextWidth("$s...", fontSize, bold) > maxWidth) {
                s = s.dropLast(1)
            }
            return "$s..."
        }

        private fun estimateTextWidth(text: String, fontSize: Float, bold: Boolean): Float {
            var units = 0f
            for (ch in text) {
                units += when (ch) {
                    'i', 'l', 'I', '.', ',', ':', ';', '!', '|', '\'' -> 0.28f
                    'f', 'j', 'r', 't', '-', '(', ')', ' ' -> 0.36f
                    'm', 'w', 'M', 'W', '@' -> 0.82f
                    in 'A'..'Z' -> if (bold) 0.68f else 0.64f
                    in '0'..'9' -> 0.56f
                    else -> if (bold) 0.55f else 0.51f
                }
            }
            return units * fontSize
        }

        private fun sanitizePdfText(raw: String): String {
            return buildString(raw.length) {
                for (ch in raw) {
                    when (ch) {
                        '\u2014', '\u2013' -> append('-')
                        '\u2022' -> append('*')
                        '\u2026' -> append("...")
                        in ' '..'~' -> append(ch)
                        else -> if (ch.code in 160..255) append(ch) else append(' ')
                    }
                }
            }.trim()
        }

        private fun escapePdfLiteral(text: String): String {
            return buildString(text.length + 8) {
                for (ch in text) {
                    when (ch) {
                        '\\' -> append("\\\\")
                        '(' -> append("\\(")
                        ')' -> append("\\)")
                        else -> append(ch)
                    }
                }
            }
        }

        private fun rgbFill(argb: Int): String {
            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            return "${fmt(r)} ${fmt(g)} ${fmt(b)} rg\n"
        }

        private fun rgbStroke(argb: Int): String {
            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            return "${fmt(r)} ${fmt(g)} ${fmt(b)} RG\n"
        }

        private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
    }

    private fun buildCompactPdfDocument(
        pageWidth: Int,
        pageHeight: Int,
        pageStreams: List<ByteArray>
    ): ByteArray {
        val out = ByteArrayOutputStream(4096)
        fun writeAscii(s: String) {
            out.write(s.toByteArray(Charsets.ISO_8859_1))
        }

        // Standard PDF 1.4 header with binary comment marker
        writeAscii("%PDF-1.4\n")
        out.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        val totalObjects = 4 + pageStreams.size * 2
        val offsets = IntArray(totalObjects + 1)

        val pageObjectIds = pageStreams.indices.map { 5 + it * 2 }
        val kidsRef = pageObjectIds.joinToString(" ") { "$it 0 R" }

        // 1: Catalog
        offsets[1] = out.size()
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // 2: Pages
        offsets[2] = out.size()
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [ $kidsRef ] /Count ${pageStreams.size} >>\nendobj\n")

        // 3: Standard Helvetica
        offsets[3] = out.size()
        writeAscii("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n")

        // 4: Standard Helvetica-Bold
        offsets[4] = out.size()
        writeAscii("4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n")

        // Pages + Content Streams
        pageStreams.forEachIndexed { idx, compressedBytes ->
            val pageObjId = 5 + idx * 2
            val contentObjId = pageObjId + 1

            offsets[pageObjId] = out.size()
            writeAscii(
                "$pageObjId 0 obj\n" +
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidth $pageHeight] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>\n" +
                    "endobj\n"
            )

            offsets[contentObjId] = out.size()
            writeAscii("$contentObjId 0 obj\n<< /Length ${compressedBytes.size} /Filter /FlateDecode >>\nstream\n")
            out.write(compressedBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val xrefOffset = out.size()
        writeAscii("xref\n0 ${totalObjects + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (objId in 1..totalObjects) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[objId]))
        }
        writeAscii("trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

        return out.toByteArray()
    }
}
