package io.github.mattstaib.kartenscanner

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Design tokens. Screens take colours, text styles, shapes and spacing from here (mostly through
 * MaterialTheme), never as raw numbers. The rules for where buttons go are in DESIGN.md.
 */

// ---- Colours ----
// The app is always light (cream), also when the phone is in dark mode: a deliberate brand choice.

val Cream = Color(0xFFFFF7E8)
val Ink = Color(0xFF1F2340)
val InkSoft = Color(0xFF6B6F8A)
val Brand = Color(0xFF3E63DD)
val Danger = Color(0xFFD93D42)
private val Sand = Color(0xFFF1E9D8)

/** Brand extras beyond the Material roles. */
val Gold = Color(0xFFFFB224)
/** Gold that stays readable as text on white (treasure prices). */
val GoldText = Color(0xFFB86E00)
/** Behind the camera before it starts. */
val Night = Color(0xFF14172B)
/** Under text and buttons that sit on the camera picture. */
val CameraScrim = Color.Black.copy(alpha = 0.55f)
/** Placeholder behind card pictures that are still loading. */
val CardPlaceholder = Color(0xFFE6E0D2)
/** The two sides of a trade. */
val GiveColor = Color(0xFFF76B15)
val GetColor = Color(0xFF30A46C)

private val AppColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE3FF),
    onPrimaryContainer = Color(0xFF14286B),
    // "Selected": navigation indicator, chips, segmented buttons.
    secondary = Gold,
    onSecondary = Ink,
    secondaryContainer = Color(0xFFFFE3A3),
    onSecondaryContainer = Ink,
    tertiary = GetColor,
    onTertiary = Color.White,
    background = Cream,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = InkSoft,
    // Panels, dialogs, sheets and the navigation bar are white on the cream background.
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Sand,
    outline = Color(0xFF8C8778),
    outlineVariant = Color(0xFFE3DAC7),
    error = Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFFE1E1),
    onErrorContainer = Color(0xFF6E0F12),
)

// ---- Type ----
// The Material type scale, a little larger and bolder than the default: the app is made for children.

private val AppTypography = Typography().let { d ->
    Typography(
        // Money: the collection's worth, a card's price.
        displaySmall = d.displaySmall.copy(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Black),
        // Screen titles, the price of the card just scanned.
        headlineMedium = d.headlineMedium.copy(fontWeight = FontWeight.Black),
        // Dialog titles, empty-state titles.
        headlineSmall = d.headlineSmall.copy(fontWeight = FontWeight.Black),
        // Top app bars, card names.
        titleLarge = d.titleLarge.copy(fontWeight = FontWeight.Black),
        // Section titles, names in lists.
        titleMedium = d.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
        titleSmall = d.titleSmall.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
        bodyLarge = d.bodyLarge.copy(fontSize = 17.sp, lineHeight = 24.sp),
        bodyMedium = d.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = d.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        // Buttons and chips.
        labelLarge = d.labelLarge.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
        // Navigation labels, tags.
        labelMedium = d.labelMedium.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold),
        labelSmall = d.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
    )
}

// ---- Shape ----

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), // small card thumbnails
    small = RoundedCornerShape(8.dp),      // card pictures
    medium = RoundedCornerShape(12.dp),    // list rows
    large = RoundedCornerShape(20.dp),     // panels and summary cards
    extraLarge = RoundedCornerShape(28.dp), // dialogs, sheets
)

// ---- Spacing: an 8 dp grid with 4 dp half steps ----

object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** Left and right margin of every screen. */
val Gutter = 16.dp

/** Height of the one main button of a screen. */
val PrimaryButtonHeight = 56.dp

@Composable
fun KartenTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppColors, typography = AppTypography, shapes = AppShapes, content = content)
}

// ---- Icons that the Material core icon set lacks ----

object AppIcons {
    val Camera: ImageVector = icon(
        "Camera",
        "M12 15.2a3.2 3.2 0 1 0 0-6.4 3.2 3.2 0 0 0 0 6.4z",
        "M9 2 7.17 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2h-3.17L15 2H9zm3 15c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5z",
    )

    /** A card with a second one behind it. */
    val Cards: ImageVector = icon(
        "Cards",
        "M6 3h10v2H6v13H4V5a2 2 0 0 1 2-2z",
        "M10 7h8a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z",
    )

    val Trade: ImageVector = icon("Trade", "M6.99 11 3 15l3.99 4v-3H14v-2H6.99v-3zM21 9l-4-4v3H10v2h7v3l4-4z")

    val Minus: ImageVector = icon("Minus", "M19 13H5v-2h14v2z")

    val Torch: ImageVector = icon(
        "Torch",
        "M6 2h12v3H6zM6 7v1l2 3v11h8V11l2-3V7H6zm6 8.5c-.83 0-1.5-.67-1.5-1.5s.67-1.5 1.5-1.5 1.5.67 1.5 1.5-.67 1.5-1.5 1.5z",
    )

    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            // Even-odd, so holes (the lens, the torch's dot) stay holes whatever way a path runs.
            paths.forEach { addPath(addPathNodes(it), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) }
        }.build()
}
