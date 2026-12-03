package com.example.export

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExcelStyle(val index: Int) {
    DEFAULT(0),
    TITLE_BANNER(1),
    SUBTITLE_RIGHT(2),
    YEAR_BANNER(3),
    SEM_YELLOW_HEADER(4),
    SUB_HEADER_GRAY(5),
    SUBJECT_LIME(6),
    SCORE_CELL(7),
    SCORE_AB(8),
    SGPA_MERGED(9),
    TOTAL_LABEL(10),
    TOTAL_VALUE(11),
    RESULTS_BANNER(12),
    GRADE_CELL(13),
    MUTED_DASH(14),
    CGPA_BANNER(15)
}

class XlsxWorkbookBuilder(private val sheetName: String = "Academic Report") {

    private sealed interface CellValue {
        data class Text(val text: String) : CellValue
        data class Number(val value: Double) : CellValue
        data object Blank : CellValue
    }

    private data class CellEntry(
        val col: Int,
        val row: Int,
        val value: CellValue,
        val style: ExcelStyle
    )

    private data class MergeRange(
        val startCol: Int,
        val startRow: Int,
        val endCol: Int,
        val endRow: Int
    )

    private val cells = mutableMapOf<Pair<Int, Int>, CellEntry>()
    private val merges = mutableListOf<MergeRange>()
    private val colWidths = mutableMapOf<Int, Double>()
    private val rowHeights = mutableMapOf<Int, Double>()

    fun setColumnWidth(col: Int, widthChars: Double) {
        colWidths[col] = widthChars
    }

    fun setRowHeight(row: Int, heightPt: Double) {
        rowHeights[row] = heightPt
    }

    fun setText(col: Int, row: Int, text: String, style: ExcelStyle) {
        cells[col to row] = CellEntry(col, row, CellValue.Text(text), style)
    }

    fun setNumber(col: Int, row: Int, value: Double, style: ExcelStyle) {
        cells[col to row] = CellEntry(col, row, CellValue.Number(value), style)
    }

    fun setBlank(col: Int, row: Int, style: ExcelStyle) {
        cells[col to row] = CellEntry(col, row, CellValue.Blank, style)
    }

    fun merge(startCol: Int, startRow: Int, endCol: Int, endRow: Int, fillStyle: ExcelStyle? = null) {
        if (startCol == endCol && startRow == endRow) return
        merges.add(MergeRange(startCol, startRow, endCol, endRow))
        if (fillStyle != null) {
            for (r in startRow..endRow) {
                for (c in startCol..endCol) {
                    if ((c to r) !in cells) {
                        cells[c to r] = CellEntry(c, r, CellValue.Blank, fillStyle)
                    }
                }
            }
        }
    }

    fun buildBytes(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml())
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml())
        }
        return baos.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun colName(colIndex: Int): String {
        var idx = colIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A' + (idx % 26)))
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun cellRef(col: Int, row: Int): String = "${colName(col)}${row + 1}"

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun contentTypesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
          <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
          <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
        </Types>
    """.trimIndent()

    private fun rootRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
        </Relationships>
    """.trimIndent()

    private fun workbookXml(): String {
        val safeName = escapeXml(sheetName.take(31).ifBlank { "Report" })
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name="$safeName" sheetId="1" r:id="rId1"/>
              </sheets>
            </workbook>
        """.trimIndent()
    }

    private fun workbookRelsXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
          <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
        </Relationships>
    """.trimIndent()

    private fun stylesXml(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <fonts count="10">
            <font><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
            <font><b/><sz val="14"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FF334155"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
            <font><b/><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
            <font><b/><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
            <font><b/><sz val="10"/><color rgb="FFB45309"/><name val="Calibri"/></font>
            <font><b/><sz val="18"/><color rgb="FF047857"/><name val="Calibri"/></font>
            <font><b/><sz val="10"/><color rgb="FF4F46E5"/><name val="Calibri"/></font>
            <font><sz val="10"/><color rgb="FF94A3B8"/><name val="Calibri"/></font>
          </fonts>
          <fills count="9">
            <fill><patternFill patternType="none"/></fill>
            <fill><patternFill patternType="gray125"/></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFEEF2FF"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FF4F46E5"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFEF9C3"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFE2E8F0"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFFFFFF"/></patternFill></fill>
            <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
          </fills>
          <borders count="3">
            <border><left/><right/><top/><bottom/><diagonal/></border>
            <border>
              <left style="thin"><color rgb="FF475569"/></left>
              <right style="thin"><color rgb="FF475569"/></right>
              <top style="thin"><color rgb="FF475569"/></top>
              <bottom style="thin"><color rgb="FF475569"/></bottom>
              <diagonal/>
            </border>
            <border>
              <left style="medium"><color rgb="FF334155"/></left>
              <right style="medium"><color rgb="FF334155"/></right>
              <top style="medium"><color rgb="FF334155"/></top>
              <bottom style="medium"><color rgb="FF334155"/></bottom>
              <diagonal/>
            </border>
          </borders>
          <cellStyleXfs count="1">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
          </cellStyleXfs>
          <cellXfs count="16">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
            <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="4" fillId="4" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="5" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="5" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
            <xf numFmtId="0" fontId="0" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="6" fillId="8" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="7" fillId="7" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="4" fillId="5" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
            <xf numFmtId="0" fontId="4" fillId="5" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="5" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="8" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="9" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
            <xf numFmtId="0" fontId="7" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
          </cellXfs>
        </styleSheet>
    """.trimIndent()

    private fun sheetXml(): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")

        if (colWidths.isNotEmpty()) {
            sb.append("<cols>")
            colWidths.toSortedMap().forEach { (col, width) ->
                val idx = col + 1
                sb.append("<col min=\"$idx\" max=\"$idx\" width=\"$width\" customWidth=\"1\"/>")
            }
            sb.append("</cols>")
        }

        sb.append("<sheetData>")
        val byRow = cells.values.groupBy { it.row }.toSortedMap()
        byRow.forEach { (rowIdx, rowCells) ->
            val htAttr = rowHeights[rowIdx]?.let { " ht=\"$it\" customHeight=\"1\"" } ?: ""
            sb.append("<row r=\"${rowIdx + 1}\"$htAttr>")
            rowCells.sortedBy { it.col }.forEach { cell ->
                val ref = cellRef(cell.col, cell.row)
                val styleId = cell.style.index
                when (val v = cell.value) {
                    is CellValue.Number -> {
                        val numStr = if (v.value % 1.0 == 0.0) v.value.toInt().toString() else v.value.toString()
                        sb.append("<c r=\"$ref\" s=\"$styleId\"><v>$numStr</v></c>")
                    }
                    is CellValue.Text -> {
                        sb.append("<c r=\"$ref\" s=\"$styleId\" t=\"inlineStr\"><is><t>${escapeXml(v.text)}</t></is></c>")
                    }
                    is CellValue.Blank -> {
                        sb.append("<c r=\"$ref\" s=\"$styleId\"/>")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")

        if (merges.isNotEmpty()) {
            sb.append("<mergeCells count=\"${merges.size}\">")
            merges.forEach { m ->
                val ref = "${cellRef(m.startCol, m.startRow)}:${cellRef(m.endCol, m.endRow)}"
                sb.append("<mergeCell ref=\"$ref\"/>")
            }
            sb.append("</mergeCells>")
        }

        sb.append("</worksheet>")
        return sb.toString()
    }
}
