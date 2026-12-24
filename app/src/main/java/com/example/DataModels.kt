package com.example

import android.net.Uri
import androidx.compose.runtime.Immutable

/**
 * Exact 12-column schema required by Excel Matcher Pro.
 * [CODE] is always the primary matching key.
 */
enum class ExcelColumn(
  val header: String,
  val aliases: Set<String> = emptySet(),
  val isPrimaryKey: Boolean = false,
  val tableWidthDp: Int = 104,
) {
  CODE(
    header = "CODE",
    aliases = setOf("ITEMCODE", "ITEM_CODE", "BARCODE", "ID", "KEY"),
    isPrimaryKey = true,
    tableWidthDp = 128,
  ),
  HEIGHTX(header = "HEIGHTX", aliases = setOf("HEIGHT", "HT", "H"), tableWidthDp = 90),
  ITEM(header = "ITEM", aliases = setOf("ITEMTYPE", "ITEMS"), tableWidthDp = 82),
  WIDTHX(header = "WIDTHX", aliases = setOf("WIDTH", "WD", "W"), tableWidthDp = 90),
  IPO(header = "IPO", aliases = setOf("IPONO", "IPO_NO"), tableWidthDp = 82),
  LOT(header = "LOT", aliases = setOf("LOTNO", "LOT_NO"), tableWidthDp = 96),
  BLOCKNAME(header = "BLOCKNAME", aliases = setOf("BLOCK", "BLOCK_NAME"), tableWidthDp = 112),
  AREA(header = "AREA", aliases = setOf("SQM", "AREASQM"), tableWidthDp = 86),
  NAMES(header = "Names", aliases = setOf("NAME", "PROJECT", "PROJECTNAME"), tableWidthDp = 152),
  TYPE(header = "TYPE", aliases = setOf("TYPES", "CATEGORY"), tableWidthDp = 82),
  QTY(header = "Qty", aliases = setOf("QUANTITY", "PCS"), tableWidthDp = 72),
  PALLET_NO(
    header = "PALLET NO",
    aliases = setOf("PALLETNO", "PALLET_NO", "PALLET", "PALLETNUMBER"),
    tableWidthDp = 112,
  );

  companion object {
    val ALL: List<ExcelColumn> = entries
    val COMPARABLE: List<ExcelColumn> = entries.filter { !it.isPrimaryKey }

    fun normalizeHeaderKey(raw: String): String =
      raw.replace("\uFEFF", "")
        .trim()
        .uppercase()
        .replace(Regex("[^A-Z0-9]+"), "")

    fun fromHeader(raw: String): ExcelColumn? {
      val key = normalizeHeaderKey(raw)
      if (key.isEmpty()) return null
      return entries.firstOrNull { column ->
        normalizeHeaderKey(column.header) == key || column.aliases.any { it == key }
      }
    }
  }
}

enum class FileFormat(val label: String) {
  XLSX("XLSX"),
  CSV("CSV"),
}

@Immutable
data class SheetRow(
  val rowNumber: Int,
  val values: Map<ExcelColumn, String>,
) {
  val code: String
    get() = values[ExcelColumn.CODE].orEmpty()

  fun valueOf(column: ExcelColumn): String = values[column].orEmpty()
}

@Immutable
data class ImportedSheet(
  val uriString: String,
  val displayName: String,
  val format: FileFormat,
  val sheetName: String,
  val rows: List<SheetRow>,
  val matchedColumns: Set<ExcelColumn>,
  val missingSchemaColumns: List<ExcelColumn>,
  val detectedHeaderCount: Int,
  val duplicateCodeCount: Int,
  val parseDurationMs: Long,
) {
  val rowCount: Int
    get() = rows.size
}

enum class MatchStatus(val label: String, val shortLabel: String) {
  MATCHED("MATCHED", "Matched"),
  MISMATCH("MISMATCH", "Mismatch"),
  MISSING_IN_FILE2("MISSING IN FILE 2", "Missing"),
  EXTRA_IN_FILE2("EXTRA IN FILE 2", "Extra"),
}

enum class StatusFilter(val label: String) {
  ALL("All"),
  MATCHED("Matched"),
  MISMATCH("Mismatch"),
  MISSING("Missing"),
  EXTRA("Extra"),
}

enum class ResultsViewMode {
  CARDS,
  TABLE,
}

