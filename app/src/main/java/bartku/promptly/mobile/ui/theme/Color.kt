package bartku.promptly.mobile.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Brand palette derived from the supplied Promptly logo and the approved mockup.
internal val Navy950 = Color(0xFF0B1220)
internal val Navy900 = Color(0xFF10151E)
internal val Navy800 = Color(0xFF171F2C)
internal val Navy700 = Color(0xFF202C3D)
internal val Navy600 = Color(0xFF24354B)
internal val OutlineDark = Color(0xFF5B6E89)
internal val LineDark = Color(0xFF34445B)
internal val Blue = Color(0xFF3988F5)
internal val BlueSoft = Color(0xFF1D3554)
internal val BluePale = Color(0xFF68AAFF)
internal val TextDark = Color(0xFFF1F5FB)
internal val MutedDark = Color(0xFF9BAAC0)
internal val MenuDanger = Color(0xFFC62828)

internal val LightBackground = Color(0xFFF6F8FC)
internal val LightSurface = Color(0xFFFFFFFF)
internal val LightBlue = Color(0xFF1565D8)
internal val LightBlueContainer = Color(0xFFD6E6FF)
internal val LightOnBlueContainer = Color(0xFF062B5A)
internal val LightSecondaryContainer = Color(0xFFDCE9FF)
internal val LightOnSecondaryContainer = Color(0xFF0B2A4D)
internal val LightOutline = Color(0xFF7A8BA3)
internal val LightLine = Color(0xFFCBD8E8)
internal val LightText = Color(0xFF101828)
internal val LightMuted = Color(0xFF4A5A70)

val PromptlyLightColors = lightColorScheme(
    primary = LightBlue,
    onPrimary = Color.White,
    primaryContainer = LightBlueContainer,
    onPrimaryContainer = LightOnBlueContainer,
    inversePrimary = BluePale,
    secondary = LightBlue,
    onSecondary = Color.White,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = Color(0xFF3E5C82),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE2ECFF),
    onTertiaryContainer = Color(0xFF10233B),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFE3EAF4),
    onSurfaceVariant = LightMuted,
    surfaceTint = LightBlue,
    inverseSurface = Color(0xFF1B2431),
    inverseOnSurface = TextDark,
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    outline = LightOutline,
    outlineVariant = LightLine,
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDCE4EF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFCFE),
    surfaceContainer = Color(0xFFF1F5FB),
    surfaceContainerHigh = Color(0xFFE9EFF8),
    surfaceContainerHighest = Color(0xFFE1E9F4),
)

val PromptlyDarkColors = darkColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = BlueSoft,
    onPrimaryContainer = Color(0xFFDCEAFF),
    inversePrimary = LightBlue,
    secondary = BluePale,
    onSecondary = Navy950,
    secondaryContainer = Navy600,
    onSecondaryContainer = Color(0xFFDCEAFF),
    tertiary = Color(0xFF9FC5F2),
    onTertiary = Navy950,
    tertiaryContainer = Color(0xFF2A3E56),
    onTertiaryContainer = Color(0xFFDCEAFF),
    background = Navy900,
    onBackground = TextDark,
    surface = Navy800,
    onSurface = TextDark,
    surfaceVariant = Navy700,
    onSurfaceVariant = MutedDark,
    surfaceTint = Blue,
    inverseSurface = TextDark,
    inverseOnSurface = Navy900,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = OutlineDark,
    outlineVariant = LineDark,
    scrim = Color.Black,
    surfaceBright = Color(0xFF263447),
    surfaceDim = Color(0xFF0B1017),
    surfaceContainerLowest = Color(0xFF0D1219),
    surfaceContainerLow = Color(0xFF131A24),
    surfaceContainer = Navy800,
    surfaceContainerHigh = Color(0xFF1B2431),
    surfaceContainerHighest = Navy700,
)
