package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.PageSizeOption
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ftk_pdf_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_PAGE_SIZE = stringPreferencesKey("default_page_size")
        val COMPRESS_BY_DEFAULT = booleanPreferencesKey("compress_by_default")
        val OCR_AUTO_DETECT = booleanPreferencesKey("ocr_auto_detect")
        val OCR_EDITABLE_PDF = booleanPreferencesKey("ocr_editable_pdf")
        val OCR_MULTI_LANG = booleanPreferencesKey("ocr_multi_lang")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val theme = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name)
            }.getOrDefault(ThemeMode.LIGHT)

            val pageSize = runCatching {
                PageSizeOption.valueOf(prefs[Keys.DEFAULT_PAGE_SIZE] ?: PageSizeOption.A4.name)
            }.getOrDefault(PageSizeOption.A4)

            AppSettings(
                themeMode = theme,
                defaultPageSize = pageSize,
                compressByDefault = prefs[Keys.COMPRESS_BY_DEFAULT] ?: false,
                ocrAutoDetect = prefs[Keys.OCR_AUTO_DETECT] ?: true,
                ocrExtractEditablePdf = prefs[Keys.OCR_EDITABLE_PDF] ?: true,
                ocrMultiLanguage = prefs[Keys.OCR_MULTI_LANG] ?: true,
                voiceLanguageCode = prefs[Keys.VOICE_LANGUAGE] ?: "en-US"
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultPageSize(size: PageSizeOption) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_PAGE_SIZE] = size.name }
    }

    suspend fun setCompressByDefault(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.COMPRESS_BY_DEFAULT] = enabled }
    }

    suspend fun setOcrAutoDetect(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OCR_AUTO_DETECT] = enabled }
    }

    suspend fun setOcrExtractEditablePdf(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OCR_EDITABLE_PDF] = enabled }
    }

    suspend fun setOcrMultiLanguage(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OCR_MULTI_LANG] = enabled }
    }

    suspend fun setVoiceLanguage(code: String) {
        context.settingsDataStore.edit { it[Keys.VOICE_LANGUAGE] = code }
    }
}
