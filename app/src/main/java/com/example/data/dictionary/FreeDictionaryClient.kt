package com.example.data.dictionary

import com.example.BuildConfig
import com.example.data.format.FormatIoUtils.readBytesBounded
import com.example.model.DictionaryEntry
import com.example.model.DictionaryMeaning
import com.example.model.DictionarySourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/** Result from the free online dictionary fallback API. */
sealed interface FreeDictionaryApiResult {
    data class Found(val entry: DictionaryEntry) : FreeDictionaryApiResult
    data object NotFound : FreeDictionaryApiResult
    data class Error(val message: String) : FreeDictionaryApiResult
}

/**
 * Zero-key fallback client powered by the open-source Free Dictionary API (dictionaryapi.dev).
 * Used automatically when a word is not found in installed offline StarDict dictionaries or cache.
 */
object FreeDictionaryClient {

    private const val ALLOWED_HOST = "api.dictionaryapi.dev"
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 5_000
    private const val MAX_RESPONSE_BYTES = 256 * 1024

    fun buildLookupUrl(word: String): String {
        val encoded = URLEncoder.encode(word.trim().lowercase(), "UTF-8").replace("+", "%20")
        return "https://$ALLOWED_HOST/api/v2/entries/en/$encoded"
    }

    fun isAllowedUrl(url: String): Boolean {
        return try {
            val uri = URI(url)
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals(ALLOWED_HOST, ignoreCase = true)
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun lookup(queriedWord: String): FreeDictionaryApiResult = withContext(Dispatchers.IO) {
        val candidates = StarDictParser.candidateLookupWords(queriedWord)
        if (candidates.isEmpty()) return@withContext FreeDictionaryApiResult.NotFound

        var lastNetworkError: String? = null
        for (candidate in candidates.take(3)) {
            val url = buildLookupUrl(candidate)
            if (!isAllowedUrl(url)) continue
            val conn = try {
                (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "FlowReader/${BuildConfig.VERSION_NAME} (Android)")
                }
            } catch (t: Throwable) {
                lastNetworkError = t.message ?: "Unable to connect"
                continue
            }

            try {
                when (val code = conn.responseCode) {
                    in 200..299 -> {
                        val bytes = conn.inputStream.use { it.readBytesBounded(MAX_RESPONSE_BYTES) }
                            ?: return@withContext FreeDictionaryApiResult.Error("Dictionary response was too large.")
                        val entry = parseJsonResponse(String(bytes, Charsets.UTF_8), queriedWord)
                        if (entry != null) {
                            return@withContext FreeDictionaryApiResult.Found(entry)
                        }
                    }
                    404 -> {
                        // Try next stem candidate before returning NotFound
                    }
                    else -> {
                        lastNetworkError = "Dictionary service returned HTTP $code."
                    }
                }
            } catch (t: Throwable) {
                lastNetworkError = t.message ?: "No internet connection"
                break
            } finally {
                conn.disconnect()
            }
        }

        if (lastNetworkError != null) {
            FreeDictionaryApiResult.Error(lastNetworkError)
        } else {
            FreeDictionaryApiResult.NotFound
        }
    }

    internal fun parseJsonResponse(json: String, queriedWord: String): DictionaryEntry? {
        val array = try {
            JSONArray(json)
        } catch (_: Throwable) {
            return null
        }
        if (array.length() == 0) return null

        val first = array.optJSONObject(0) ?: return null
        val headword = first.optString("word").ifBlank { queriedWord }
        var phonetic = first.optString("phonetic").takeIf { it.isNotBlank() }

        val grouped = linkedMapOf<String, MutableList<String>>()
        val examples = mutableMapOf<String, String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            if (phonetic == null) {
                val phonetics = obj.optJSONArray("phonetics")
                if (phonetics != null) {
                    for (p in 0 until phonetics.length()) {
                        val text = phonetics.optJSONObject(p)?.optString("text")?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            phonetic = text
                            break
                        }
                    }
                }
            }

            val meanings = obj.optJSONArray("meanings") ?: continue
            for (m in 0 until meanings.length()) {
                val meaningObj = meanings.optJSONObject(m) ?: continue
                val pos = meaningObj.optString("partOfSpeech").trim().lowercase()
                    .ifBlank { "definition" }
                val defs = meaningObj.optJSONArray("definitions") ?: continue
                val list = grouped.getOrPut(pos) { mutableListOf() }
                for (d in 0 until defs.length()) {
                    val defObj = defs.optJSONObject(d) ?: continue
                    val defText = defObj.optString("definition").trim()
                    if (defText.isNotEmpty() && list.size < 4) {
                        list.add(defText)
                    }
                    if (examples[pos] == null) {
                        val ex = defObj.optString("example").trim()
                        if (ex.isNotEmpty()) examples[pos] = ex
                    }
                }
            }
        }

        val meanings = grouped.mapNotNull { (pos, defs) ->
            if (defs.isEmpty()) null
            else DictionaryMeaning(
                partOfSpeech = pos,
                definitions = defs,
                example = examples[pos]
            )
        }
        if (meanings.isEmpty()) return null

        return DictionaryEntry(
            word = headword,
            queriedWord = queriedWord,
            phonetic = phonetic,
            meanings = meanings,
            sourceName = "Free Dictionary",
            sourceType = DictionarySourceType.FREE_API
        )
    }
}
