package com.lapakku.app.ui.screen.client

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.local.CustomFieldDefEntity
import com.lapakku.app.data.local.SettingsDataStore
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.DraftClientForm
import com.lapakku.app.domain.model.DraftLapakInput
import com.lapakku.app.domain.model.SaveResult
import com.lapakku.app.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

@HiltViewModel
class ClientFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: LapakRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val editingClientId: Long? = savedStateHandle.get<Long>("clientId")?.takeIf { it > 0L }
    private val json = Json { ignoreUnknownKeys = true }

    private val _form = MutableStateFlow(DraftClientForm(editingClientId = editingClientId))
    val form: StateFlow<DraftClientForm> = _form

    val fieldErrors = MutableStateFlow<Map<String, String>>(emptyMap())

    val customFieldDefs: StateFlow<List<CustomFieldDefEntity>> = repository.observeCustomFields()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val jenisUsahaSuggestions: StateFlow<List<String>> = repository.observeDistinctJenisUsaha()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val nomorLapakSuggestions: StateFlow<List<String>> = repository.observeDistinctNomorLapak()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var defaultPrice: Long = 500_000L

    init {
        viewModelScope.launch {
            defaultPrice = settingsDataStore.settingsFlow.first().hargaDefault
            if (editingClientId != null) {
                val summary = repository.getClientSummaryOnce(editingClientId)
                if (summary != null) {
                    _form.value = DraftClientForm(
                        editingClientId = editingClientId,
                        nama = summary.client.nama,
                        kontak = summary.client.kontak,
                        jenisUsaha = summary.client.jenisUsaha,
                        catatan = summary.client.catatan,
                        customFields = summary.customFields,
                        lapakInputs = summary.lapakList.map {
                            DraftLapakInput(
                                id = it.id,
                                nomorLapak = it.nomorLapak,
                                ukuran = it.ukuran?.toString() ?: "",
                                satuanUkuran = it.satuanUkuran,
                                hargaPerLapak = it.hargaPerLapak.toString(),
                                statusLapak = it.statusLapak,
                                catatan = it.catatan
                            )
                        }.ifEmpty { listOf(DraftLapakInput(hargaPerLapak = defaultPrice.toString())) }
                    )
                }
            } else {
                // Muat auto-save draft bila ada
                val draftStr = settingsDataStore.draftFormFlow.first()
                val restored = draftStr?.let {
                    runCatching { json.decodeFromString<DraftClientForm>(it) }.getOrNull()
                }
                if (restored != null && restored.editingClientId == null) {
                    _form.value = restored
                } else {
                    _form.value = DraftClientForm(
                        lapakInputs = listOf(DraftLapakInput(hargaPerLapak = defaultPrice.toString()))
                    )
                }
            }
        }
    }

    fun updateForm(transform: (DraftClientForm) -> DraftClientForm) {
        val next = transform(_form.value)
        _form.value = next
        if (editingClientId == null) {
            viewModelScope.launch {
                settingsDataStore.saveDraftForm(json.encodeToString(next))
            }
        }
    }

    fun addLapakBlock() {
        updateForm {
            it.copy(lapakInputs = it.lapakInputs + DraftLapakInput(hargaPerLapak = defaultPrice.toString()))
        }
    }

    fun removeLapakBlock(index: Int) {
        if (_form.value.lapakInputs.size <= 1) return
        updateForm {
            it.copy(lapakInputs = it.lapakInputs.filterIndexed { i, _ -> i != index })
        }
    }

    fun updateLapakAt(index: Int, transform: (DraftLapakInput) -> DraftLapakInput) {
        updateForm { current ->
            val updatedList = current.lapakInputs.mapIndexed { i, item ->
                if (i == index) transform(item) else item
            }
            current.copy(lapakInputs = updatedList)
        }
    }

    fun submit(onSuccess: (Long, String) -> Unit, onError: (String) -> Unit) {
        val current = _form.value
        val errors = mutableMapOf<String, String>()

        if (current.nama.isBlank()) errors["nama"] = "Nama pelanggan wajib diisi"
        if (current.jenisUsaha.isBlank()) errors["jenisUsaha"] = "Jenis usaha wajib diisi"

        val seenNorm = mutableSetOf<String>()
        current.lapakInputs.forEachIndexed { idx, item ->
            val raw = item.nomorLapak.trim()
            if (raw.isEmpty()) {
                errors["lapak_$idx"] = "Nomor lapak wajib diisi"
            } else {
                val norm = Formatters.normalizeNomor(raw)
                if (!seenNorm.add(norm)) {
                    errors["lapak_$idx"] = "Nomor lapak \"$raw\" duplikat di form ini"
                }
            }
        }

        customFieldDefs.value.filter { it.wajib }.forEach { def ->
            if (current.customFields[def.key].isNullOrBlank()) {
                errors["cf_${def.key}"] = "${def.label} wajib diisi"
            }
        }

        fieldErrors.value = errors
        if (errors.isNotEmpty()) {
            onError("Periksa kembali kolom yang bertanda merah.")
            return
        }

        viewModelScope.launch {
            val res = repository.saveClientWithLapak(
                editingClientId = editingClientId,
                nama = current.nama,
                kontak = current.kontak,
                jenisUsaha = current.jenisUsaha,
                catatan = current.catatan,
                customFields = current.customFields,
                lapakInputs = current.lapakInputs
            )
            when (res) {
                is SaveResult.Success -> {
                    if (editingClientId == null) settingsDataStore.clearDraftForm()
                    onSuccess(res.id, res.message)
                }
                is SaveResult.Error -> onError(res.message)
            }
        }
    }
}