@Immutable
data class FieldDiff(
  val column: ExcelColumn,
  val file1Value: String,
  val file2Value: String,
) {
  fun formatted(): String {
    val left = file1Value.ifBlank { "∅" }
    val right = file2Value.ifBlank { "∅" }
    return "${column.header}: $left -> $right"
  }
}

@Immutable
data class MatchRowResult(
  val id: Int,
  val code: String,
  val status: MatchStatus,
  val file1Row: SheetRow?,
  val file2Row: SheetRow?,
  val diffs: List<FieldDiff>,
) {
  val diffMap: Map<ExcelColumn, FieldDiff> = diffs.associateBy { it.column }

  val diffSummary: String
    get() = diffs.joinToString("; ") { it.formatted() }

  fun primaryValue(column: ExcelColumn): String =
    when (status) {
      MatchStatus.EXTRA_IN_FILE2 -> file2Row?.valueOf(column).orEmpty()
      else -> file1Row?.valueOf(column) ?: file2Row?.valueOf(column).orEmpty()
    }

  fun searchText(): String {
    val parts = buildList {
      add(code)
      add(primaryValue(ExcelColumn.LOT))
      add(primaryValue(ExcelColumn.BLOCKNAME))
      add(primaryValue(ExcelColumn.PALLET_NO))
      add(primaryValue(ExcelColumn.ITEM))
      add(primaryValue(ExcelColumn.NAMES))
      file2Row?.let {
        add(it.valueOf(ExcelColumn.LOT))
        add(it.valueOf(ExcelColumn.BLOCKNAME))
        add(it.valueOf(ExcelColumn.PALLET_NO))
      }
    }
    return parts.joinToString(" ").lowercase()
  }
}

@Immutable
data class MatchSummary(
  val totalRows: Int = 0,
  val matchedCount: Int = 0,
  val mismatchedCount: Int = 0,
  val missingCount: Int = 0,
  val extraCount: Int = 0,
  val columnMismatchCounts: Map<ExcelColumn, Int> = emptyMap(),
  val durationMs: Long = 0L,
  val comparedAtFormatted: String = "",
) {
  val matchRatePercent: Int
    get() = if (totalRows == 0) 0 else ((matchedCount * 100f) / totalRows).toInt()
}

@Immutable
data class MatchConfig(
  val matchAllColumns: Boolean = true,
  val selectedColumns: Set<ExcelColumn> = ExcelColumn.COMPARABLE.toSet(),
  val caseInsensitive: Boolean = true,
  val collapseExtraSpaces: Boolean = true,
  val normalizeNumbers: Boolean = true,
) {
  val activeColumns: List<ExcelColumn>
    get() =
      if (matchAllColumns) {
        ExcelColumn.COMPARABLE
      } else {
        ExcelColumn.COMPARABLE.filter { it in selectedColumns }
      }
}

sealed interface FileSlotState {
  data object Empty : FileSlotState

  data class Loading(val displayName: String) : FileSlotState

  data class Loaded(val sheet: ImportedSheet) : FileSlotState

  data class Error(val message: String) : FileSlotState
}

@Immutable
data class MatchReport(
  val results: List<MatchRowResult>,
  val summary: MatchSummary,
  val configUsed: MatchConfig,
  val file1Name: String,
  val file2Name: String,
  val file1RowCount: Int,
  val file2RowCount: Int,
)

@Immutable
data class MatcherUiState(
  val file1: FileSlotState = FileSlotState.Empty,
  val file2: FileSlotState = FileSlotState.Empty,
  val config: MatchConfig = MatchConfig(),
  val isMatching: Boolean = false,
  val isExporting: Boolean = false,
  val report: MatchReport? = null,
  val statusFilter: StatusFilter = StatusFilter.ALL,
  val searchQuery: String = "",
  val viewMode: ResultsViewMode = ResultsViewMode.CARDS,
  val showSettingsSheet: Boolean = false,
  val showExportDialog: Boolean = false,
  val bannerMessage: String? = null,
  val isErrorBanner: Boolean = false,
  val lastExportedFileName: String? = null,
  val lastExportedUri: Uri? = null,
) {
  val file1Sheet: ImportedSheet?
    get() = (file1 as? FileSlotState.Loaded)?.sheet

  val file2Sheet: ImportedSheet?
    get() = (file2 as? FileSlotState.Loaded)?.sheet

  val canCompare: Boolean
    get() = file1Sheet != null && file2Sheet != null && !isMatching

  val isBusy: Boolean
    get() =
      file1 is FileSlotState.Loading ||
        file2 is FileSlotState.Loading ||
        isMatching ||
        isExporting
}
