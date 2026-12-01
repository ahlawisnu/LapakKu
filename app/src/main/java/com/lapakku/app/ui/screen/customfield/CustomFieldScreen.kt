package com.lapakku.app.ui.screen.customfield

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.local.CustomFieldDefEntity
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.SaveResult
import com.lapakku.app.ui.component.EmptyStateView
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CustomFieldViewModel @Inject constructor(
    private val repository: LapakRepository
) : ViewModel() {

    val fields: StateFlow<List<CustomFieldDefEntity>> = repository.observeCustomFields()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveField(field: CustomFieldDefEntity, onResult: (SaveResult) -> Unit) {
        viewModelScope.launch {
            onResult(repository.saveCustomField(field))
        }
    }

    fun deleteField(field: CustomFieldDefEntity) {
        viewModelScope.launch { repository.deleteCustomField(field) }
    }

    fun moveUp(index: Int) {
        val list = fields.value
        if (index <= 0) return
        viewModelScope.launch { repository.swapCustomFieldOrder(list[index], list[index - 1]) }
    }

    fun moveDown(index: Int) {
        val list = fields.value
        if (index >= list.lastIndex) return
        viewModelScope.launch { repository.swapCustomFieldOrder(list[index], list[index + 1]) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomFieldScreen(
    onBack: () -> Unit,
    viewModel: CustomFieldViewModel = hiltViewModel()
) {
    val fields by viewModel.fields.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var editingField by remember { mutableStateOf<CustomFieldDefEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = { Text("Custom Field Dinamis", fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah Custom Field")
            }
        }
    ) { padding ->
        if (fields.isEmpty()) {
            EmptyStateView(
                title = "Belum Ada Custom Field",
                description = "Buat kolom tambahan seperti Nomor KTP, Status Kontrak, atau Daya Listrik.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(fields, key = { _, item -> item.id }) { index, item ->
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
                                Text(item.label, fontWeight = FontWeight.Bold)
                                Text(
                                    "Tipe: ${item.tipe} • ${if (item.wajib) "Wajib" else "Opsional"} • ${if (item.tampilDiTabel) "Tampil Filter" else "Form Saja"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.moveUp(index) }, enabled = index > 0) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Naik")
                            }
                            IconButton(onClick = { viewModel.moveDown(index) }, enabled = index < fields.lastIndex) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Turun")
                            }
                            IconButton(onClick = { editingField = item }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { viewModel.deleteField(item) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Hapus")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingField != null) {
        CustomFieldDialog(
            initial = editingField,
            nextOrder = fields.size,
            onDismiss = {
                showAddDialog = false
                editingField = null
            },
            onSave = { entity ->
                viewModel.saveField(entity) { res ->
                    scope.launch {
                        when (res) {
                            is SaveResult.Success -> {
                                showAddDialog = false
                                editingField = null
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomFieldDialog(
    initial: CustomFieldDefEntity?,
    nextOrder: Int,
    onDismiss: () -> Unit,
    onSave: (CustomFieldDefEntity) -> Unit
) {
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var tipe by remember { mutableStateOf(initial?.tipe ?: "TEXT") }
    var options by remember { mutableStateOf(initial?.options ?: "") }
    var wajib by remember { mutableStateOf(initial?.wajib ?: false) }
    var tampilDiTabel by remember { mutableStateOf(initial?.tampilDiTabel ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Custom Field" else "Edit Custom Field") },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nama Field *") },
                    singleLine = true
                )
                Text("Tipe Input", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TEXT", "NUMBER", "CURRENCY", "DATE", "SELECT", "BOOLEAN").forEach { t ->
                        FilterChip(
                            selected = tipe == t,
                            onClick = { tipe = t },
                            label = { Text(t) }
                        )
                    }
                }
                if (tipe == "SELECT") {
                    OutlinedTextField(
                        value = options,
                        onValueChange = { options = it },
                        label = { Text("Opsi Pilihan (pisahkan koma)") },
                        placeholder = { Text("Opsi 1, Opsi 2, Opsi 3") }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = wajib, onCheckedChange = { wajib = it })
                    Text("Wajib diisi di form")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = tampilDiTabel, onCheckedChange = { tampilDiTabel = it })
                    Text("Tampilkan di filter Daftar Lapak")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    CustomFieldDefEntity(
                        id = initial?.id ?: 0L,
                        label = label,
                        key = initial?.key ?: "",
                        tipe = tipe,
                        options = options,
                        wajib = wajib,
                        urutan = initial?.urutan ?: nextOrder,
                        tampilDiTabel = tampilDiTabel
                    )
                )
            }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
