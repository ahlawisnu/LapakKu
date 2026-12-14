package com.lapakku.app.ui.screen.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.local.SettingsDataStore
import com.lapakku.app.data.repo.BackupRepository
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.AppSettings
import com.lapakku.app.domain.model.PrinterConfig
import com.lapakku.app.ui.component.PrinterSettingsDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val lapakRepository: LapakRepository,
    private val backupRepository: BackupRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val printerConfig: StateFlow<PrinterConfig> = settingsDataStore.printerConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PrinterConfig())

    val receiptFolderUri: StateFlow<String?> = settingsDataStore.receiptFolderUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun updatePrinterConfig(config: PrinterConfig, onDone: () -> Unit) {
        viewModelScope.launch {
            settingsDataStore.savePrinterConfig(config)
            onDone()
        }
    }

    fun saveGeneralSettings(hargaDefault: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            settingsDataStore.updateHargaDefault(hargaDefault)
            onDone()
        }
    }

    fun setTema(tema: String) {
        viewModelScope.launch { settingsDataStore.updateTema(tema) }
    }

    fun setReceiptFolder(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val accessFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, accessFlags)
                settingsDataStore.saveReceiptFolderUri(uri.toString())
            }.fold(
                onSuccess = { onResult("Folder kwitansi berhasil disimpan.") },
                onFailure = { onResult("Gagal menyimpan folder kwitansi: ${it.message}") }
            )
        }
    }

    fun clearReceiptFolder(onDone: () -> Unit) {
        viewModelScope.launch {
            settingsDataStore.saveReceiptFolderUri(null)
            onDone()
        }
    }

    fun resetDatabase(reseedSample: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            lapakRepository.resetAllData(reseedSample)
            onDone()
        }
    }

    fun quickBackupZip(uri: android.net.Uri, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            backupRepository.exportFullZip(uri).fold(
                onSuccess = { onMsg("Backup cepat ZIP berhasil disimpan.") },
                onFailure = { onMsg("Gagal backup: ${it.message}") }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val printerConfig by viewModel.printerConfig.collectAsState()
    val receiptFolderUri by viewModel.receiptFolderUri.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var hargaText by remember(settings.hargaDefault) { mutableStateOf(settings.hargaDefault.toString()) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val receiptFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            viewModel.setReceiptFolder(it) { message ->
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
        }
    }

    val quickZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let {
            viewModel.quickBackupZip(it) { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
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
                title = { Text("Pengaturan", fontWeight = FontWeight.Bold) }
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tarif Default", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = hargaText,
                        onValueChange = { hargaText = it.filter { c -> c.isDigit() } },
                        label = { Text("Harga Default per Lapak (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            viewModel.saveGeneralSettings(
                                hargaDefault = hargaText.toLongOrNull() ?: 500_000L
                            ) {
                                scope.launch { snackbarHostState.showSnackbar("Pengaturan disimpan.") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Simpan Pengaturan") }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tema Tampilan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "Sistem", "light" to "Terang", "dark" to "Gelap").forEach { (key, label) ->
                            FilterChip(
                                selected = settings.tema == key,
                                onClick = { viewModel.setTema(key) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mesin Print & Struk", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Ukuran aktif: ${printerConfig.summaryLabel()} • ${printerConfig.layoutStyle.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (printerConfig.lastBluetoothName.isNotBlank()) {
                        Text(
                            "Printer Bluetooth terakhir: ${printerConfig.lastBluetoothName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedButton(
                        onClick = { showPrinterDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Atur Ukuran & Mesin Print") }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Penyimpanan Kwitansi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (receiptFolderUri.isNullOrBlank()) {
                            "Kwitansi disimpan di penyimpanan aplikasi. Pilih folder untuk menyimpan salinan tambahan."
                        } else {
                            "Folder khusus aktif. Kwitansi tetap disimpan di aplikasi dan juga disalin ke folder ini."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { receiptFolderLauncher.launch(receiptFolderUri?.let(Uri::parse)) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (receiptFolderUri.isNullOrBlank()) "Pilih Folder Kwitansi" else "Ubah Folder Kwitansi") }
                    if (!receiptFolderUri.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.clearReceiptFolder {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Folder khusus dihapus; kwitansi tetap tersimpan di aplikasi.")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Hapus Folder Khusus") }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pemeliharaan Data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = { quickZipLauncher.launch("LapakKu_QuickBackup_${System.currentTimeMillis()}.zip") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Backup Cepat (ZIP)") }
                    OutlinedButton(
                        onClick = { showResetDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Reset Database", color = MaterialTheme.colorScheme.error) }
                }
            }

            Text(
                "LapakKu v1.0.0 • Offline SQLite (Room) + Storage Access Framework",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Semua Data?") },
            text = { Text("Pilih apakah ingin mengosongkan total database atau mengisi ulang data contoh awal.") },
            confirmButton = {
                Button(onClick = {
                    showResetDialog = false
                    viewModel.resetDatabase(reseedSample = false) {
                        scope.launch { snackbarHostState.showSnackbar("Database dikosongkan.") }
                    }
                }) { Text("Kosongkan Total") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showResetDialog = false
                        viewModel.resetDatabase(reseedSample = true) {
                            scope.launch { snackbarHostState.showSnackbar("Data contoh berhasil dipulihkan.") }
                        }
                    }) { Text("Reset ke Contoh") }
                    TextButton(onClick = { showResetDialog = false }) { Text("Batal") }
                }
            }
        )
    }

    if (showPrinterDialog) {
        PrinterSettingsDialog(
            initialConfig = printerConfig,
            onDismiss = { showPrinterDialog = false },
            onSave = { updated ->
                showPrinterDialog = false
                viewModel.updatePrinterConfig(updated) {
                    scope.launch { snackbarHostState.showSnackbar("Pengaturan mesin print disimpan.") }
                }
            }
        )
    }
}
