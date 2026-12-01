package com.aipos.aipospm.ui.theme

import androidx.compose.ui.graphics.Color

// ─────────────────────────────────────────────────────────────
// AIPOS Material 3 Security Palette
//
// Complete Material 3 / Material You tonal surface hierarchy:
//   Primary   -> Deep / Luminous Teal (trust, encryption, safety)
//   Secondary -> Soft Indigo Accent   (vault keys & developer credentials)
//   Tertiary  -> Warm Gold / Amber    (favorites & 2FA TOTP highlights)
// ─────────────────────────────────────────────────────────────

// ── Light Theme ──────────────────────────────────────────────

val PrimaryLight = Color(0xFF0F766E)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFCCFBF1)
val OnPrimaryContainerLight = Color(0xFF115E59)

val SecondaryLight = Color(0xFF4F46E5)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFE0E7FF)
val OnSecondaryContainerLight = Color(0xFF3730A3)

val TertiaryLight = Color(0xFFB45309)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFFEF3C7)
val OnTertiaryContainerLight = Color(0xFF78350F)

val ErrorLight = Color(0xFFB91C1C)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFEE2E2)
val OnErrorContainerLight = Color(0xFF7F1D1D)

// Crisp Slate Surface Container Ramp (Light)
val BackgroundLight = Color(0xFFF8FAFC)
val OnBackgroundLight = Color(0xFF0F172A)
val SurfaceLight = Color(0xFFF8FAFC)
val OnSurfaceLight = Color(0xFF0F172A)
val SurfaceVariantLight = Color(0xFFE2E8F0)
val OnSurfaceVariantLight = Color(0xFF475569)
val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFFFFFFF)
val SurfaceContainerLight = Color(0xFFF1F5F9)
val SurfaceContainerHighLight = Color(0xFFE8EEF5)
val SurfaceContainerHighestLight = Color(0xFFE2E8F0)
val OutlineLight = Color(0xFF94A3B8)
val OutlineVariantLight = Color(0xFFCBD5E1)

// ── Dark Theme ───────────────────────────────────────────────

val PrimaryDark = Color(0xFF2DD4BF)
val OnPrimaryDark = Color(0xFF003735)
val PrimaryContainerDark = Color(0xFF114B4E)
val OnPrimaryContainerDark = Color(0xFF99F6E4)

val SecondaryDark = Color(0xFF818CF8)
val OnSecondaryDark = Color(0xFF1E1B4B)
val SecondaryContainerDark = Color(0xFF312E81)
val OnSecondaryContainerDark = Color(0xFFC7D2FE)

val TertiaryDark = Color(0xFFFBBF24)
val OnTertiaryDark = Color(0xFF451A03)
val TertiaryContainerDark = Color(0xFF5C2808)
val OnTertiaryContainerDark = Color(0xFFFDE68A)

val ErrorDark = Color(0xFFF87171)
val OnErrorDark = Color(0xFF450A0A)
val ErrorContainerDark = Color(0xFF5C1515)
val OnErrorContainerDark = Color(0xFFFECACA)

// Deep Obsidian Surface Container Ramp (Dark)
val BackgroundDark = Color(0xFF0B0F19)
val OnBackgroundDark = Color(0xFFF1F5F9)
val SurfaceDark = Color(0xFF0B0F19)
val OnSurfaceDark = Color(0xFFF1F5F9)
val SurfaceVariantDark = Color(0xFF1F2937)
val OnSurfaceVariantDark = Color(0xFF9CA3AF)
val SurfaceContainerLowestDark = Color(0xFF070A12)
val SurfaceContainerLowDark = Color(0xFF141C2B)
val SurfaceContainerDark = Color(0xFF192234)
val SurfaceContainerHighDark = Color(0xFF1F2A3F)
val SurfaceContainerHighestDark = Color(0xFF26334D)
val OutlineDark = Color(0xFF4B5563)
val OutlineVariantDark = Color(0xFF273244)

// ── WCAG-AA Verified Semantic Security Colors ────────────────
// Prefer MaterialTheme.semanticColors in composables so Light & Dark contrast adapts automatically.
val SuccessLight = Color(0xFF047857)
val SuccessContainerLight = Color(0xFFD1FAE5)
val OnSuccessContainerLight = Color(0xFF064E3B)

val WarningLight = Color(0xFFB45309)
val WarningContainerLight = Color(0xFFFEF3C7)
val OnWarningContainerLight = Color(0xFF78350F)

val DangerLight = Color(0xFFB91C1C)
val DangerContainerLight = Color(0xFFFEE2E2)
val OnDangerContainerLight = Color(0xFF7F1D1D)

val SuccessDark = Color(0xFF34D399)
val SuccessContainerDark = Color(0xFF064E3B)
val OnSuccessContainerDark = Color(0xFFA7F3D0)

val WarningDark = Color(0xFFFBBF24)
val WarningContainerDark = Color(0xFF5C2808)
val OnWarningContainerDark = Color(0xFFFDE68A)

val DangerDark = Color(0xFFF87171)
val DangerContainerDark = Color(0xFF5C1515)
val OnDangerContainerDark = Color(0xFFFECACA)

// Legacy aliases retained for non-themed callers; new UI uses MaterialTheme.semanticColors
val SecurityGreen = SuccessLight
val WarningAmber = WarningLight
val DangerRed = DangerLight
