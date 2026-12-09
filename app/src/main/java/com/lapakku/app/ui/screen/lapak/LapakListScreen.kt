package com.lapakku.app.ui.screen.lapak

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.local.CustomFieldDefEntity
import com.lapakku.app.data.local.LapakEntity
import com.lapakku.app.data.local.SettingsDataStore
import com.lapakku.app.data.repo.BackupRepository
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.LapakFilterState
import com.lapakku.app.domain.model.LapakRowItem
import com.lapakku.app.domain.model.LapakSortOption
import com.lapakku.app.domain.model.SaveResult
import com.lapakku.app.domain.model.StatusPencairan
import com.lapakku.app.ui.component.EmptyStateView
import com.lapakku.app.ui.component.StatusLapakBadge
import com.lapakku.app.ui.component.StatusPencairanBadge
import com.lapakku.app.ui.component.buildHighlightedText
import com.lapakku.app.util.Formatters
import com.lapakku.app.util.NaturalSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LapakListUiState(
    val totalAllLapak: Int = 0,
    val filteredItems: List<LapakRowItem> = emptyList(),
    val filterState: LapakFilterState = LapakFilterState(),
    val availableJenisUsaha: List<String> = emptyList(),
    val filterableCustomFields: List<CustomFieldDefEntity> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val isLoading: Boolean = true
)

