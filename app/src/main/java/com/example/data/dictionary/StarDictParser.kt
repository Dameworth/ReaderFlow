package com.example.data.dictionary

import com.example.data.format.FormatParser
import com.example.model.DictionaryEntry
import com.example.model.DictionaryMeaning
import com.example.model.DictionarySourceType
import com.example.model.SelectedWordHit
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater

/** Parsed metadata from a StarDict `.ifo` descriptor file. */
data class StarDictIfo(
    val bookName: String,
    val wordCount: Int,
    val idxFileSize: Long,
    val idxOffsetBits: Int = 32,
    val sameTypeSequence: String = ""
)

/** Compact pointer into a StarDict `.dict` or `.dict.dz` payload. */
data class StarDictIndexItem(
    val word: String,
    val normalizedWord: String,
    val dataOffset: Long,
    val dataSize: Int
)

/**
 * Pure Kotlin StarDict reader supporting `.ifo`, `.idx`/`.idx.gz`, `.dict`, and chunked
 * random-access `.dict.dz` (dictzip) archives with part-of-speech extraction and stemming.
 */
object StarDictParser {

    private const val MAX_ENTRY_BYTES = 256 * 1024
    private const val MAX_DICTZIP_CHUNKS_CACHE = 4

    private val WORD_CHAR_REGEX = Regex("""[\p{L}\p{N}'’-]""")
    private val PUNCT_TRIM_CHARS = charArrayOf('\'', '’', '-', '—', '–')

    private val POS_ABBR_MAP = linkedMapOf(
        "noun" to "noun",
        "nouns" to "noun",
        "n." to "noun",
        "n" to "noun",
        "verb" to "verb",
        "verbs" to "verb",
        "v." to "verb",
        "v" to "verb",
        "vt." to "verb",
        "vi." to "verb",
        "v.t." to "verb",
        "v.i." to "verb",
        "vb." to "verb",
        "adjective" to "adjective",
        "adj." to "adjective",
        "adj" to "adjective",
        "a." to "adjective",
        "adverb" to "adverb",
        "adv." to "adverb",
        "adv" to "adverb",
        "pronoun" to "pronoun",
        "pron." to "pronoun",
        "pron" to "pronoun",
        "preposition" to "preposition",
        "prep." to "preposition",
        "prep" to "preposition",
        "conjunction" to "conjunction",
        "conj." to "conjunction",
        "conj" to "conjunction",
        "interjection" to "interjection",
        "interj." to "interjection",
        "int." to "interjection",
        "determiner" to "determiner",
        "det." to "determiner",
        "article" to "article",
        "art." to "article",
        "numeral" to "numeral",
        "num." to "numeral",
        "abbreviation" to "abbreviation",
        "abbr." to "abbreviation",
        "prefix" to "prefix",
        "suffix" to "suffix"
    )

