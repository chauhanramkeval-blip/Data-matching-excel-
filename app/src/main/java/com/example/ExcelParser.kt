package com.example

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser

/**
 * Fast, Android-native spreadsheet parser supporting `.xlsx` (OOXML ZIP + XmlPullParser)
 * and `.csv` (RFC 4180 streaming parser with delimiter auto-detection).
 *
 * Avoids Apache POI desktop dependencies (`java.awt`, `log4j`, `stax`) so it runs smoothly
 * on Android API 24+ with low memory usage even for 5,000+ rows.
 */
object ExcelParser {

  private const val MAX_SHARED_STRINGS_BYTES = 24 * 1024 * 1024
  private const val MAX_WORKSHEET_BYTES = 64 * 1024 * 1024

  fun parseFromUri(context: Context, uri: Uri): ImportedSheet {
    val displayName = resolveDisplayName(context, uri)
    val format = detectFormat(context, uri, displayName)
    val resolver = context.contentResolver
    val stream =
      resolver.openInputStream(uri)
        ?: throw IllegalStateException("Could not open selected file: $displayName")
    return stream.use { input ->
      parseStream(
        inputStream = input,
        uriString = uri.toString(),
        displayName = displayName,
        format = format,
      )
    }
  }

  fun parseStream(
    inputStream: InputStream,
    uriString: String,
    displayName: String,
    format: FileFormat,
  ): ImportedSheet {
    val startMs = System.currentTimeMillis()
    val buffered = BufferedInputStream(inputStream, 32 * 1024)
    val effectiveFormat =
      if (isZipHeader(buffered)) {
        FileFormat.XLSX
      } else {
        format
      }

    val rawSheet =
      when (effectiveFormat) {
        FileFormat.XLSX -> parseXlsx(buffered)
        FileFormat.CSV -> parseCsv(buffered)
      }

    if (rawSheet.rows.isEmpty()) {
      throw IllegalArgumentException("The selected file appears to be empty.")
    }

    val headerIndex = findBestHeaderRowIndex(rawSheet.rows)
    val headerCells = rawSheet.rows[headerIndex]
    val columnMap = mapHeadersToSchema(headerCells)

    if (columnMap.isEmpty()) {
      throw IllegalArgumentException(
        "No matching columns found. Expected headers such as CODE, HEIGHTX, ITEM, WIDTHX, LOT, BLOCKNAME, PALLET NO."
      )
    }

    val codeColumnPresent = columnMap.values.any { it == ExcelColumn.CODE }
    if (!codeColumnPresent) {
      throw IllegalArgumentException(
        "Missing required primary key column 'CODE' in $displayName."
      )
    }

    val dataRows = ArrayList<SheetRow>(maxOf(0, rawSheet.rows.size - headerIndex - 1))
    val seenCodes = HashSet<String>()
    var duplicateCount = 0

    for (idx in (headerIndex + 1) until rawSheet.rows.size) {
      val cells = rawSheet.rows[idx]
      if (cells.all { it.isBlank() }) continue

      val mappedValues = LinkedHashMap<ExcelColumn, String>(columnMap.size)
      for ((colIdx, schemaCol) in columnMap) {
        val value = if (colIdx < cells.size) cells[colIdx].trim() else ""
        mappedValues[schemaCol] = value
      }

      val code = mappedValues[ExcelColumn.CODE].orEmpty()
      if (code.isBlank() && mappedValues.values.all { it.isBlank() }) continue

      val normalizedCode = code.trim().uppercase()
      if (normalizedCode.isNotEmpty() && !seenCodes.add(normalizedCode)) {
        duplicateCount++
      }

      dataRows.add(
        SheetRow(
          rowNumber = idx + 1,
          values = mappedValues,
        )
      )
    }

    val matchedColumns = columnMap.values.toSet()
    val missingSchemaColumns = ExcelColumn.ALL.filter { it !in matchedColumns }
    val elapsed = System.currentTimeMillis() - startMs

    return ImportedSheet(
      uriString = uriString,
      displayName = displayName,
      format = effectiveFormat,
      sheetName = rawSheet.sheetName,
      rows = dataRows,
      matchedColumns = matchedColumns,
      missingSchemaColumns = missingSchemaColumns,
      detectedHeaderCount = headerCells.count { it.isNotBlank() },
      duplicateCodeCount = duplicateCount,
      parseDurationMs = elapsed,
    )
  }

