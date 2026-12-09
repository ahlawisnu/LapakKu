package com.lapakku.app.ui.screen.receipt

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.data.repo.ReceiptRepository
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.ui.component.SignatureCanvas
import com.lapakku.app.util.Formatters
import com.lapakku.app.util.ReceiptRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReceiptViewModel @Inject constructor(
    private val repository: LapakRepository,
    private val receiptRepository: ReceiptRepository
) : ViewModel() {

    val clients: StateFlow<List<ClientSummary>> = repository.observeAllClientSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preview = MutableStateFlow<Bitmap?>(null)
    val lastSavedPath = MutableStateFlow<String?>(null)
    val importedSignature = MutableStateFlow<Bitmap?>(null)

    fun generate(
        summary: ClientSummary,
        signature: Bitmap?,
        paidAmount: Long,
        onResult: (String) -> Unit
    ) {
        viewModelScope.launch {
            val no = "KW-${System.currentTimeMillis().toString().takeLast(8)}"
            val bitmap = ReceiptRenderer.render(summary, signature, no, paidAmount = paidAmount)
            preview.value = bitmap
            onResult("Pratinjau kwitansi $no siap. Pilih format untuk menyimpan.")
        }
    }

    fun savePreview(format: Bitmap.CompressFormat, onResult: (String) -> Unit) {
        val bitmap = preview.value
        if (bitmap == null) {
            onResult("Buat pratinjau kwitansi terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val name = "kwitansi_${System.currentTimeMillis()}"
            val res = receiptRepository.saveReceipt(bitmap, name, format)
            onResult(
                res.fold(
                    onSuccess = { "Kwitansi tersimpan: ${it.name}" },
                    onFailure = { "Gagal menyimpan: ${it.message}" }
                )
            )
            res.getOrNull()?.let { lastSavedPath.value = it.absolutePath }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScreen(
    onBack: () -> Unit,
    viewModel: ReceiptViewModel = hiltViewModel()
) {
    val clients by viewModel.clients.collectAsState()
    val previewBitmap by viewModel.preview.collectAsState()
    val savedPath by viewModel.lastSavedPath.collectAsState()
    val importedSignature by viewModel.importedSignature.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedClient by remember { mutableStateOf<ClientSummary?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("") }
    var drawnSignature by remember { mutableStateOf<Bitmap?>(null) }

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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = { Text("Buat Kwitansi", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih Pelanggan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = { expanded = true },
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
                }
            }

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
            ) { Text("Buat Pratinjau Kwitansi") }

            previewBitmap?.let { bitmap ->
                val imageBitmap: ImageBitmap = bitmap.asImageBitmap()
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pratinjau", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Pratinjau kwitansi",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    viewModel.savePreview(Bitmap.CompressFormat.PNG) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Simpan PNG") }
                            Button(
                                onClick = {
                                    viewModel.savePreview(Bitmap.CompressFormat.JPEG) { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Simpan JPG") }
                        }
                        savedPath?.let { Text("Path: $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}