    private val XDXF_POS_REGEX = Regex("""<(?:abr|pos|i)[^>]*>\s*([^<]{1,20})\s*</(?:abr|pos|i)>""", RegexOption.IGNORE_CASE)
    private val XDXF_EX_REGEX = Regex("""<ex[^>]*>(.*?)</ex>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val POS_LINE_PREFIX_REGEX = Regex(
        """^\s*(?:[\(\[]\s*)?(noun|verb|adjective|adverb|pronoun|preposition|conjunction|interjection|determiner|article|numeral|abbreviation|prefix|suffix|n\.|v\.|vt\.|vi\.|v\.t\.|v\.i\.|vb\.|adj\.|adv\.|pron\.|prep\.|conj\.|interj\.|det\.|art\.|num\.|abbr\.|a\.)(?:\s*[\)\]]|\s*[:—\-–]|\s+)\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val PHONETIC_SLASH_REGEX = Regex("""/([^/\n]{1,40})/""")
    private val NUMBERED_PREFIX_REGEX = Regex("""^\d+[\.)]\s*""")

    /** Extracts the word surrounding [charOffset] in [text] for long-press lookup & highlight. */
    fun extractWordAtOffset(text: String, charOffset: Int): SelectedWordHit? {
        if (text.isEmpty()) return null
        val clamped = charOffset.coerceIn(0, text.lastIndex)
        val anchor = when {
            isWordChar(text[clamped]) -> clamped
            clamped > 0 && isWordChar(text[clamped - 1]) -> clamped - 1
            clamped + 1 < text.length && isWordChar(text[clamped + 1]) -> clamped + 1
            else -> return null
        }

        var start = anchor
        while (start > 0 && isWordChar(text[start - 1])) start--
        var end = anchor + 1
        while (end < text.length && isWordChar(text[end])) end++

        while (start < end && text[start] in PUNCT_TRIM_CHARS) start++
        while (end > start && text[end - 1] in PUNCT_TRIM_CHARS) end--

        if (start >= end) return null
        val word = text.substring(start, end).trim()
        if (word.isEmpty() || word.all { it.isDigit() }) return null
        return SelectedWordHit(word = word, start = start, end = end)
    }

    private fun isWordChar(c: Char): Boolean = WORD_CHAR_REGEX.matches(c.toString())

    /** Generates lookup candidates (original, lowercased, and basic English stems/lemmas). */
    fun candidateLookupWords(rawWord: String): List<String> {
        val cleaned = rawWord.trim().trim(*PUNCT_TRIM_CHARS)
        if (cleaned.isEmpty()) return emptyList()
        val lower = cleaned.lowercase(Locale.ROOT)
        val out = linkedSetOf<String>()
        out.add(lower)

        // Possessives & contractions: "book's" -> "book"
        if (lower.endsWith("'s") || lower.endsWith("’s")) {
            out.add(lower.dropLast(2))
        }
        if (lower.contains('-')) {
            lower.split('-').filter { it.length >= 2 }.forEach { out.add(it) }
        }

        val base = out.first()
        if (base.length > 3) {
            if (base.endsWith("ies") && base.length > 4) out.add(base.dropLast(3) + "y")
            if (base.endsWith("ied") && base.length > 4) out.add(base.dropLast(3) + "y")
            if (base.endsWith("es") && base.length > 4) out.add(base.dropLast(2))
            if (base.endsWith("s") && !base.endsWith("ss")) out.add(base.dropLast(1))
            if (base.endsWith("ing") && base.length > 5) {
                val stem = base.dropLast(3)
                out.add(stem)
                out.add(stem + "e")
                if (stem.length >= 2 && stem.last() == stem[stem.lastIndex - 1]) {
                    out.add(stem.dropLast(1))
                }
            }
            if (base.endsWith("ed") && base.length > 4) {
                val stem = base.dropLast(2)
                out.add(stem)
                out.add(stem + "e")
                if (stem.length >= 2 && stem.last() == stem[stem.lastIndex - 1]) {
                    out.add(stem.dropLast(1))
                }
            }
            if (base.endsWith("ly") && base.length > 5) {
                val stem = base.dropLast(2)
                out.add(stem)
                if (stem.endsWith("i")) out.add(stem.dropLast(1) + "y")
            }
            if (base.endsWith("er") && base.length > 4) {
                val stem = base.dropLast(2)
                out.add(stem)
                out.add(stem + "e")
                if (stem.endsWith("i")) out.add(stem.dropLast(1) + "y")
            }
            if (base.endsWith("est") && base.length > 5) {
                val stem = base.dropLast(3)
                out.add(stem)
                out.add(stem + "e")
                if (stem.endsWith("i")) out.add(stem.dropLast(1) + "y")
            }
        }
        return out.filter { it.isNotBlank() }
    }

    /** Parses a StarDict `.ifo` metadata file. */
    fun parseIfo(text: String): StarDictIfo? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return null
        val map = mutableMapOf<String, String>()
        for (line in lines) {
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val key = line.substring(0, eq).trim().lowercase(Locale.ROOT)
            val value = line.substring(eq + 1).trim()
            map[key] = value
        }
        val bookName = map["bookname"]?.takeIf { it.isNotBlank() } ?: return null
        val wordCount = map["wordcount"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val idxFileSize = map["idxfilesize"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val idxOffsetBits = if (map["idxoffsetbits"] == "64") 64 else 32
        val sameTypeSequence = map["sametypesequence"].orEmpty()
        return StarDictIfo(
            bookName = bookName,
            wordCount = wordCount,
            idxFileSize = idxFileSize,
            idxOffsetBits = idxOffsetBits,
            sameTypeSequence = sameTypeSequence
        )
    }

    /** Loads and parses a StarDict `.idx` (or gzipped `.idx.gz`) file into a sorted list. */
    fun loadIndex(idxFile: File, offsetBits: Int): List<StarDictIndexItem> {
        val bytes = if (idxFile.name.endsWith(".gz", ignoreCase = true)) {
            GZIPInputStream(idxFile.inputStream().buffered()).use { it.readBytes() }
        } else {
            idxFile.readBytes()
        }
        return parseIndexBytes(bytes, offsetBits)
    }

    /** Parses raw StarDict `.idx` bytes into entries sorted by StarDict lookup order. */
    fun parseIndexBytes(bytes: ByteArray, offsetBits: Int): List<StarDictIndexItem> {
        val offsetBytes = if (offsetBits == 64) 8 else 4
        val result = ArrayList<StarDictIndexItem>()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        var pos = 0
        val limit = bytes.size
        while (pos < limit) {
            var nul = pos
            while (nul < limit && bytes[nul].toInt() != 0) nul++
            if (nul >= limit) break
            val word = String(bytes, pos, nul - pos, Charsets.UTF_8)
            val metaStart = nul + 1
            if (metaStart + offsetBytes + 4 > limit) break
            buf.position(metaStart)
            val dataOffset = if (offsetBytes == 8) {
                buf.long
            } else {
                buf.int.toLong() and 0xFFFF_FFFFL
            }
            val dataSize = buf.int
            pos = metaStart + offsetBytes + 4
            if (word.isNotBlank() && dataOffset >= 0L && dataSize in 1..MAX_ENTRY_BYTES) {
                result.add(
                    StarDictIndexItem(
                        word = word,
                        normalizedWord = word.lowercase(Locale.ROOT),
                        dataOffset = dataOffset,
                        dataSize = dataSize
                    )
                )
            }
        }
        return result.sortedBy { it.normalizedWord }
    }

    /** Finds an entry matching [word] (case-insensitive binary search over sorted index). */
    fun findIndexItem(index: List<StarDictIndexItem>, targetLower: String): StarDictIndexItem? {
        if (index.isEmpty()) return null
        var low = 0
        var high = index.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cmp = index[mid].normalizedWord.compareTo(targetLower)
            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> return index[mid]
            }
        }
        return null
    }

