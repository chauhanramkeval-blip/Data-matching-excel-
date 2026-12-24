package com.example

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.theme.ExcelMatcherThemeTokens
import com.example.ui.theme.MonoCellStyle

private val SPREADSHEET_MIME_TYPES =
  arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "text/csv",
    "text/comma-separated-values",
    "text/plain",
    "application/octet-stream",
  )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatcherScreen(
  viewModel: ExcelMatcherViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val filteredRows by viewModel.filteredResults.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var importSectionExpanded by rememberSaveable { mutableStateOf(true) }

  // Collapse file pickers automatically once a report arrives so results dominate the viewport
  LaunchedEffect(state.report?.summary?.comparedAtFormatted) {
    if (state.report != null) {
      importSectionExpanded = false
    }
  }

  LaunchedEffect(state.bannerMessage) {
    val msg = state.bannerMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(
      message = msg,
      duration = if (state.isErrorBanner) SnackbarDuration.Long else SnackbarDuration.Short,
    )
    viewModel.dismissBanner()
  }

  val file1Picker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.importFile(slot = 1, uri = uri)
    }

  val file2Picker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.importFile(slot = 2, uri = uri)
    }

  val exportCreateDoc =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      )
    ) { uri ->
      if (uri != null) viewModel.exportToUri(uri)
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor =
            if (state.isErrorBanner) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.inverseSurface,
          contentColor =
            if (state.isErrorBanner) MaterialTheme.colorScheme.onErrorContainer
            else MaterialTheme.colorScheme.inverseOnSurface,
        )
      }
    },
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(MaterialTheme.colorScheme.primary),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.GridOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(19.dp),
              )
            }
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (state.report != null) {
                    "${state.config.activeColumns.size} cols · ${if (state.config.caseInsensitive) "Case-insensitive" else "Exact case"}"
                  } else {
                    stringResource(R.string.app_subtitle)
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        actions = {
          if (state.file1Sheet != null || state.file2Sheet != null) {
            IconButton(
              onClick = { viewModel.swapFiles() },
              modifier = Modifier.testTag("swap_files_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = stringResource(R.string.swap_files),
              )
            }
          }
          IconButton(
            onClick = { viewModel.setSettingsSheetVisible(true) },
            modifier = Modifier.testTag("match_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Tune,
              contentDescription = stringResource(R.string.cd_settings),
            )
          }
          if (state.file1Sheet != null || state.file2Sheet != null || state.report != null) {
            IconButton(
              onClick = {
                importSectionExpanded = true
                viewModel.clearSession()
              },
              modifier = Modifier.testTag("clear_session_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = stringResource(R.string.clear_all),
              )
            }
          }
        },
      )
    },
    bottomBar = {
      // Sticky Export CTA bar once a comparison report exists
      AnimatedVisibility(
        visible = state.report != null,
        enter = expandVertically(),
        exit = shrinkVertically(),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 4.dp,
          shadowElevation = 4.dp,
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { viewModel.setExportDialogVisible(true) },
              enabled = !state.isExporting,
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_report_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              if (state.isExporting) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.exporting_report))
              } else {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = stringResource(R.string.cd_export),
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = stringResource(R.string.export_report_button),
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      val isWide = maxWidth >= 680.dp

      Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (state.isMatching || state.isExporting) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        val report = state.report
        if (report == null) {
          // Onboarding & File Selection Workspace
          Column(
            modifier =
              Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .widthIn(max = 840.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            ImportSectionBlock(
              state = state,
              isWide = isWide,
              onPickFile1 = { file1Picker.launch(SPREADSHEET_MIME_TYPES) },
              onPickFile2 = { file2Picker.launch(SPREADSHEET_MIME_TYPES) },
              onCompare = { viewModel.runMatch() },
              onOpenSettings = { viewModel.setSettingsSheetVisible(true) },
            )

            EmptyCompareIllustrationCard()

            SchemaPreviewCard()

            Spacer(modifier = Modifier.height(16.dp))
          }
        } else {
          // Active Comparison Results Dashboard
          Column(
            modifier =
              Modifier.fillMaxSize()
                .widthIn(max = if (isWide) 1280.dp else 900.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Compact collapsible file header bar
            Surface(
              onClick = { importSectionExpanded = !importSectionExpanded },
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  val palette = ExcelMatcherThemeTokens.status
                  MiniBadge("F1", palette.file1BadgeBg, palette.file1BadgeText)
                  Text(
                    text = "${report.file1Name} (${report.file1RowCount})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  Text("vs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  MiniBadge("F2", palette.file2BadgeBg, palette.file2BadgeText)
                  Text(
                    text = "${report.file2Name} (${report.file2RowCount})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                }
                Icon(
                  imageVector =
                    if (importSectionExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                  contentDescription = "Toggle file picker",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            AnimatedVisibility(visible = importSectionExpanded) {
              Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ImportSectionBlock(
                  state = state,
                  isWide = isWide,
                  onPickFile1 = { file1Picker.launch(SPREADSHEET_MIME_TYPES) },
                  onPickFile2 = { file2Picker.launch(SPREADSHEET_MIME_TYPES) },
                  onCompare = { viewModel.runMatch() },
                  onOpenSettings = { viewModel.setSettingsSheetVisible(true) },
                )
              }
            }

            // Summary KPI cards + proportional match bar
            SummaryDashboardCard(
              summary = report.summary,
              activeFilter = state.statusFilter,
              onSelectFilter = { viewModel.setStatusFilter(it) },
              modifier = Modifier.padding(horizontal = 16.dp),
            )

            // Search bar + view mode toggle
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier.weight(1f).testTag("search_results_input"),
                placeholder = {
                  Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                },
                trailingIcon = {
                  if (state.searchQuery.isNotEmpty()) {
                    IconButton(
                      onClick = { viewModel.setSearchQuery("") },
                      modifier = Modifier.testTag("clear_search_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_search),
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  ),
              )

              Surface(
                onClick = { viewModel.toggleViewMode() },
                modifier = Modifier.size(52.dp).testTag("toggle_view_mode_button"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector =
                      if (state.viewMode == ResultsViewMode.CARDS) Icons.Rounded.TableChart
                      else Icons.Rounded.ViewAgenda,
                    contentDescription = stringResource(R.string.cd_toggle_view),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }

            // Filter chips + row counter
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StatusFilter.entries.forEach { filter ->
                val count =
                  when (filter) {
                    StatusFilter.ALL -> report.summary.totalRows
                    StatusFilter.MATCHED -> report.summary.matchedCount
                    StatusFilter.MISMATCH -> report.summary.mismatchedCount
                    StatusFilter.MISSING -> report.summary.missingCount
                    StatusFilter.EXTRA -> report.summary.extraCount
                  }
                val selected = state.statusFilter == filter
                FilterChip(
                  selected = selected,
                  onClick = { viewModel.setStatusFilter(filter) },
                  label = {
                    Text(
                      text = "${filter.label} ($count)",
                      style = MaterialTheme.typography.labelMedium,
                    )
                  },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primary,
                      selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                  modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                )
              }
            }

            // Results area (Cards or scrollable Table)
            if (filteredRows.isEmpty()) {
              Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp),
                contentAlignment = Alignment.Center,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = stringResource(R.string.no_results_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = stringResource(R.string.no_results_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                  if (state.searchQuery.isNotEmpty() || state.statusFilter != StatusFilter.ALL) {
                    TextButton(
                      onClick = {
                        viewModel.setSearchQuery("")
                        viewModel.setStatusFilter(StatusFilter.ALL)
                      }
                    ) {
                      Text("Reset filters")
                    }
                  }
                }
              }
            } else {
              val listPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)
              if (state.viewMode == ResultsViewMode.CARDS) {
                ResultsCardList(
                  rows = filteredRows,
                  contentPadding = listPadding,
                  modifier = Modifier.weight(1f),
                )
              } else {
                ResultsDataTable(
                  rows = filteredRows,
                  contentPadding = PaddingValues(bottom = 16.dp),
                  modifier = Modifier.weight(1f).padding(bottom = 8.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  if (state.showSettingsSheet) {
    MatchSettingsSheet(
      currentConfig = state.config,
      onDismiss = { viewModel.setSettingsSheetVisible(false) },
      onApply = { updated ->
        viewModel.runMatch(configOverride = updated)
      },
    )
  }

  if (state.showExportDialog && state.report != null) {
    ExportReportDialog(
      canDirectSaveToDownloads = viewModel.canDirectSaveToDownloads(),
      report = state.report!!,
      onSaveToDownloads = { viewModel.exportToDownloads() },
      onChooseFolder = {
        viewModel.setExportDialogVisible(false)
        exportCreateDoc.launch(XlsxReportWriter.defaultReportFileName())
      },
      onDismiss = { viewModel.setExportDialogVisible(false) },
    )
  }
}

@Composable
private fun ImportSectionBlock(
  state: MatcherUiState,
  isWide: Boolean,
  onPickFile1: () -> Unit,
  onPickFile2: () -> Unit,
  onCompare: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (isWide) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FileImportCard(
          slot = 1,
          title = stringResource(R.string.file1_title),
          state = state.file1,
          onPickClick = onPickFile1,
          modifier = Modifier.weight(1f),
        )
        FileImportCard(
          slot = 2,
          title = stringResource(R.string.file2_title),
          state = state.file2,
          onPickClick = onPickFile2,
          modifier = Modifier.weight(1f),
        )
      }
    } else {
      FileImportCard(
        slot = 1,
        title = stringResource(R.string.file1_title),
        state = state.file1,
        onPickClick = onPickFile1,
      )
      FileImportCard(
        slot = 2,
        title = stringResource(R.string.file2_title),
        state = state.file2,
        onPickClick = onPickFile2,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = onCompare,
        enabled = state.canCompare,
        modifier = Modifier.weight(1f).height(50.dp).testTag("run_match_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        if (state.isMatching) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.compare_progress_title))
        } else {
          Icon(
            imageVector = Icons.Rounded.CompareArrows,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text =
              if (state.report == null) stringResource(R.string.run_match_button)
              else stringResource(R.string.re_run_match_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Surface(
        onClick = onOpenSettings,
        modifier = Modifier.height(50.dp).testTag("inline_settings_button"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = stringResource(R.string.cd_settings),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "${state.config.activeColumns.size} cols",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyCompareIllustrationCard() {
  val previewPainter =
    if (LocalInspectionMode.current) {
      painterResource(R.drawable.img_empty_compare_1798105259181)
    } else {
      null
    }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      AsyncImage(
        model = R.drawable.img_empty_compare_1798105259181,
        contentDescription = stringResource(R.string.cd_empty_illustration),
        placeholder = previewPainter,
        error = previewPainter,
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp)),
        contentScale = ContentScale.Crop,
      )
      Text(
        text = stringResource(R.string.empty_state_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_state_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchemaPreviewCard() {
  val palette = ExcelMatcherThemeTokens.status
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(R.string.schema_preview_label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ExcelColumn.ALL.forEach { column ->
          val isKey = column.isPrimaryKey
          Surface(
            shape = RoundedCornerShape(8.dp),
            color =
              if (isKey) palette.matchedBg
              else MaterialTheme.colorScheme.surfaceVariant,
            border =
              BorderStroke(
                width = 1.dp,
                color =
                  if (isKey) palette.matchedBorder
                  else MaterialTheme.colorScheme.outlineVariant,
              ),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = column.header,
                style =
                  MonoCellStyle.copy(
                    fontWeight = if (isKey) FontWeight.Bold else FontWeight.Medium,
                    color =
                      if (isKey) palette.matchedText
                      else MaterialTheme.colorScheme.onSurface,
                  ),
              )
              if (isKey) {
                Text(
                  text = stringResource(R.string.schema_primary_key_badge),
                  style = MaterialTheme.typography.labelSmall,
                  color = palette.matchedText,
                )
              }
            }
          }
        }
      }
    }
  }
}
