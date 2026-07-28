package cn.yebing.sweetvideo.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val SweetBlue = Color(0xFF15559A)
val SweetBrightBlue = Color(0xFF0A59F7)
val SweetLightBackground = Color(0xFFF0F0F0)
val SweetDarkBackground = Color(0xFF202020)
val SweetLightCard = Color(0xFFFFFFFF)
val SweetDarkCard = Color(0xFF303030)
val SweetText = Color(0xFF202020)
val SweetTextDark = Color(0xFFF2F2F2)
val SweetTag = Color(0xFFE9B870)

private val lightColors = lightColorScheme(
    primary = SweetBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E7FF),
    onPrimaryContainer = Color(0xFF001B3D),
    background = SweetLightBackground,
    onBackground = SweetText,
    surface = SweetLightCard,
    onSurface = SweetText,
    surfaceVariant = Color(0xFFE7E7E7),
    onSurfaceVariant = Color(0xFF5D5D5D),
    outline = Color(0xFFD0D0D0)
)

private val darkColors = darkColorScheme(
    primary = Color(0xFF9FC7FF),
    onPrimary = Color(0xFF00315F),
    primaryContainer = Color(0xFF104B82),
    onPrimaryContainer = Color(0xFFD3E5FF),
    background = SweetDarkBackground,
    onBackground = SweetTextDark,
    surface = SweetDarkCard,
    onSurface = SweetTextDark,
    surfaceVariant = Color(0xFF3B3B3B),
    onSurfaceVariant = Color(0xFFC7C7C7),
    outline = Color(0xFF555555)
)

@Composable
fun SweetVideoTheme(
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit
) {
    val useDark = darkTheme ?: isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (useDark) darkColors else lightColors,
        typography = MaterialTheme.typography.copy(
            titleLarge = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            ),
            titleMedium = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            ),
            bodyLarge = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp
            )
        ),
        content = content
    )
}