    /** Reads raw entry bytes from a plain `.dict` or chunked `.dict.dz` (dictzip) file. */
    fun readEntryBytes(dictFile: File, offset: Long, size: Int): ByteArray? {
        if (!dictFile.exists() || size <= 0 || size > MAX_ENTRY_BYTES || offset < 0L) return null
        return if (dictFile.name.endsWith(".dz", ignoreCase = true)) {
            readDictZipSlice(dictFile, offset, size)
        } else {
            RandomAccessFile(dictFile, "r").use { raf ->
                if (offset + size > raf.length()) return null
                val out = ByteArray(size)
                raf.seek(offset)
                raf.readFully(out)
                out
            }
        }
    }

    /**
     * Random-access reader for dictzip (`.dict.dz`) files using the gzip `RA` extra header.
     * Falls back to streaming gzip decompression if no dictzip random-access table is present.
     */
    internal fun readDictZipSlice(file: File, offset: Long, size: Int): ByteArray? {
        RandomAccessFile(file, "r").use { raf ->
            val header = readGzipHeaderWithRa(raf)
            if (header == null) {
                // Standard gzip fallback (not dictzip-indexed)
                return GZIPInputStream(file.inputStream().buffered()).use { gzin ->
                    var skipped = 0L
                    while (skipped < offset) {
                        val s = gzin.skip(offset - skipped)
                        if (s <= 0) {
                            if (gzin.read() == -1) return null
                            skipped += 1
                        } else {
                            skipped += s
                        }
                    }
                    val out = ByteArray(size)
                    var read = 0
                    while (read < size) {
                        val n = gzin.read(out, read, size - read)
                        if (n <= 0) break
                        read += n
                    }
                    if (read == size) out else null
                }
            }

            val firstChunk = (offset / header.chunkLength).toInt()
            val lastChunk = ((offset + size - 1) / header.chunkLength).toInt()
            if (firstChunk < 0 || lastChunk >= header.chunkSizes.size) return null

            val combined = ByteArrayOutputStream(size)
            val inflater = Inflater(true)
            val chunkCache = HashMap<Int, ByteArray>(MAX_DICTZIP_CHUNKS_CACHE)
            try {
                for (chunkIdx in firstChunk..lastChunk) {
                    val compressedOffset = header.chunkOffsets[chunkIdx]
                    val compressedLen = header.chunkSizes[chunkIdx]
                    val compressed = ByteArray(compressedLen)
                    raf.seek(compressedOffset)
                    raf.readFully(compressed)

                    inflater.reset()
                    inflater.setInput(compressed)
                    val uncompressed = ByteArrayOutputStream(header.chunkLength)
                    val buf = ByteArray(8192)
                    while (!inflater.finished()) {
                        val count = inflater.inflate(buf)
                        if (count > 0) {
                            uncompressed.write(buf, 0, count)
                        } else if (inflater.needsInput() || inflater.needsDictionary()) {
                            break
                        }
                    }
                    val chunkBytes = uncompressed.toByteArray()
                    chunkCache[chunkIdx] = chunkBytes

                    val chunkStartByte = chunkIdx.toLong() * header.chunkLength
                    val copyStart = (offset - chunkStartByte).coerceAtLeast(0L).toInt()
                    val copyEnd = ((offset + size) - chunkStartByte).coerceAtMost(chunkBytes.size.toLong()).toInt()
                    if (copyEnd > copyStart) {
                        combined.write(chunkBytes, copyStart, copyEnd - copyStart)
                    }
                }
            } finally {
                inflater.end()
            }
            val result = combined.toByteArray()
            return if (result.size == size) result else null
        }
    }

