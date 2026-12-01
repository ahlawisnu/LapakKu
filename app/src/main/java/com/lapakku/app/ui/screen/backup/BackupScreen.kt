package com.lapakku.app.ui.screen.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.repo.BackupRepository
import com.lapakku.app.data.repo.FullBackupSnapshot
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.ImportConflictMode
import com.lapakku.app.domain.model.ImportSummaryReport
import com.lapakku.app.util.CsvUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupRepository: BackupRepository,
    private val lapakRepository: LapakRepository
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    // Wizard Import 3 Langkah
    val wizardStep = MutableStateFlow(0) // 0: Idle, 1: Mapping & Preview, 2: Laporan Hasil
    val headers = MutableStateFlow<List<String>>(emptyList())
    val previewRows = MutableStateFlow<List<List<String>>>(emptyList())
    val columnMapping = MutableStateFlow<Map<String, Int>>(emptyMap())
    val conflictMode = MutableStateFlow(ImportConflictMode.SKIP)
    val importReport = MutableStateFlow<ImportSummaryReport?>(null)

    fun exportAllCsv(uri: Uri, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            val rows = lapakRepository.observeAllLapakRows().first()
            backupRepository.exportFilteredLapakCsv(uri, rows).fold(
                onSuccess = { onMsg("Berhasil export $it baris ke CSV.") },
                onFailure = { onMsg("Gagal export CSV: ${it.message}") }
            )
        }
    }

    fun downloadCsvTemplate(uri: Uri, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            backupRepository.exportCsvTemplate(uri).fold(
                onSuccess = { onMsg("Template CSV berhasil disimpan.") },
                onFailure = { onMsg("Gagal membuat template: ${it.message}") }
            )
        }
    }

    fun exportJson(uri: Uri, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            backupRepository.exportFullJson(uri).fold(
                onSuccess = { onMsg("Backup JSON penuh berhasil disimpan.") },
                onFailure = { onMsg("Gagal export JSON: ${it.message}") }
            )
        }
    }

    fun exportZip(uri: Uri, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            backupRepository.exportFullZip(uri).fold(
                onSuccess = { onMsg("Arsip ZIP lengkap berhasil dibuat.") },
                onFailure = { onMsg("Gagal membuat ZIP: ${it.message}") }
            )
        }
    }

    fun restoreZip(uri: Uri, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            backupRepository.restoreFromZip(uri).fold(
                onSuccess = { snap ->
                    onMsg("Restore ZIP sukses: ${snap.clients.size} pelanggan & ${snap.lapak.size} lapak dipulihkan.")
                },
                onFailure = { err ->
                    onMsg("Restore ZIP gagal: ${err.message}")
                }
            )
        }
    }

    fun loadImportFile(uri: Uri, onError: (String) -> Unit) {
        viewModelScope.launch {
            val textRes = backupRepository.readUriText(uri)
            val content = textRes.getOrElse {
                onError("Gagal membaca file: ${it.message}")
                return@launch
            }
            val trimmed = content.trim()
            if (trimmed.isEmpty()) {
                onError("File kosong atau tidak valid.")
                return@launch
            }

            try {
                if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    // JSON FullBackupSnapshot
                    val snapshot = json.decodeFromString<FullBackupSnapshot>(trimmed)
                    val clientMap = snapshot.clients.associateBy { it.id }
                    val syntheticHeaders = listOf("nomor_lapak", "nama_pelanggan", "kontak", "jenis_usaha", "ukuran", "satuan_ukuran", "harga_per_lapak", "status_lapak", "catatan_lapak")
                    val rows = snapshot.lapak.map { l ->
                        val c = clientMap[l.clientId]
                        listOf(
                            l.nomorLapak,
                            c?.nama ?: "Pelanggan",
                            c?.kontak.orEmpty(),
                            c?.jenisUsaha ?: "Umum",
                            l.ukuran?.toString().orEmpty(),
                            l.satuanUkuran,
                            l.hargaPerLapak.toString(),
                            l.statusLapak,
                            l.catatan
                        )
                    }
                    headers.value = syntheticHeaders
                    previewRows.value = rows
                    columnMapping.value = autoDetectMapping(syntheticHeaders)
                    wizardStep.value = 1
                } else {
                    // CSV
                    val parsed = CsvUtils.parseCsv(trimmed)
                    if (parsed.size < 2) {
                        onError("File CSV tidak memiliki baris data yang valid.")
                        return@launch
                    }
                    headers.value = parsed.first()
                    previewRows.value = parsed.drop(1)
                    columnMapping.value = autoDetectMapping(parsed.first())
                    wizardStep.value = 1
                }
            } catch (e: Exception) {
                onError("Format file rusak atau tidak dikenali: ${e.message}")
            }
        }
    }

    private fun autoDetectMapping(hdrs: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        hdrs.forEachIndexed { idx, raw ->
            val h = raw.trim().lowercase().replace(Regex("[\\s\\-]"), "_")
            when {
                h.contains("nomor") || h == "lapak" -> map.putIfAbsent("nomor_lapak", idx)
                h.contains("nama") || h.contains("pelanggan") || h.contains("client") -> map.putIfAbsent("nama_pelanggan", idx)
                h.contains("kontak") || h.contains("hp") || h.contains("telp") -> map.putIfAbsent("kontak", idx)
                h.contains("jenis") || h.contains("usaha") -> map.putIfAbsent("jenis_usaha", idx)
                h == "ukuran" || h.contains("luas") -> map.putIfAbsent("ukuran", idx)
                h.contains("satuan") -> map.putIfAbsent("satuan_ukuran", idx)
                h.contains("harga") || h.contains("tarif") -> map.putIfAbsent("harga_per_lapak", idx)
                h == "status" || h.contains("status_lapak") -> map.putIfAbsent("status_lapak", idx)
                h.contains("catatan") -> map.putIfAbsent("catatan_lapak", idx)
            }
        }
        return map
    }

    fun executeImport() {
        viewModelScope.launch {
            val report = backupRepository.executeMappedImport(
                dataRows = previewRows.value,
                columnMapping = columnMapping.value,
                conflictMode = conflictMode.value
            )
            importReport.value = report
            wizardStep.value = 2
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel()
) {
    val wizardStep by viewModel.wizardStep.collectAsState()
    val headers by viewModel.headers.collectAsState()
    val previewRows by viewModel.previewRows.collectAsState()
    val mapping by viewModel.columnMapping.collectAsState()
    val conflictMode by viewModel.conflictMode.collectAsState()
    val report by viewModel.importReport.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingRestoreZipUri by remember { mutableStateOf<Uri?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportAllCsv(it) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } } }
    }
    val templateCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.downloadCsvTemplate(it) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } } }
    }
    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.exportJson(it) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } } }
    }
    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { viewModel.exportZip(it) { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } } }
    }
    val importFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.loadImportFile(it) { err -> scope.launch { snackbarHostState.showSnackbar(err) } } }
    }
    val restoreZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestoreZipUri = uri
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = { Text("Import & Export Data", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Bagian Export
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export Data (SAF)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = { exportZipLauncher.launch("LapakKu_FullBackup_${System.currentTimeMillis()}.zip") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Export ZIP Lengkap (JSON + CSV + Schema)") }
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("LapakKu_Backup_${System.currentTimeMillis()}.json") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Export JSON (Full Snapshot)") }
                    OutlinedButton(
                        onClick = { exportCsvLauncher.launch("LapakKu_Lapak_${System.currentTimeMillis()}.csv") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Export CSV (Semua Lapak)") }
                    TextButton(
                        onClick = { templateCsvLauncher.launch("Template_Import_LapakKu.csv") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Unduh Template CSV") }
                }
            }

            // Bagian Restore ZIP
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Restore Arsip ZIP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Memulihkan seluruh pelanggan, lapak, pencairan, dan custom field dari file ZIP backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { restoreZipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Pilih File ZIP untuk Restore") }
                }
            }

            // Wizard Import CSV / JSON 3 Langkah
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Wizard Import CSV / JSON", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    when (wizardStep) {
                        0 -> {
                            Text(
                                "Langkah 1 dari 3: Pilih file CSV atau JSON dari penyimpanan perangkat.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = { importFileLauncher.launch(arrayOf("text/*", "application/json", "application/octet-stream")) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Pilih File CSV / JSON") }
                        }
                        1 -> {
                            Text(
                                "Langkah 2 dari 3: Preview (${previewRows.size} baris) & Mapping Kolom",
                                fontWeight = FontWeight.SemiBold
                            )
                            val targetFields = listOf(
                                "nomor_lapak" to "Nomor Lapak *",
                                "nama_pelanggan" to "Nama Pelanggan *",
                                "jenis_usaha" to "Jenis Usaha",
                                "kontak" to "Kontak",
                                "ukuran" to "Ukuran",
                                "harga_per_lapak" to "Harga Sewa",
                                "status_lapak" to "Status Lapak"
                            )
                            targetFields.forEach { (key, label) ->
                                Column {
                                    Text(label, style = MaterialTheme.typography.labelMedium)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        headers.forEachIndexed { idx, colName ->
                                            FilterChip(
                                                selected = mapping[key] == idx,
                                                onClick = {
                                                    viewModel.columnMapping.value = mapping + (key to idx)
                                                },
                                                label = { Text(colName) }
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()
                            Text("Mode Penanganan Konflik Nomor Lapak:", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ImportConflictMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = conflictMode == mode,
                                        onClick = { viewModel.conflictMode.value = mode },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.wizardStep.value = 0 },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Batal") }
                                Button(
                                    onClick = { viewModel.executeImport() },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Jalankan Import") }
                            }
                        }
                        2 -> {
                            val rep = report
                            Text("Langkah 3 dari 3: Laporan Hasil Import", fontWeight = FontWeight.Bold)
                            if (rep != null) {
                                Text("Total: ${rep.totalRows} | Berhasil: ${rep.successCount} | Diperbarui: ${rep.updatedCount} | Dilewati: ${rep.skippedCount} | Gagal: ${rep.failedCount}")
                                HorizontalDivider()
                                rep.details.take(30).forEach { rowRep ->
                                    Text(
                                        "Baris ${rowRep.rowNumber} [${rowRep.nomorLapak}] → ${rowRep.status}: ${rowRep.reason}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Button(
                                onClick = { viewModel.wizardStep.value = 0 },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Selesai") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    pendingRestoreZipUri?.let { zipUri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreZipUri = null },
            title = { Text("Timpa Seluruh Data Lama?") },
            text = { Text("Restore ZIP akan menghapus semua data pelanggan, lapak, dan pencairan saat ini lalu menggantinya dengan isi arsip.") },
            confirmButton = {
                Button(onClick = {
                    pendingRestoreZipUri = null
                    viewModel.restoreZip(zipUri) { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }) { Text("Ya, Restore") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreZipUri = null }) { Text("Batal") }
            }
        )
    }
}
