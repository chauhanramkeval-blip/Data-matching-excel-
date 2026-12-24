package com.example

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExcelMatcherViewModel(application: Application) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(MatcherUiState())
  val uiState: StateFlow<MatcherUiState> = _uiState.asStateFlow()

  private var indexedSearchPairs: List<Pair<MatchRowResult, String>> = emptyList()

  /**
   * Filtered rows reactive to report, status filter, and search query.
   * Pre-indexes searchable strings so filtering 5,000+ rows stays instantaneous.
   */
  val filteredResults: StateFlow<List<MatchRowResult>> =
    _uiState
      .map { Triple(it.report, it.statusFilter, it.searchQuery) }
      .distinctUntilChanged()
      .map { (report, filter, query) ->
        if (report == null) {
          emptyList()
        } else {
          val trimmedQuery = query.trim().lowercase()
          val source =
            if (indexedSearchPairs.size == report.results.size) {
              indexedSearchPairs
            } else {
              report.results.map { it to it.searchText() }.also { indexedSearchPairs = it }
            }

          source
            .asSequence()
            .filter { (row, _) ->
              when (filter) {
                StatusFilter.ALL -> true
                StatusFilter.MATCHED -> row.status == MatchStatus.MATCHED
                StatusFilter.MISMATCH -> row.status == MatchStatus.MISMATCH
                StatusFilter.MISSING -> row.status == MatchStatus.MISSING_IN_FILE2
                StatusFilter.EXTRA -> row.status == MatchStatus.EXTRA_IN_FILE2
              }
            }
            .filter { (_, haystack) ->
              trimmedQuery.isEmpty() || haystack.contains(trimmedQuery)
            }
            .map { it.first }
            .toList()
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  fun importFile(slot: Int, uri: Uri) {
    val context = getApplication<Application>()
    val initialName = ExcelParser.resolveDisplayName(context, uri)
    updateSlot(slot, FileSlotState.Loading(initialName))

    viewModelScope.launch {
      try {
        val sheet =
          withContext(Dispatchers.IO) {
            ExcelParser.parseFromUri(context, uri)
          }
        updateSlot(slot, FileSlotState.Loaded(sheet))
        _uiState.update {
          it.copy(
            bannerMessage = null,
            isErrorBanner = false,
          )
        }
        // Automatically run comparison once both files are loaded for snappy feedback
        val state = _uiState.value
        if (state.file1Sheet != null && state.file2Sheet != null) {
          runMatch()
        }
      } catch (e: Exception) {
        val msg = e.message ?: "Unable to read spreadsheet."
        updateSlot(slot, FileSlotState.Error(msg))
        _uiState.update {
          it.copy(
            bannerMessage = "File $slot error: $msg",
            isErrorBanner = true,
          )
        }
      }
    }
  }

  fun runMatch(configOverride: MatchConfig? = null) {
    val currentState = _uiState.value
    val sheet1 = currentState.file1Sheet ?: return
    val sheet2 = currentState.file2Sheet ?: return
    val activeConfig = configOverride ?: currentState.config

    if (!activeConfig.matchAllColumns && activeConfig.selectedColumns.isEmpty()) {
      _uiState.update {
        it.copy(
          bannerMessage = "Select at least one column to compare or enable Match All Columns.",
          isErrorBanner = true,
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        config = activeConfig,
        isMatching = true,
        showSettingsSheet = false,
        bannerMessage = null,
        isErrorBanner = false,
      )
    }

    viewModelScope.launch {
      try {
        val (report, searchIndex) =
          withContext(Dispatchers.IO) {
            val generated = MatchingEngine.compare(sheet1, sheet2, activeConfig)
            val index = generated.results.map { it to it.searchText() }
            generated to index
          }
        indexedSearchPairs = searchIndex
        _uiState.update {
          it.copy(
            report = report,
            isMatching = false,
            bannerMessage =
              "Matched ${report.summary.matchedCount} of ${report.summary.totalRows} rows in ${report.summary.durationMs}ms",
            isErrorBanner = false,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isMatching = false,
            bannerMessage = e.message ?: "Comparison failed.",
            isErrorBanner = true,
          )
        }
      }
    }
  }

  fun swapFiles() {
    val state = _uiState.value
    _uiState.update {
      it.copy(
        file1 = state.file2,
        file2 = state.file1,
        report = null,
      )
    }
    indexedSearchPairs = emptyList()
    val updated = _uiState.value
    if (updated.file1Sheet != null && updated.file2Sheet != null) {
      runMatch()
    }
  }

  fun clearSession() {
    indexedSearchPairs = emptyList()
    _uiState.update {
      MatcherUiState(
        config = it.config,
        viewMode = it.viewMode,
      )
    }
  }

  fun setStatusFilter(filter: StatusFilter) {
    _uiState.update { it.copy(statusFilter = filter) }
  }

  fun setSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun toggleViewMode() {
    _uiState.update {
      it.copy(
        viewMode =
          if (it.viewMode == ResultsViewMode.CARDS) ResultsViewMode.TABLE else ResultsViewMode.CARDS
      )
    }
  }

  fun setSettingsSheetVisible(visible: Boolean) {
    _uiState.update { it.copy(showSettingsSheet = visible) }
  }

  fun setExportDialogVisible(visible: Boolean) {
    _uiState.update { it.copy(showExportDialog = visible) }
  }

  fun dismissBanner() {
    _uiState.update { it.copy(bannerMessage = null, isErrorBanner = false) }
  }

  fun canDirectSaveToDownloads(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

  fun exportToDownloads() {
    val report = _uiState.value.report ?: return
    val context = getApplication<Application>()
    _uiState.update { it.copy(isExporting = true, showExportDialog = false) }

    viewModelScope.launch {
      try {
        val (uri, fileName) =
          withContext(Dispatchers.IO) {
            XlsxReportWriter.saveToDownloadsApi29Plus(context, report)
          }
        _uiState.update {
          it.copy(
            isExporting = false,
            lastExportedFileName = fileName,
            lastExportedUri = uri,
            bannerMessage = "Saved to Downloads: $fileName",
            isErrorBanner = false,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isExporting = false,
            bannerMessage = e.message ?: "Export failed.",
            isErrorBanner = true,
          )
        }
      }
    }
  }

  fun exportToUri(uri: Uri) {
    val report = _uiState.value.report ?: return
    val context = getApplication<Application>()
    _uiState.update { it.copy(isExporting = true, showExportDialog = false) }

    viewModelScope.launch {
      try {
        val displayName =
          withContext(Dispatchers.IO) {
            XlsxReportWriter.writeToUri(context, uri, report)
            ExcelParser.resolveDisplayName(context, uri)
          }
        _uiState.update {
          it.copy(
            isExporting = false,
            lastExportedFileName = displayName,
            lastExportedUri = uri,
            bannerMessage = "Saved report: $displayName",
            isErrorBanner = false,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            isExporting = false,
            bannerMessage = e.message ?: "Export failed.",
            isErrorBanner = true,
          )
        }
      }
    }
  }

  private fun updateSlot(slot: Int, state: FileSlotState) {
    _uiState.update {
      if (slot == 1) it.copy(file1 = state) else it.copy(file2 = state)
    }
  }
}
