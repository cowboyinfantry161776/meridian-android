package me.grok.meridian.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import me.grok.meridian.R

val Ink = Color(0xFF141210)
val Surface = Color(0xFF1E1B17)
val Surface2 = Color(0xFF2A251F)
val Fg = Color(0xFFF4EFE6)
val Muted = Color(0xFFA3988C)
val Line = Color(0xFF3A332C)
val Accent = Color(0xFFE25B2A)
val AccentFg = Color(0xFF1A0E08)
val Paper = Color(0xFFEFE4CF)
val PaperInk = Color(0xFF1C1612)
val InkSoft = Color(0xFF6D6256)
val Rule = Color(0xFFD3C4AB)
val Cyber = Color(0xFF3B82F6)
val Down = Color(0xFF0F9D8A)
val Land = Color(0xFFE3D3B4)

val Newsreader = FontFamily(
    Font(R.font.newsreader, FontWeight.Normal),
    Font(R.font.newsreader, FontWeight.Medium),
    Font(R.font.newsreader, FontWeight.SemiBold),
    Font(R.font.newsreader, FontWeight.Bold),
)

val Outfit = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
)

private val Scheme = darkColorScheme(
    primary = Accent,
    onPrimary = AccentFg,
    background = Ink,
    onBackground = Fg,
    surface = Surface,
    onSurface = Fg,
    surfaceVariant = Surface2,
    onSurfaceVariant = Muted,
    outline = Line,
    secondary = Paper,
    onSecondary = PaperInk,
)

@Composable
fun MeridianTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        typography = MaterialTheme.typography.copy(
            displaySmall = TextStyle(fontFamily = Newsreader, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, color = Fg),
            headlineMedium = TextStyle(fontFamily = Newsreader, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, color = Fg),
            headlineSmall = TextStyle(fontFamily = Newsreader, fontWeight = FontWeight.Medium, fontSize = 20.sp, color = Fg),
            titleLarge = TextStyle(fontFamily = Newsreader, fontWeight = FontWeight.Medium, fontSize = 18.sp, color = Fg),
            bodyLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 16.sp, color = Fg),
            bodyMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = Fg),
            bodySmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Normal, fontSize = 12.sp, color = Muted),
            labelLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 14.sp),
            labelSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.2.sp),
        ),
        content = content,
    )
}