  private data class RawSheetData(
    val sheetName: String,
    val rows: List<List<String>>,
  )

  private fun parseXlsx(inputStream: InputStream): RawSheetData {
    var sharedStringsBytes: ByteArray? = null
    var workbookXmlBytes: ByteArray? = null
    var workbookRelsBytes: ByteArray? = null
    val worksheetEntries = LinkedHashMap<String, ByteArray>()

    ZipInputStream(inputStream).use { zip ->
      var entry = zip.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val normalizedName = entry.name.replace('\\', '/').trimStart('/')
          when {
            normalizedName.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
              sharedStringsBytes = readBoundedBytes(zip, MAX_SHARED_STRINGS_BYTES)
            }
            normalizedName.equals("xl/workbook.xml", ignoreCase = true) -> {
              workbookXmlBytes = readBoundedBytes(zip, 2 * 1024 * 1024)
            }
            normalizedName.equals("xl/_rels/workbook.xml.rels", ignoreCase = true) -> {
              workbookRelsBytes = readBoundedBytes(zip, 2 * 1024 * 1024)
            }
            normalizedName.startsWith("xl/worksheets/", ignoreCase = true) &&
              normalizedName.endsWith(".xml", ignoreCase = true) -> {
              worksheetEntries[normalizedName.lowercase()] = readBoundedBytes(zip, MAX_WORKSHEET_BYTES)
            }
          }
        }
        zip.closeEntry()
        entry = zip.nextEntry
      }
    }

    if (worksheetEntries.isEmpty()) {
      throw IllegalArgumentException("No worksheets found inside this .xlsx file.")
    }

    val (firstSheetName, targetSheetPath) =
      resolveFirstSheetInfo(workbookXmlBytes, workbookRelsBytes)
    val sheetBytes =
      (targetSheetPath?.let { worksheetEntries[it.lowercase()] })
        ?: worksheetEntries["xl/worksheets/sheet1.xml"]
        ?: worksheetEntries.entries.first().value

    val sharedStrings =
      if (sharedStringsBytes != null) parseSharedStrings(sharedStringsBytes) else emptyList()

    val rows = parseWorksheetXml(sheetBytes, sharedStrings)
    return RawSheetData(
      sheetName = firstSheetName.ifBlank { "Sheet1" },
      rows = rows,
    )
  }

  private fun resolveFirstSheetInfo(
    workbookBytes: ByteArray?,
    relsBytes: ByteArray?,
  ): Pair<String, String?> {
    if (workbookBytes == null) return "Sheet1" to null

    var sheetName = "Sheet1"
    var firstRelId: String? = null

    runCatching {
      val parser = Xml.newPullParser()
      parser.setInput(ByteArrayInputStream(workbookBytes), StandardCharsets.UTF_8.name())
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name.localName() == "sheet") {
          sheetName = parser.getAttributeValue(null, "name") ?: "Sheet1"
          firstRelId =
            parser.getAttributeValue(
              "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
              "id",
            ) ?: parser.getAttributeValue(null, "r:id")
          break
        }
        event = parser.next()
      }
    }

    if (firstRelId == null || relsBytes == null) {
      return sheetName to null
    }

    var targetPath: String? = null
    runCatching {
      val parser = Xml.newPullParser()
      parser.setInput(ByteArrayInputStream(relsBytes), StandardCharsets.UTF_8.name())
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG && parser.name.localName() == "Relationship") {
          val id = parser.getAttributeValue(null, "Id")
          if (id == firstRelId) {
            val rawTarget = parser.getAttributeValue(null, "Target")?.replace('\\', '/')
            targetPath =
              when {
                rawTarget == null -> null
                rawTarget.startsWith("/") -> rawTarget.trimStart('/')
                rawTarget.startsWith("xl/") -> rawTarget
                else -> "xl/$rawTarget"
              }
            break
          }
        }
        event = parser.next()
      }
    }

    return sheetName to targetPath
  }

  private fun parseSharedStrings(bytes: ByteArray): List<String> {
    val result = ArrayList<String>(1024)
    val parser = Xml.newPullParser()
    parser.setInput(ByteArrayInputStream(bytes), StandardCharsets.UTF_8.name())

    var inSi = false
    var inText = false
    var inPhonetic = false
    val sb = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (parser.name.localName()) {
            "si" -> {
              inSi = true
              sb.setLength(0)
            }
            "rPh" -> inPhonetic = true
            "t" -> if (inSi && !inPhonetic) inText = true
          }
        }
        XmlPullParser.TEXT -> {
          if (inSi && inText && !inPhonetic) {
            sb.append(parser.text)
          }
        }
        XmlPullParser.END_TAG -> {
          when (parser.name.localName()) {
            "t" -> inText = false
            "rPh" -> inPhonetic = false
            "si" -> {
              if (inSi) {
                result.add(sb.toString())
                inSi = false
              }
            }
          }
        }
      }
      event = parser.next()
    }
    return result
  }

  private fun parseWorksheetXml(
    bytes: ByteArray,
    sharedStrings: List<String>,
  ): List<List<String>> {
    val rows = ArrayList<List<String>>(1024)
    val parser = Xml.newPullParser()
    parser.setInput(ByteArrayInputStream(bytes), StandardCharsets.UTF_8.name())

    var inRow = false
    var currentRowCells = ArrayList<String>()
    var currentCellColIndex = -1
    var nextSequentialIndex = 0
    var currentCellType: String? = null
    var inValue = false
    var inInlineText = false
    var inPhonetic = false
    val valueBuilder = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (parser.name.localName()) {
            "row" -> {
              inRow = true
              currentRowCells = ArrayList()
              nextSequentialIndex = 0
            }
            "c" -> {
              if (inRow) {
                val cellRef = parser.getAttributeValue(null, "r")
                currentCellColIndex =
                  if (!cellRef.isNullOrBlank()) {
                    columnIndexFromCellRef(cellRef)
                  } else {
                    nextSequentialIndex
                  }
                nextSequentialIndex = currentCellColIndex + 1
                currentCellType = parser.getAttributeValue(null, "t")
                valueBuilder.setLength(0)
              }
            }
            "v" -> if (inRow) inValue = true
            "rPh" -> inPhonetic = true
            "t" -> if (inRow && currentCellType == "inlineStr" && !inPhonetic) inInlineText = true
          }
        }
        XmlPullParser.TEXT -> {
          if (inRow && ((inValue) || (inInlineText && !inPhonetic))) {
            valueBuilder.append(parser.text)
          }
        }
        XmlPullParser.END_TAG -> {
          when (parser.name.localName()) {
            "v" -> inValue = false
            "t" -> inInlineText = false
            "rPh" -> inPhonetic = false
            "c" -> {
              if (inRow && currentCellColIndex >= 0) {
                val rawValue = valueBuilder.toString()
                val resolved =
                  when (currentCellType) {
                    "s" -> {
                      val idx = rawValue.trim().toIntOrNull()
                      if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "b" -> if (rawValue.trim() == "1") "TRUE" else "FALSE"
                    else -> rawValue
                  }
                setCellAtIndex(currentRowCells, currentCellColIndex, resolved)
                currentCellColIndex = -1
                currentCellType = null
              }
            }
            "row" -> {
              if (inRow) {
                if (currentRowCells.any { it.isNotBlank() }) {
                  rows.add(currentRowCells)
                }
                inRow = false
              }
            }
          }
        }
      }
      event = parser.next()
    }
    return rows
  }

  private fun parseCsv(inputStream: InputStream): RawSheetData {
    val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
    val content = reader.readText().removePrefix("\uFEFF")
    val delimiter = detectCsvDelimiter(content)
    val rows = parseRfc4180Csv(content, delimiter)
    return RawSheetData(sheetName = "CSV", rows = rows)
  }

  private fun detectCsvDelimiter(content: String): Char {
    val firstLine = content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val commaCount = firstLine.count { it == ',' }
    val semiCount = firstLine.count { it == ';' }
    val tabCount = firstLine.count { it == '\t' }
    return when {
      tabCount > commaCount && tabCount > semiCount -> '\t'
      semiCount > commaCount -> ';'
      else -> ','
    }
  }

  private fun parseRfc4180Csv(text: String, delimiter: Char): List<List<String>> {
    val rows = ArrayList<List<String>>()
    var currentRow = ArrayList<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    val len = text.length

    while (i < len) {
      val ch = text[i]
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < len && text[i + 1] == '"') {
            field.append('"')
            i++
          } else {
            inQuotes = false
          }
        } else {
          field.append(ch)
        }
      } else {
        when (ch) {
          '"' -> inQuotes = true
          delimiter -> {
            currentRow.add(field.toString())
            field.setLength(0)
          }
          '\r' -> {
            currentRow.add(field.toString())
            field.setLength(0)
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
            currentRow = ArrayList()
            if (i + 1 < len && text[i + 1] == '\n') i++
          }
          '\n' -> {
            currentRow.add(field.toString())
            field.setLength(0)
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
            currentRow = ArrayList()
          }
          else -> field.append(ch)
        }
      }
      i++
    }

    if (field.isNotEmpty() || currentRow.isNotEmpty()) {
      currentRow.add(field.toString())
      if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
    }

    return rows
  }

  private fun findBestHeaderRowIndex(rows: List<List<String>>): Int {
    val inspectLimit = minOf(rows.size, 15)
    var bestIdx = 0
    var bestScore = -1
    for (i in 0 until inspectLimit) {
      val mappedCount = mapHeadersToSchema(rows[i]).size
      if (mappedCount > bestScore) {
        bestScore = mappedCount
        bestIdx = i
      }
    }
    return bestIdx
  }

  private fun mapHeadersToSchema(headerCells: List<String>): Map<Int, ExcelColumn> {
    val result = LinkedHashMap<Int, ExcelColumn>()
    val usedColumns = HashSet<ExcelColumn>()
    headerCells.forEachIndexed { idx, rawHeader ->
      val col = ExcelColumn.fromHeader(rawHeader)
      if (col != null && usedColumns.add(col)) {
        result[idx] = col
      }
    }
    return result
  }

  private fun columnIndexFromCellRef(ref: String): Int {
    var col = 0
    for (ch in ref) {
      if (ch in 'A'..'Z') {
        col = col * 26 + (ch - 'A' + 1)
      } else if (ch in 'a'..'z') {
        col = col * 26 + (ch - 'a' + 1)
      } else {
        break
      }
    }
    return if (col > 0) col - 1 else 0
  }

  private fun setCellAtIndex(cells: ArrayList<String>, index: Int, value: String) {
    while (cells.size <= index) {
      cells.add("")
    }
    cells[index] = value
  }

  private fun isZipHeader(stream: BufferedInputStream): Boolean {
    stream.mark(4)
    val sig = ByteArray(4)
    val read = stream.read(sig, 0, 4)
    stream.reset()
    return read >= 4 &&
      sig[0] == 0x50.toByte() &&
      sig[1] == 0x4B.toByte() &&
      (sig[2] == 0x03.toByte() || sig[2] == 0x05.toByte() || sig[2] == 0x07.toByte())
  }

  private fun readBoundedBytes(zip: ZipInputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream(16 * 1024)
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
      val read = zip.read(buffer)
      if (read <= 0) break
      total += read
      if (total > maxBytes) {
        throw IllegalArgumentException("Spreadsheet XML entry exceeds safe size limit.")
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  private fun String.localName(): String {
    val colon = indexOf(':')
    return if (colon >= 0) substring(colon + 1) else this
  }

  fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
              val name = cursor.getString(idx)
              if (!name.isNullOrBlank()) return name
            }
          }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "spreadsheet"
  }

  private fun detectFormat(context: Context, uri: Uri, displayName: String): FileFormat {
    val lower = displayName.lowercase()
    if (lower.endsWith(".csv") || lower.endsWith(".tsv") || lower.endsWith(".txt")) {
      return FileFormat.CSV
    }
    if (lower.endsWith(".xlsx") || lower.endsWith(".xlsm")) {
      return FileFormat.XLSX
    }
    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
    return if (mime.contains("csv") || mime.contains("text/")) FileFormat.CSV else FileFormat.XLSX
  }
}
