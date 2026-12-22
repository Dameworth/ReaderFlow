package com.example.data.dictionary

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.format.FormatIoUtils.readBytesBounded
import com.example.data.format.FormatParser
import com.example.model.DictionaryEntry
import com.example.model.DictionaryLookupState
import com.example.model.DictionaryMeaning
import com.example.model.DictionarySourceType
import com.example.model.InstalledDictionary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Coordinates offline StarDict dictionaries, persistent lookup caching, and the zero-key
 * Free Dictionary API fallback.
 */
class DictionaryRepository(private val context: Context) {

    private data class LoadedStarDict(
        val meta: InstalledDictionary,
        val ifo: StarDictIfo,
        val index: List<StarDictIndexItem>,
        val dictFile: File
    )

    private val rootDir: File by lazy {
        File(context.filesDir, "stardict").apply { mkdirs() }
    }
    private val metaFile: File by lazy { File(rootDir, "dictionaries.json") }
    private val cacheFile: File by lazy { File(context.cacheDir, "dictionary_cache.json") }

    private val _dictionaries = MutableStateFlow<List<InstalledDictionary>>(emptyList())
    val dictionaries: StateFlow<List<InstalledDictionary>> = _dictionaries.asStateFlow()

    private val _cachedWordCount = MutableStateFlow(0)
    val cachedWordCount: StateFlow<Int> = _cachedWordCount.asStateFlow()