    private data class DictZipHeader(
        val chunkLength: Int,
        val chunkSizes: IntArray,
        val chunkOffsets: LongArray
    )

    private fun readGzipHeaderWithRa(raf: RandomAccessFile): DictZipHeader? {
        if (raf.length() < 12) return null
        raf.seek(0)
        val id1 = raf.readUnsignedByte()
        val id2 = raf.readUnsignedByte()
        val cm = raf.readUnsignedByte()
        if (id1 != 0x1F || id2 != 0x8B || cm != 8) return null
        val flg = raf.readUnsignedByte()
        raf.skipBytes(6) // mtime(4) + xfl(1) + os(1)

        var chunkLength = 0
        var chunkSizes: IntArray? = null

        if ((flg and 0x04) != 0) { // FEXTRA
            val xlen = readLeUnsignedShort(raf)
            val extraEnd = raf.filePointer + xlen
            while (raf.filePointer + 4 <= extraEnd) {
                val si1 = raf.readUnsignedByte()
                val si2 = raf.readUnsignedByte()
                val subLen = readLeUnsignedShort(raf)
                val subStart = raf.filePointer
                if (si1 == 'R'.code && si2 == 'A'.code && subLen >= 6) {
                    val ver = readLeUnsignedShort(raf)
                    if (ver == 1) {
                        chunkLength = readLeUnsignedShort(raf)
                        val chunkCount = readLeUnsignedShort(raf)
                        if (chunkLength > 0 && chunkCount > 0 && subLen >= 6 + chunkCount * 2) {
                            chunkSizes = IntArray(chunkCount) { readLeUnsignedShort(raf) }
                        }
                    }
                }
                raf.seek(subStart + subLen)
            }
            raf.seek(extraEnd)
        }
        if ((flg and 0x08) != 0) { // FNAME
            while (raf.readUnsignedByte() != 0) { /* skip */ }
        }
        if ((flg and 0x10) != 0) { // FCOMMENT
            while (raf.readUnsignedByte() != 0) { /* skip */ }
        }
        if ((flg and 0x02) != 0) { // FHCRC
            raf.skipBytes(2)
        }

        val sizes = chunkSizes ?: return null
        if (chunkLength <= 0) return null
        val dataStart = raf.filePointer
        val offsets = LongArray(sizes.size)
        var running = dataStart
        for (i in sizes.indices) {
            offsets[i] = running
            running += sizes[i]
        }
        return DictZipHeader(chunkLength, sizes, offsets)
    }

    private fun readLeUnsignedShort(raf: RandomAccessFile): Int {
        val lo = raf.readUnsignedByte()
        val hi = raf.readUnsignedByte()
        return lo or (hi shl 8)
    }

    /** Looks up [queriedWord] in a loaded StarDict dictionary using exact match then stems. */
    fun lookupWord(
        queriedWord: String,
        index: List<StarDictIndexItem>,
        dictFile: File,
        ifo: StarDictIfo
    ): DictionaryEntry? {
        val candidates = candidateLookupWords(queriedWord)
        for (candidate in candidates) {
            val item = findIndexItem(index, candidate) ?: continue
            val raw = readEntryBytes(dictFile, item.dataOffset, item.dataSize) ?: continue
            val (phonetic, meanings) = parseDefinitionPayload(raw, ifo.sameTypeSequence)
            if (meanings.isNotEmpty()) {
                return DictionaryEntry(
                    word = item.word,
                    queriedWord = queriedWord,
                    phonetic = phonetic,
                    meanings = meanings,
                    sourceName = ifo.bookName,
                    sourceType = DictionarySourceType.STARDICT
                )
            }
        }
        return null
    }

