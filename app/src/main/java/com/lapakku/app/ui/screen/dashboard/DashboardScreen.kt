package com.lapakku.app.ui.screen.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lapakku.app.data.repo.LapakRepository
import com.lapakku.app.domain.model.KEY_LOKASI
import com.lapakku.app.domain.model.ClientSummary
import com.lapakku.app.domain.model.decodeLokasiList
import com.lapakku.app.ui.component.StatusPencairanBadge
import com.lapakku.app.util.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DashboardUiState(
    val jumlahPelanggan: Int = 0,
    val jumlahLapakTerpesan: Int = 0,
    val totalNilai: Long = 0L,
    val sudahDicairkan: Long = 0L,
    val sisaBelumDicairkan: Long = 0L,
    val totalLokasi: Int = 0,
    val kapasitasLokasi: Int = 0,
    val lapakPerJenisUsaha: List<Pair<String, Int>> = emptyList(),
    val terbaruClients: List<ClientSummary> = emptyList()
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    repository: LapakRepository
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = repository.observeAllClientSummaries()
        .map { clients: List<ClientSummary> ->
            val allLapak = clients.flatMap { it.lapakList }
            val activeOrBooked = allLapak.count { it.statusLapak == "dipesan" || it.statusLapak == "aktif" }
            val totalNilai = clients.sumOf { it.totalHarga }
            val sudahCair = clients.sumOf { it.sudahDicairkan }
            val sisa = (totalNilai - sudahCair).coerceAtLeast(0L)

            val semuaLokasi = clients.flatMap { decodeLokasiList(it.customFields[KEY_LOKASI]) }

            val byJenis = clients
                .groupBy { it.client.jenisUsaha }
                .mapValues { entry -> entry.value.sumOf { it.jumlahLapak } }
                .toList()
                .sortedByDescending { it.second }

            DashboardUiState(
                jumlahPelanggan = clients.size,
                jumlahLapakTerpesan = activeOrBooked,
                totalNilai = totalNilai,
                sudahDicairkan = sudahCair,
                sisaBelumDicairkan = sisa,
                totalLokasi = semuaLokasi.size,
                kapasitasLokasi = semuaLokasi.sumOf { it.kapasitas },
                lapakPerJenisUsaha = byJenis,
                terbaruClients = clients.take(5)
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenClientDetail: (Long) -> Unit,
    onAddClient: () -> Unit,
    onOpenCustomFields: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReceipt: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("LapakKu", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenCustomFields) {
                        Icon(Icons.Outlined.Tune, contentDescription = "Kelola Custom Field")
                    }
                    IconButton(onClick = onOpenBackup) {
                        Icon(Icons.Outlined.ImportExport, contentDescription = "Import & Export")
                    }
                    IconButton(onClick = onOpenReceipt) {
                        Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = "Buat Kwitansi")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddClient,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("Pelanggan Baru") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "Total Pelanggan",
                        value = "${state.jumlahPelanggan}",
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Lapak Terpakai",
                        value = "${state.jumlahLapakTerpesan}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Lokasi & Kapasitas", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${state.totalLokasi} lokasi • ${state.kapasitasLokasi} lapak",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Kapasitas kini diatur per lokasi pada form pelanggan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ringkasan Nilai & Pencairan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total Nilai Sewa", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatRupiah(state.totalNilai), fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Sudah Dicairkan", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                Formatters.formatRupiah(state.sudahDicairkan),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Sisa Belum Dicairkan", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                Formatters.formatRupiah(state.sisaBelumDicairkan),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Distribusi Lapak per Jenis Usaha", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        if (state.lapakPerJenisUsaha.isEmpty()) {
                            Text("Belum ada data lapak.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            val maxCount = (state.lapakPerJenisUsaha.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                            state.lapakPerJenisUsaha.forEach { (jenis, count) ->
                                Column(Modifier.padding(vertical = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(jenis, style = MaterialTheme.typography.bodyMedium)
                                        Text("$count lapak", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                    ) {
                                        drawRect(color = trackColor, size = size)
                                        val barWidth = size.width * (count.toFloat() / maxCount)
                                        drawRect(
                                            color = primaryColor,
                                            topLeft = Offset.Zero,
                                            size = Size(barWidth, size.height)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "5 Pelanggan Terbaru",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(state.terbaruClients, key = { it.client.id }) { summary ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenClientDetail(summary.client.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(summary.client.nama, fontWeight = FontWeight.Bold)
                            Text(
                                "${summary.client.jenisUsaha} • ${summary.jumlahLapak} lapak • ${Formatters.formatRupiah(summary.totalHarga)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPencairanBadge(summary.statusPencairan)
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun KpiCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}