    private val loadedIndexCache = HashMap<String, LoadedStarDict>()
    private val lookupCache = LinkedHashMap<String, DictionaryEntry>(64, 0.75f, true)
    private var initialized = false

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        synchronized(this@DictionaryRepository) {
            if (initialized) return@withContext
            initialized = true
            _dictionaries.value = readInstalledDictionaries()
            readLookupCache()
            _cachedWordCount.value = lookupCache.size
        }
    }

    /**
     * Looks up [rawWord] in order:
     * 1. Installed & enabled offline StarDict dictionaries
     * 2. Local persistent lookup cache
     * 3. Free Dictionary API (if [allowNetwork] is true)
     */
    suspend fun lookup(rawWord: String, allowNetwork: Boolean = true): DictionaryLookupState =
        withContext(Dispatchers.IO) {
            ensureInitialized()
            val cleaned = rawWord.trim()
            if (cleaned.isEmpty()) {
                return@withContext DictionaryLookupState.NotFound(rawWord, "No word selected.")
            }

            // 1. Offline StarDict dictionaries
            val activeDicts = _dictionaries.value.filter { it.enabled }
            for (dict in activeDicts) {
                val loaded = getOrLoadStarDict(dict) ?: continue
                val hit = StarDictParser.lookupWord(cleaned, loaded.index, loaded.dictFile, loaded.ifo)
                if (hit != null) {
                    return@withContext DictionaryLookupState.Found(hit)
                }
            }

            // 2. Persistent on-device cache
            val candidates = StarDictParser.candidateLookupWords(cleaned)
            synchronized(this@DictionaryRepository) {
                for (candidate in candidates) {
                    val cached = lookupCache[candidate]
                    if (cached != null) {
                        return@withContext DictionaryLookupState.Found(
                            cached.copy(
                                queriedWord = cleaned,
                                sourceType = DictionarySourceType.CACHED
                            )
                        )
                    }
                }
            }

            // 3. Free online dictionary fallback
            if (!allowNetwork) {
                return@withContext DictionaryLookupState.NotFound(
                    word = cleaned,
                    message = if (activeDicts.isEmpty()) {
                        "No offline StarDict dictionary installed."
                    } else {
                        "Not found in your offline dictionaries."
                    },
                    canRetryOnline = true
                )
            }

            when (val result = FreeDictionaryClient.lookup(cleaned)) {
                is FreeDictionaryApiResult.Found -> {
                    saveToCache(result.entry)
                    DictionaryLookupState.Found(result.entry)
                }
                is FreeDictionaryApiResult.NotFound -> {
                    DictionaryLookupState.NotFound(
                        word = cleaned,
                        message = "No definition found for \"$cleaned\".",
                        canRetryOnline = false
                    )
                }
                is FreeDictionaryApiResult.Error -> {
                    DictionaryLookupState.NotFound(
                        word = cleaned,
                        message = "Couldn't reach the free dictionary online. Add an offline StarDict dictionary for instant offline lookups.",
                        canRetryOnline = true
                    )
                }
            }
        }

    suspend fun toggleDictionaryEnabled(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        ensureInitialized()
        synchronized(this@DictionaryRepository) {
            val updated = _dictionaries.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            _dictionaries.value = updated
            if (!enabled) loadedIndexCache.remove(id)
            writeInstalledDictionaries(updated)
        }
    }

    suspend fun removeDictionary(id: String) = withContext(Dispatchers.IO) {
        ensureInitialized()
        synchronized(this@DictionaryRepository) {
            val target = _dictionaries.value.firstOrNull { it.id == id }
            if (target != null) {
                File(target.directoryPath).deleteRecursively()
            }
            loadedIndexCache.remove(id)
            val updated = _dictionaries.value.filterNot { it.id == id }
            _dictionaries.value = updated
            writeInstalledDictionaries(updated)
        }
    }

    suspend fun clearLookupCache() = withContext(Dispatchers.IO) {
        ensureInitialized()
        synchronized(this@DictionaryRepository) {
            lookupCache.clear()
            cacheFile.delete()
            _cachedWordCount.value = 0
        }
    }

    /**
     * Imports one or more StarDict dictionaries (`.ifo` + `.idx[.gz]` + `.dict[.dz]`) from a
     * user-selected SAF folder tree.
     */
    suspend fun importFromFolderTree(treeUri: Uri): Result<List<InstalledDictionary>> =
        withContext(Dispatchers.IO) {
            ensureInitialized()
            runCatching {
                val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
                val collected = mutableListOf<Triple<Uri, String, Long>>()
                collectTreeFiles(treeUri, treeDocId, depth = 0, out = collected)
                if (collected.isEmpty()) {
                    throw IllegalStateException("No files found in the selected folder.")
                }

                val staging = File(context.cacheDir, "stardict_stage_${UUID.randomUUID()}").apply { mkdirs() }
                try {
                    val relevant = collected.filter { (_, name, _) -> isStarDictComponent(name) }
                    if (relevant.isEmpty()) {
                        throw IllegalStateException("No StarDict files (.ifo, .idx, .dict, or .dict.dz) found in that folder.")
                    }
                    for ((uri, name, size) in relevant) {
                        if (size > MAX_DICT_FILE_BYTES) continue
                        val safeName = File(name).name
                        if (safeName.isBlank()) continue
                        val dest = File(staging, safeName)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            copyBounded(input, dest, MAX_DICT_FILE_BYTES)
                        }
                    }
                    val installed = installFromStagingDir(staging)
                    if (installed.isEmpty()) {
                        throw IllegalStateException("Folder must contain matching .ifo, .idx (or .idx.gz), and .dict (or .dict.dz) files.")
                    }
                    installed
                } finally {
                    staging.deleteRecursively()
                }
            }
        }

    /**
     * Imports one or more StarDict dictionaries from a `.zip`, `.tar.gz`, `.tgz`, or `.tar` archive.
     */
    suspend fun importFromArchive(uri: Uri, displayName: String?): Result<List<InstalledDictionary>> =
        withContext(Dispatchers.IO) {
            ensureInitialized()
            runCatching {
                val lower = (displayName ?: uri.lastPathSegment.orEmpty()).lowercase(Locale.ROOT)
                val staging = File(context.cacheDir, "stardict_arch_${UUID.randomUUID()}").apply { mkdirs() }
                try {
                    context.contentResolver.openInputStream(uri)?.use { raw ->
                        val buffered = BufferedInputStream(raw)
                        when {
                            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> {
                                GZIPInputStream(buffered).use { gz -> extractTarToStaging(gz, staging) }
                            }
                            lower.endsWith(".tar") -> {
                                extractTarToStaging(buffered, staging)
                            }
                            else -> {
                                extractZipToStaging(buffered, staging)
                            }
                        }
                    } ?: throw IllegalStateException("Could not open selected archive.")

                    val installed = installFromStagingDir(staging)
                    if (installed.isEmpty()) {
                        throw IllegalStateException("Archive did not contain a valid StarDict dictionary (.ifo + .idx + .dict/.dict.dz).")
                    }
                    installed
                } finally {
                    staging.deleteRecursively()
                }
            }
        }

    private fun collectTreeFiles(
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        out: MutableList<Triple<Uri, String, Long>>
    ) {
        if (depth > 3 || out.size >= 400) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (!name.startsWith(".")) {
                        collectTreeFiles(treeUri, docId, depth + 1, out)
                    }
                } else {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    out.add(Triple(docUri, name, size))
                }
            }
        }
    }

    private fun extractZipToStaging(input: InputStream, staging: File) {
        ZipInputStream(input).use { zis ->
            var count = 0
            while (count < 200) {
                val entry = zis.nextEntry ?: break
                count++
                if (!entry.isDirectory) {
                    val safeName = File(entry.name).name
                    if (safeName.isNotBlank() && isStarDictComponent(safeName)) {
                        val dest = resolveSafeChild(staging, safeName) ?: continue
                        copyBounded(zis, dest, MAX_DICT_FILE_BYTES)
                    }
                }
                zis.closeEntry()
            }
        }
    }

    private fun extractTarToStaging(input: InputStream, staging: File) {
        val header = ByteArray(512)
        val buffer = ByteArray(16 * 1024)
        var entries = 0
        while (entries < 200) {
            if (!readFully(input, header)) break
            if (header.all { it == 0.toByte() }) break
            entries++

            val rawName = String(header, 0, 100, Charsets.UTF_8).substringBefore('\u0000').trim()
            val prefix = String(header, 345, 155, Charsets.UTF_8).substringBefore('\u0000').trim()
            val fullName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
            val sizeStr = String(header, 124, 12, Charsets.US_ASCII)
            val entrySize = FormatParser.parseTarOctal(sizeStr) ?: break
            val typeFlag = header[156].toInt().toChar()
            val safeName = File(fullName).name
            val shouldExtract = (typeFlag == '0' || typeFlag == '\u0000') &&
                safeName.isNotBlank() &&
                isStarDictComponent(safeName) &&
                entrySize in 1..MAX_DICT_FILE_BYTES

            var remaining = entrySize
            if (shouldExtract) {
                val dest = resolveSafeChild(staging, safeName)
                if (dest != null) {
                    FileOutputStream(dest).use { out ->
                        while (remaining > 0) {
                            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                            val n = input.read(buffer, 0, toRead)
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                            remaining -= n
                        }
                    }
                }
            }
            // Discard any unread bytes + 512-byte padding
            val padding = ((512 - (entrySize % 512)) % 512)
            skipExactly(input, remaining + padding)
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var total = 0
        while (total < buf.size) {
            val n = input.read(buf, total, buf.size - total)
            if (n <= 0) return false
            total += n
        }
        return true
    }

    private fun skipExactly(input: InputStream, count: Long) {
        var left = count
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                if (input.read() == -1) return
                left--
            }
        }
    }

    private fun resolveSafeChild(dir: File, safeName: String): File? {
        val candidate = File(dir, safeName).canonicalFile
        val rootCanonical = dir.canonicalFile
        return if (candidate.path.startsWith(rootCanonical.path + File.separator)) candidate else null
    }

    private fun copyBounded(input: InputStream, dest: File, maxBytes: Long) {
        val buffer = ByteArray(16 * 1024)
        var written = 0L
        FileOutputStream(dest).use { out ->
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                written += n
                if (written > maxBytes) {
                    throw IllegalStateException("Dictionary file exceeds safe size limit.")
                }
                out.write(buffer, 0, n)
            }
        }
    }

    private fun installFromStagingDir(staging: File): List<InstalledDictionary> {
        val files = staging.walkTopDown().filter { it.isFile }.toList()
        val ifoFiles = files.filter { it.name.endsWith(".ifo", ignoreCase = true) }
        val installedNow = mutableListOf<InstalledDictionary>()

        for (ifoFile in ifoFiles) {
            val baseName = ifoFile.name.dropLast(4)
            val idxFile = files.firstOrNull {
                it.name.equals("$baseName.idx", ignoreCase = true) ||
                    it.name.equals("$baseName.idx.gz", ignoreCase = true)
            } ?: continue
            val dictFile = files.firstOrNull {
                it.name.equals("$baseName.dict.dz", ignoreCase = true) ||
                    it.name.equals("$baseName.dict", ignoreCase = true)
            } ?: continue

            val ifoText = ifoFile.readBytesBounded(256 * 1024)?.toString(Charsets.UTF_8) ?: continue
            val parsedIfo = StarDictParser.parseIfo(ifoText) ?: continue

            val dictId = "sd_${UUID.randomUUID().toString().take(8)}"
            val destDir = File(rootDir, dictId).apply { mkdirs() }
            val destIfo = File(destDir, ifoFile.name)
            val destIdx = File(destDir, idxFile.name)
            val destDict = File(destDir, dictFile.name)
            ifoFile.copyTo(destIfo, overwrite = true)
            idxFile.copyTo(destIdx, overwrite = true)
            dictFile.copyTo(destDict, overwrite = true)

            val totalSize = destIfo.length() + destIdx.length() + destDict.length()
            val entry = InstalledDictionary(
                id = dictId,
                name = parsedIfo.bookName,
                wordCount = parsedIfo.wordCount,
                sizeBytes = totalSize,
                directoryPath = destDir.absolutePath,
                enabled = true,
                isDictZip = destDict.name.endsWith(".dz", ignoreCase = true)
            )
            installedNow.add(entry)
        }

        if (installedNow.isNotEmpty()) {
            synchronized(this) {
                val updated = installedNow + _dictionaries.value
                _dictionaries.value = updated
                writeInstalledDictionaries(updated)
            }
        }
        return installedNow
    }

    private fun isStarDictComponent(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.ROOT)
        return lower.endsWith(".ifo") ||
            lower.endsWith(".idx") ||
            lower.endsWith(".idx.gz") ||
            lower.endsWith(".dict") ||
            lower.endsWith(".dict.dz")
    }

    private fun getOrLoadStarDict(meta: InstalledDictionary): LoadedStarDict? {
        synchronized(this) {
            loadedIndexCache[meta.id]?.let { return it }
        }
        val dir = File(meta.directoryPath)
        if (!dir.isDirectory) return null
        val files = dir.listFiles().orEmpty()
        val ifoFile = files.firstOrNull { it.name.endsWith(".ifo", ignoreCase = true) } ?: return null
        val idxFile = files.firstOrNull {
            it.name.endsWith(".idx", ignoreCase = true) || it.name.endsWith(".idx.gz", ignoreCase = true)
        } ?: return null
        val dictFile = files.firstOrNull {
            it.name.endsWith(".dict.dz", ignoreCase = true) || it.name.endsWith(".dict", ignoreCase = true)
        } ?: return null

        val loaded = try {
            val ifo = StarDictParser.parseIfo(ifoFile.readText(Charsets.UTF_8)) ?: return null
            val index = StarDictParser.loadIndex(idxFile, ifo.idxOffsetBits)
            LoadedStarDict(meta = meta, ifo = ifo, index = index, dictFile = dictFile)
        } catch (_: Throwable) {
            return null
        }

        synchronized(this) {
            loadedIndexCache[meta.id] = loaded
        }
        return loaded
    }

    private fun saveToCache(entry: DictionaryEntry) {
        synchronized(this) {
            val key = entry.word.lowercase(Locale.ROOT)
            lookupCache[key] = entry
            val queriedKey = entry.queriedWord.lowercase(Locale.ROOT)
            if (queriedKey != key) {
                lookupCache[queriedKey] = entry
            }
            while (lookupCache.size > MAX_CACHE_ENTRIES) {
                val eldest = lookupCache.entries.iterator().next().key
                lookupCache.remove(eldest)
            }
            writeLookupCache()
            _cachedWordCount.value = lookupCache.size
        }
    }

    private fun readInstalledDictionaries(): List<InstalledDictionary> {
        if (!metaFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(metaFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val dirPath = o.optString("directoryPath")
                    if (dirPath.isBlank() || !File(dirPath).isDirectory) continue
                    add(
                        InstalledDictionary(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            wordCount = o.optInt("wordCount", 0),
                            sizeBytes = o.optLong("sizeBytes", 0L),
                            directoryPath = dirPath,
                            enabled = o.optBoolean("enabled", true),
                            isDictZip = o.optBoolean("isDictZip", false)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun writeInstalledDictionaries(list: List<InstalledDictionary>) {
        try {
            val arr = JSONArray()
            list.forEach { d ->
                arr.put(
                    JSONObject()
                        .put("id", d.id)
                        .put("name", d.name)
                        .put("wordCount", d.wordCount)
                        .put("sizeBytes", d.sizeBytes)
                        .put("directoryPath", d.directoryPath)
                        .put("enabled", d.enabled)
                        .put("isDictZip", d.isDictZip)
                )
            }
            metaFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    private fun readLookupCache() {
        if (!cacheFile.exists()) return
        try {
            val arr = JSONArray(cacheFile.readText(Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key")
                val word = o.optString("word")
                if (key.isBlank() || word.isBlank()) continue
                val meaningsArr = o.optJSONArray("meanings") ?: continue
                val meanings = buildList {
                    for (m in 0 until meaningsArr.length()) {
                        val mo = meaningsArr.optJSONObject(m) ?: continue
                        val pos = mo.optString("partOfSpeech", "definition")
                        val defsArr = mo.optJSONArray("definitions") ?: continue
                        val defs = buildList {
                            for (d in 0 until defsArr.length()) {
                                defsArr.optString(d).takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                        if (defs.isNotEmpty()) {
                            add(
                                DictionaryMeaning(
                                    partOfSpeech = pos,
                                    definitions = defs,
                                    example = mo.optString("example").takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }
                if (meanings.isNotEmpty()) {
                    lookupCache[key] = DictionaryEntry(
                        word = word,
                        queriedWord = o.optString("queriedWord", word),
                        phonetic = o.optString("phonetic").takeIf { it.isNotBlank() },
                        meanings = meanings,
                        sourceName = o.optString("sourceName", "Free Dictionary"),
                        sourceType = DictionarySourceType.CACHED
                    )
                }
            }
        } catch (_: Throwable) {
            // Ignore corrupt cache
        }
    }

    private fun writeLookupCache() {
        try {
            val arr = JSONArray()
            for ((key, entry) in lookupCache) {
                val meaningsArr = JSONArray()
                entry.meanings.forEach { m ->
                    val defsArr = JSONArray()
                    m.definitions.forEach { defsArr.put(it) }
                    meaningsArr.put(
                        JSONObject()
                            .put("partOfSpeech", m.partOfSpeech)
                            .put("definitions", defsArr)
                            .put("example", m.example.orEmpty())
                    )
                }
                arr.put(
                    JSONObject()
                        .put("key", key)
                        .put("word", entry.word)
                        .put("queriedWord", entry.queriedWord)
                        .put("phonetic", entry.phonetic.orEmpty())
                        .put("meanings", meaningsArr)
                        .put("sourceName", entry.sourceName)
                )
            }
            cacheFile.writeText(arr.toString(), Charsets.UTF_8)
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    companion object {
        private const val MAX_DICT_FILE_BYTES = 120L * 1024L * 1024L
        private const val MAX_CACHE_ENTRIES = 250
    }
}
