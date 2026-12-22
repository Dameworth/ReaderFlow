package com.example.model

/** Origin of a dictionary definition shown in the reader pop-up. */
enum class DictionarySourceType(val badgeLabel: String) {
    STARDICT("StarDict"),
    CACHED("Cached"),
    FREE_API("Free Dictionary")
}

/** A group of definitions sharing the same part of speech (e.g. noun, verb, adjective). */
data class DictionaryMeaning(
    val partOfSpeech: String,
    val definitions: List<String>,
    val example: String? = null
)

/** Structured definition displayed in the instant pop-up card. */
data class DictionaryEntry(
    val word: String,
    val queriedWord: String,
    val phonetic: String? = null,
    val meanings: List<DictionaryMeaning>,
    val sourceName: String,
    val sourceType: DictionarySourceType
)

/** Metadata for an installed offline StarDict dictionary on device. */
data class InstalledDictionary(
    val id: String,
    val name: String,
    val wordCount: Int,
    val sizeBytes: Long,
    val directoryPath: String,
    val enabled: Boolean = true,
    val isDictZip: Boolean = false
)

/** Exact word location extracted when a user long-presses a paragraph in the reader. */
data class SelectedWordHit(
    val word: String,
    val start: Int,
    val end: Int
)

/** State of the active dictionary lookup pop-up inside the reader. */
sealed interface DictionaryLookupState {
    data object Idle : DictionaryLookupState
    data class Loading(val word: String) : DictionaryLookupState
    data class Found(val entry: DictionaryEntry) : DictionaryLookupState
    data class NotFound(
        val word: String,
        val message: String,
        val canRetryOnline: Boolean = false
    ) : DictionaryLookupState
}
