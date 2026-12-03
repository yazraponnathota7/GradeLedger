package com.example.export

import com.example.data.AcademicYearWithSemesters
import com.example.data.SemesterWithSubjects
import com.example.data.formatGpa
import com.example.data.formatNumberClean
import kotlin.math.max

object AcademicExcelExporter {

    fun exportSingleSemester(
        yearTitle: String,
        semester: SemesterWithSubjects
    ): ByteArray {
        val builder = XlsxWorkbookBuilder(sheetName = semester.semester.label)
        configureSemesterColumnWidths(builder, colOffset = 0)

        // Top-right Academic Year title
        builder.setRowHeight(0, 24.0)
        builder.setText(2, 0, yearTitle, ExcelStyle.SUBTITLE_RIGHT)
        builder.merge(2, 0, 4, 0)

        writeSemesterBlock(
            builder = builder,
            semester = semester,
            colOffset = 0,
            startRow = 1,
            alignedTheoryRowCount = max(1, semester.theorySubjects.size)
        )

        return builder.buildBytes()
    }

    fun exportAcademicYear(year: AcademicYearWithSemesters): ByteArray {
        val builder = XlsxWorkbookBuilder(sheetName = year.year.title)

        // Columns 0..4 for SEM-1, Col 5 spacer, Columns 6..10 for SEM-2
        configureSemesterColumnWidths(builder, colOffset = 0)
        builder.setColumnWidth(5, 4.0)
        configureSemesterColumnWidths(builder, colOffset = 6)

        // Centered top banner ACADEMIC PERFORMANCE & subtitle AY
        builder.setRowHeight(0, 28.0)
        builder.setText(0, 0, "ACADEMIC PERFORMANCE", ExcelStyle.TITLE_BANNER)
        builder.merge(0, 0, 10, 0, ExcelStyle.TITLE_BANNER)

        builder.setRowHeight(1, 22.0)
        builder.setText(0, 1, year.year.title, ExcelStyle.YEAR_BANNER)
        builder.merge(0, 1, 10, 1, ExcelStyle.YEAR_BANNER)

        val maxTheory = maxOf(
            1,
            year.sem1.theorySubjects.size,
            year.sem2.theorySubjects.size
        )

        writeSemesterBlock(
            builder = builder,
            semester = year.sem1,
            colOffset = 0,
            startRow = 3,
            alignedTheoryRowCount = maxTheory
        )

        writeSemesterBlock(
            builder = builder,
            semester = year.sem2,
            colOffset = 6,
            startRow = 3,
            alignedTheoryRowCount = maxTheory
        )

        return builder.buildBytes()
    }

    fun exportAllAcademicYears(
        years: List<AcademicYearWithSemesters>,
        cgpa: Double?
    ): ByteArray {
        val builder = XlsxWorkbookBuilder(sheetName = "ACADEMIC PERFORMANCE")
        if (years.isEmpty()) {
            builder.setText(0, 0, "ACADEMIC PERFORMANCE", ExcelStyle.TITLE_BANNER)
            return builder.buildBytes()
        }

        val totalCols = years.size * 12 - 1 // 11 cols per AY + 1 spacer col between years
        val cgpaStr = cgpa?.let { formatGpa(it) } ?: "—"

        builder.setRowHeight(0, 30.0)
        builder.setText(0, 0, "ACADEMIC PERFORMANCE", ExcelStyle.TITLE_BANNER)
        builder.merge(0, 0, totalCols - 1, 0, ExcelStyle.TITLE_BANNER)

        builder.setRowHeight(1, 26.0)
        builder.setText(0, 1, "OVERALL CGPA: $cgpaStr", ExcelStyle.CGPA_BANNER)
        builder.merge(0, 1, totalCols - 1, 1, ExcelStyle.CGPA_BANNER)

        years.forEachIndexed { index, ay ->
            val yCol = index * 12
            configureSemesterColumnWidths(builder, colOffset = yCol)
            builder.setColumnWidth(yCol + 5, 4.0)
            configureSemesterColumnWidths(builder, colOffset = yCol + 6)
            if (index < years.lastIndex) {
                builder.setColumnWidth(yCol + 11, 5.0)
            }

            builder.setRowHeight(3, 24.0)
            builder.setText(yCol, 3, ay.year.title, ExcelStyle.YEAR_BANNER)
            builder.merge(yCol, 3, yCol + 10, 3, ExcelStyle.YEAR_BANNER)

            val maxTheory = maxOf(
                1,
                ay.sem1.theorySubjects.size,
                ay.sem2.theorySubjects.size
            )

            writeSemesterBlock(
                builder = builder,
                semester = ay.sem1,
                colOffset = yCol,
                startRow = 4,
                alignedTheoryRowCount = maxTheory
            )
            writeSemesterBlock(
                builder = builder,
                semester = ay.sem2,
                colOffset = yCol + 6,
                startRow = 4,
                alignedTheoryRowCount = maxTheory
            )
        }

        return builder.buildBytes()
    }

