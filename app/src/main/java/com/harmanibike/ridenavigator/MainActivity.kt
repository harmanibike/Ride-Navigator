package com.harmanibike.ridenavigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.harmanibike.ridenavigator.data.RideSettings
import com.harmanibike.ridenavigator.data.SettingsRepository
import com.harmanibike.ridenavigator.domain.BikeType
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { RideNavigatorScreen() } }
    }
}

@Composable
private fun RideNavigatorScreen() {
    val context = LocalContext.current
    val repository = remember(context) { SettingsRepository(context) }
    val settings by repository.settings.collectAsState(initial = RideSettings())
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Beranda", "Peta", "Rute", "Riwayat", "Setelan")

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {},
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background
        ) {
            when (selectedTab) {
                0 -> HomeScreen(settings, onOpenMap = { selectedTab = 1 })
                1 -> MapIntroScreen(settings.mapMode)
                2 -> SimpleScreen("Rencanakan rute", "Pilih titik awal dan tujuan. Mesin routing sepeda akan ditambahkan pada tahap berikutnya.")
                3 -> SimpleScreen("Riwayat perjalanan", "Perjalanan yang direkam akan tersimpan secara lokal di perangkat.")
                else -> SettingsScreen(
                    settings = settings,
                    onBikeSelected = { scope.launch { repository.saveBikeType(it.name) } },
                    onMapModeSelected = { scope.launch { repository.saveMapMode(it) } },
                    onVoiceChanged = { scope.launch { repository.saveVoiceEnabled(it) } }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(settings: RideSettings, onOpenMap: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Ride Navigator", style = MaterialTheme.typography.headlineMedium)
        Text("Temukan rute, jelajahi jalan, dan catat perjalanan sepeda Anda.")
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Siap untuk bersepeda?", style = MaterialTheme.typography.titleLarge)
                Text("Profil aktif: ${BikeType.valueOfOrDefault(settings.bikeType).displayName}")
                Button(onClick = onOpenMap) { Text("Buka peta") }
            }
        }
        Text("Fitur utama", style = MaterialTheme.typography.titleMedium)
        FeatureCard("Navigasi sepeda", "Peta dan panduan suara untuk perjalanan.")
        FeatureCard("Rekam perjalanan", "Simpan jarak, durasi, dan elevasi.")
        FeatureCard("Jelajah offline", "Gunakan peta wilayah yang sudah diunduh.")
        Text("Mode peta: ${settings.mapMode}", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun FeatureCard(title: String, description: String) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: RideSettings,
    onBikeSelected: (BikeType) -> Unit,
    onMapModeSelected: (String) -> Unit,
    onVoiceChanged: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Pengaturan", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text("Jenis sepeda", style = MaterialTheme.typography.titleMedium)
            Text("Pilih profil untuk menyesuaikan rekomendasi rute.")
        }
        items(BikeType.entries) { bike ->
            Card {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(bike.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(bike.description, style = MaterialTheme.typography.bodySmall)
                    }
                    FilterChip(
                        selected = settings.bikeType == bike.name,
                        onClick = { onBikeSelected(bike) },
                        label = { Text(if (settings.bikeType == bike.name) "Aktif" else "Pilih") }
                    )
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("Mode peta", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("AUTO", "ONLINE", "OFFLINE").forEach { mode ->
                    FilterChip(
                        selected = settings.mapMode == mode,
                        onClick = { onMapModeSelected(mode) },
                        label = { Text(mode) }
                    )
                }
            }
            Text("Otomatis memilih online saat tersedia; mode offline membutuhkan data peta wilayah yang sudah diunduh.")
            Spacer(Modifier.height(8.dp))
            FilterChip(
                selected = settings.voiceEnabled,
                onClick = { onVoiceChanged(!settings.voiceEnabled) },
                label = { Text(if (settings.voiceEnabled) "Panduan suara aktif" else "Panduan suara nonaktif") }
            )
        }
    }
}

@Composable
private fun MapIntroScreen(mapMode: String) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Peta", style = MaterialTheme.typography.headlineMedium)
        Text("Mode pilihan: $mapMode")
        Card {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Integrasi peta sedang disiapkan", style = MaterialTheme.typography.titleMedium)
                Text("Tahap berikutnya menghubungkan MapLibre, izin lokasi GPS, penanda posisi, dan pengelola unduhan peta offline.")
            }
        }
        Text("Catatan: mode offline baru berfungsi setelah paket peta dan data routing untuk wilayah pilihan tersedia di perangkat.")
    }
}

@Composable
private fun SimpleScreen(title: String, message: String) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(message)
    }
}

private fun BikeType.CompanionPlaceholder() = Unit

private fun BikeType.valueOfOrDefault(value: String): BikeType =
    entries.firstOrNull { it.name == value } ?: BikeType.MTB