@OptIn(FlowPreview::class)
@HiltViewModel
class LapakListViewModel @Inject constructor(
    private val repository: LapakRepository,
    private val backupRepository: BackupRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _filterState = MutableStateFlow(LapakFilterState())
    val filterState: StateFlow<LapakFilterState> = _filterState

    private val _searchInput = MutableStateFlow("")
    val searchInput: StateFlow<String> = _searchInput

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())

    init {
        viewModelScope.launch {
            val saved = settingsDataStore.savedLapakFilterFlow.first()
            _filterState.value = saved
            _searchInput.value = saved.query
        }
        viewModelScope.launch {
            _searchInput
                .debounce(250L)
                .collect { debouncedQuery ->
                    if (_filterState.value.query != debouncedQuery) {
                        updateFilter { it.copy(query = debouncedQuery) }
                    }
                }
        }
    }

    val uiState: StateFlow<LapakListUiState> = combine(
        repository.observeAllLapakRows(),
        repository.observeDistinctJenisUsaha(),
        repository.observeCustomFields(),
        _filterState,
        _selectedIds
    ) { allRows, jenisList, customFields, filter, selected ->
        val filtered = applyFilterAndSort(allRows, filter)
        LapakListUiState(
            totalAllLapak = allRows.size,
            filteredItems = filtered,
            filterState = filter,
            availableJenisUsaha = jenisList,
            filterableCustomFields = customFields.filter {
                it.tampilDiTabel && (it.tipe == "SELECT" || it.tipe == "BOOLEAN")
            },
            selectedIds = selected,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LapakListUiState())

    fun onSearchInputChanged(newText: String) {
        _searchInput.value = newText
    }

    fun updateFilter(transform: (LapakFilterState) -> LapakFilterState) {
        val updated = transform(_filterState.value)
        _filterState.value = updated
        viewModelScope.launch {
            settingsDataStore.saveLapakFilter(updated)
        }
    }

    fun resetFilters() {
        _searchInput.value = ""
        updateFilter {
            LapakFilterState(sortOption = it.sortOption, groupByClient = it.groupByClient)
        }
    }

    fun toggleSelection(lapakId: Long) {
        _selectedIds.value = if (lapakId in _selectedIds.value) {
            _selectedIds.value - lapakId
        } else {
            _selectedIds.value + lapakId
        }
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun selectAllVisible(ids: List<Long>) {
        _selectedIds.value = ids.toSet()
    }

    fun bulkDeleteSelected(onDone: (String) -> Unit) {
        val ids = _selectedIds.value.toList()
        viewModelScope.launch {
            repository.bulkDeleteLapak(ids)
            clearSelection()
            onDone("${ids.size} lapak berhasil dihapus.")
        }
    }

    fun bulkUpdateStatus(status: String, onDone: (String) -> Unit) {
        val ids = _selectedIds.value.toList()
        viewModelScope.launch {
            repository.bulkUpdateStatusLapak(ids, status)
            clearSelection()
            onDone("Status ${ids.size} lapak diubah menjadi $status.")
        }
    }

    fun updateSingleLapak(
        lapak: LapakEntity,
        nomor: String,
        ukuran: Double?,
        satuan: String,
        harga: Long,
        status: String,
        catatan: String,
        onResult: (SaveResult) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateSingleLapak(lapak, nomor, ukuran, satuan, harga, status, catatan)
            onResult(res)
        }
    }

    fun deleteSingleLapak(lapakId: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteLapak(lapakId)
            onDone()
        }
    }

    fun exportFilteredToCsv(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val currentRows = uiState.value.filteredItems
            val res = backupRepository.exportFilteredLapakCsv(uri, currentRows)
            res.fold(
                onSuccess = { count -> onResult("Berhasil export $count baris lapak ke CSV.") },
                onFailure = { err -> onResult("Gagal export CSV: ${err.message}") }
            )
        }
    }

    private fun applyFilterAndSort(rows: List<LapakRowItem>, filter: LapakFilterState): List<LapakRowItem> {
        val rawQ = filter.query.trim()
        val normQ = Formatters.normalizeNomor(rawQ)

        val matched = rows.filter { item ->
            val queryMatch = if (rawQ.isEmpty()) true else {
                item.namaPemilik.contains(rawQ, ignoreCase = true) ||
                    item.kontakPemilik.contains(rawQ, ignoreCase = true) ||
                    item.jenisUsaha.contains(rawQ, ignoreCase = true) ||
                    item.nomorLapak.contains(rawQ, ignoreCase = true) ||
                    (normQ.isNotEmpty() && item.lapak.nomorLapakNormalized.contains(normQ)) ||
                    (normQ.isNotEmpty() && Formatters.normalizeNomor(item.kontakPemilik).contains(normQ))
            }

            val jenisMatch = filter.selectedJenisUsaha.isEmpty() ||
                item.jenisUsaha in filter.selectedJenisUsaha

            val statusLapakMatch = filter.selectedStatusLapak.isEmpty() ||
                item.statusLapak in filter.selectedStatusLapak

            val statusCairMatch = filter.selectedStatusPencairan.isEmpty() ||
                item.statusPencairan.name in filter.selectedStatusPencairan

            val minHargaMatch = filter.minHarga == null || item.harga >= filter.minHarga
            val maxHargaMatch = filter.maxHarga == null || item.harga <= filter.maxHarga

            val ukuranMatch = when (filter.filterUkuran) {
                "ADA" -> item.lapak.ukuran != null && item.lapak.ukuran > 0.0
                "TIDAK_ADA" -> item.lapak.ukuran == null || item.lapak.ukuran == 0.0
                else -> true
            }

            val cfMatch = filter.customFieldFilters.all { (key, expectedVal) ->
                if (expectedVal.isBlank()) true
                else item.customFields[key]?.equals(expectedVal, ignoreCase = true) == true
            }

            queryMatch && jenisMatch && statusLapakMatch && statusCairMatch &&
                minHargaMatch && maxHargaMatch && ukuranMatch && cfMatch
        }

        return when (filter.sortOption) {
            LapakSortOption.NOMOR_ASC -> matched.sortedWith { a, b ->
                NaturalSort.compare(a.nomorLapak, b.nomorLapak)
            }
            LapakSortOption.HARGA_DESC -> matched.sortedByDescending { it.harga }
            LapakSortOption.HARGA_ASC -> matched.sortedBy { it.harga }
            LapakSortOption.NAMA_ASC -> matched.sortedBy { it.namaPemilik.lowercase() }
            LapakSortOption.TERBARU -> matched.sortedByDescending { it.lapak.updatedAt }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LapakListScreen(
    onOpenClientDetail: (Long) -> Unit,
    viewModel: LapakListViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val searchInput by viewModel.searchInput.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var editingLapak by remember { mutableStateOf<LapakRowItem?>(null) }
    var deletingLapak by remember { mutableStateOf<LapakRowItem?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showBulkStatusDialog by remember { mutableStateOf(false) }
    var expandedClientGroups by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportFilteredToCsv(uri) { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
    }

    val isSelectionMode = state.selectedIds.isNotEmpty()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Batal pilih")
                        }
                    },
                    title = { Text("${state.selectedIds.size} dipilih") },
                    actions = {
                        TextButton(onClick = {
                            viewModel.selectAllVisible(state.filteredItems.map { it.lapak.id })
                        }) {
                            Text("Semua")
                        }
                        IconButton(onClick = { showBulkStatusDialog = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Ubah status massal")
                        }
                        IconButton(onClick = { showBulkDeleteConfirm = true }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Hapus massal")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text("Daftar Lapak", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = {
                            csvExportLauncher.launch("lapak_export_${System.currentTimeMillis()}.csv")
                        }) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = "Export CSV hasil filter")
                        }
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Urutkan")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            LapakSortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            opt.label,
                                            fontWeight = if (state.filterState.sortOption == opt) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        viewModel.updateFilter { it.copy(sortOption = opt) }
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                        IconButton(onClick = { showFilterSheet = true }) {
                            BadgedBox(
                                badge = {
                                    if (state.filterState.activeFilterCount > 0) {
                                        Badge { Text("${state.filterState.activeFilterCount}") }
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.FilterList, contentDescription = "Filter lapak")
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            // Search Box Tunggal
            OutlinedTextField(
                value = searchInput,
                onValueChange = { viewModel.onSearchInputChanged(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("Cari nomor lapak, pelanggan, kontak, usaha...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchInput.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchInputChanged("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true
            )

            // Toggle Tampilan & Counter Hasil
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Menampilkan ${state.filteredItems.size} dari ${state.totalAllLapak} lapak",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !state.filterState.groupByClient,
                        onClick = { viewModel.updateFilter { it.copy(groupByClient = false) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Per Lapak", style = MaterialTheme.typography.labelSmall)
                    }
                    SegmentedButton(
                        selected = state.filterState.groupByClient,
                        onClick = { viewModel.updateFilter { it.copy(groupByClient = true) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Per Pelanggan", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Active Filter Chips
            if (state.filterState.activeFilterCount > 0 || searchInput.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { viewModel.resetFilters() },
                        label = { Text("Reset Semua") }
                    )
                    state.filterState.selectedJenisUsaha.forEach { jenis ->
                        InputChip(
                            selected = true,
                            onClick = {
                                viewModel.updateFilter {
                                    it.copy(selectedJenisUsaha = it.selectedJenisUsaha - jenis)
                                }
                            },
                            label = { Text("Usaha: $jenis") },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    state.filterState.selectedStatusLapak.forEach { st ->
                        InputChip(
                            selected = true,
                            onClick = {
                                viewModel.updateFilter {
                                    it.copy(selectedStatusLapak = it.selectedStatusLapak - st)
                                }
                            },
                            label = { Text("Lapak: $st") },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    state.filterState.selectedStatusPencairan.forEach { st ->
                        InputChip(
                            selected = true,
                            onClick = {
                                viewModel.updateFilter {
                                    it.copy(selectedStatusPencairan = it.selectedStatusPencairan - st)
                                }
                            },
                            label = { Text("Bayar: $st") },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (state.filterState.minHarga != null || state.filterState.maxHarga != null) {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.updateFilter { it.copy(minHarga = null, maxHarga = null) } },
                            label = { Text("Rentang Harga") },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (state.filterState.filterUkuran != "ALL") {
                        InputChip(
                            selected = true,
                            onClick = { viewModel.updateFilter { it.copy(filterUkuran = "ALL") } },
                            label = { Text("Ukuran: ${state.filterState.filterUkuran}") },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    state.filterState.customFieldFilters.filter { it.value.isNotBlank() }.forEach { (k, v) ->
                        InputChip(
                            selected = true,
                            onClick = {
                                viewModel.updateFilter {
                                    it.copy(customFieldFilters = it.customFieldFilters - k)
                                }
                            },
                            label = { Text("$k: $v") },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }

            // Daftar Hasil / Empty State
            if (state.totalAllLapak == 0) {
                EmptyStateView(
                    title = "Belum Ada Data Lapak",
                    description = "Tambahkan pelanggan baru untuk mulai mencatat penyewaan lapak."
                )
            } else if (state.filteredItems.isEmpty()) {
                EmptyStateView(
                    title = "Tidak Ada Lapak yang Cocok",
                    description = "Coba ubah kata kunci pencarian atau reset filter yang aktif.",
                    actionLabel = "Reset Filter",
                    onAction = { viewModel.resetFilters() }
                )
            } else if (!state.filterState.groupByClient) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.filteredItems, key = { it.lapak.id }) { item ->
                        LapakItemCard(
                            item = item,
                            searchQuery = state.filterState.query,
                            isSelected = item.lapak.id in state.selectedIds,
                            isSelectionMode = isSelectionMode,
                            onToggleSelect = { viewModel.toggleSelection(item.lapak.id) },
                            onOpenClient = { onOpenClientDetail(item.clientSummary.client.id) },
                            onEditLapak = { editingLapak = item },
                            onDeleteLapak = { deletingLapak = item }
                        )
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            } else {
                val grouped = state.filteredItems.groupBy { it.clientSummary.client.id }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    grouped.forEach { (clientId, itemsForClient) ->
                        val summary = itemsForClient.first().clientSummary
                        val isExpanded = clientId !in expandedClientGroups // default terbuka
                        item(key = "group_$clientId") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = buildHighlightedText(summary.client.nama, state.filterState.query),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${summary.client.jenisUsaha} • ${itemsForClient.size} lapak tampil • Total ${Formatters.formatRupiah(summary.totalHarga)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPencairanBadge(summary.statusPencairan)
                                        TextButton(onClick = {
                                            expandedClientGroups = if (isExpanded) {
                                                expandedClientGroups + clientId
                                            } else {
                                                expandedClientGroups - clientId
                                            }
                                        }) {
                                            Text(if (isExpanded) "Tutup" else "Buka")
                                        }
                                    }
                                    if (isExpanded) {
                                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                                        itemsForClient.forEach { rowItem ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = buildHighlightedText(rowItem.nomorLapak, state.filterState.query),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    StatusLapakBadge(rowItem.statusLapak)
                                                }
                                                Text(Formatters.formatRupiah(rowItem.harga), style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    // Bottom Sheet Filter Berlapis
    if (showFilterSheet) {
        LapakFilterBottomSheet(
            currentFilter = state.filterState,
            availableJenisUsaha = state.availableJenisUsaha,
            customFields = state.filterableCustomFields,
            onDismiss = { showFilterSheet = false },
            onApply = { newFilter ->
                viewModel.updateFilter { newFilter }
                showFilterSheet = false
            },
            onReset = {
                viewModel.resetFilters()
                showFilterSheet = false
            }
        )
    }

    // Dialog Edit Satu Lapak
    editingLapak?.let { target ->
        EditSingleLapakDialog(
            item = target,
            onDismiss = { editingLapak = null },
            onSave = { nomor, ukuran, satuan, harga, status, catatan ->
                viewModel.updateSingleLapak(target.lapak, nomor, ukuran, satuan, harga, status, catatan) { res ->
                    scope.launch {
                        when (res) {
                            is SaveResult.Success -> {
                                editingLapak = null
                                snackbarHostState.showSnackbar(res.message)
                            }
                            is SaveResult.Error -> snackbarHostState.showSnackbar(res.message)
                        }
                    }
                }
            }
        )
    }

    // Dialog Konfirmasi Hapus Lapak
    deletingLapak?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingLapak = null },
            title = { Text("Hapus Lapak ${target.nomorLapak}?") },
            text = { Text("Lapak ini akan dihapus dari pelanggan ${target.namaPemilik}.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteSingleLapak(target.lapak.id) {
                        deletingLapak = null
                        scope.launch { snackbarHostState.showSnackbar("Lapak ${target.nomorLapak} dihapus.") }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingLapak = null }) { Text("Batal") }
            }
        )
    }

    // Dialog Konfirmasi Hapus Massal
    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Hapus ${state.selectedIds.size} Lapak Terpilih?") },
            text = { Text("Tindakan ini tidak dapat dibatalkan.") },
            confirmButton = {
                Button(onClick = {
                    showBulkDeleteConfirm = false
                    viewModel.bulkDeleteSelected { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }) { Text("Hapus Semua") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    // Dialog Ubah Status Massal
    if (showBulkStatusDialog) {
        AlertDialog(
            onDismissRequest = { showBulkStatusDialog = false },
            title = { Text("Ubah Status ${state.selectedIds.size} Lapak") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("dipesan", "aktif", "kosong", "nonaktif").forEach { st ->
                        OutlinedButton(
                            onClick = {
                                showBulkStatusDialog = false
                                viewModel.bulkUpdateStatus(st) { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(st.replaceFirstChar { it.uppercase() })
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBulkStatusDialog = false }) { Text("Tutup") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LapakItemCard(
    item: LapakRowItem,
    searchQuery: String,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onToggleSelect: () -> Unit,
    onOpenClient: () -> Unit,
    onEditLapak: () -> Unit,
    onDeleteLapak: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onOpenClient()
                },
                onLongClick = onToggleSelect
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (isSelectionMode) {
                        Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                    }
                    Text(
                        text = buildHighlightedText(item.nomorLapak, searchQuery),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusLapakBadge(item.statusLapak)
                    Spacer(Modifier.width(6.dp))
                    StatusPencairanBadge(item.statusPencairan)
                }

                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Aksi lapak")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                        text = { Text("Buka Pelanggan") },
                        onClick = { menuExpanded = false; onOpenClient() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Payments, contentDescription = null) },
                        text = { Text("Catat Pencairan") },
                        onClick = { menuExpanded = false; onOpenClient() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        text = { Text("Edit Lapak") },
                        onClick = { menuExpanded = false; onEditLapak() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        text = { Text("Hapus Lapak") },
                        onClick = { menuExpanded = false; onDeleteLapak() }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = buildHighlightedText(item.namaPemilik, searchQuery),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val ukuranText = item.lapak.ukuran?.let { " • $it ${item.lapak.satuanUkuran}" } ?: ""
                Text(
                    text = buildHighlightedText("${item.jenisUsaha}$ukuranText", searchQuery),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatRupiah(item.harga),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (item.kontakPemilik.isNotBlank()) {
                Text(
                    text = buildHighlightedText("Kontak: ${item.kontakPemilik}", searchQuery),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LapakFilterBottomSheet(
    currentFilter: LapakFilterState,
    availableJenisUsaha: List<String>,
    customFields: List<CustomFieldDefEntity>,
    onDismiss: () -> Unit,
    onApply: (LapakFilterState) -> Unit,
    onReset: () -> Unit
) {
    var draft by remember { mutableStateOf(currentFilter) }
    var minHargaText by remember { mutableStateOf(currentFilter.minHarga?.toString() ?: "") }
    var maxHargaText by remember { mutableStateOf(currentFilter.maxHarga?.toString() ?: "") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Filter Daftar Lapak", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            // Jenis Usaha
            Text("Jenis Usaha", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableJenisUsaha.forEach { jenis ->
                    val selected = jenis in draft.selectedJenisUsaha
                    FilterChip(
                        selected = selected,
                        onClick = {
                            draft = draft.copy(
                                selectedJenisUsaha = if (selected) draft.selectedJenisUsaha - jenis else draft.selectedJenisUsaha + jenis
                            )
                        },
                        label = { Text(jenis) }
                    )
                }
            }

            // Status Lapak
            Text("Status Lapak", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("dipesan", "aktif", "kosong", "nonaktif").forEach { st ->
                    val selected = st in draft.selectedStatusLapak
                    FilterChip(
                        selected = selected,
                        onClick = {
                            draft = draft.copy(
                                selectedStatusLapak = if (selected) draft.selectedStatusLapak - st else draft.selectedStatusLapak + st
                            )
                        },
                        label = { Text(st.replaceFirstChar { it.uppercase() }) }
                    )
                }
            }

            // Status Pencairan
            Text("Status Pencairan", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPencairan.entries.forEach { st ->
                    val selected = st.name in draft.selectedStatusPencairan
                    FilterChip(
                        selected = selected,
                        onClick = {
                            draft = draft.copy(
                                selectedStatusPencairan = if (selected) draft.selectedStatusPencairan - st.name else draft.selectedStatusPencairan + st.name
                            )
                        },
                        label = { Text(st.label) }
                    )
                }
            }

            // Rentang Harga
            Text("Rentang Harga per Lapak (Rp)", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minHargaText,
                    onValueChange = { minHargaText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Min Harga") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = maxHargaText,
                    onValueChange = { maxHargaText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Max Harga") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }

            // Kelengkapan Ukuran
            Text("Data Ukuran Lapak", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "Semua", "ADA" to "Ada Ukuran", "TIDAK_ADA" to "Tanpa Ukuran").forEach { (code, label) ->
                    FilterChip(
                        selected = draft.filterUkuran == code,
                        onClick = { draft = draft.copy(filterUkuran = code) },
                        label = { Text(label) }
                    )
                }
            }

            // Custom Field Dinamis (SELECT / BOOLEAN)
            customFields.forEach { def ->
                Text(def.label, style = MaterialTheme.typography.labelLarge)
                val options = if (def.tipe == "BOOLEAN") listOf("Ya", "Tidak")
                else def.options.split(',').map { it.trim() }.filter { it.isNotEmpty() }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { opt ->
                        val activeVal = draft.customFieldFilters[def.key]
                        FilterChip(
                            selected = activeVal == opt,
                            onClick = {
                                val nextMap = if (activeVal == opt) {
                                    draft.customFieldFilters - def.key
                                } else {
                                    draft.customFieldFilters + (def.key to opt)
                                }
                                draft = draft.copy(customFieldFilters = nextMap)
                            },
                            label = { Text(opt) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) {
                    Text("Reset")
                }
                Button(
                    onClick = {
                        onApply(
                            draft.copy(
                                minHarga = minHargaText.toLongOrNull(),
                                maxHarga = maxHargaText.toLongOrNull()
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Terapkan Filter")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditSingleLapakDialog(
    item: LapakRowItem,
    onDismiss: () -> Unit,
    onSave: (String, Double?, String, Long, String, String) -> Unit
) {
    var nomor by remember { mutableStateOf(item.nomorLapak) }
    var ukuran by remember { mutableStateOf(item.lapak.ukuran?.toString() ?: "") }
    var satuan by remember { mutableStateOf(item.lapak.satuanUkuran) }
    var harga by remember { mutableStateOf(item.harga.toString()) }
    var status by remember { mutableStateOf(item.statusLapak) }
    var catatan by remember { mutableStateOf(item.lapak.catatan) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Lapak ${item.nomorLapak}") },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nomor,
                    onValueChange = { nomor = it },
                    label = { Text("Nomor Lapak *") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ukuran,
                        onValueChange = { ukuran = it },
                        label = { Text("Ukuran") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { satuan = it },
                        label = { Text("Satuan") },
                        modifier = Modifier.weight(0.7f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = harga,
                    onValueChange = { harga = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Harga Sewa (Rp)") },
                    singleLine = true
                )
                Text("Status Lapak", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("dipesan", "aktif", "kosong", "nonaktif").forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st) }
                        )
                    }
                }
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan") }
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    nomor,
                    ukuran.replace(',', '.').toDoubleOrNull(),
                    satuan.ifBlank { "m²" },
                    harga.toLongOrNull() ?: 0L,
                    status,
                    catatan
                )
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
