package com.example.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.AcademicYearWithSemesters
import com.example.data.SemesterWithSubjects
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import java.io.ByteArrayOutputStream
import kotlin.math.max

object AcademicPdfExporter {

    private const val A4_SHORT = 595
    private const val A4_LONG = 842

    private val colorYellowHeader = Color.parseColor("#FEF9C3")
    private val colorSubHeader = Color.parseColor("#E2E8F0")
    private val colorLimeSubject = Color.parseColor("#DCFCE7")
    private val colorWhite = Color.WHITE
    private val colorIndigo = Color.parseColor("#4F46E5")
    private val colorIndigoSoft = Color.parseColor("#EEF2FF")
    private val colorSlate900 = Color.parseColor("#0F172A")
    private val colorSlate600 = Color.parseColor("#475569")
    private val colorSlate400 = Color.parseColor("#94A3B8")
    private val colorBorder = Color.parseColor("#475569")
    private val colorEmeraldDark = Color.parseColor("#047857")
    private val colorAmberBg = Color.parseColor("#FEF3C7")
    private val colorAmberText = Color.parseColor("#B45309")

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
}