    /**
     * Parses a StarDict raw entry payload into optional phonetic transcription and
     * definitions grouped by part of speech (noun, verb, adjective, etc.).
     */
    fun parseDefinitionPayload(
        rawBytes: ByteArray,
        sameTypeSequence: String
    ): Pair<String?, List<DictionaryMeaning>> {
        val textParts = mutableListOf<Pair<Char, String>>()

        if (sameTypeSequence.isNotEmpty()) {
            var pos = 0
            for (i in sameTypeSequence.indices) {
                if (pos >= rawBytes.size) break
                val type = sameTypeSequence[i]
                val isLast = i == sameTypeSequence.lastIndex
                val isText = type in "mgtwyxkh"
                if (!isText) {
                    if (isLast) break
                    if (pos + 4 > rawBytes.size) break
                    val len = ByteBuffer.wrap(rawBytes, pos, 4).order(ByteOrder.BIG_ENDIAN).int
                    pos += 4 + len.coerceAtLeast(0)
                    continue
                }
                val end = if (isLast) {
                    var e = rawBytes.size
                    while (e > pos && rawBytes[e - 1].toInt() == 0) e--
                    e
                } else {
                    var nul = pos
                    while (nul < rawBytes.size && rawBytes[nul].toInt() != 0) nul++
                    nul
                }
                if (end > pos) {
                    textParts.add(type to String(rawBytes, pos, end - pos, Charsets.UTF_8))
                }
                pos = end + 1
            }
        } else {
            var pos = 0
            while (pos < rawBytes.size) {
                val type = rawBytes[pos].toInt().toChar()
                pos++
                val isText = type in "mgtwyxkh"
                if (!isText) {
                    if (pos + 4 > rawBytes.size) break
                    val len = ByteBuffer.wrap(rawBytes, pos, 4).order(ByteOrder.BIG_ENDIAN).int
                    pos += 4 + len.coerceAtLeast(0)
                    continue
                }
                var nul = pos
                while (nul < rawBytes.size && rawBytes[nul].toInt() != 0) nul++
                if (nul > pos) {
                    textParts.add(type to String(rawBytes, pos, nul - pos, Charsets.UTF_8))
                }
                pos = nul + 1
            }
        }

        if (textParts.isEmpty()) {
            return null to emptyList()
        }

        var phonetic: String? = null
        val grouped = linkedMapOf<String, MutableList<String>>()
        val examples = mutableMapOf<String, String>()

        for ((type, rawText) in textParts) {
            // Pull XDXF example/pos tags before flattening markup
            var currentPos = "definition"
            if (type == 'x' || type == 'h') {
                XDXF_POS_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.let { tagText ->
                    normalizePartOfSpeech(tagText)?.let { currentPos = it }
                }
                XDXF_EX_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.let { exRaw ->
                    val cleanedEx = FormatParser.formatRichTextToPlain(exRaw, preserveParagraphs = false)
                    if (cleanedEx.isNotBlank() && examples[currentPos] == null) {
                        examples[currentPos] = cleanedEx
                    }
                }
            }

            val plain = if (type == 'm' || type == 't') {
                rawText.replace("\r\n", "\n").replace('\r', '\n').trim()
            } else {
                FormatParser.formatRichTextToPlain(rawText, preserveParagraphs = true)
            }

            if (phonetic == null) {
                PHONETIC_SLASH_REGEX.find(plain)?.groupValues?.getOrNull(1)?.trim()?.let {
                    if (it.isNotEmpty()) phonetic = "/$it/"
                }
            }

            val lines = plain.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            for (line in lines) {
                val cleanLine = NUMBERED_PREFIX_REGEX.replace(line, "").trim()
                if (PHONETIC_SLASH_REGEX.matches(cleanLine)) continue
                val match = POS_LINE_PREFIX_REGEX.matchEntire(cleanLine)
                if (match != null) {
                    val detected = normalizePartOfSpeech(match.groupValues[1])
                    val rest = match.groupValues[2].trim()
                    if (detected != null) {
                        currentPos = detected
                        if (rest.isNotEmpty()) {
                            grouped.getOrPut(currentPos) { mutableListOf() }.add(rest)
                        }
                        continue
                    }
                }
                val standalonePos = normalizePartOfSpeech(cleanLine.trim('(', ')', '[', ']', ':'))
                if (standalonePos != null) {
                    currentPos = standalonePos
                    continue
                }
                grouped.getOrPut(currentPos) { mutableListOf() }.add(cleanLine)
            }
        }

        val meanings = grouped.mapNotNull { (pos, defs) ->
            val unique = defs.distinct().take(4)
            if (unique.isEmpty()) null
            else DictionaryMeaning(
                partOfSpeech = pos,
                definitions = unique,
                example = examples[pos]
            )
        }
        return phonetic to meanings
    }

    /** Normalizes common dictionary part-of-speech abbreviations (e.g. `v.t.`, `adj.`) to full names. */
    fun normalizePartOfSpeech(token: String): String? {
        val clean = token.trim().lowercase(Locale.ROOT)
        return POS_ABBR_MAP[clean]
    }
}
