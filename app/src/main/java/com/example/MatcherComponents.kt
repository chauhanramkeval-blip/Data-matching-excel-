package com.example

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ExcelMatcherThemeTokens
import com.example.ui.theme.MonoCellStyle
import com.example.ui.theme.MonoStatStyle

@Composable
fun FileImportCard(
  slot: Int,
  title: String,
  state: FileSlotState,
  onPickClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val status = ExcelMatcherThemeTokens.status
  val badgeBg = if (slot == 1) status.file1BadgeBg else status.file2BadgeBg
  val badgeText = if (slot == 1) status.file1BadgeText else status.file2BadgeText
  val isLoaded = state is FileSlotState.Loaded
  val isError = state is FileSlotState.Error

  val borderColor by animateColorAsState(
    targetValue =
      when {
        isError -> status.missingBorder
        isLoaded -> badgeBg.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline
      },
    label = "fileCardBorder",
  )

  Surface(
    onClick = onPickClick,
    modifier = modifier.fillMaxWidth().testTag("select_file_${slot}_button"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = if (isLoaded) 2.dp else 0.dp,
    border = BorderStroke(if (isLoaded) 1.5.dp else 1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Slot badge (F1 / F2)
      Box(
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(badgeBg),
        contentAlignment = Alignment.Center,
      ) {
        when (state) {
          is FileSlotState.Loading -> {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.5.dp,
              color = badgeText,
            )
          }
          is FileSlotState.Loaded -> {
            Text(
              text = "F$slot",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = badgeText,
            )
          }
          is FileSlotState.Error -> {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = badgeText,
              modifier = Modifier.size(22.dp),
            )
          }
          FileSlotState.Empty -> {
            Icon(
              imageVector = Icons.Rounded.FileUpload,
              contentDescription = null,
              tint = badgeText,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        when (state) {
          FileSlotState.Empty -> {
            Text(
              text = stringResource(R.string.no_file_selected),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          is FileSlotState.Loading -> {
            Text(
              text = state.displayName,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.import_progress_parsing),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          is FileSlotState.Loaded -> {
            Text(
              text = state.sheet.displayName,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              MiniBadge(
                text = state.sheet.format.label,
                bg = MaterialTheme.colorScheme.surfaceVariant,
                fg = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = stringResource(R.string.rows_count_format, state.sheet.rowCount),
                style = MonoCellStyle.copy(color = MaterialTheme.colorScheme.primary),
                maxLines = 1,
              )
              Text(
                text = "· ${state.sheet.matchedColumns.size}/${ExcelColumn.ALL.size} cols",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
            if (state.sheet.duplicateCodeCount > 0) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = status.mismatchText,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = "${state.sheet.duplicateCodeCount} duplicate CODEs paired in order",
                  style = MaterialTheme.typography.bodySmall,
                  color = status.mismatchText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          is FileSlotState.Error -> {
            Text(
              text = state.message,
              style = MaterialTheme.typography.bodySmall,
              color = status.missingText,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (isLoaded) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = "File loaded",
          tint = status.matchedText,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
fun MiniBadge(
  text: String,
  bg: Color,
  fg: Color,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(6.dp))
        .background(bg)
        .padding(horizontal = 6.dp, vertical = 2.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = fg,
      maxLines = 1,
    )
  }
}

@Composable
fun SummaryDashboardCard(
  summary: MatchSummary,
  activeFilter: StatusFilter,
  onSelectFilter: (StatusFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  val status = ExcelMatcherThemeTokens.status

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Proportional visual bar
      if (summary.totalRows > 0) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .height(8.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.surfaceVariant),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          val total = summary.totalRows.toFloat()
          if (summary.matchedCount > 0) {
            Box(
              modifier =
                Modifier.weight(summary.matchedCount / total)
                  .fillMaxHeight()
                  .background(status.matchedText)
            )
          }
          if (summary.mismatchedCount > 0) {
            Box(
              modifier =
                Modifier.weight(summary.mismatchedCount / total)
                  .fillMaxHeight()
                  .background(status.mismatchText)
            )
          }
          if (summary.missingCount > 0) {
            Box(
              modifier =
                Modifier.weight(summary.missingCount / total)
                  .fillMaxHeight()
                  .background(status.missingText)
            )
          }
          if (summary.extraCount > 0) {
            Box(
              modifier =
                Modifier.weight(summary.extraCount / total)
                  .fillMaxHeight()
                  .background(status.extraText)
            )
          }
        }
      }

      // 5 tappable KPI metric tiles
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        MetricTile(
          label = stringResource(R.string.stat_total),
          value = summary.totalRows,
          fg = MaterialTheme.colorScheme.onSurface,
          bg = MaterialTheme.colorScheme.surfaceVariant,
          border = MaterialTheme.colorScheme.outlineVariant,
          selected = activeFilter == StatusFilter.ALL,
          onClick = { onSelectFilter(StatusFilter.ALL) },
          testTag = "stat_card_total",
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = stringResource(R.string.stat_matched),
          value = summary.matchedCount,
          fg = status.matchedText,
          bg = status.matchedBg,
          border = status.matchedBorder,
          selected = activeFilter == StatusFilter.MATCHED,
          onClick = { onSelectFilter(StatusFilter.MATCHED) },
          testTag = "stat_card_matched",
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = stringResource(R.string.stat_mismatched),
          value = summary.mismatchedCount,
          fg = status.mismatchText,
          bg = status.mismatchBg,
          border = status.mismatchBorder,
          selected = activeFilter == StatusFilter.MISMATCH,
          onClick = { onSelectFilter(StatusFilter.MISMATCH) },
          testTag = "stat_card_mismatched",
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = stringResource(R.string.stat_missing),
          value = summary.missingCount,
          fg = status.missingText,
          bg = status.missingBg,
          border = status.missingBorder,
          selected = activeFilter == StatusFilter.MISSING,
          onClick = { onSelectFilter(StatusFilter.MISSING) },
          testTag = "stat_card_missing",
          modifier = Modifier.weight(1f),
        )
        MetricTile(
          label = stringResource(R.string.stat_extra),
          value = summary.extraCount,
          fg = status.extraText,
          bg = status.extraBg,
          border = status.extraBorder,
          selected = activeFilter == StatusFilter.EXTRA,
          onClick = { onSelectFilter(StatusFilter.EXTRA) },
          testTag = "stat_card_extra",
          modifier = Modifier.weight(1f),
        )
      }

      // Meta caption line with match rate and top mismatching columns
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "${summary.matchRatePercent}% exact match · ${summary.durationMs} ms",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (summary.columnMismatchCounts.isNotEmpty()) {
          val top =
            summary.columnMismatchCounts.entries.take(2).joinToString(" · ") {
              "${it.key.header} (${it.value})"
            }
          Text(
            text = "Top diffs: $top",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = status.mismatchText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun MetricTile(
  label: String,
  value: Int,
  fg: Color,
  bg: Color,
  border: Color,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier =
      modifier
        .testTag(testTag)
        .semantics { contentDescription = "$label: $value rows" },
    shape = RoundedCornerShape(12.dp),
    color = bg,
    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) fg else border.copy(alpha = 0.6f)),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = formatCompactCount(value),
        style = MonoStatStyle.copy(fontSize = if (value >= 1000) 15.sp else 18.sp),
        color = fg,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = fg.copy(alpha = 0.9f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private fun formatCompactCount(n: Int): String =
  when {
    n >= 10_000 -> "${n / 1000}k"
    else -> n.toString()
  }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MatchSettingsSheet(
  currentConfig: MatchConfig,
  onDismiss: () -> Unit,
  onApply: (MatchConfig) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var draft by remember(currentConfig) { mutableStateOf(currentConfig) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Tune,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Column {
          Text(
            text = stringResource(R.string.settings_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              stringResource(
                R.string.active_columns_format,
                draft.activeColumns.size,
                ExcelColumn.COMPARABLE.size,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SettingToggleRow(
        title = stringResource(R.string.setting_match_all),
        description = stringResource(R.string.setting_match_all_desc),
        checked = draft.matchAllColumns,
        onCheckedChange = { all ->
          draft =
            draft.copy(
              matchAllColumns = all,
              selectedColumns =
                if (all) ExcelColumn.COMPARABLE.toSet() else draft.selectedColumns.ifEmpty { ExcelColumn.COMPARABLE.toSet() },
            )
        },
        testTag = "toggle_match_all_columns",
      )

      if (!draft.matchAllColumns) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = stringResource(R.string.setting_select_specific),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              TextButton(
                onClick = { draft = draft.copy(selectedColumns = ExcelColumn.COMPARABLE.toSet()) },
                modifier = Modifier.testTag("settings_select_all_cols"),
              ) {
                Text(stringResource(R.string.setting_select_all))
              }
              TextButton(
                onClick = { draft = draft.copy(selectedColumns = emptySet()) },
                modifier = Modifier.testTag("settings_clear_all_cols"),
              ) {
                Text(stringResource(R.string.setting_select_none))
              }
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            ExcelColumn.COMPARABLE.forEach { column ->
              val selected = column in draft.selectedColumns
              FilterChip(
                selected = selected,
                onClick = {
                  val next =
                    if (selected) draft.selectedColumns - column else draft.selectedColumns + column
                  draft = draft.copy(selectedColumns = next)
                },
                label = {
                  Text(
                    text = column.header,
                    style = MaterialTheme.typography.labelMedium,
                  )
                },
                leadingIcon =
                  if (selected) {
                    {
                      Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  } else {
                    null
                  },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
                modifier = Modifier.testTag("col_chip_${column.name.lowercase()}"),
              )
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      SettingToggleRow(
        title = stringResource(R.string.setting_case_insensitive),
        description = stringResource(R.string.setting_case_insensitive_desc),
        checked = draft.caseInsensitive,
        onCheckedChange = { draft = draft.copy(caseInsensitive = it) },
        testTag = "toggle_case_insensitive",
      )
      SettingToggleRow(
        title = stringResource(R.string.setting_trim_spaces),
        description = stringResource(R.string.setting_trim_spaces_desc),
        checked = draft.collapseExtraSpaces,
        onCheckedChange = { draft = draft.copy(collapseExtraSpaces = it) },
        testTag = "toggle_trim_spaces",
      )
      SettingToggleRow(
        title = stringResource(R.string.setting_normalize_numbers),
        description = stringResource(R.string.setting_normalize_numbers_desc),
        checked = draft.normalizeNumbers,
        onCheckedChange = { draft = draft.copy(normalizeNumbers = it) },
        testTag = "toggle_normalize_numbers",
      )

      Spacer(modifier = Modifier.height(4.dp))

      Button(
        onClick = { onApply(draft) },
        enabled = draft.matchAllColumns || draft.selectedColumns.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("apply_match_settings_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.SwapHoriz,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.settings_apply_button),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  description: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(
      modifier = Modifier.weight(1f).padding(end = 12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
fun ExportReportDialog(
  canDirectSaveToDownloads: Boolean,
  report: MatchReport,
  onSaveToDownloads: () -> Unit,
  onChooseFolder: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    icon = {
      Icon(
        imageVector = Icons.Rounded.GridOn,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = stringResource(R.string.export_dialog_title),
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.export_dialog_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text("Summary · Overview & column stats", style = MaterialTheme.typography.bodySmall)
            Text("Matched · ${report.summary.matchedCount} rows", style = MaterialTheme.typography.bodySmall)
            Text(
              "Mismatched · ${report.summary.mismatchedCount} rows (highlighted)",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text("Missing_in_File2 · ${report.summary.missingCount} rows", style = MaterialTheme.typography.bodySmall)
            Text("Extra_in_File2 · ${report.summary.extraCount} rows", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      if (canDirectSaveToDownloads) {
        Button(
          onClick = onSaveToDownloads,
          modifier = Modifier.testTag("export_save_downloads_button"),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.save_to_downloads))
        }
      } else {
        Button(
          onClick = onChooseFolder,
          modifier = Modifier.testTag("export_choose_folder_button"),
        ) {
          Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.save_as_button))
        }
      }
    },
    dismissButton = {
      if (canDirectSaveToDownloads) {
        OutlinedButton(
          onClick = onChooseFolder,
          modifier = Modifier.testTag("export_choose_folder_button"),
          colors = ButtonDefaults.outlinedButtonColors(),
        ) {
          Text(stringResource(R.string.save_as_button))
        }
      } else {
        TextButton(onClick = onDismiss) {
          Text(stringResource(R.string.error_dismiss))
        }
      }
    },
  )
}
