package com.lapakku.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lapakku.app.domain.model.AppSettings
import com.lapakku.app.domain.model.LapakFilterState
import com.lapakku.app.domain.model.PrinterConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lapakku_prefs")

class SettingsDataStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        val KEY_HARGA_DEFAULT = longPreferencesKey("harga_default")
        val KEY_TEMA = stringPreferencesKey("tema_aplikasi") // "system" | "light" | "dark"
        val KEY_DRAFT_FORM = stringPreferencesKey("draft_client_form")
        val KEY_LAPAK_FILTER = stringPreferencesKey("saved_lapak_filter")
        val KEY_PRINTER_CONFIG = stringPreferencesKey("printer_config")
        val KEY_RECEIPT_FOLDER_URI = stringPreferencesKey("receipt_folder_uri")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            hargaDefault = prefs[KEY_HARGA_DEFAULT] ?: 500_000L,
            tema = prefs[KEY_TEMA] ?: "system"
        )
    }

    suspend fun updateHargaDefault(value: Long) {
        context.dataStore.edit { it[KEY_HARGA_DEFAULT] = value.coerceAtLeast(0L) }
    }

    suspend fun updateTema(tema: String) {
        context.dataStore.edit { it[KEY_TEMA] = tema }
    }

    val receiptFolderUriFlow: Flow<String?> = context.dataStore.data.map { it[KEY_RECEIPT_FOLDER_URI] }

    suspend fun saveReceiptFolderUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(KEY_RECEIPT_FOLDER_URI)
            else prefs[KEY_RECEIPT_FOLDER_URI] = uri
        }
    }

    val draftFormFlow: Flow<String?> = context.dataStore.data.map { it[KEY_DRAFT_FORM] }

    suspend fun saveDraftForm(draftJson: String) {
        context.dataStore.edit { it[KEY_DRAFT_FORM] = draftJson }
    }

    suspend fun clearDraftForm() {
        context.dataStore.edit { it.remove(KEY_DRAFT_FORM) }
    }

    val savedLapakFilterFlow: Flow<LapakFilterState> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_LAPAK_FILTER]
        if (raw.isNullOrBlank()) LapakFilterState()
        else try {
            json.decodeFromString<LapakFilterState>(raw)
        } catch (e: Exception) {
            LapakFilterState()
        }
    }

    suspend fun saveLapakFilter(state: LapakFilterState) {
        context.dataStore.edit { it[KEY_LAPAK_FILTER] = json.encodeToString(state) }
    }

    val printerConfigFlow: Flow<PrinterConfig> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_PRINTER_CONFIG]
        if (raw.isNullOrBlank()) PrinterConfig()
        else try {
            json.decodeFromString<PrinterConfig>(raw)
        } catch (e: Exception) {
            PrinterConfig()
        }
    }

    suspend fun savePrinterConfig(config: PrinterConfig) {
        context.dataStore.edit { it[KEY_PRINTER_CONFIG] = json.encodeToString(config) }
    }
}
