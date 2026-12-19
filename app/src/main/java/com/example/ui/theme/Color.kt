package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Ultra-Clean Modern Minimal Light Palette (Alabaster Canvas & Refined Deep Emerald)
val ForestInk = Color(0xFF194A3D)
val ForestInkDeep = Color(0xFF0E2E26)
val ForestMintContainer = Color(0xFFDDF0E8)
val ForestOnContainer = Color(0xFF0B2920)

val AntiqueBrass = Color(0xFF8F5D2E)
val AntiqueBrassContainer = Color(0xFFF6E9DA)
val AntiqueBrassOnContainer = Color(0xFF3A220A)

val SlateCobalt = Color(0xFF2F5E7E)
val SlateCobaltContainer = Color(0xFFDFEEF8)
val SlateCobaltOnContainer = Color(0xFF0E293B)

val PaperBackground = Color(0xFFF9F8F5)
val PaperSurface = Color(0xFFFFFFFF)
val PaperSurfaceLow = Color(0xFFF2F1EC)
val PaperSurfaceContainer = Color(0xFFEBE9E2)
val PaperSurfaceHigh = Color(0xFFE3E0D8)
val InkPrimary = Color(0xFF161B18)
val InkSecondary = Color(0xFF5D6762)
val ArchivalOutline = Color(0xFFD4D0C6)
val ArchivalRuleLine = Color(0xFFE9E6DF)

val AcademicError = Color(0xFFB3261E)
val AcademicErrorContainer = Color(0xFFFCEAE8)

// Ultra-Clean Modern Minimal Dark Palette (Obsidian Slate & Luminous Seafoam)
val DarkBackground = Color(0xFF111513)
val DarkSurface = Color(0xFF181E1B)
val DarkSurfaceLow = Color(0xFF202824)
val DarkSurfaceContainer = Color(0xFF26302B)
val DarkSurfaceHigh = Color(0xFF2F3B35)
val DarkPrimary = Color(0xFF86D6BC)
val DarkOnPrimary = Color(0xFF07261C)
val DarkPrimaryContainer = Color(0xFF1A4639)
val DarkOnPrimaryContainer = Color(0xFFD2F3E7)
val DarkSecondary = Color(0xFFE4B884)
val DarkOnSecondary = Color(0xFF3B2207)
val DarkSecondaryContainer = Color(0xFF4F3213)
val DarkOnSecondaryContainer = Color(0xFFFCE4C7)
val DarkTertiary = Color(0xFF9AC5E4)
val DarkOnTertiary = Color(0xFF0C2B40)
val DarkTertiaryContainer = Color(0xFF1F425B)
val DarkOnTertiaryContainer = Color(0xFFD6ECFC)
val DarkInkPrimary = Color(0xFFEFF1EE)
val DarkInkSecondary = Color(0xFF9FA9A3)
val DarkOutline = Color(0xFF39453F)
val DarkRuleLine = Color(0xFF26302B)

@Immutable
data class SemanticChipColors(
    val synonymBg: Color,
    val synonymText: Color,
    val synonymBorder: Color,
    val antonymBg: Color,
    val antonymText: Color,
    val antonymBorder: Color,
    val collocationBg: Color,
    val collocationText: Color,
    val collocationBorder: Color,
    val wordFamilyBg: Color,
    val wordFamilyText: Color,
    val masteryNewBg: Color,
    val masteryNewText: Color,
    val masteryLearningBg: Color,
    val masteryLearningText: Color,
    val masteryMasteredBg: Color,
    val masteryMasteredText: Color
)

val LightSemanticChipColors = SemanticChipColors(
    synonymBg = Color(0xFFE9F5EF),
    synonymText = Color(0xFF17593C),
    synonymBorder = Color(0xFFC8E6D5),
    antonymBg = Color(0xFFFCEEEB),
    antonymText = Color(0xFF9E2B2B),
    antonymBorder = Color(0xFFF3CECB),
    collocationBg = Color(0xFFFAF3E6),
    collocationText = Color(0xFF704A17),
    collocationBorder = Color(0xFFEBDCBF),
    wordFamilyBg = Color(0xFFEDF3F8),
    wordFamilyText = Color(0xFF244C69),
    masteryNewBg = Color(0xFFEEF1EC),
    masteryNewText = Color(0xFF4B5853),
    masteryLearningBg = Color(0xFFFEF4D2),
    masteryLearningText = Color(0xFF8F450F),
    masteryMasteredBg = Color(0xFFE2F8EA),
    masteryMasteredText = Color(0xFF166534)
)

val DarkSemanticChipColors = SemanticChipColors(
    synonymBg = Color(0xFF173527),
    synonymText = Color(0xFF9EE4BF),
    synonymBorder = Color(0xFF26533E),
    antonymBg = Color(0xFF3B1D1F),
    antonymText = Color(0xFFF8B6B6),
    antonymBorder = Color(0xFF632F33),
    collocationBg = Color(0xFF342916),
    collocationText = Color(0xFFF2CF94),
    collocationBorder = Color(0xFF564323),
    wordFamilyBg = Color(0xFF1B3040),
    wordFamilyText = Color(0xFFADD3EE),
    masteryNewBg = Color(0xFF28312D),
    masteryNewText = Color(0xFFC2CBC6),
    masteryLearningBg = Color(0xFF3F3014),
    masteryLearningText = Color(0xFFFAD27A),
    masteryMasteredBg = Color(0xFF163A26),
    masteryMasteredText = Color(0xFF8EE3B0)
)

val LocalSemanticChipColors = staticCompositionLocalOf { LightSemanticChipColors }
