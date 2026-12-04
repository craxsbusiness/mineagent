package com.currychawal.ui.theme

import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Curry Chawal color tokens
//
// Light: warm ivory background, deep coffee-brown primary ink, saffron
// accent, muted curry-orange secondary, warm neutrals.
// Dark:  espresso background, dark warm-brown surfaces, warm cream text,
// saffron accent.
// ---------------------------------------------------------------------------

// Shared brand inks ----------------------------------------------------------
val CoffeeBrown = Color(0xFF493326)      // primary ink (light)
val EspressoBrown = Color(0xFF2E1F14)    // darkest warm brown, on-*Container
val SaffronAccent = Color(0xFFD99A32)    // brand accent (both themes)
val MutedCurryOrange = Color(0xFFB96B2F) // muted curry (light secondary)

// Light theme ---------------------------------------------------------------
val IvoryBackground = Color(0xFFF8F5EF)  // warm ivory page background
val WarmSurface = Color(0xFFFFFDF8)      // elevated surface
val BeigeVariant = Color(0xFFEDE5D8)     // surfaceVariant
val BeigeSurfaceContainer = Color(0xFFF1EBDE)
val WarmText = Color(0xFF2E2620)         // primary text
val WarmTextMuted = Color(0xFF6B5D4F)    // secondary / muted text
val SaffronTint = Color(0xFFF5E0B8)      // light saffron container
val CurrySaffronMuted = Color(0xFFF2D9A6)
val ChiliRed = Color(0xFFA83232)         // error (warm red)

// Dark theme ----------------------------------------------------------------
val EspressoBackground = Color(0xFF1A140F)
val DarkWarmBrownSurface = Color(0xFF241B13)
val CoffeeBrownDark = Color(0xFF3D2C1E)
val CoffeeSurfaceVariant = Color(0xFF3A2D22)
val MutedCurryOrangeDark = Color(0xFFC98143)
val WarmCream = Color(0xFFF1E8D7)        // primary text on dark
val MutedCream = Color(0xFFC9BBA4)       // muted text on dark
val ChiliRedDark = Color(0xFFE0705E)

// Surfaces that are theme-stable (logo, illustration contexts)
val LogoTileCream = Color(0xFFF6F1E7)
val LogoTileBorder = Color(0xFFE5DCCB)
