package com.example.model

import com.example.BuildConfig

data class AppReleaseNote(
    val version: String,
    val title: String,
    val summary: String
)

object AppVersionInfo {
    val versionName: String get() = BuildConfig.VERSION_NAME
    val versionCode: Int get() = BuildConfig.VERSION_CODE

    val formattedVersion: String get() = "Version $versionName (Build $versionCode)"

    /**
     * Semantic version history ordered newest to oldest.
     * Keep the first entry's [AppReleaseNote.version] in sync with version.properties
     * (exposed via BuildConfig.VERSION_NAME) per VERSIONING.md.
     */
    val releaseHistory: List<AppReleaseNote> = listOf(
        AppReleaseNote(
            version = "1.6.1",
            title = "Supported formats guide & cleaner welcome",
            summary = "Simplified the welcome screen blurb and added a full Supported Formats breakdown in Settings right above App Version."
        ),
        AppReleaseNote(
            version = "1.6.0",
            title = "Instant dictionary & StarDict support",
            summary = "Long-press any word while reading for an instant pop-up definition with part-of-speech badges (noun, verb, etc.). Supports offline StarDict (.ifo/.idx/.dict or .dict.dz) packs plus free online fallback and caching."
        ),
        AppReleaseNote(
            version = "1.5.1",
            title = "Chapter label & comic progress bar",
            summary = "Prefixed bare numeric and Roman-numeral chapter headers with Chapter, and added a persistent bottom progress pill while reading comics."
        ),
        AppReleaseNote(
            version = "1.5.0",
            title = "Bookcase rename & folder refresh",
            summary = "Renamed Shelves to Bookcase throughout the app and added quick refresh buttons to Library, Bookcase, and Settings top bars."
        ),
        AppReleaseNote(
            version = "1.4.3",
            title = "Empty library copy & changelog dialog",
            summary = "Simplified the empty library message and moved release history into a scrollable dialog in Settings."
        ),
        AppReleaseNote(
            version = "1.4.2",
            title = "Semantic versioning & app info",
            summary = "Adopted MAJOR.MINOR.PATCH numbering, added this version section with changelog in Settings, and synced network headers to BuildConfig."
        ),
        AppReleaseNote(
            version = "1.4.1",
            title = "Code audit, size optimization & benchmarks",
            summary = "Consolidated shared format helpers, removed unused code, tightened R8 keep rules, added English-only locale filtering, and benchmarked core paths."
        ),
        AppReleaseNote(
            version = "1.4.0",
            title = "Comic EPUB & expanded formats",
            summary = "Added fixed-layout and image-heavy comic EPUB support (with RTL progression) plus MOBI, PRC, AZW, AZW3, PDB, FBZ, DOCX, ODT, and KEPUB support."
        ),
        AppReleaseNote(
            version = "1.3.1",
            title = "Search reliability & exact pagination",
            summary = "Fixed free book search timeouts with an OPDS fallback and replaced word-count pagination with exact screen-fitting page layout."
        ),
        AppReleaseNote(
            version = "1.3.0",
            title = "Multi-category library filtering",
            summary = "Added multi-category tags on books, combined multi-facet filtering in the library, and replaced the free books label with a search icon."
        ),
        AppReleaseNote(
            version = "1.2.0",
            title = "Color themes & free book discovery",
            summary = "Added Sage, Sky, Dusk, and Forest themes, refined cover screen copy, and integrated Project Gutenberg search via Gutendex."
        ),
        AppReleaseNote(
            version = "1.1.1",
            title = "Code cleanup & footprint pass",
            summary = "Refactored reader modules to reduce app size and remove redundancy."
        ),
        AppReleaseNote(
            version = "1.1.0",
            title = "Portrait single-page & clean library",
            summary = "Displayed single pages on unfolded portrait screens while keeping landscape split view, and removed bundled starter books and shelves."
        ),
        AppReleaseNote(
            version = "1.0.0",
            title = "Initial release",
            summary = "Offline-first e-book and comic reader with shelves, bookmarks, EPUB/PDF/CBZ/CBT/FB2/TXT support, foldable layouts, and optional Google sync."
        )
    )
}
