package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Brand Emerald — anchored to #077749 adaptive icon
val EmeraldPrimary = Color(0xFF077749)
val EmeraldPrimaryBright = Color(0xFF0B955C)
val EmeraldDarkPrimary = Color(0xFF4ADE80)
val EmeraldContainerLight = Color(0xFFD9F3E7)
val EmeraldOnContainerLight = Color(0xFF044429)
val EmeraldContainerDark = Color(0xFF0E3826)
val EmeraldOnContainerDark = Color(0xFFA7F3D0)

// Neutral Industrial Slate Surfaces
val LightCanvas = Color(0xFFF4F7F5)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEAF0EC)
val LightOutline = Color(0xFFD1DBD5)
val LightOutlineVariant = Color(0xFFE1E8E4)
val LightInk = Color(0xFF111C18)
val LightInkMuted = Color(0xFF4E6058)

val DarkCanvas = Color(0xFF0C1411)
val DarkSurface = Color(0xFF141F1B)
val DarkSurfaceVariant = Color(0xFF1C2B25)
val DarkOutline = Color(0xFF2D4038)
val DarkOutlineVariant = Color(0xFF21312A)
val DarkInk = Color(0xFFEBF2EE)
val DarkInkMuted = Color(0xFF9EB3A9)

// Accent Slate-Blue (Secondary)
val SlateSecondary = Color(0xFF335C67)
val SlateSecondaryContainer = Color(0xFFDCE9EC)
val SlateOnSecondaryContainer = Color(0xFF163239)

// Amber Highlight (Tertiary)
val AmberAccent = Color(0xFFB45309)
val AmberAccentDark = Color(0xFFFBBF24)

@Immutable
data class SemanticStatusPalette(
  val matchedText: Color,
  val matchedBg: Color,
  val matchedBorder: Color,
  val mismatchText: Color,
  val mismatchBg: Color,
  val mismatchBorder: Color,
  val mismatchCellBg: Color,
  val missingText: Color,
  val missingBg: Color,
  val missingBorder: Color,
  val extraText: Color,
  val extraBg: Color,
  val extraBorder: Color,
  val file1BadgeBg: Color,
  val file1BadgeText: Color,
  val file2BadgeBg: Color,
  val file2BadgeText: Color,
)

val LightStatusPalette =
  SemanticStatusPalette(
    matchedText = Color(0xFF146C38),
    matchedBg = Color(0xFFDCFCE7),
    matchedBorder = Color(0xFF86EFAC),
    mismatchText = Color(0xFF9A4406),
    mismatchBg = Color(0xFFFEF3C7),
    mismatchBorder = Color(0xFFFCD34D),
    mismatchCellBg = Color(0xFFFDE68A),
    missingText = Color(0xFF9F1239),
    missingBg = Color(0xFFFFE4E6),
    missingBorder = Color(0xFFFDA4AF),
    extraText = Color(0xFF1D4ED8),
    extraBg = Color(0xFFDBEAFE),
    extraBorder = Color(0xFF93C5FD),
    file1BadgeBg = Color(0xFF077749),
    file1BadgeText = Color(0xFFFFFFFF),
    file2BadgeBg = Color(0xFF1E3A5F),
    file2BadgeText = Color(0xFFFFFFFF),
  )

val DarkStatusPalette =
  SemanticStatusPalette(
    matchedText = Color(0xFF4ADE80),
    matchedBg = Color(0xFF103321),
    matchedBorder = Color(0xFF1E603B),
    mismatchText = Color(0xFFFCD34D),
    mismatchBg = Color(0xFF3A2607),
    mismatchBorder = Color(0xFF784E0E),
    mismatchCellBg = Color(0xFF4D3108),
    missingText = Color(0xFFFB7185),
    missingBg = Color(0xFF3E1019),
    missingBorder = Color(0xFF7F1D2E),
    extraText = Color(0xFF60A5FA),
    extraBg = Color(0xFF11264A),
    extraBorder = Color(0xFF1E4480),
    file1BadgeBg = Color(0xFF0F8E59),
    file1BadgeText = Color(0xFFFFFFFF),
    file2BadgeBg = Color(0xFF2B548A),
    file2BadgeText = Color(0xFFFFFFFF),
  )
