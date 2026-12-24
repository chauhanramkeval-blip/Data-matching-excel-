package com.example

import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * High-speed normalization and row-matching engine keyed by [ExcelColumn.CODE].
 * Supports duplicate CODE occurrences by pairing rows in deterministic encounter order.
 */
object MatchingEngine {

  private val multiSpaceRegex = Regex("\\s+")

  fun compare(
    file1: ImportedSheet,
    file2: ImportedSheet,
    config: MatchConfig,
  ): MatchReport {
    val startMs = System.currentTimeMillis()
    val columnsToCompare = config.activeColumns

    // Index File 2 rows by normalized CODE preserving encounter order for duplicates
    val file2Buckets = LinkedHashMap<String, ArrayDeque<SheetRow>>(file2.rows.size)
    for (row in file2.rows) {
      val key = normalizeKey(row.code, config)
      file2Buckets.getOrPut(key) { ArrayDeque() }.addLast(row)
    }

    val results = ArrayList<MatchRowResult>(maxOf(file1.rows.size, file2.rows.size))
    val columnMismatchCounts = LinkedHashMap<ExcelColumn, Int>()
    var matchedCount = 0
    var mismatchedCount = 0
    var missingCount = 0
    var extraCount = 0
    var nextId = 1

    // Walk File 1 rows in order and pair with File 2 rows
    for (row1 in file1.rows) {
      val key = normalizeKey(row1.code, config)
      val bucket = file2Buckets[key]
      val row2 = if (bucket != null && bucket.isNotEmpty()) bucket.removeFirst() else null

      if (row2 == null) {
        missingCount++
        results.add(
          MatchRowResult(
            id = nextId++,
            code = formatDisplayCode(row1.code, config),
            status = MatchStatus.MISSING_IN_FILE2,
            file1Row = row1,
            file2Row = null,
            diffs = emptyList(),
          )
        )
      } else {
        val diffs = ArrayList<FieldDiff>()
        for (column in columnsToCompare) {
          val raw1 = row1.valueOf(column)
          val raw2 = row2.valueOf(column)
          val norm1 = normalizeValue(raw1, config)
          val norm2 = normalizeValue(raw2, config)
          if (norm1 != norm2) {
            diffs.add(FieldDiff(column = column, file1Value = raw1, file2Value = raw2))
            columnMismatchCounts[column] = (columnMismatchCounts[column] ?: 0) + 1
          }
        }

        if (diffs.isEmpty()) {
          matchedCount++
          results.add(
            MatchRowResult(
              id = nextId++,
              code = formatDisplayCode(row1.code, config),
              status = MatchStatus.MATCHED,
              file1Row = row1,
              file2Row = row2,
              diffs = emptyList(),
            )
          )
        } else {
          mismatchedCount++
          results.add(
            MatchRowResult(
              id = nextId++,
              code = formatDisplayCode(row1.code, config),
              status = MatchStatus.MISMATCH,
              file1Row = row1,
              file2Row = row2,
              diffs = diffs,
            )
          )
        }
      }
    }

    // Remaining unpaired rows in File 2 are EXTRA IN FILE 2
    for (bucket in file2Buckets.values) {
      while (bucket.isNotEmpty()) {
        val row2 = bucket.removeFirst()
        extraCount++
        results.add(
          MatchRowResult(
            id = nextId++,
            code = formatDisplayCode(row2.code, config),
            status = MatchStatus.EXTRA_IN_FILE2,
            file1Row = null,
            file2Row = row2,
            diffs = emptyList(),
          )
        )
      }
    }

    val durationMs = System.currentTimeMillis() - startMs
    val timestamp = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())

    val summary =
      MatchSummary(
        totalRows = results.size,
        matchedCount = matchedCount,
        mismatchedCount = mismatchedCount,
        missingCount = missingCount,
        extraCount = extraCount,
        columnMismatchCounts =
          columnMismatchCounts.entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value },
        durationMs = durationMs,
        comparedAtFormatted = timestamp,
      )

    return MatchReport(
      results = results,
      summary = summary,
      configUsed = config,
      file1Name = file1.displayName,
      file2Name = file2.displayName,
      file1RowCount = file1.rowCount,
      file2RowCount = file2.rowCount,
    )
  }

  fun normalizeKey(raw: String, config: MatchConfig): String =
    normalizeValue(raw, config.copy(caseInsensitive = true))

  fun normalizeValue(raw: String, config: MatchConfig): String {
    var value = raw.trim()
    if (config.collapseExtraSpaces && value.isNotEmpty()) {
      value = multiSpaceRegex.replace(value, " ")
    }
    if (config.normalizeNumbers && value.isNotEmpty()) {
      canonicalizeNumberOrNull(value)?.let { return it }
    }
    if (config.caseInsensitive) {
      value = value.uppercase(Locale.ROOT)
    }
    return value
  }

  /**
   * Converts numeric strings like `"150.0"`, `"0.090"`, `"00150"` to canonical plain strings
   * (`"150"`, `"0.09"`). Returns null for alphanumeric values (e.g. `"10-L"`, `"L7 A"`).
   */
  private fun canonicalizeNumberOrNull(text: String): String? {
    val clean = text.replace(",", "")
    if (clean.isEmpty()) return null
    val first = clean[0]
    if (first !in '0'..'9' && first != '-' && first != '+' && first != '.') return null
    // Avoid mis-parsing identifiers with letters or dashes like "10-L"
    for (i in 1 until clean.length) {
      val c = clean[i]
      if (c !in '0'..'9' && c != '.') return null
    }
    return runCatching {
      val bd = BigDecimal(clean)
      if (bd.compareTo(BigDecimal.ZERO) == 0) {
        "0"
      } else {
        bd.stripTrailingZeros().toPlainString()
      }
    }.getOrNull()
  }

  private fun formatDisplayCode(raw: String, config: MatchConfig): String {
    val trimmed = raw.trim()
    return if (config.normalizeNumbers) {
      canonicalizeNumberOrNull(trimmed) ?: trimmed
    } else {
      trimmed
    }
  }
}
