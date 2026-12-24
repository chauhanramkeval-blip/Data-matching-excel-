package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExcelMatcherThemeTokens
import com.example.ui.theme.MonoCellStyle
import com.example.ui.theme.MonoCodeStyle

@Composable
private fun statusVisuals(status: MatchStatus): Triple<Color, Color, ImageVector> {
  val palette = ExcelMatcherThemeTokens.status
  return when (status) {
    MatchStatus.MATCHED -> Triple(palette.matchedText, palette.matchedBg, Icons.Rounded.CheckCircle)
    MatchStatus.MISMATCH -> Triple(palette.mismatchText, palette.mismatchBg, Icons.Rounded.ReportProblem)
    MatchStatus.MISSING_IN_FILE2 -> Triple(palette.missingText, palette.missingBg, Icons.Rounded.RemoveCircleOutline)
    MatchStatus.EXTRA_IN_FILE2 -> Triple(palette.extraText, palette.extraBg, Icons.Rounded.AddCircleOutline)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResultsCardList(
  rows: List<MatchRowResult>,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = contentPadding,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(items = rows, key = { it.id }) { row ->
      ComparisonResultCard(row = row)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonResultCard(row: MatchRowResult) {
  val statusPalette = ExcelMatcherThemeTokens.status
  val (fg, bg, icon) = statusVisuals(row.status)
  var expanded by rememberSaveable(row.id) { mutableStateOf(row.status == MatchStatus.MISMATCH) }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable { expanded = !expanded },
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border =
      BorderStroke(
        width = if (row.status == MatchStatus.MISMATCH) 1.5.dp else 1.dp,
        color =
          when (row.status) {
            MatchStatus.MISMATCH -> statusPalette.mismatchBorder
            MatchStatus.MISSING_IN_FILE2 -> statusPalette.missingBorder.copy(alpha = 0.7f)
            MatchStatus.EXTRA_IN_FILE2 -> statusPalette.extraBorder.copy(alpha = 0.7f)
            MatchStatus.MATCHED -> MaterialTheme.colorScheme.outlineVariant
          },
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Header row: CODE + Status pill + expand chevron
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = row.status.label,
            tint = fg,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = row.code.ifBlank { "—" },
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val itemCode = row.primaryValue(ExcelColumn.ITEM)
          if (itemCode.isNotBlank()) {
            MiniBadge(
              text = itemCode,
              bg = MaterialTheme.colorScheme.surfaceVariant,
              fg = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MiniBadge(
            text = row.status.label,
            bg = bg,
            fg = fg,
          )
          Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Collapse details" else "Expand details",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      // Quick key metadata line (LOT, BLOCKNAME, PALLET NO, Qty)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        QuickMetaPair("LOT", row.primaryValue(ExcelColumn.LOT), ExcelColumn.LOT in row.diffMap)
        QuickMetaPair(
          "BLOCK",
          row.primaryValue(ExcelColumn.BLOCKNAME),
          ExcelColumn.BLOCKNAME in row.diffMap,
        )
        QuickMetaPair(
          "PALLET",
          row.primaryValue(ExcelColumn.PALLET_NO),
          ExcelColumn.PALLET_NO in row.diffMap,
        )
        QuickMetaPair("Qty", row.primaryValue(ExcelColumn.QTY), ExcelColumn.QTY in row.diffMap)
      }

      // Highlighted mismatch diff pills
      if (row.diffs.isNotEmpty()) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          row.diffs.forEach { diff ->
            val left = diff.file1Value.ifBlank { "∅" }
            val right = diff.file2Value.ifBlank { "∅" }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = statusPalette.mismatchBg,
              border = BorderStroke(1.dp, statusPalette.mismatchBorder),
            ) {
              Text(
                text = "${diff.column.header}: $left → $right",
                style = MonoCellStyle.copy(color = statusPalette.mismatchText, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      // Expanded full 12-column details grid
      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(modifier = Modifier.height(2.dp))
          ExcelColumn.COMPARABLE.chunked(2).forEach { pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              pair.forEach { column ->
                val diff = row.diffMap[column]
                val cellBg =
                  if (diff != null) statusPalette.mismatchCellBg.copy(alpha = 0.55f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                val valueText =
                  if (diff != null) {
                    "${diff.file1Value.ifBlank { "∅" }} → ${diff.file2Value.ifBlank { "∅" }}"
                  } else {
                    row.primaryValue(column).ifBlank { "—" }
                  }
                Column(
                  modifier =
                    Modifier.weight(1f)
                      .clip(RoundedCornerShape(8.dp))
                      .background(cellBg)
                      .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                  Text(
                    text = column.header,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (diff != null) statusPalette.mismatchText else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = valueText,
                    style =
                      MonoCellStyle.copy(
                        color =
                          if (diff != null) statusPalette.mismatchText
                          else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (diff != null) FontWeight.Bold else FontWeight.Medium,
                      ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuickMetaPair(label: String, value: String, isMismatch: Boolean) {
  val palette = ExcelMatcherThemeTokens.status
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = "$label:",
      style = MaterialTheme.typography.bodySmall,
      color = if (isMismatch) palette.mismatchText else MaterialTheme.colorScheme.onSurfaceVariant,
      fontWeight = if (isMismatch) FontWeight.Bold else FontWeight.Normal,
    )
    Text(
      text = value.ifBlank { "—" },
      style =
        MonoCellStyle.copy(
          color = if (isMismatch) palette.mismatchText else MaterialTheme.colorScheme.onSurface,
          fontWeight = if (isMismatch) FontWeight.Bold else FontWeight.Medium,
        ),
      maxLines = 1,
    )
  }
}

/**
 * Horizontally scrollable 12-column + STATUS spreadsheet table.
 * Mismatched cells are highlighted in amber showing `File1 → File2`.
 */
@Composable
fun ResultsDataTable(
  rows: List<MatchRowResult>,
  contentPadding: PaddingValues,
  modifier: Modifier = Modifier,
) {
  val hScrollState = rememberScrollState()
  val palette = ExcelMatcherThemeTokens.status
  val headerBg = MaterialTheme.colorScheme.primary
  val headerFg = MaterialTheme.colorScheme.onPrimary
  val stripeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
  val borderColor = MaterialTheme.colorScheme.outlineVariant

  Surface(
    modifier = modifier.fillMaxSize().padding(horizontal = 12.dp),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Table header row synced with horizontal scroll
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(hScrollState)
            .background(headerBg)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TableHeaderCell(text = "STATUS", widthDp = 124, color = headerFg)
        ExcelColumn.ALL.forEach { col ->
          TableHeaderCell(text = col.header, widthDp = col.tableWidthDp, color = headerFg)
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
      ) {
        itemsIndexed(items = rows, key = { _, item -> item.id }) { index, row ->
          val (statusFg, statusBg, _) = statusVisuals(row.status)
          val rowBaseBg =
            when {
              row.status == MatchStatus.MISSING_IN_FILE2 -> palette.missingBg.copy(alpha = 0.35f)
              row.status == MatchStatus.EXTRA_IN_FILE2 -> palette.extraBg.copy(alpha = 0.35f)
              index % 2 == 1 -> stripeBg
              else -> MaterialTheme.colorScheme.surface
            }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .horizontalScroll(hScrollState)
                .background(rowBaseBg)
                .border(0.5.dp, borderColor),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.width(124.dp)
                  .background(statusBg.copy(alpha = 0.85f))
                  .padding(horizontal = 8.dp, vertical = 10.dp),
              contentAlignment = Alignment.CenterStart,
            ) {
              Text(
                text = row.status.shortLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = statusFg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            ExcelColumn.ALL.forEach { col ->
              val diff = row.diffMap[col]
              val cellBg =
                if (diff != null) palette.mismatchCellBg.copy(alpha = 0.72f) else Color.Transparent
              val cellText =
                if (diff != null) {
                  "${diff.file1Value.ifBlank { "∅" }} → ${diff.file2Value.ifBlank { "∅" }}"
                } else {
                  row.primaryValue(col).ifBlank { "—" }
                }

              Box(
                modifier =
                  Modifier.width(
                    if (diff != null) maxOf(col.tableWidthDp, 136).dp else col.tableWidthDp.dp
                  )
                    .background(cellBg)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                Text(
                  text = cellText,
                  style =
                    if (col == ExcelColumn.CODE) {
                      MonoCodeStyle.copy(fontSize = MonoCellStyle.fontSize)
                    } else {
                      MonoCellStyle
                    },
                  fontWeight =
                    if (diff != null || col == ExcelColumn.CODE) FontWeight.Bold
                    else FontWeight.Normal,
                  color =
                    if (diff != null) palette.mismatchText
                    else MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TableHeaderCell(
  text: String,
  widthDp: Int,
  color: Color,
) {
  Box(
    modifier = Modifier.width(widthDp.dp).padding(horizontal = 8.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
