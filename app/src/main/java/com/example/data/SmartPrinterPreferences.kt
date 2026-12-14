package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PrintColorMode
import com.example.model.PrintConfig
import com.example.model.PrintSidesMode
import com.example.model.RecentKiosk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.smartPrinterDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smartprinter_prefs"
)

class SmartPrinterPreferences(private val context: Context) {

    private object Keys {
        val LAST_KIOSK_HISTORY = stringPreferencesKey("last_kiosk_history")
        val DEFAULT_COLOR_MODE = stringPreferencesKey("default_color_mode")
        val DEFAULT_SIDES_MODE = stringPreferencesKey("default_sides_mode")
    }

    val recentKiosksFlow: Flow<List<RecentKiosk>> = context.smartPrinterDataStore.data.map { prefs ->
        val raw = prefs[Keys.LAST_KIOSK_HISTORY].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            raw.split(";;").mapNotNull { entry ->
                val parts = entry.split("|", limit = 2)
                if (parts.size == 2 && parts[1].isNotBlank()) {
                    RecentKiosk(label = parts[0], url = parts[1])
                } else {
                    null
                }
            }
        }
    }

    val defaultPrintConfigFlow: Flow<PrintConfig> = context.smartPrinterDataStore.data.map { prefs ->
        val color = runCatching {
            PrintColorMode.valueOf(prefs[Keys.DEFAULT_COLOR_MODE] ?: PrintColorMode.BLACK_WHITE.name)
        }.getOrDefault(PrintColorMode.BLACK_WHITE)
        val sides = runCatching {
            PrintSidesMode.valueOf(prefs[Keys.DEFAULT_SIDES_MODE] ?: PrintSidesMode.SINGLE_SIDED.name)
        }.getOrDefault(PrintSidesMode.SINGLE_SIDED)
        PrintConfig(colorMode = color, sidesMode = sides)
    }

    suspend fun saveRecentKiosk(kiosk: RecentKiosk) {
        context.smartPrinterDataStore.edit { prefs ->
            val current = prefs[Keys.LAST_KIOSK_HISTORY].orEmpty()
                .split(";;")
                .mapNotNull { entry ->
                    val parts = entry.split("|", limit = 2)
                    if (parts.size == 2 && parts[1].isNotBlank()) {
                        RecentKiosk(parts[0], parts[1])
                    } else null
                }
                .filterNot { it.url == kiosk.url }

            val updated = (listOf(kiosk) + current).take(5)
            prefs[Keys.LAST_KIOSK_HISTORY] = updated.joinToString(";;") {
                "${it.label.replace("|", "").replace(";;", "")}|${it.url}"
            }
        }
    }

    suspend fun saveDefaultPrintConfig(config: PrintConfig) {
        context.smartPrinterDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_COLOR_MODE] = config.colorMode.name
            prefs[Keys.DEFAULT_SIDES_MODE] = config.sidesMode.name
        }
    }
}
