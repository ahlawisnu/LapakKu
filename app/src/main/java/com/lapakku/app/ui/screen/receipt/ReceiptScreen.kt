package com.lapakku.app.ui.screen.receipt

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.local.SettingsDataStore
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.data.repo.ReceiptRepository
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.PrinterConfig
import com.lapakku.app.domain.model.PrinterPaperPreset
import com.lapakku.app.domain.model.ReceiptLayoutStyle
import com.lapakku.app.ui.component.PrinterSettingsDialog
import com.lapakku.app.ui.component.SignatureCanvas
import com.lapakku.app.util.Formatters
import com.lapakku.app.util.ReceiptPrinter
import com.lapakku.app.util.ReceiptRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class ReceiptViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LapakRepository,
    private val receiptRepository: ReceiptRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val initialClientId: Long = savedStateHandle.get<Long>("clientId") ?: 0L

    val clients: StateFlow<List<ClientSummary>> = repository.observeAllClientSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val printerConfig: StateFlow<PrinterConfig> = settingsDataStore.printerConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PrinterConfig())

    val preview = MutableStateFlow<Bitmap?>(null)
    val currentPayload = MutableStateFlow<ReceiptRenderer.ReceiptPayload?>(null)
    val lastSavedPath = MutableStateFlow<String?>(null)
    val importedSignature = MutableStateFlow<Bitmap?>(null)
    val isBluetoothPrinting = MutableStateFlow(false)

    fun generate(
        summary: ClientSummary,
        signature: Bitmap?,
        paidAmount: Long,
        onResult: (String) -> Unit
    ) {
        viewModelScope.launch {
            val no = "KW-${System.currentTimeMillis().toString().takeLast(8)}"
            val payload = ReceiptRenderer.ReceiptPayload(
                summary = summary,
                signature = signature,
                receiptNo = no,
                paidAmount = paidAmount,
                timestampMillis = System.currentTimeMillis()
            )
            currentPayload.value = payload
            val config = printerConfig.value
            val bitmap = withContext(Dispatchers.Default) {
                val previewScale = if (config.effectiveWidthDots < 700) 2f else 1f
                ReceiptRenderer.render(payload, config, renderScale = previewScale)
            }
            preview.value = bitmap
            onResult("Pratinjau ${if (config.layoutStyle == ReceiptLayoutStyle.STRUK) "struk" else "kwitansi"} $no siap (${config.summaryLabel()}).")
        }
    }

    fun updatePrinterConfig(newConfig: PrinterConfig, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch {
            settingsDataStore.savePrinterConfig(newConfig)
            val existing = currentPayload.value
            if (existing != null) {
                val bitmap = withContext(Dispatchers.Default) {
                    val previewScale = if (newConfig.effectiveWidthDots < 700) 2f else 1f
                    ReceiptRenderer.render(existing, newConfig, renderScale = previewScale)
                }
                preview.value = bitmap
            }
            onSaved?.invoke()
        }
    }

    fun savePreview(format: Bitmap.CompressFormat, onResult: (String) -> Unit) {
        val bitmap = preview.value
        if (bitmap == null) {
            onResult("Buat pratinjau kwitansi terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            // Gunakan nomor kwitansi sebagai nama file agar unik & sesuai database
            val payload = currentPayload.value
            val baseName = payload?.receiptNo?.let { no -> "Kwitansi-${no.replace(Regex("[^A-Za-z0-9]"), "_")}" }
                ?: "LapakKu_${System.currentTimeMillis()}"
            val folderUri = settingsDataStore.receiptFolderUriFlow.first()?.let(Uri::parse)
            val res = receiptRepository.saveReceipt(bitmap, baseName, format, folderUri)
            onResult(
                res.fold(
                    onSuccess = { saved ->
                        if (saved.customFolderError == null && folderUri != null) {
                            "Kwitansi tersimpan di aplikasi dan folder pilihan: ${saved.internalFile.name}"
                        } else if (saved.customFolderError != null) {
                            "Kwitansi tersimpan di aplikasi, tetapi gagal disalin ke folder pilihan: ${saved.customFolderError}"
                        } else {
                            "Kwitansi tersimpan di aplikasi: ${saved.internalFile.name}"
                        }
                    },
                    onFailure = { "Gagal menyimpan: ${it.message}" }
                )
            )
            res.getOrNull()?.let { lastSavedPath.value = it.internalFile.absolutePath }
        }
    }

    fun printBluetooth(
        context: Context,
        device: ReceiptPrinter.PairedPrinterDevice,
        onResult: (String) -> Unit
    ) {
        val payload = currentPayload.value
        if (payload == null) {
            onResult("Buat pratinjau struk terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            isBluetoothPrinting.value = true
            val config = printerConfig.value
            val res = ReceiptPrinter.printViaBluetooth(
                context = context,
                deviceAddress = device.address,
                payload = payload,
                printerConfig = config
            )
            isBluetoothPrinting.value = false
            res.fold(
                onSuccess = {
                    settingsDataStore.savePrinterConfig(
                        config.copy(
                            lastBluetoothAddress = device.address,
                            lastBluetoothName = device.name
                        )
                    )
                    onResult("Struk berhasil dikirim ke ${device.name}.")
                },
                onFailure = { err ->
                    onResult("Gagal cetak Bluetooth: ${err.message ?: "Kesalahan koneksi"}")
                }
            )
        }
    }

    fun importSignature(uri: Uri, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val res = receiptRepository.saveSignatureFromUri(uri)
            onResult(
                res.fold(
                    onSuccess = { "Tanda tangan dari galeri tersimpan." },
                    onFailure = { "Gagal memuat tanda tangan: ${it.message}" }
                )
            )
            res.getOrNull()?.let { file ->
                importedSignature.value = receiptRepository.loadSignature(file)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReceiptScreen(
    onBack: () -> Unit,
    viewModel: ReceiptViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val clients by viewModel.clients.collectAsState()
    val printerConfig by viewModel.printerConfig.collectAsState()
    val previewBitmap by viewModel.preview.collectAsState()
    val currentPayload by viewModel.currentPayload.collectAsState()
    val savedPath by viewModel.lastSavedPath.collectAsState()
    val importedSignature by viewModel.importedSignature.collectAsState()
    val isBluetoothPrinting by viewModel.isBluetoothPrinting.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedClient by remember { mutableStateOf<ClientSummary?>(null) }
    var preselectedApplied by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("") }
    var drawnSignature by remember { mutableStateOf<Bitmap?>(null) }
    var showPrinterSettingsDialog by remember { mutableStateOf(false) }
    var showBluetoothDialog by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<ReceiptPrinter.PairedPrinterDevice>>(emptyList()) }
    var btLoadError by remember { mutableStateOf<String?>(null) }
    var selectedBtAddress by remember(printerConfig.lastBluetoothAddress) {
        mutableStateOf(printerConfig.lastBluetoothAddress)
    }

    LaunchedEffect(clients, viewModel.initialClientId) {
        if (!preselectedApplied && viewModel.initialClientId > 0L && clients.isNotEmpty()) {
            clients.find { it.client.id == viewModel.initialClientId }?.let {
                selectedClient = it
                preselectedApplied = true
            }
        }
    }

    val activeSignature = drawnSignature ?: importedSignature

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            drawnSignature = null
            viewModel.importSignature(it) { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
    }

    fun loadPairedBluetoothDevices() {
        ReceiptPrinter.getPairedPrinters(context).fold(
            onSuccess = { list ->
                pairedDevices = list
                btLoadError = null
                if (selectedBtAddress.isBlank() || list.none { it.address == selectedBtAddress }) {
                    selectedBtAddress = list.firstOrNull()?.address.orEmpty()
                }
            },
            onFailure = { err ->
                pairedDevices = emptyList()
                btLoadError = err.message ?: "Gagal membaca perangkat Bluetooth."
            }
        )
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            loadPairedBluetoothDevices()
            showBluetoothDialog = true
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin Bluetooth diperlukan untuk mencari printer thermal yang terhubung.")
            }
        }
    }

    fun openBluetoothPrinterPicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !ReceiptPrinter.hasBluetoothPermission(context)) {
            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            loadPairedBluetoothDevices()
            showBluetoothDialog = true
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
                title = { Text("Buat Kwitansi & Struk", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showPrinterSettingsDialog = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan Printer")
                    }
                }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card 1: Pelanggan & Nominal
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih Pelanggan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedClient?.client?.nama ?: "— pilih pelanggan —")
                    }
                    if (expanded) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Cari pelanggan") },
                            placeholder = { Text("Nama, kontak, atau jenis usaha") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Cari") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val query = searchQuery.trim()
                        val filteredClients = clients.filter { summary ->
                            query.isEmpty() ||
                                summary.client.nama.contains(query, ignoreCase = true) ||
                                summary.client.kontak.contains(query, ignoreCase = true) ||
                                summary.client.jenisUsaha.contains(query, ignoreCase = true)
                        }
                        if (filteredClients.isEmpty()) {
                            Text(
                                "Tidak ada pelanggan yang cocok.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        filteredClients.forEach { summary ->
                            OutlinedButton(
                                onClick = {
                                    selectedClient = summary
                                    expanded = false
                                    searchQuery = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${summary.client.nama} — ${Formatters.formatRupiah(summary.totalHarga)}")
                            }
                        }
                    }
                    OutlinedTextField(
                        value = Formatters.formatAngka(paidText),
                        onValueChange = { input ->
                            // Simpan hanya digit; tampilan diberi pemisah ribuan agar tidak keluar dari bingkai.
                            paidText = input.filter { it.isDigit() }.take(15)
                        },
                        label = { Text("Nominal Bayar Kali Ini (Rp, opsional)") },
                        placeholder = { Text("0") },
                        prefix = { Text("Rp ") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        maxLines = 1
                    )
                    selectedClient?.let { summary ->
                        if (summary.sisaTagihan > 0L) {
                            TextButton(
                                onClick = { paidText = summary.sisaTagihan.toString() }
                            ) {
                                Text("Isi sesuai sisa tagihan (${Formatters.formatRupiah(summary.sisaTagihan)})")
                            }
                        }
                    }
                }
            }

            // Card 2: Ukuran Mesin Print & Format Struk
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Ukuran Kertas & Mesin Print",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${printerConfig.summaryLabel()} • ${printerConfig.layoutStyle.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(onClick = { showPrinterSettingsDialog = true }) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Atur")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrinterPaperPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = printerConfig.preset == preset,
                                onClick = {
                                    if (preset == PrinterPaperPreset.CUSTOM) {
                                        viewModel.updatePrinterConfig(printerConfig.copy(preset = preset))
                                        showPrinterSettingsDialog = true
                                    } else {
                                        viewModel.updatePrinterConfig(printerConfig.copy(preset = preset))
                                    }
                                },
                                label = { Text(preset.shortLabel) }
                            )
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReceiptLayoutStyle.entries.forEach { style ->
                            FilterChip(
                                selected = printerConfig.layoutStyle == style,
                                onClick = {
                                    viewModel.updatePrinterConfig(printerConfig.copy(layoutStyle = style))
                                },
                                label = { Text(style.label) }
                            )
                        }
                    }
                }
            }

            // Card 3: Tanda Tangan Digital
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tanda Tangan Digital (opsional)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Ambil dari Galeri") }
                    SignatureCanvas(onBitmapChanged = { drawnSignature = it })
                }
            }

            Button(
                onClick = {
                    val summary = selectedClient
                    if (summary == null) {
                        scope.launch { snackbarHostState.showSnackbar("Pilih pelanggan terlebih dahulu.") }
                    } else {
                        viewModel.generate(
                            summary = summary,
                            signature = activeSignature,
                            paidAmount = paidText.toLongOrNull() ?: 0L
                        ) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Buat Pratinjau Struk / Kwitansi") }

            previewBitmap?.let { bitmap ->
                val imageBitmap: ImageBitmap = bitmap.asImageBitmap()
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pratinjau Struk / Kwitansi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                printerConfig.summaryLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Tampilkan di atas kanvas putih agar struk selalu terbaca jelas di mode gelap maupun terang.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = "Pratinjau kwitansi",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth(if (printerConfig.effectivePaperWidthMm <= 65) 0.72f else 0.92f)
                                    .heightIn(max = 460.dp)
                                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(4.dp))
                                    .background(Color.White)
                            )
                        }

                        Text("Cetak Langsung", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { openBluetoothPrinterPicker() },
                                enabled = !isBluetoothPrinting,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isBluetoothPrinting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Outlined.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Cetak Bluetooth")
                            }
                            OutlinedButton(
                                onClick = {
                                    val payload = currentPayload
                                    if (payload == null) {
                                        scope.launch { snackbarHostState.showSnackbar("Buat pratinjau terlebih dahulu.") }
                                    } else {
                                        ReceiptPrinter.printViaSystem(context, payload, printerConfig).onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Gagal membuka cetak sistem: ${err.message}")
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Print / PDF")
                            }
                        }

                        Text("Simpan Gambar", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.savePreview(Bitmap.CompressFormat.PNG) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Simpan PNG")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.savePreview(Bitmap.CompressFormat.JPEG) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Simpan JPG")
                            }
                        }
                        savedPath?.let { Text("Path: $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showPrinterSettingsDialog) {
        PrinterSettingsDialog(
            initialConfig = printerConfig,
            onDismiss = { showPrinterSettingsDialog = false },
            onSave = { updated ->
                showPrinterSettingsDialog = false
                viewModel.updatePrinterConfig(updated) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Pengaturan mesin print disimpan (${updated.summaryLabel()}).")
                    }
                }
            }
        )
    }

    if (showBluetoothDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBluetoothPrinting) showBluetoothDialog = false },
            title = { Text("Pilih Printer Thermal Bluetooth", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Ukuran aktif: ${printerConfig.summaryLabel()} • Mode: ${printerConfig.escPosMode.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (btLoadError != null) {
                        Text(
                            btLoadError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (pairedDevices.isEmpty()) {
                        Text(
                            "Belum ada printer Bluetooth yang terpasang (paired). Pasangkan printer thermal Anda terlebih dahulu di Pengaturan Bluetooth perangkat.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        pairedDevices.forEach { device ->
                            val isSelected = selectedBtAddress == device.address
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBtAddress = device.address }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedBtAddress = device.address }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(device.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        device.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (printerConfig.lastBluetoothAddress == device.address) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = "Terakhir dipakai",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { loadPairedBluetoothDevices() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Muat Ulang")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Buka Bluetooth")
                        }
                    }
                }
            },
            confirmButton = {
                val chosen = pairedDevices.find { it.address == selectedBtAddress }
                Button(
                    onClick = {
                        if (chosen != null) {
                            showBluetoothDialog = false
                            viewModel.printBluetooth(context, chosen) { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        }
                    },
                    enabled = chosen != null && !isBluetoothPrinting
                ) {
                    Text("Cetak Sekarang")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBluetoothDialog = false },
                    enabled = !isBluetoothPrinting
                ) {
                    Text("Tutup")
                }
            }
        )
    }
}
