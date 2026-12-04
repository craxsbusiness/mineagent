package com.currychawal.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp

/**
 * Spacing, radius, duration and icon-size tokens.
 *
 * The system is intentionally compact: 4dp base grid, one mid radius
 * (8dp) and one generous radius (16dp), short material durations. No
 * oversized cards or over-rounded styling.
 */
@Immutable
object Dimens {
    // Spacing — 4dp grid
    const val SpaceXs = 4
    const val SpaceSm = 8
    const val SpaceMd = 12
    const val SpaceLg = 16
    const val SpaceXl = 24
    const val Space2Xl = 32

    // Corner radii
    const val RadiusSm = 6
    const val RadiusMd = 8
    const val RadiusLg = 12
    const val RadiusXl = 16

    // Elevation (dp) — restrained
    const val ElevationNone = 0
    const val ElevationRaised = 2
    const val ElevationDialog = 6

    // Icon sizes (dp)
    const val IconToolbar = 24
    const val IconList = 20
    const val IconInline = 16
    const val IconLogoLarge = 88
    const val IconLogoMedium = 48

    // Chat layout
    const val ChatBubbleMaxWidthFraction = 0.86f
    const val ComposerMinHeight = 48
    const val ComposerMaxHeight = 160
}

/**
 * Material motion durations (ms), compact scale.
 */
@Immutable
object Durations {
    const val Fast = 100
    const val Normal = 200
    const val Slow = 300
}

fun Int.dp(): Dp = Dp(toFloat())
