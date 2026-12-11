package com.chartis.core.domain

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chartis.core.pdf.PdfPageSize
import com.chartis.core.vision.FilterMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "chartis_app_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val defaultOcrLanguage: String = "en-Latn",
    val defaultNamingTemplate: String = "{document_type}_{date}_{merchant_or_title}",
    val defaultDatePattern: String = "yyyy-MM-dd",
    val defaultPdfPageSize: PdfPageSize = PdfPageSize.A4,
    val defaultExportQuality: Int = 85,
    val defaultFilterMode: FilterMode = FilterMode.AUTO_COLOR,
    val createSearchablePdfByDefault: Boolean = true,
    val autoOcrOnImport: Boolean = true,
    val ocrIndexPaused: Boolean = false,
    val trashRetentionDays: Int = 30,
    val remindersEnabled: Boolean = true,
    val hiddenHomeSections: Set<String> = emptySet(),
    val pinnedToolIds: Set<String> = setOf("merge_pdf", "compress_pdf", "split_pdf", "img_to_pdf", "sign_pdf", "ocr_extract"),
    val onboardingCompleted: Boolean = false,
    val captureSoundEnabled: Boolean = true,
    val captureHapticsEnabled: Boolean = true,
)

class SettingsRepository(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { p ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[KEY_THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            useDynamicColor = p[KEY_DYNAMIC_COLOR] ?: false,
            defaultOcrLanguage = p[KEY_OCR_LANG] ?: "en-Latn",
            defaultNamingTemplate = p[KEY_NAMING_TEMPLATE] ?: "{document_type}_{date}_{merchant_or_title}",
            defaultDatePattern = p[KEY_DATE_PATTERN] ?: "yyyy-MM-dd",
            defaultPdfPageSize = runCatching { PdfPageSize.valueOf(p[KEY_PAGE_SIZE] ?: "A4") }.getOrDefault(PdfPageSize.A4),
            defaultExportQuality = p[KEY_EXPORT_QUALITY] ?: 85,
            defaultFilterMode = runCatching { FilterMode.valueOf(p[KEY_FILTER_MODE] ?: "AUTO_COLOR") }.getOrDefault(FilterMode.AUTO_COLOR),
            createSearchablePdfByDefault = p[KEY_SEARCHABLE_PDF] ?: true,
            autoOcrOnImport = p[KEY_AUTO_OCR] ?: true,
            ocrIndexPaused = p[KEY_OCR_PAUSED] ?: false,
            trashRetentionDays = p[KEY_TRASH_DAYS] ?: 30,
            remindersEnabled = p[KEY_REMINDERS] ?: true,
            hiddenHomeSections = p[KEY_HIDDEN_SECTIONS] ?: emptySet(),
            pinnedToolIds = p[KEY_PINNED_TOOLS] ?: setOf("merge_pdf", "compress_pdf", "split_pdf", "img_to_pdf", "sign_pdf", "ocr_extract"),
            onboardingCompleted = p[KEY_ONBOARDED] ?: false,
            captureSoundEnabled = p[KEY_CAPTURE_SOUND] ?: true,
            captureHapticsEnabled = p[KEY_CAPTURE_HAPTICS] ?: true,
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun updateDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun updateOcrLanguage(code: String) {
        context.settingsDataStore.edit { it[KEY_OCR_LANG] = code }
    }

    suspend fun updateNamingTemplate(template: String, datePattern: String) {
        context.settingsDataStore.edit {
            it[KEY_NAMING_TEMPLATE] = template
            it[KEY_DATE_PATTERN] = datePattern
        }
    }

    suspend fun updateExportDefaults(pageSize: PdfPageSize, quality: Int, filterMode: FilterMode, searchablePdf: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_PAGE_SIZE] = pageSize.name
            it[KEY_EXPORT_QUALITY] = quality.coerceIn(30, 100)
            it[KEY_FILTER_MODE] = filterMode.name
            it[KEY_SEARCHABLE_PDF] = searchablePdf
        }
    }

    suspend fun updateAutoOcr(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_OCR] = enabled }
    }

    suspend fun updateOcrPaused(paused: Boolean) {
        context.settingsDataStore.edit { it[KEY_OCR_PAUSED] = paused }
    }

    suspend fun updateTrashRetentionDays(days: Int) {
        context.settingsDataStore.edit { it[KEY_TRASH_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun updateRemindersEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_REMINDERS] = enabled }
    }

    suspend fun toggleHomeSection(sectionKey: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_HIDDEN_SECTIONS] ?: emptySet()
            prefs[KEY_HIDDEN_SECTIONS] = if (sectionKey in current) current - sectionKey else current + sectionKey
        }
    }

    suspend fun updatePinnedTools(toolIds: Set<String>) {
        context.settingsDataStore.edit { it[KEY_PINNED_TOOLS] = toolIds }
    }

    suspend fun updateCaptureFeedback(sound: Boolean, haptics: Boolean) {
        context.settingsDataStore.edit {
            it[KEY_CAPTURE_SOUND] = sound
            it[KEY_CAPTURE_HAPTICS] = haptics
        }
    }

    suspend fun markOnboarded() {
        context.settingsDataStore.edit { it[KEY_ONBOARDED] = true }
    }

    suspend fun clearAllPreferences() {
        context.settingsDataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_OCR_LANG = stringPreferencesKey("ocr_lang")
        private val KEY_NAMING_TEMPLATE = stringPreferencesKey("naming_template")
        private val KEY_DATE_PATTERN = stringPreferencesKey("date_pattern")
        private val KEY_PAGE_SIZE = stringPreferencesKey("page_size")
        private val KEY_EXPORT_QUALITY = intPreferencesKey("export_quality")
        private val KEY_FILTER_MODE = stringPreferencesKey("filter_mode")
        private val KEY_SEARCHABLE_PDF = booleanPreferencesKey("searchable_pdf")
        private val KEY_AUTO_OCR = booleanPreferencesKey("auto_ocr")
        private val KEY_OCR_PAUSED = booleanPreferencesKey("ocr_paused")
        private val KEY_TRASH_DAYS = intPreferencesKey("trash_days")
        private val KEY_REMINDERS = booleanPreferencesKey("reminders_enabled")
        private val KEY_HIDDEN_SECTIONS = stringSetPreferencesKey("hidden_home_sections")
        private val KEY_PINNED_TOOLS = stringSetPreferencesKey("pinned_tool_ids")
        private val KEY_ONBOARDED = booleanPreferencesKey("onboarded")
        private val KEY_CAPTURE_SOUND = booleanPreferencesKey("capture_sound")
        private val KEY_CAPTURE_HAPTICS = booleanPreferencesKey("capture_haptics")
    }
}
