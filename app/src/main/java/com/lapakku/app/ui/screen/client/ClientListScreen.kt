package com.lapakku.app.ui.screen.client

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.StatusPencairan
import com.lapakku.app.ui.component.EmptyStateView
import com.lapakku.app.ui.component.StatusPencairanBadge
import com.lapakku.app.ui.component.buildHighlightedText
import com.lapakku.app.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ClientListViewModel @Inject constructor(
    private val repository: LapakRepository
) : ViewModel() {

    val searchQuery = MutableStateFlow("")
    val selectedJenis = MutableStateFlow<String?>(null)
    val selectedStatusPencairan = MutableStateFlow<StatusPencairan?>(null)

    val clientsState: StateFlow<List<ClientSummary>> = combine(
        repository.observeAllClientSummaries(),
        searchQuery,
        selectedJenis,
        selectedStatusPencairan
    ) { all, query, jenis, status ->
        val q = query.trim()
        val normQ = Formatters.normalizeNomor(q)
        all.filter { summary ->
            val matchQuery = if (q.isEmpty()) true else {
                summary.client.nama.contains(q, ignoreCase = true) ||
                    summary.client.kontak.contains(q, ignoreCase = true) ||
                    summary.client.jenisUsaha.contains(q, ignoreCase = true) ||
                    summary.lapakList.any {
                        it.nomorLapak.contains(q, ignoreCase = true) ||
                            (normQ.isNotEmpty() && it.nomorLapakNormalized.contains(normQ))
                    }
            }
            val matchJenis = jenis == null || summary.client.jenisUsaha == jenis
            val matchStatus = status == null || summary.statusPencairan == status
            matchQuery && matchJenis && matchStatus
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val jenisUsahaList: StateFlow<List<String>> = repository.observeDistinctJenisUsaha()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun deleteClientWithUndo(
        clientId: Long,
        onDeleted: (suspend () -> Unit) -> Unit
    ) {
        viewModelScope.launch {
            val snapshot = repository.deleteClientWithUndoSnapshot(clientId)
            if (snapshot != null) {
                onDeleted {
                    repository.restoreDeletedClient(snapshot)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientListScreen(
    onOpenDetail: (Long) -> Unit,
    onAddClient: () -> Unit,
    onEditClient: (Long) -> Unit,
    viewModel: ClientListViewModel = hiltViewModel()
) {
    val clients by viewModel.clientsState.collectAsState()
    val query by viewModel.searchQuery.collectAsState()
    val selectedJenis by viewModel.selectedJenis.collectAsState()
    val selectedStatus by viewModel.selectedStatusPencairan.collectAsState()
    val jenisList by viewModel.jenisUsahaList.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmDeleteClient by remember { mutableStateOf<ClientSummary?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text("Pelanggan", fontWeight = FontWeight.Bold) })
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClient) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah Pelanggan")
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
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.searchQuery.value = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = { Text("Cari nama, nomor lapak, kontak, usaha...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPencairan.entries.forEach { st ->
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = {
                            viewModel.selectedStatusPencairan.value = if (selectedStatus == st) null else st
                        },
                        label = { Text(st.label) }
                    )
                }
                jenisList.forEach { jenis ->
                    FilterChip(
                        selected = selectedJenis == jenis,
                        onClick = {
                            viewModel.selectedJenis.value = if (selectedJenis == jenis) null else jenis
                        },
                        label = { Text(jenis) }
                    )
                }
            }

            if (clients.isEmpty()) {
                EmptyStateView(
                    title = "Belum Ada Pelanggan",
                    description = "Tekan tombol + untuk menambahkan penyewa lapak baru.",
                    actionLabel = "Tambah Pelanggan",
                    onAction = onAddClient
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(clients, key = { it.client.id }) { summary ->
                        ClientCardItem(
                            summary = summary,
                            query = query,
                            onClick = { onOpenDetail(summary.client.id) },
                            onEdit = { onEditClient(summary.client.id) },
                            onDelete = { confirmDeleteClient = summary }
                        )
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    confirmDeleteClient?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteClient = null },
            title = { Text("Hapus ${target.client.nama}?") },
            text = { Text("Semua ${target.jumlahLapak} lapak dan riwayat pencairan milik pelanggan ini akan ikut terhapus.") },
            confirmButton = {
                Button(onClick = {
                    confirmDeleteClient = null
                    viewModel.deleteClientWithUndo(target.client.id) { undoAction ->
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = "Pelanggan \"${target.client.nama}\" dihapus.",
                                actionLabel = "UNDO",
                                duration = SnackbarDuration.Long
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                undoAction()
                            }
                        }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteClient = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun ClientCardItem(
    summary: ClientSummary,
    query: String,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val lapakCodes = summary.lapakList.joinToString(", ") { it.nomorLapak }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = buildHighlightedText(summary.client.nama, query),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildHighlightedText("${summary.client.jenisUsaha} • ${summary.client.kontak.ifBlank { "Tanpa kontak" }}", query),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPencairanBadge(summary.statusPencairan)
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Opsi pelanggan")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        text = { Text("Edit Pelanggan") },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        text = { Text("Hapus") },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = buildHighlightedText("Lapak (${summary.jumlahLapak}): $lapakCodes", query),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Total: ${Formatters.formatRupiah(summary.totalHarga)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Sisa: ${Formatters.formatRupiah(summary.sisaTagihan)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (summary.sisaTagihan > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
