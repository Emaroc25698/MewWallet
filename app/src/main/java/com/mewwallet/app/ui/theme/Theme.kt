package com.mewwallet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mewwallet.app.R
import com.mewwallet.app.data.repository.ThemeChoice

object MewColors {
    val Pink = Color(0xFFE9A0B9); val Rose = Color(0xFF92536D); val SoftPink = Color(0xFFFFF0F5); val Cream = Color(0xFFFFF9F4)
    val Mint = Color(0xFFA8D5BA); val Lavender = Color(0xFFC9B8E8); val Gold = Color(0xFFE8B65B); val Text = Color(0xFF49343D)
    val DarkBackground = Color(0xFF211A20); val DarkCard = Color(0xFF30252D)
}

/** The brand green and rose are used for shapes; text uses darker/lighter partners that reach 4.5:1 contrast. */
data class Extra(val income: Color, val expense: Color, val incomeText: Color, val expenseText: Color, val warning: Color, val heroStart: Color, val heroEnd: Color, val dark: Boolean, val animate: Boolean, val sweet: Boolean)

val LocalExtra = staticCompositionLocalOf { Extra(Color.Green, Color.Red, Color.Green, Color.Red, Color.Yellow, Color.White, Color.White, false, true, true) }

/** Two-language text without a rebuild of the Activity. Thai is the primary language. */
object Lang { var english by mutableStateOf(false) }
fun t(thai: String, english: String): String = if (Lang.english) english else thai

private val noto = FontFamily(Font(R.font.noto_sans_thai_regular, FontWeight.Normal), Font(R.font.noto_sans_thai_medium, FontWeight.Medium), Font(R.font.noto_sans_thai_bold, FontWeight.Bold))

// Thai needs tall lines: vowels and tone marks stack above and below the letters.
private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = noto, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)
private val type = Typography(
    displaySmall = style(36, 50, FontWeight.Bold), headlineMedium = style(26, 38, FontWeight.Bold), headlineSmall = style(22, 33, FontWeight.Bold),
    titleLarge = style(19, 29, FontWeight.Bold), titleMedium = style(16, 25, FontWeight.Medium), titleSmall = style(14, 22, FontWeight.Medium),
    bodyLarge = style(16, 26), bodyMedium = style(14, 23), bodySmall = style(12, 19),
    labelLarge = style(14, 22, FontWeight.Medium), labelMedium = style(12, 19, FontWeight.Medium), labelSmall = style(11, 17, FontWeight.Medium),
)

/** Money lines up in columns because every digit has the same width. */
val TextStyle.money: TextStyle get() = copy(fontFeatureSettings = "tnum")

private fun light(primary: Color, container: Color, background: Color, surfaceVariant: Color): ColorScheme = lightColorScheme(
    primary = primary, onPrimary = Color.White, primaryContainer = container, onPrimaryContainer = MewColors.Text, secondary = primary, onSecondary = Color.White,
    secondaryContainer = container, onSecondaryContainer = MewColors.Text, tertiary = primary, background = background, onBackground = MewColors.Text, surface = Color.White, onSurface = MewColors.Text,
    surfaceVariant = surfaceVariant, onSurfaceVariant = Color(0xFF7A646E), outline = Color(0xFFC9B4BD), outlineVariant = Color(0xFFEBDDE3), error = Color(0xFFB4465C), onError = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = surfaceVariant,
)

private val dark = darkColorScheme(
    primary = MewColors.Pink, onPrimary = Color(0xFF3A1D2A), primaryContainer = Color(0xFF55394A), onPrimaryContainer = Color(0xFFFFE3EC), secondary = MewColors.Lavender, onSecondary = Color(0xFF2B2140),
    secondaryContainer = Color(0xFF4A3A46), onSecondaryContainer = Color(0xFFFFE3EC), background = MewColors.DarkBackground, onBackground = Color(0xFFF6E9EF), surface = MewColors.DarkCard, onSurface = Color(0xFFF6E9EF),
    surfaceVariant = Color(0xFF41333D), onSurfaceVariant = Color(0xFFCDB8C3), outline = Color(0xFF7D6873), outlineVariant = Color(0xFF4C3C47), error = Color(0xFFF2A3B1), onError = Color(0xFF4A1521),
    surfaceContainerLowest = MewColors.DarkBackground, surfaceContainerLow = MewColors.DarkCard, surfaceContainer = MewColors.DarkCard, surfaceContainerHigh = MewColors.DarkCard, surfaceContainerHighest = Color(0xFF41333D),
)

@Composable
fun MewTheme(choice: ThemeChoice, animate: Boolean, sweet: Boolean, content: @Composable () -> Unit) {
    val isDark = choice == ThemeChoice.DARK || (choice == ThemeChoice.SYSTEM && isSystemInDarkTheme())
    val scheme = when {
        isDark -> dark
        choice == ThemeChoice.MINT -> light(Color(0xFF2F6B4C), Color(0xFFD5EDDE), Color(0xFFF3FAF5), Color(0xFFE6F3EA))
        choice == ThemeChoice.LAVENDER -> light(Color(0xFF6B5396), Color(0xFFE6DCF6), Color(0xFFF8F5FD), Color(0xFFEFE9F9))
        choice == ThemeChoice.CREAM -> light(Color(0xFF80583F), Color(0xFFF6E3D3), MewColors.Cream, Color(0xFFF8EEE5))
        else -> light(MewColors.Rose, Color(0xFFFBDCE6), MewColors.Cream, MewColors.SoftPink)
    }
    val extra = if (isDark) Extra(Color(0xFF329B72), Color(0xFFD96B80), Color(0xFF7FD3AE), Color(0xFFF2A3B1), MewColors.Gold, Color(0xFF6B4357), Color(0xFF43324A), true, animate, sweet)
    else Extra(Color(0xFF329B72), Color(0xFFD96B80), Color(0xFF23774F), Color(0xFFB4465C), MewColors.Gold, when (choice) {
        ThemeChoice.MINT -> Color(0xFFBFE3CC); ThemeChoice.LAVENDER -> Color(0xFFD9CBF1); ThemeChoice.CREAM -> Color(0xFFF7DFCB); else -> Color(0xFFF7C6D6)
    }, when (choice) { ThemeChoice.MINT -> Color(0xFFE6F5EB); ThemeChoice.LAVENDER -> Color(0xFFF1EAFB); ThemeChoice.CREAM -> Color(0xFFFFF3E6); else -> Color(0xFFFFE9E2) }, false, animate, sweet)
    CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(30.dp))) {
            // Text outside cards would otherwise stay black, also on the dark background.
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