    private fun configureSemesterColumnWidths(builder: XlsxWorkbookBuilder, colOffset: Int) {
        builder.setColumnWidth(colOffset + 0, 26.0)
        builder.setColumnWidth(colOffset + 1, 10.5)
        builder.setColumnWidth(colOffset + 2, 10.5)
        builder.setColumnWidth(colOffset + 3, 10.5)
        builder.setColumnWidth(colOffset + 4, 12.0)
    }

    private fun writeSemesterBlock(
        builder: XlsxWorkbookBuilder,
        semester: SemesterWithSubjects,
        colOffset: Int,
        startRow: Int,
        alignedTheoryRowCount: Int
    ) {
        val semLabel = semester.semester.label

        // Row 0 of block: Soft yellow merged header bar (#FEF9C3) spanning across exam columns
        builder.setRowHeight(startRow, 22.0)
        builder.setBlank(colOffset + 0, startRow, ExcelStyle.DEFAULT)
        builder.setText(colOffset + 1, startRow, semLabel, ExcelStyle.SEM_YELLOW_HEADER)
        builder.merge(colOffset + 1, startRow, colOffset + 4, startRow, ExcelStyle.SEM_YELLOW_HEADER)

        // Row 1 of block: Gray-blue sub-header row (#E2E8F0): [Blank] | MID-1 | MID-2 | MID-3 | SEM-1
        val subHeaderRow = startRow + 1
        builder.setRowHeight(subHeaderRow, 20.0)
        builder.setBlank(colOffset + 0, subHeaderRow, ExcelStyle.SUB_HEADER_GRAY)
        builder.setText(colOffset + 1, subHeaderRow, "MID-1", ExcelStyle.SUB_HEADER_GRAY)
        builder.setText(colOffset + 2, subHeaderRow, "MID-2", ExcelStyle.SUB_HEADER_GRAY)
        builder.setText(colOffset + 3, subHeaderRow, "MID-3", ExcelStyle.SUB_HEADER_GRAY)
        builder.setText(colOffset + 4, subHeaderRow, semLabel, ExcelStyle.SUB_HEADER_GRAY)

        // Theory Subject rows
        val theory = semester.theorySubjects
        val firstTheoryRow = subHeaderRow + 1
        val lastTheoryRow = firstTheoryRow + alignedTheoryRowCount - 1

        for (i in 0 until alignedTheoryRowCount) {
            val r = firstTheoryRow + i
            builder.setRowHeight(r, 20.0)
            val subject = theory.getOrNull(i)
            if (subject != null) {
                builder.setText(colOffset + 0, r, subject.name.uppercase(), ExcelStyle.SUBJECT_LIME)
                writeMarkCell(builder, colOffset + 1, r, subject.mid1)
                writeMarkCell(builder, colOffset + 2, r, subject.mid2)
                writeMarkCell(builder, colOffset + 3, r, subject.mid3)
            } else {
                builder.setBlank(colOffset + 0, r, ExcelStyle.SCORE_CELL)
                builder.setBlank(colOffset + 1, r, ExcelStyle.SCORE_CELL)
                builder.setBlank(colOffset + 2, r, ExcelStyle.SCORE_CELL)
                builder.setBlank(colOffset + 3, r, ExcelStyle.SCORE_CELL)
            }
        }

        // Vertically merged SGPA cell spanning all theory rows on the right
        val sgpaText = semester.semester.sgpa?.let { formatGpa(it) } ?: "—"
        builder.setText(colOffset + 4, firstTheoryRow, sgpaText, ExcelStyle.SGPA_MERGED)
        builder.merge(colOffset + 4, firstTheoryRow, colOffset + 4, lastTheoryRow, ExcelStyle.SGPA_MERGED)

        // TOTAL row summing MID-1, MID-2, MID-3
        val totalRow = lastTheoryRow + 1
        builder.setRowHeight(totalRow, 22.0)
        builder.setText(colOffset + 0, totalRow, "TOTAL", ExcelStyle.TOTAL_LABEL)
        builder.setNumber(colOffset + 1, totalRow, semester.midTotal(1), ExcelStyle.TOTAL_VALUE)
        builder.setNumber(colOffset + 2, totalRow, semester.midTotal(2), ExcelStyle.TOTAL_VALUE)
        builder.setNumber(colOffset + 3, totalRow, semester.midTotal(3), ExcelStyle.TOTAL_VALUE)
        builder.setBlank(colOffset + 4, totalRow, ExcelStyle.TOTAL_VALUE)

        // Directly below TOTAL: Semester Exam Results table
        val resultsBannerRow = totalRow + 2
        builder.setRowHeight(resultsBannerRow, 20.0)
        builder.setText(colOffset + 0, resultsBannerRow, "SEMESTER EXAM RESULTS", ExcelStyle.RESULTS_BANNER)
        builder.merge(colOffset + 0, resultsBannerRow, colOffset + 4, resultsBannerRow, ExcelStyle.RESULTS_BANNER)

        val resultsHeaderRow = resultsBannerRow + 1
        builder.setRowHeight(resultsHeaderRow, 20.0)
        builder.setText(colOffset + 0, resultsHeaderRow, "SUBJECT", ExcelStyle.SUB_HEADER_GRAY)
        builder.merge(colOffset + 0, resultsHeaderRow, colOffset + 2, resultsHeaderRow, ExcelStyle.SUB_HEADER_GRAY)
        builder.setText(colOffset + 3, resultsHeaderRow, "SEM MARKS", ExcelStyle.SUB_HEADER_GRAY)
        builder.setText(colOffset + 4, resultsHeaderRow, "GRADE", ExcelStyle.SUB_HEADER_GRAY)

        var currentRow = resultsHeaderRow + 1
        theory.forEach { subject ->
            builder.setRowHeight(currentRow, 19.0)
            builder.setText(colOffset + 0, currentRow, subject.name.uppercase(), ExcelStyle.SUBJECT_LIME)
            builder.merge(colOffset + 0, currentRow, colOffset + 2, currentRow, ExcelStyle.SUBJECT_LIME)

            val semMarksNum = subject.semMarks.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
            if (semMarksNum != null) {
                builder.setNumber(colOffset + 3, currentRow, semMarksNum, ExcelStyle.SCORE_CELL)
            } else {
                builder.setText(colOffset + 3, currentRow, "—", ExcelStyle.MUTED_DASH)
            }

            val grade = subject.grade.ifBlank { "—" }
            builder.setText(
                colOffset + 4,
                currentRow,
                grade,
                if (grade == "—") ExcelStyle.MUTED_DASH else ExcelStyle.GRADE_CELL
            )
            currentRow++
        }

        semester.labSubjects.forEach { lab ->
            builder.setRowHeight(currentRow, 19.0)
            builder.setText(colOffset + 0, currentRow, "${lab.name.uppercase()} (LAB)", ExcelStyle.SUBJECT_LIME)
            builder.merge(colOffset + 0, currentRow, colOffset + 2, currentRow, ExcelStyle.SUBJECT_LIME)
            builder.setText(colOffset + 3, currentRow, "—", ExcelStyle.MUTED_DASH)
            val grade = lab.grade.ifBlank { "—" }
            builder.setText(
                colOffset + 4,
                currentRow,
                grade,
                if (grade == "—") ExcelStyle.MUTED_DASH else ExcelStyle.GRADE_CELL
            )
            currentRow++
        }
    }

    private fun writeMarkCell(builder: XlsxWorkbookBuilder, col: Int, row: Int, rawValue: String) {
        val clean = rawValue.trim()
        val num = clean.toDoubleOrNull()?.takeIf { it.isFinite() }
        when {
            clean.equals("AB", ignoreCase = true) -> {
                builder.setText(col, row, "AB", ExcelStyle.SCORE_AB)
            }
            num != null -> {
                builder.setNumber(col, row, num, ExcelStyle.SCORE_CELL)
            }
            else -> {
                builder.setText(col, row, "—", ExcelStyle.MUTED_DASH)
            }
        }
    }
}
