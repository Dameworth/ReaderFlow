package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MarginMode
import com.example.model.ReaderFontFamily
import com.example.model.ReaderSettings
import com.example.model.ReadingThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class SelectedLibraryFolder(
    val uriString: String,
    val displayName: String,
    val addedEpochMs: Long = System.currentTimeMillis()
)

private val Context.folioPrefs: DataStore<Preferences> by preferencesDataStore(name = "folio_reader_prefs")

class ReaderPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val MARGIN_MODE = stringPreferencesKey("margin_mode")
        val AUTO_COVER_DISPLAY = booleanPreferencesKey("auto_cover_display")
        val COMIC_RTL = booleanPreferencesKey("comic_rtl")
        val COMIC_SPREAD = booleanPreferencesKey("comic_spread")
        val PDF_NIGHT_INVERT = booleanPreferencesKey("pdf_night_invert")
        val PAGINATED_TEXT = booleanPreferencesKey("paginated_text")
        val GUEST_MODE = booleanPreferencesKey("guest_mode_enabled")
        val LIBRARY_FOLDERS_JSON = stringPreferencesKey("library_folders_json")
        val HAS_SEEN_LIBRARY_TUTORIAL = booleanPreferencesKey("has_seen_library_tutorial")
    }

    val guestModeFlow: Flow<Boolean> = context.applicationContext.folioPrefs.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.applicationContext.folioPrefs.edit { prefs ->
            prefs[Keys.GUEST_MODE] = enabled
        }
    }

    val hasSeenLibraryTutorialFlow: Flow<Boolean> =
        context.applicationContext.folioPrefs.data.map { prefs ->
            prefs[Keys.HAS_SEEN_LIBRARY_TUTORIAL] ?: false
        }

    suspend fun setHasSeenLibraryTutorial(seen: Boolean) {
        context.applicationContext.folioPrefs.edit { prefs ->
            prefs[Keys.HAS_SEEN_LIBRARY_TUTORIAL] = seen
        }
    }

    val libraryFoldersFlow: Flow<List<SelectedLibraryFolder>> =
        context.applicationContext.folioPrefs.data.map { prefs ->
            decodeFolders(prefs[Keys.LIBRARY_FOLDERS_JSON])
        }

    suspend fun addLibraryFolder(folder: SelectedLibraryFolder): Boolean {
        var added = false
        context.applicationContext.folioPrefs.edit { prefs ->
            val current = decodeFolders(prefs[Keys.LIBRARY_FOLDERS_JSON])
            if (current.none { it.uriString == folder.uriString }) {
                prefs[Keys.LIBRARY_FOLDERS_JSON] = encodeFolders(current + folder)
                added = true
            }
        }
        return added
    }

    suspend fun removeLibraryFolder(uriString: String) {
        context.applicationContext.folioPrefs.edit { prefs ->
            val current = decodeFolders(prefs[Keys.LIBRARY_FOLDERS_JSON])
            val updated = current.filterNot { it.uriString == uriString }
            prefs[Keys.LIBRARY_FOLDERS_JSON] = encodeFolders(updated)
        }
    }

    val settingsFlow: Flow<ReaderSettings> = context.applicationContext.folioPrefs.data.map { prefs ->
        ReaderSettings(
            themeMode = ReadingThemeMode.fromNameSafe(prefs[Keys.THEME_MODE] ?: ReadingThemeMode.NIGHT.name),
            fontFamily = ReaderFontFamily.fromNameSafe(prefs[Keys.FONT_FAMILY] ?: ReaderFontFamily.LITERATA.name),
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 18).coerceIn(13, 30),
            lineHeightScale = (prefs[Keys.LINE_HEIGHT] ?: 1.6f).coerceIn(1.2f, 2.2f),
            marginMode = MarginMode.fromNameSafe(prefs[Keys.MARGIN_MODE] ?: MarginMode.BALANCED.name),
            autoCoverDisplay = prefs[Keys.AUTO_COVER_DISPLAY] ?: true,
            comicRtl = prefs[Keys.COMIC_RTL] ?: false,
            comicTwoPageSpread = prefs[Keys.COMIC_SPREAD] ?: true,
            pdfNightInvert = prefs[Keys.PDF_NIGHT_INVERT] ?: false,
            paginatedTextMode = prefs[Keys.PAGINATED_TEXT] ?: true
        )
    }

    suspend fun saveSettings(settings: ReaderSettings) {
        context.applicationContext.folioPrefs.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.FONT_FAMILY] = settings.fontFamily.name
            prefs[Keys.FONT_SIZE_SP] = settings.fontSizeSp.coerceIn(13, 30)
            prefs[Keys.LINE_HEIGHT] = settings.lineHeightScale.coerceIn(1.2f, 2.2f)
            prefs[Keys.MARGIN_MODE] = settings.marginMode.name
            prefs[Keys.AUTO_COVER_DISPLAY] = settings.autoCoverDisplay
            prefs[Keys.COMIC_RTL] = settings.comicRtl
            prefs[Keys.COMIC_SPREAD] = settings.comicTwoPageSpread
            prefs[Keys.PDF_NIGHT_INVERT] = settings.pdfNightInvert
            prefs[Keys.PAGINATED_TEXT] = settings.paginatedTextMode
        }
    }

    companion object {
        internal fun encodeFolders(folders: List<SelectedLibraryFolder>): String {
            val array = JSONArray()
            folders.forEach { folder ->
                array.put(
                    JSONObject().apply {
                        put("uri", folder.uriString)
                        put("name", folder.displayName)
                        put("added", folder.addedEpochMs)
                    }
                )
            }
            return array.toString()
        }

        internal fun decodeFolders(raw: String?): List<SelectedLibraryFolder> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val uri = obj.optString("uri").trim()
                        if (uri.isEmpty()) continue
                        val name = obj.optString("name").trim().ifEmpty { "Selected folder" }
                        val added = obj.optLong("added", 0L)
                        add(SelectedLibraryFolder(uriString = uri, displayName = name, addedEpochMs = added))
                    }
                }.distinctBy { it.uriString }
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }
}
