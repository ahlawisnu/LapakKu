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
import com.lapakku.app.domain.model.KEY_LOKASI
import com.lapakku.app.domain.model.LokasiLapak
import com.lapakku.app.domain.model.SaveResult
import com.lapakku.app.domain.model.decodeLokasiList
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
                    val lokasiList = decodeLokasiList(summary.customFields[KEY_LOKASI])
                    _form.value = DraftClientForm(
                        editingClientId = editingClientId,
                        nama = summary.client.nama,
                        kontak = summary.client.kontak,
                        jenisUsaha = summary.client.jenisUsaha,
                        catatan = summary.client.catatan,
                        customFields = summary.customFields,
                        hargaDefault = defaultPrice,
                        jumlahLapak = summary.lapakList.size.coerceAtLeast(1),
                        lokasiInputs = lokasiList.ifEmpty { listOf(LokasiLapak()) },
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
                    // Selaraskan harga default terbaru dari pengaturan saat kalkulator aktif
                    val base = restored.copy(
                        jumlahLapak = restored.lapakInputs.size.coerceAtLeast(1),
                        lokasiInputs = restored.lokasiInputs.ifEmpty { listOf(LokasiLapak()) }
                    )
                    _form.value = if (base.pakaiKalkulatorOtomatis) {
                        base.copy(
                            hargaDefault = defaultPrice,
                            lapakInputs = base.lapakInputs.map { it.copy(hargaPerLapak = defaultPrice.toString()) }
                        )
                    } else base
                } else {
                    _form.value = DraftClientForm(
                        hargaDefault = defaultPrice,
                        jumlahLapak = 1,
                        lokasiInputs = listOf(LokasiLapak()),
                        lapakInputs = listOf(DraftLapakInput(hargaPerLapak = defaultPrice.toString()))
                    )
                }
            }
        }
    }

    /** Hitung ulang semua harga tiap lapak dari harga default (kalkulator otomatis). */
    fun applyAutoCalculator() {
        updateForm { f ->
            f.copy(
                hargaDefault = defaultPrice,
                lapakInputs = f.lapakInputs.map { it.copy(hargaPerLapak = defaultPrice.toString()) }
            )
        }
    }

    fun setAutoCalculator(enabled: Boolean) {
        updateForm { f ->
            val next = f.copy(pakaiKalkulatorOtomatis = enabled)
            if (enabled) next.copy(
                hargaDefault = defaultPrice,
                lapakInputs = next.lapakInputs.map { it.copy(hargaPerLapak = defaultPrice.toString()) }
            ) else next
        }
    }

    fun addLokasi() {
        updateForm { it.copy(lokasiInputs = it.lokasiInputs + LokasiLapak()) }
    }

    fun updateLokasiAt(index: Int, transform: (LokasiLapak) -> LokasiLapak) {
        updateForm { current ->
            current.copy(
                lokasiInputs = current.lokasiInputs.mapIndexed { i, item ->
                    if (i == index) transform(item) else item
                }
            )
        }
    }

    fun removeLokasiAt(index: Int) {
        val namaLokasi = _form.value.lokasiInputs.getOrNull(index)?.nama
        updateForm { current ->
            current.copy(
                lokasiInputs = current.lokasiInputs.filterIndexed { i, _ -> i != index },
                lapakInputs = if (namaLokasi.isNullOrBlank()) current.lapakInputs
                else current.lapakInputs.map {
                    if (it.lokasi == namaLokasi) it.copy(lokasi = "") else it
                }
            )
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
        updateForm { f ->
            val harga = if (f.pakaiKalkulatorOtomatis) f.hargaDefault.toString() else ""
            f.copy(lapakInputs = f.lapakInputs + DraftLapakInput(jumlah = 1, hargaPerLapak = harga))
        }
    }
    /** Ubah jumlah pada baris lapak tertentu. */
    fun setLapakJumlah(index: Int, value: Int) {
        updateForm { f ->
            f.copy(lapakInputs = f.lapakInputs.mapIndexed { i, item ->
                if (i == index) item.copy(jumlah = value.coerceIn(0, 9999)) else item
            })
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
        if (current.daftarNomorManual.isEmpty()) errors["jumlahLapak"] = "Isi minimal satu nomor lapak"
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

        // Simpan langsung nomor yang diisi manual; harga per entri = jumlah × harga satuan
        val manualInputs = current.lapakInputs
            .map { it.copy(nomorLapak = it.nomorLapak.trim().uppercase()) }
            .filter { it.nomorLapak.isNotBlank() && it.jumlah > 0 }
            .distinctBy { it.nomorLapak }
            .map { row ->
                val satuan = if (current.pakaiKalkulatorOtomatis)
                    current.hargaDefault
                else
                    row.hargaPerLapak.toLongOrNull() ?: current.hargaDefault
                val qty = row.jumlah.coerceAtLeast(1)
                row.copy(
                    jumlah = qty,
                    satuanUkuran = row.satuanUkuran.ifBlank { "m" },
                    hargaPerLapak = (satuan * qty).toString(),
                    statusLapak = "dipesan"
                )
            }
        viewModelScope.launch {
            val res = repository.saveClientWithLapak(
                editingClientId = editingClientId,
                nama = current.nama,
                kontak = current.kontak,
                jenisUsaha = current.jenisUsaha,
                catatan = current.catatan,
                customFields = current.customFields,
                lapakInputs = manualInputs,
                lokasiInputs = current.lokasiInputs,
                hargaDefault = current.hargaDefault,
                pakaiKalkulatorOtomatis = current.pakaiKalkulatorOtomatis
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

    val totalHargaReadOnly = if (form.pakaiKalkulatorOtomatis) {
        form.totalOtomatis
    } else {
        form.totalManual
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

            // Kalkulator Otomatis
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Kalkulator Otomatis", fontWeight = FontWeight.Bold)
                            Text(
                                "Harga = ${Formatters.formatRupiah(form.hargaDefault)} × ${form.totalLapak} lapak",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = form.pakaiKalkulatorOtomatis,
                            onCheckedChange = { viewModel.setAutoCalculator(it) }
                        )
                    }
                    if (form.pakaiKalkulatorOtomatis) {
                        OutlinedButton(
                            onClick = { viewModel.applyAutoCalculator() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Terapkan Ulang Harga Default") }
                    }
                }
            }

            // Nomor Lapak: diisi manual (pelanggan memilih lokasi acak di lapangan)
            Text("Nomor Lapak", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Tulis nomor lapak yang dipilih, misal A1, B3, C7. Bisa lebih dari satu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            form.lapakInputs.forEachIndexed { index, lapak ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = lapak.nomorLapak,
                                onValueChange = { v -> viewModel.updateLapakAt(index) { it.copy(nomorLapak = v.uppercase()) } },
                                label = { Text("Nomor lapak ${index + 1}") },
                                placeholder = { Text("misal A1") },
                                modifier = Modifier.weight(1.4f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = if (lapak.jumlah == 0) "" else lapak.jumlah.toString(),
                                onValueChange = { v -> viewModel.setLapakJumlah(index, v.filter { c -> c.isDigit() }.toIntOrNull() ?: 0) },
                                label = { Text("Jumlah") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.8f),
                                singleLine = true
                            )
                            if (form.lapakInputs.size > 1) {
                                IconButton(onClick = { viewModel.removeLapakBlock(index) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Hapus lapak")
                                }
                            }
                        }
                        Text(
                            "${lapak.jumlah.coerceAtLeast(0)} × ${Formatters.formatRupiah(form.hargaDefault)} = ${Formatters.formatRupiah(lapak.jumlah.coerceAtLeast(0).toLong() * form.hargaDefault)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = { viewModel.addLapakBlock() },
                modifier = Modifier.fillMaxWidth()
            ) { Icon(Icons.Outlined.Add, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Tambah Lapak") }
            Text(
                "Nomor lapak: ${form.daftarNomorManual.joinToString(", ").ifBlank { "-" }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Total lapak dipesan: ${form.totalLapak}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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
                    Text("Total yang harus dibayar (${form.totalLapak} Lapak)", fontWeight = FontWeight.SemiBold)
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
