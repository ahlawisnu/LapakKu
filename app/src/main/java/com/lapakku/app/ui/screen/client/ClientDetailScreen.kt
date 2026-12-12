package com.lapakku.app.ui.screen.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.local.CustomFieldDefEntity
import com.lapakku.app.data.local.PencairanEntity
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.SaveResult
import com.lapakku.app.ui.component.StatusLapakBadge
import com.lapakku.app.ui.component.StatusPencairanBadge
import com.lapakku.app.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ClientDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LapakRepository
) : ViewModel() {

    val clientId: Long = savedStateHandle.get<Long>("clientId") ?: 0L

    val summaryState: StateFlow<ClientSummary?> = repository.observeClientSummary(clientId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val customFieldDefs: StateFlow<List<CustomFieldDefEntity>> = repository.observeCustomFields()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun savePencairan(
        id: Long,
        tanggalStr: String,
        nominal: Long,
        metode: String,
        catatan: String,
        onResult: (SaveResult) -> Unit
    ) {
        viewModelScope.launch {
            val millis = Formatters.parseDate(tanggalStr) ?: System.currentTimeMillis()
            val res = repository.savePencairan(id, clientId, millis, nominal, metode, catatan)
            onResult(res)
        }
    }

    fun deletePencairan(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deletePencairan(id)
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientDetailScreen(
    onBack: () -> Unit,
    onEditClient: (Long) -> Unit,
    onCreateReceipt: (Long) -> Unit = {},
    viewModel: ClientDetailViewModel = hiltViewModel()
) {
    val summary by viewModel.summaryState.collectAsState()
    val customDefs by viewModel.customFieldDefs.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var editingPencairan by remember { mutableStateOf<PencairanEntity?>(null) }
    var showAddPencairan by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = { Text("Detail Pelanggan", fontWeight = FontWeight.Bold) },
                actions = {
                    summary?.let {
                        IconButton(onClick = { onCreateReceipt(it.client.id) }) {
                            Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = "Buat Kwitansi / Struk")
                        }
                        IconButton(onClick = { onEditClient(it.client.id) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit Pelanggan")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val data = summary ?: return@Scaffold
        val progress = if (data.totalHarga > 0L) {
            (data.sudahDicairkan.toFloat() / data.totalHarga.toFloat()).coerceIn(0f, 1f)
        } else 0f

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Profil Pelanggan
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(data.client.nama, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            StatusPencairanBadge(data.statusPencairan)
                        }
                        Text("Jenis Usaha: ${data.client.jenisUsaha}", style = MaterialTheme.typography.bodyMedium)
                        if (data.client.kontak.isNotBlank()) {
                            Text("Kontak: ${data.client.kontak}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (data.client.catatan.isNotBlank()) {
                            Text("Catatan: ${data.client.catatan}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        customDefs.forEach { def ->
                            val valStr = data.customFields[def.key]
                            if (!valStr.isNullOrBlank()) {
                                Text("${def.label}: $valStr", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // Ringkasan Pencairan + Progress Bar
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Status Pencairan Dana", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { showAddPencairan = true }) {
                                Icon(Icons.Outlined.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Catat Pencairan")
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Tagihan (${data.jumlahLapak} lapak)")
                            Text(Formatters.formatRupiah(data.totalHarga), fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Sudah Dicairkan")
                            Text(Formatters.formatRupiah(data.sudahDicairkan), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Sisa Tagihan")
                            Text(Formatters.formatRupiah(data.sisaTagihan), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Daftar Lapak
            item {
                Text("Daftar Lapak (${data.jumlahLapak})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(data.lapakList, key = { "lapak_${it.id}" }) { lapak ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(lapak.nomorLapak, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                StatusLapakBadge(lapak.statusLapak)
                            }
                        }
                        Text(Formatters.formatRupiah(lapak.hargaPerLapak), fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Riwayat Pencairan
            item {
                Text("Riwayat Pencairan (${data.pencairanList.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(data.pencairanList.sortedByDescending { it.tanggal }, key = { "cair_${it.id}" }) { p ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(Formatters.formatRupiah(p.nominal), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text("${Formatters.formatDate(p.tanggal)} • ${p.metode}", style = MaterialTheme.typography.bodySmall)
                            if (p.catatan.isNotBlank()) {
                                Text(p.catatan, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { editingPencairan = p }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit pencairan")
                        }
                        IconButton(onClick = {
                            viewModel.deletePencairan(p.id) {
                                scope.launch { snackbarHostState.showSnackbar("Catatan pencairan dihapus.") }
                            }
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Hapus pencairan")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddPencairan || editingPencairan != null) {
        val target = editingPencairan
        PencairanDialog(
            initial = target,
            defaultNominal = summary?.sisaTagihan?.takeIf { it > 0L } ?: 0L,
            onDismiss = {
                showAddPencairan = false
                editingPencairan = null
            },
            onSave = { tgl, nom, metode, cat ->
                viewModel.savePencairan(target?.id ?: 0L, tgl, nom, metode, cat) { res ->
                    scope.launch {
                        when (res) {
                            is SaveResult.Success -> {
                                showAddPencairan = false
                                editingPencairan = null
                                snackbarHostState.showSnackbar(res.message)
                            }
                            is SaveResult.Error -> snackbarHostState.showSnackbar(res.message)
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun PencairanDialog(
    initial: PencairanEntity?,
    defaultNominal: Long,
    onDismiss: () -> Unit,
    onSave: (String, Long, String, String) -> Unit
) {
    var tanggal by remember { mutableStateOf(Formatters.formatDate(initial?.tanggal ?: System.currentTimeMillis())) }
    var nominal by remember { mutableStateOf((initial?.nominal ?: defaultNominal).takeIf { it > 0 }?.toString() ?: "") }
    var metode by remember { mutableStateOf(initial?.metode ?: "Transfer") }
    var catatan by remember { mutableStateOf(initial?.catatan ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Catat Pencairan Dana" else "Edit Pencairan") },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nominal,
                    onValueChange = { nominal = it.filter { c -> c.isDigit() } },
                    label = { Text("Nominal (Rp) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = tanggal,
                    onValueChange = { tanggal = it },
                    label = { Text("Tanggal (dd/MM/yyyy)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = metode,
                    onValueChange = { metode = it },
                    label = { Text("Metode (Tunai / Transfer / QRIS)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan") }
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(tanggal, nominal.toLongOrNull() ?: 0L, metode, catatan)
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
