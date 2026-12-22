package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Minimal High-Contrast Editorial Palette — Paper (Light)
val PaperBackground = Color(0xFFFAFAFA)
val PaperSurface = Color(0xFFF1F1F3)
val PaperSurfaceHigh = Color(0xFFE7E7EB)
val PaperSurfaceLowest = Color(0xFFFFFFFF)
val PaperInk = Color(0xFF111113)
val PaperInkMuted = Color(0xFF4A4A52)
val PaperOutline = Color(0xFFCCCCCC)
val PaperOutlineVariant = Color(0xFFE2E2E6)
val PrimaryLight = Color(0xFF18181B)
val PrimaryContainerLight = Color(0xFFE4E4E7)
val OnPrimaryContainerLight = Color(0xFF111113)
val SecondaryLight = Color(0xFF3F3F46)
val SecondaryContainerLight = Color(0xFFECECEF)
val OnSecondaryContainerLight = Color(0xFF18181B)

// Warm Sepia reading surface (high-contrast ink on matte parchment)
val SepiaBackground = Color(0xFFF4EBDC)
val SepiaSurface = Color(0xFFEAE0CE)
val SepiaInk = Color(0xFF231A11)
val SepiaInkMuted = Color(0xFF4E3E2E)
val SepiaAccent = Color(0xFF5C3D1E)

// Night (Calm Neutral Charcoal — zero harsh color cast)
val NightBackground = Color(0xFF111214)
val NightSurface = Color(0xFF191A1E)
val NightSurfaceHigh = Color(0xFF222429)
val NightSurfaceLowest = Color(0xFF0A0B0D)
val NightInk = Color(0xFFF4F4F5)
val NightInkMuted = Color(0xFFA8AAB3)
val NightOutline = Color(0xFF3A3C44)
val NightOutlineVariant = Color(0xFF26282E)
val PrimaryDark = Color(0xFFF4F4F5)
val OnPrimaryDark = Color(0xFF111214)
val PrimaryContainerDark = Color(0xFF2B2D33)
val OnPrimaryContainerDark = Color(0xFFF4F4F5)
val SecondaryDark = Color(0xFFD4D4D8)
val SecondaryContainerDark = Color(0xFF24262B)
val OnSecondaryContainerDark = Color(0xFFF4F4F5)

// AMOLED Pure Black Night surface
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF0E0E10)
val AmoledSurfaceHigh = Color(0xFF18181B)
val AmoledInk = Color(0xFFF5F5F7)
val AmoledInkMuted = Color(0xFFB0B2BA)
val AmoledOutlineVariant = Color(0xFF232429)

// Sage (soft light green paper)
val SageBackground = Color(0xFFEEF3EE)
val SageSurface = Color(0xFFE3EBE3)
val SageInk = Color(0xFF17221B)
val SageInkMuted = Color(0xFF3F5246)
val SageAccent = Color(0xFF2A5C45)

// Sky (crisp daylight slate-blue tint)
val SkyBackground = Color(0xFFEDF2F7)
val SkySurface = Color(0xFFE1E9F2)
val SkyInk = Color(0xFF141D28)
val SkyInkMuted = Color(0xFF3F4E62)
val SkyAccent = Color(0xFF254D78)

// Dusk (calm deep slate-navy dark)
val DuskBackground = Color(0xFF131922)
val DuskSurface = Color(0xFF1B2330)
val DuskSurfaceHigh = Color(0xFF242E3F)
val DuskInk = Color(0xFFEDF1F7)
val DuskInkMuted = Color(0xFFA0AEC0)
val DuskOutline = Color(0xFF324055)
val DuskAccent = Color(0xFF9AC0E8)

// Forest (calm deep pine-charcoal dark)
val ForestBackground = Color(0xFF111A16)
val ForestSurface = Color(0xFF18241F)
val ForestSurfaceHigh = Color(0xFF21312A)
val ForestInk = Color(0xFFEBF2EE)
val ForestInkMuted = Color(0xFF9CB0A5)
val ForestOutline = Color(0xFF2E433A)
val ForestAccent = Color(0xFF95CFAF)

// Restrained shelf tag dots (small muted editorial markers, never loud UI fills)
val ShelfAmber = Color(0xFFB8763A)
val ShelfSage = Color(0xFF3E7B67)
val ShelfSlate = Color(0xFF4E6287)
val ShelfTerracotta = Color(0xFFA8524A)
val ShelfPlum = Color(0xFF6E537F)
val ShelfInk = Color(0xFF3A3C44)

val ErrorLight = Color(0xFFB3261E)
val ErrorDark = Color(0xFFF2B8B5)
val SuccessSage = Color(0xFF2E7D5E)

// Muted editorial book-cloth palettes (base, shade, accent) shared by Compose cards and outer screen
object CoverGradientPalettes {
    val hexPalettes: List<IntArray> = listOf(
        // Charcoal Slate
        intArrayOf(0xFF1F242B.toInt(), 0xFF14181D.toInt(), 0xFF2B313A.toInt(), 0xFFD4D8DF.toInt()),
        // Deep Umber
        intArrayOf(0xFF332620.toInt(), 0xFF211814.toInt(), 0xFF42322A.toInt(), 0xFFE6D5C7.toInt()),
        // Pine Cloth
        intArrayOf(0xFF1E2E29.toInt(), 0xFF131E1B.toInt(), 0xFF283D36.toInt(), 0xFFCDE0D8.toInt()),
        // Oxford Navy
        intArrayOf(0xFF1E2638.toInt(), 0xFF131926.toInt(), 0xFF29334A.toInt(), 0xFFCDD6E8.toInt()),
        // Muted Oxblood
        intArrayOf(0xFF3A2024.toInt(), 0xFF261417.toInt(), 0xFF4B2A2F.toInt(), 0xFFE8CDD1.toInt()),
        // Graphite Linen
        intArrayOf(0xFF262629.toInt(), 0xFF18181A.toInt(), 0xFF333337.toInt(), 0xFFDDDDE2.toInt())
    )

    fun baseColorForBook(coverDrawableKey: String?, bookKey: String): Int =
        hexPalettes[indexForBook(coverDrawableKey, bookKey)][0]

    fun indexForBook(coverDrawableKey: String?, bookKey: String): Int = when (coverDrawableKey) {
        "cover_atlas" -> 3
        "cover_comic" -> 4
        "cover_botany" -> 2
        else -> {
            val hash = bookKey.hashCode()
            val nonNeg = if (hash == Int.MIN_VALUE) 0 else kotlin.math.abs(hash)
            nonNeg % hexPalettes.size
        }
    }
}
