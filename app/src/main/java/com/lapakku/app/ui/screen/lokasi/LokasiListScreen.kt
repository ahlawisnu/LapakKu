package com.lapakku.app.ui.screen.lokasi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.KEY_LOKASI
import com.lapakku.app.domain.model.LokasiLapak
import com.lapakku.app.domain.model.decodeLokasiList
import com.lapakku.app.ui.component.EmptyStateView
import com.lapakku.app.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class LokasiRow(
    val lokasi: LokasiLapak,
    val clientId: Long,
    val clientNama: String,
    val jenisUsaha: String
)

@HiltViewModel
class LokasiListViewModel @Inject constructor(
    repository: LapakRepository
) : ViewModel() {
    val rows: StateFlow<List<LokasiRow>> = repository.observeAllClientSummaries()
        .map { clients: List<ClientSummary> ->
            clients.flatMap { c ->
                decodeLokasiList(c.customFields[KEY_LOKASI]).map { loc ->
                    LokasiRow(
                        lokasi = loc,
                        clientId = c.client.id,
                        clientNama = c.client.nama,
                        jenisUsaha = c.client.jenisUsaha
                    )
                }
            }.sortedBy { it.lokasi.nama }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LokasiListScreen(
    onOpenClientDetail: (Long) -> Unit,
    viewModel: LokasiListViewModel = hiltViewModel()
) {
    val allRows by viewModel.rows.collectAsState()
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val rows = if (q.isEmpty()) allRows else allRows.filter {
        it.lokasi.nama.contains(q, ignoreCase = true) ||
            it.clientNama.contains(q, ignoreCase = true) ||
            it.jenisUsaha.contains(q, ignoreCase = true)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Lokasi Lapak", fontWeight = FontWeight.Bold) }) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Cari lokasi atau pelanggan...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            if (rows.isEmpty()) {
                EmptyStateView(
                    title = if (q.isEmpty()) "Belum ada lokasi lapak" else "Tidak ada hasil",
                    description = if (q.isEmpty())
                        "Tambahkan lokasi melalui form pelanggan."
                    else "Coba kata kunci lain.",
                    modifier = Modifier.fillMaxWidth()
                )
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(rows, key = { "${it.clientId}_${it.lokasi.nama}" }) { row ->
                    LokasiItem(row = row, onClick = { onOpenClientDetail(row.clientId) })
                }
            }
        }
    }
}

@Composable
private fun LokasiItem(row: LokasiRow, onClick: () -> Unit) {
    val loc = row.lokasi
    val kap = loc.kapasitas.coerceAtLeast(0)
    val terisi = loc.jumlahDipesan.coerceAtLeast(0)
    val progress = if (kap > 0) (terisi.toFloat() / kap.toFloat()).coerceIn(0f, 1f) else 0f
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        onClick = onClick
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
                loc.nama.ifBlank { "Lokasi tanpa nama" },
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${row.clientNama} • ${row.jenisUsaha}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Kapasitas: $kap", style = MaterialTheme.typography.bodySmall)
                Text("Dipesan: $terisi", style = MaterialTheme.typography.bodySmall)
                Text("Sisa: ${loc.sisaKapasitas}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            if (loc.hargaPerLapak > 0L) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Harga/lapak: ${Formatters.formatRupiah(loc.hargaPerLapak)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
