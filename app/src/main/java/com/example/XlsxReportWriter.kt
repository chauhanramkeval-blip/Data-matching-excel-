package com.example

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a fully compliant, styled 5-sheet OOXML `.xlsx` report workbook:
 * 1. Summary
 * 2. Matched
 * 3. Mismatched (with highlighted amber/red cells showing `File1 -> File2`)
 * 4. Missing_in_File2
 * 5. Extra_in_File2
 */
object XlsxReportWriter {

  // Style indices matching styles.xml
  private const val STYLE_DEFAULT = 0
  private const val STYLE_HEADER_MAIN = 1
  private const val STYLE_HEADER_GREEN = 2
  private const val STYLE_HEADER_AMBER = 3
  private const val STYLE_HEADER_RED = 4
  private const val STYLE_HEADER_BLUE = 5
  private const val STYLE_TITLE = 6
  private const val STYLE_SECTION_LABEL = 7
  private const val STYLE_STATUS_MATCHED = 8
  private const val STYLE_STATUS_MISMATCH = 9
  private const val STYLE_STATUS_MISSING = 10
  private const val STYLE_STATUS_EXTRA = 11
  private const val STYLE_CELL_DIFF = 12
  private const val STYLE_BOLD_VALUE = 13

  fun defaultReportFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    return "ExcelMatcher_Report_$stamp.xlsx"
  }

  /**
   * Saves the `.xlsx` report directly to the public Downloads folder via MediaStore on API 29+
   * (zero storage permissions required). Returns the created Uri and filename.
   */
  fun saveToDownloadsApi29Plus(
    context: Context,
    report: MatchReport,
    fileName: String = defaultReportFileName(),
  ): Pair<Uri, String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      throw UnsupportedOperationException("Direct MediaStore Downloads requires Android 10+.")
    }
    val values =
      ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(
          MediaStore.Downloads.MIME_TYPE,
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
      }

    val resolver = context.contentResolver
    val uri =
      resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("Could not create file in Downloads folder.")

    try {
      resolver.openOutputStream(uri)?.use { out -> writeWorkbook(report, out) }
        ?: throw IllegalStateException("Could not open output stream for $fileName.")

      val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
      resolver.update(uri, doneValues, null, null)
      return uri to fileName
    } catch (t: Throwable) {
      resolver.delete(uri, null, null)
      throw t
    }
  }

  fun writeToUri(context: Context, uri: Uri, report: MatchReport) {
    context.contentResolver.openOutputStream(uri)?.use { out -> writeWorkbook(report, out) }
      ?: throw IllegalStateException("Could not open destination file for writing.")
  }

  fun writeWorkbook(report: MatchReport, outputStream: OutputStream) {
    val matched = report.results.filter { it.status == MatchStatus.MATCHED }
    val mismatched = report.results.filter { it.status == MatchStatus.MISMATCH }
    val missing = report.results.filter { it.status == MatchStatus.MISSING_IN_FILE2 }
    val extra = report.results.filter { it.status == MatchStatus.EXTRA_IN_FILE2 }

    ZipOutputStream(BufferedOutputStream(outputStream, 32 * 1024)).use { zip ->
      zip.putUtf8Entry("[Content_Types].xml", contentTypesXml())
      zip.putUtf8Entry("_rels/.rels", rootRelsXml())
      zip.putUtf8Entry("xl/workbook.xml", workbookXml())
      zip.putUtf8Entry("xl/_rels/workbook.xml.rels", workbookRelsXml())
      zip.putUtf8Entry("xl/styles.xml", stylesXml())
      zip.putUtf8Entry("xl/worksheets/sheet1.xml", buildSummarySheetXml(report))
      zip.putUtf8Entry(
        "xl/worksheets/sheet2.xml",
        buildSimpleDataSheetXml(
          rows = matched,
          statusLabel = "MATCHED",
          headerStyle = STYLE_HEADER_GREEN,
          statusStyle = STYLE_STATUS_MATCHED,
          useFile2 = false,
        ),
      )
      zip.putUtf8Entry("xl/worksheets/sheet3.xml", buildMismatchSheetXml(mismatched))
      zip.putUtf8Entry(
        "xl/worksheets/sheet4.xml",
        buildSimpleDataSheetXml(
          rows = missing,
          statusLabel = "MISSING IN FILE 2",
          headerStyle = STYLE_HEADER_RED,
          statusStyle = STYLE_STATUS_MISSING,
          useFile2 = false,
        ),
      )
      zip.putUtf8Entry(
        "xl/worksheets/sheet5.xml",
        buildSimpleDataSheetXml(
          rows = extra,
          statusLabel = "EXTRA IN FILE 2",
          headerStyle = STYLE_HEADER_BLUE,
          statusStyle = STYLE_STATUS_EXTRA,
          useFile2 = true,
        ),
      )
    }
  }

  private fun ZipOutputStream.putUtf8Entry(name: String, content: String) {
    putNextEntry(ZipEntry(name))
    write(content.toByteArray(StandardCharsets.UTF_8))
    closeEntry()
  }

  private fun buildSummarySheetXml(report: MatchReport): String {
    val s = report.summary
    val sb = StringBuilder(4096)
    sb.append(sheetHeader(widths = listOf(28, 36, 18)))
    sb.append("<sheetData>")

    var r = 1
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Excel Matcher Pro — Comparison Report", STYLE_TITLE)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Generated", STYLE_SECTION_LABEL)
      appendInlineCell(1, r - 1, s.comparedAtFormatted, STYLE_DEFAULT)
    }
    r++ // blank spacer row

    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Input Files", STYLE_HEADER_MAIN)
      appendInlineCell(1, r - 1, "File Name", STYLE_HEADER_MAIN)
      appendInlineCell(2, r - 1, "Row Count", STYLE_HEADER_MAIN)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "File 1 (Master / Reference)", STYLE_DEFAULT)
      appendInlineCell(1, r - 1, report.file1Name, STYLE_DEFAULT)
      appendNumberCell(2, r - 1, report.file1RowCount.toString(), STYLE_BOLD_VALUE)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "File 2 (Scan / Target)", STYLE_DEFAULT)
      appendInlineCell(1, r - 1, report.file2Name, STYLE_DEFAULT)
      appendNumberCell(2, r - 1, report.file2RowCount.toString(), STYLE_BOLD_VALUE)
    }
    r++

    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Result Category", STYLE_HEADER_MAIN)
      appendInlineCell(1, r - 1, "Description", STYLE_HEADER_MAIN)
      appendInlineCell(2, r - 1, "Count", STYLE_HEADER_MAIN)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Total Compared Records", STYLE_BOLD_VALUE)
      appendInlineCell(1, r - 1, "Union of matched, mismatched, missing, and extra", STYLE_DEFAULT)
      appendNumberCell(2, r - 1, s.totalRows.toString(), STYLE_BOLD_VALUE)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "MATCHED", STYLE_STATUS_MATCHED)
      appendInlineCell(1, r - 1, "CODE matches and all selected columns match", STYLE_DEFAULT)
      appendNumberCell(2, r - 1, s.matchedCount.toString(), STYLE_STATUS_MATCHED)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "MISMATCH", STYLE_STATUS_MISMATCH)
      appendInlineCell(1, r - 1, "CODE matches but 1 or more column values differ", STYLE_DEFAULT)
      appendNumberCell(2, r - 1, s.mismatchedCount.toString(), STYLE_STATUS_MISMATCH)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "MISSING IN FILE 2", STYLE_STATUS_MISSING)
      appendInlineCell(1, r - 1, "Present in File 1, missing in File 2", STYLE_DEFAULT)
      appendNumberCell(2, r - 1, s.missingCount.toString(), STYLE_STATUS_MISSING)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "EXTRA IN FILE 2", STYLE_STATUS_EXTRA)
      appendInlineCell(1, r - 1, "Present in File 2, missing in File 1", STYLE_DEFAULT)
      appendNumberCell(2, r - 1, s.extraCount.toString(), STYLE_STATUS_EXTRA)
    }
    r++

    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Matching Rules", STYLE_HEADER_MAIN)
      appendInlineCell(1, r - 1, "Setting", STYLE_HEADER_MAIN)
      appendInlineCell(2, r - 1, "Value", STYLE_HEADER_MAIN)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Match Mode", STYLE_DEFAULT)
      appendInlineCell(
        1,
        r - 1,
        if (report.configUsed.matchAllColumns) "All Columns" else "Specific Columns",
        STYLE_DEFAULT,
      )
      appendInlineCell(
        2,
        r - 1,
        "${report.configUsed.activeColumns.size} cols",
        STYLE_BOLD_VALUE,
      )
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Compared Columns", STYLE_DEFAULT)
      appendInlineCell(
        1,
        r - 1,
        report.configUsed.activeColumns.joinToString(", ") { it.header },
        STYLE_DEFAULT,
      )
      appendInlineCell(2, r - 1, "", STYLE_DEFAULT)
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Case-Insensitive", STYLE_DEFAULT)
      appendInlineCell(1, r - 1, "Ignore upper/lowercase differences", STYLE_DEFAULT)
      appendInlineCell(
        2,
        r - 1,
        if (report.configUsed.caseInsensitive) "ON" else "OFF",
        STYLE_BOLD_VALUE,
      )
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Collapse Extra Spaces", STYLE_DEFAULT)
      appendInlineCell(1, r - 1, "Trim and normalize repeated spaces", STYLE_DEFAULT)
      appendInlineCell(
        2,
        r - 1,
        if (report.configUsed.collapseExtraSpaces) "ON" else "OFF",
        STYLE_BOLD_VALUE,
      )
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Smart Number Format", STYLE_DEFAULT)
      appendInlineCell(1, r - 1, "Treat 150.0 as 150 and 0.090 as 0.09", STYLE_DEFAULT)
      appendInlineCell(
        2,
        r - 1,
        if (report.configUsed.normalizeNumbers) "ON" else "OFF",
        STYLE_BOLD_VALUE,
      )
    }
    sb.appendRow(r++) {
      appendInlineCell(0, r - 1, "Match Rate", STYLE_DEFAULT)
      appendInlineCell(1, r - 1, "Exact matched percentage", STYLE_DEFAULT)
      appendInlineCell(2, r - 1, "${s.matchRatePercent}%", STYLE_BOLD_VALUE)
    }

    if (s.columnMismatchCounts.isNotEmpty()) {
      r++
      sb.appendRow(r++) {
        appendInlineCell(0, r - 1, "Mismatches by Column", STYLE_HEADER_AMBER)
        appendInlineCell(1, r - 1, "Affected Field", STYLE_HEADER_AMBER)
        appendInlineCell(2, r - 1, "Mismatch Rows", STYLE_HEADER_AMBER)
      }
      for ((col, count) in s.columnMismatchCounts) {
        sb.appendRow(r++) {
          appendInlineCell(0, r - 1, col.header, STYLE_DEFAULT)
          appendInlineCell(1, r - 1, "Differing values between File 1 and File 2", STYLE_DEFAULT)
          appendNumberCell(2, r - 1, count.toString(), STYLE_STATUS_MISMATCH)
        }
      }
    }

    sb.append("</sheetData></worksheet>")
    return sb.toString()
  }

  private fun buildSimpleDataSheetXml(
    rows: List<MatchRowResult>,
    statusLabel: String,
    headerStyle: Int,
    statusStyle: Int,
    useFile2: Boolean,
  ): String {
    val widths = listOf(18) + ExcelColumn.ALL.map { maxOf(12, it.header.length + 5) }
    val sb = StringBuilder(maxOf(2048, rows.size * 380))
    val lastColRef = colLetters(ExcelColumn.ALL.size)
    sb.append(sheetHeader(widths = widths, freezeHeader = true))
    sb.append("<sheetData>")

    sb.appendRow(1) {
      appendInlineCell(0, 1, "STATUS", headerStyle)
      ExcelColumn.ALL.forEachIndexed { idx, col ->
        appendInlineCell(idx + 1, 1, col.header, headerStyle)
      }
    }

    rows.forEachIndexed { rowIdx, item ->
      val excelRow = rowIdx + 2
      val sourceRow = if (useFile2) item.file2Row else item.file1Row
      sb.appendRow(excelRow) {
        appendInlineCell(0, excelRow, statusLabel, statusStyle)
        ExcelColumn.ALL.forEachIndexed { colIdx, col ->
          val value = sourceRow?.valueOf(col).orEmpty()
          appendTypedCell(colIdx + 1, excelRow, value, STYLE_DEFAULT)
        }
      }
    }

    sb.append("</sheetData>")
    if (rows.isNotEmpty()) {
      sb.append("<autoFilter ref=\"A1:${lastColRef}${rows.size + 1}\"/>")
    }
    sb.append("</worksheet>")
    return sb.toString()
  }

  private fun buildMismatchSheetXml(rows: List<MatchRowResult>): String {
    val widths = listOf(14) + ExcelColumn.ALL.map { maxOf(14, it.header.length + 6) } + listOf(44)
    val sb = StringBuilder(maxOf(2048, rows.size * 480))
    val lastColRef = colLetters(ExcelColumn.ALL.size + 1)
    sb.append(sheetHeader(widths = widths, freezeHeader = true))
    sb.append("<sheetData>")

    sb.appendRow(1) {
      appendInlineCell(0, 1, "STATUS", STYLE_HEADER_AMBER)
      ExcelColumn.ALL.forEachIndexed { idx, col ->
        appendInlineCell(idx + 1, 1, col.header, STYLE_HEADER_AMBER)
      }
      appendInlineCell(ExcelColumn.ALL.size + 1, 1, "DIFFERENCES", STYLE_HEADER_AMBER)
    }

    rows.forEachIndexed { rowIdx, item ->
      val excelRow = rowIdx + 2
      sb.appendRow(excelRow) {
        appendInlineCell(0, excelRow, "MISMATCH", STYLE_STATUS_MISMATCH)
        ExcelColumn.ALL.forEachIndexed { colIdx, col ->
          val diff = item.diffMap[col]
          if (diff != null) {
            val left = diff.file1Value.ifBlank { "∅" }
            val right = diff.file2Value.ifBlank { "∅" }
            appendInlineCell(colIdx + 1, excelRow, "$left -> $right", STYLE_CELL_DIFF)
          } else {
            val value = item.file1Row?.valueOf(col) ?: item.file2Row?.valueOf(col).orEmpty()
            appendTypedCell(colIdx + 1, excelRow, value, STYLE_DEFAULT)
          }
        }
        appendInlineCell(ExcelColumn.ALL.size + 1, excelRow, item.diffSummary, STYLE_CELL_DIFF)
      }
    }

    sb.append("</sheetData>")
    if (rows.isNotEmpty()) {
      sb.append("<autoFilter ref=\"A1:${lastColRef}${rows.size + 1}\"/>")
    }
    sb.append("</worksheet>")
    return sb.toString()
  }

  private fun sheetHeader(widths: List<Int>, freezeHeader: Boolean = false): String {
    val sb = StringBuilder(512)
    sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
    sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
    if (freezeHeader) {
      sb.append(
        "<sheetViews><sheetView workbookViewId=\"0\">" +
          "<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>" +
          "</sheetView></sheetViews>"
      )
    }
    sb.append("<cols>")
    widths.forEachIndexed { idx, w ->
      val colNum = idx + 1
      sb.append("<col min=\"$colNum\" max=\"$colNum\" width=\"$w\" customWidth=\"1\"/>")
    }
    sb.append("</cols>")
    return sb.toString()
  }

  private inline fun StringBuilder.appendRow(rowNum: Int, block: StringBuilder.() -> Unit) {
    append("<row r=\"").append(rowNum).append("\">")
    block()
    append("</row>")
  }

  private fun StringBuilder.appendTypedCell(colIdx: Int, rowNum: Int, value: String, style: Int) {
    if (looksLikeExactExcelNumber(value)) {
      appendNumberCell(colIdx, rowNum, value.trim(), style)
    } else {
      appendInlineCell(colIdx, rowNum, value, style)
    }
  }

  private fun StringBuilder.appendInlineCell(colIdx: Int, rowNum: Int, value: String, style: Int) {
    append("<c r=\"").append(colLetters(colIdx)).append(rowNum)
    append("\" s=\"").append(style)
    append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
    append(escapeXml(value))
    append("</t></is></c>")
  }

  private fun StringBuilder.appendNumberCell(colIdx: Int, rowNum: Int, numberText: String, style: Int) {
    append("<c r=\"").append(colLetters(colIdx)).append(rowNum)
    append("\" s=\"").append(style)
    append("\" t=\"n\"><v>").append(numberText).append("</v></c>")
  }

  private fun looksLikeExactExcelNumber(raw: String): Boolean {
    val s = raw.trim()
    if (s.isEmpty() || s.length > 15) return false
    // Keep leading-zero identifiers like "00123" as strings
    if (s.length > 1 && s[0] == '0' && s[1] != '.') return false
    var dotSeen = false
    for (i in s.indices) {
      val c = s[i]
      when {
        c in '0'..'9' -> Unit
        c == '.' && !dotSeen -> dotSeen = true
        c == '-' && i == 0 && s.length > 1 -> Unit
        else -> return false
      }
    }
    return true
  }

  private fun colLetters(zeroBasedIndex: Int): String {
    var n = zeroBasedIndex + 1
    val sb = StringBuilder(3)
    while (n > 0) {
      val rem = (n - 1) % 26
      sb.append(('A' + rem))
      n = (n - 1) / 26
    }
    return sb.reverse().toString()
  }

  private fun escapeXml(input: String): String {
    val sb = StringBuilder(input.length + 12)
    for (ch in input) {
      when (ch) {
        '&' -> sb.append("&amp;")
        '<' -> sb.append("&lt;")
        '>' -> sb.append("&gt;")
        '"' -> sb.append("&quot;")
        '\'' -> sb.append("&apos;")
        else -> {
          // Strip invalid XML 1.0 control chars
          val code = ch.code
          if (code == 0x9 || code == 0xA || code == 0xD || code >= 0x20) {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  private fun contentTypesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet4.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet5.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

  private fun rootRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

  private fun workbookXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Summary" sheetId="1" r:id="rId1"/>
    <sheet name="Matched" sheetId="2" r:id="rId2"/>
    <sheet name="Mismatched" sheetId="3" r:id="rId3"/>
    <sheet name="Missing_in_File2" sheetId="4" r:id="rId4"/>
    <sheet name="Extra_in_File2" sheetId="5" r:id="rId5"/>
  </sheets>
</workbook>"""

  private fun workbookRelsXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet4.xml"/>
  <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet5.xml"/>
  <Relationship Id="rId6" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

  private fun stylesXml(): String =
    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="8">
    <font><sz val="10"/><color rgb="FF111C18"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="15"/><color rgb="FF077749"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF111C18"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF15803D"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFB45309"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFB91C1C"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF1D4ED8"/><name val="Calibri"/></font>
  </fonts>
  <fills count="12">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F6E47"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF15803D"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFB45309"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFB91C1C"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1D4ED8"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEE2E2"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDBEAFE"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFDE68A"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFDCE3DF"/></left>
      <right style="thin"><color rgb="FFDCE3DF"/></right>
      <top style="thin"><color rgb="FFDCE3DF"/></top>
      <bottom style="thin"><color rgb="FFDCE3DF"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="14">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="4" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="5" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="6" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="3" fillId="0" borderId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="4" fillId="7" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="5" fillId="8" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="6" fillId="9" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="7" fillId="10" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="5" fillId="11" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="3" fillId="0" borderId="1" applyFont="1" applyBorder="1"/>
  </cellXfs>
</styleSheet>"""
}