/** Helper agar Compose dapat menginfer lambda @Composable dari tipe ekspektasi. */
private fun errorText(message: String?): (@Composable () -> Unit)? {
    if (message.isNullOrBlank()) return null
    return { Text(message) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClientFormScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    viewModel: ClientFormViewModel = hiltViewModel()
) {
    val form by viewModel.form.collectAsState()
    val errors by viewModel.fieldErrors.collectAsState()
    val customDefs by viewModel.customFieldDefs.collectAsState()
    val jenisSuggestions by viewModel.jenisUsahaSuggestions.collectAsState()
    val nomorSuggestions by viewModel.nomorLapakSuggestions.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val totalHargaReadOnly = remember(form.lapakInputs) {
        form.lapakInputs.sumOf { it.hargaPerLapak.filter { c -> c.isDigit() }.toLongOrNull() ?: 0L }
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
                title = {
                    Text(
                        if (viewModel.editingClientId == null) "Tambah Pelanggan" else "Edit Pelanggan",
                        fontWeight = FontWeight.Bold
                    )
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
            Text("Profil Pelanggan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = form.nama,
                onValueChange = { viewModel.updateForm { f -> f.copy(nama = it) } },
                label = { Text("Nama Pelanggan *") },
                isError = errors.containsKey("nama"),
                supportingText = errorText(errors["nama"]),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = form.kontak,
                onValueChange = { viewModel.updateForm { f -> f.copy(kontak = it) } },
                label = { Text("Kontak / No. HP") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = form.jenisUsaha,
                onValueChange = { viewModel.updateForm { f -> f.copy(jenisUsaha = it) } },
                label = { Text("Jenis Usaha *") },
                isError = errors.containsKey("jenisUsaha"),
                supportingText = errorText(errors["jenisUsaha"]),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            if (jenisSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    jenisSuggestions.forEach { suggestion ->
                        SuggestionChip(
                            onClick = { viewModel.updateForm { f -> f.copy(jenisUsaha = suggestion) } },
                            label = { Text(suggestion) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = form.catatan,
                onValueChange = { viewModel.updateForm { f -> f.copy(catatan = it) } },
                label = { Text("Catatan Pelanggan") },
                modifier = Modifier.fillMaxWidth()
            )

            // Custom Fields Dinamis
            if (customDefs.isNotEmpty()) {
                Text("Informasi Tambahan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                customDefs.forEach { def ->
                    val currentVal = form.customFields[def.key].orEmpty()
                    val err = errors["cf_${def.key}"]
                    val labelText = if (def.wajib) "${def.label} *" else def.label

                    when (def.tipe) {
                        "SELECT" -> {
                            Text(labelText, style = MaterialTheme.typography.labelLarge)
                            val opts = def.options.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                opts.forEach { opt ->
                                    FilterChip(
                                        selected = currentVal == opt,
                                        onClick = {
                                            viewModel.updateForm { f ->
                                                f.copy(customFields = f.customFields + (def.key to opt))
                                            }
                                        },
                                        label = { Text(opt) }
                                    )
                                }
                            }
                            if (err != null) Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        "BOOLEAN" -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(labelText)
                                Switch(
                                    checked = currentVal == "Ya",
                                    onCheckedChange = { checked ->
                                        viewModel.updateForm { f ->
                                            f.copy(customFields = f.customFields + (def.key to if (checked) "Ya" else "Tidak"))
                                        }
                                    }
                                )
                            }
                        }
                        else -> {
                            val kbType = when (def.tipe) {
                                "NUMBER", "CURRENCY" -> KeyboardType.Number
                                else -> KeyboardType.Text
                            }
                            OutlinedTextField(
                                value = currentVal,
                                onValueChange = { v ->
                                    viewModel.updateForm { f ->
                                        f.copy(customFields = f.customFields + (def.key to v))
                                    }
                                },
                                label = { Text(labelText) },
                                placeholder = if (def.tipe == "DATE") { { Text("dd/MM/yyyy") } } else null,
                                keyboardOptions = KeyboardOptions(keyboardType = kbType),
                                isError = err != null,
                                supportingText = errorText(err),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                    }
                }
            }

            // Blok Lapak Berulang
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daftar Lapak (${form.lapakInputs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { viewModel.addLapakBlock() }) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah Lapak")
                }
            }

            if (nomorSuggestions.isNotEmpty()) {
                Text(
                    "Nomor lapak terpakai: ${nomorSuggestions.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            form.lapakInputs.forEachIndexed { index, lapakInput ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lapak #${index + 1}", fontWeight = FontWeight.Bold)
                            if (form.lapakInputs.size > 1) {
                                IconButton(onClick = { viewModel.removeLapakBlock(index) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Hapus blok lapak")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = lapakInput.nomorLapak,
                            onValueChange = { v -> viewModel.updateLapakAt(index) { it.copy(nomorLapak = v) } },
                            label = { Text("Nomor Lapak * (misal A-01)") },
                            isError = errors.containsKey("lapak_$index"),
                            supportingText = errorText(errors["lapak_$index"]),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = lapakInput.ukuran,
                                onValueChange = { v -> viewModel.updateLapakAt(index) { it.copy(ukuran = v) } },
                                label = { Text("Ukuran") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = lapakInput.satuanUkuran,
                                onValueChange = { v -> viewModel.updateLapakAt(index) { it.copy(satuanUkuran = v) } },
                                label = { Text("Satuan") },
                                modifier = Modifier.weight(0.7f),
                                singleLine = true
                            )
                        }

                        OutlinedTextField(
                            value = lapakInput.hargaPerLapak,
                            onValueChange = { v ->
                                viewModel.updateLapakAt(index) { it.copy(hargaPerLapak = v.filter { ch -> ch.isDigit() }) }
                            },
                            label = { Text("Harga per Lapak (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("dipesan", "aktif", "kosong", "nonaktif").forEach { st ->
                                FilterChip(
                                    selected = lapakInput.statusLapak == st,
                                    onClick = { viewModel.updateLapakAt(index) { it.copy(statusLapak = st) } },
                                    label = { Text(st) }
                                )
                            }
                        }
                    }
                }
            }

            // Ringkasan Total Harga Read-Only
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total Nilai (${form.lapakInputs.size} Lapak)", fontWeight = FontWeight.SemiBold)
                    Text(
                        Formatters.formatRupiah(totalHargaReadOnly),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Button(
                onClick = {
                    viewModel.submit(
                        onSuccess = { savedId, _ -> onSaved(savedId) },
                        onError = { errMsg -> scope.launch { snackbarHostState.showSnackbar(errMsg) } }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Simpan Data Pelanggan", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
