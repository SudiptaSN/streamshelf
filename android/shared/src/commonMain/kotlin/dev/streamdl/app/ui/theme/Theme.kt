package dev.streamdl.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleThemeConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.streamdl.app.platform.Platform
import dev.streamdl.app.ui.common.onTv

/**
 * VeloDL Royal Obsidian palette: deep velvet midnight-navy canvas, brushed champagne gold primary,
 * subtle imperial sapphire ambient accents, frosted translucent glass cards, and crisp alabaster text.
 * TV keeps its dedicated [Stage] palette untouched.
 */
object Palette {
    private fun tone(phone: Color, tv: Color): Color = if (onTv) tv else phone
    private fun light(phone: Color, alpha: Float): Color = if (onTv) Stage.Paper.copy(alpha = alpha).compositeOver(Stage.Room) else phone

    /** Velvet obsidian-midnight base canvas. */
    val Ink get() = tone(Color(0xFF07090F), Stage.Room)
    /** Deep sapphire-obsidian secondary surface. */
    val Night get() = tone(Color(0xFF0D121E), Stage.Room)
    /** Raised frosted slate card / sheet surface. */
    val Slate get() = tone(Color(0xFF141B2B), Stage.Card)
    /** Highest elevated surface (snackbars, active menus, floating panels). */
    val SlateHigh get() = tone(Color(0xFF1D263A), Stage.Panel)

    /** Subtle cool-ivory hairline divider. */
    val Line get() = light(Color(0x1FE8EEF8), 0.2f)
    /** Refined cool-silver outline for inputs and outlined controls. */
    val Outline get() = light(Color(0x5299A8C6), 0.5f)

    /** Brushed champagne gold — restrained, editorial royal accent. */
    val Amber get() = tone(Color(0xFFE8C574), Stage.Lamp)
    /** Deep antique bronze tint for selected pills and indicators. */
    val AmberDeep get() = tone(Color(0xFF2B2210), Color(0xFF3A2A1D))
    /** Soft moonstone sapphire secondary accent (for subtle badges / highlights). */
    val Sapphire get() = tone(Color(0xFF83ABEA), Stage.Lamp)

    /** Emerald mint — completed / healthy. */
    val Mint = Color(0xFF66D1A8)
    /** Velvet ruby — errors / destructive actions. */
    val Rose get() = if (onTv) Color(0xFFFF9C9C) else Color(0xFFEA7686)

    /** Warm alabaster ivory primary text. */
    val Text get() = if (onTv) Stage.Paper else Color(0xFFF5F3EE)
    /** Cool silver-mist secondary text. */
    val TextDim get() = tone(Color(0xFFB3BCCB), Stage.Mid)
    /** Muted pewter tertiary text. */
    val TextFaint get() = tone(Color(0xFF818C9F), Stage.Dim)

    // Glass surface tokens (phone).
    val GlassTop = Color(0xC2172033)
    val GlassBottom = Color(0x9E0E1422)
    val GlassDockTop = Color(0xD8141C2E)
    val GlassDockBottom = Color(0xC80C101B)
    val GlassRimTop = Color(0x3DF5E6C4)
    val GlassRimBottom = Color(0x12FFFFFF)
    val CardRimTop = Color(0x2EF2E0B8)
    val CardRimBottom = Color(0x0FFFFFFF)
    val GlowSapphire = Color(0x3D1C2E59)
    val GlowGold = Color(0x293D2D12)
}

/**
 * Full-bleed atmospheric velvet obsidian canvas with subtle imperial sapphire (top-left) and
 * antique champagne-gold (bottom-right) radial glow. Drawn with lightweight gradients for silky 120 FPS.
 */
fun Modifier.royalBackdrop(): Modifier = if (onTv) this else drawBehind {
    drawRect(Palette.Ink)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Palette.GlowSapphire, Color.Transparent),
            center = Offset(size.width * 0.14f, size.height * 0.08f),
            radius = size.maxDimension * 0.62f,
        ),
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Palette.GlowGold, Color.Transparent),
            center = Offset(size.width * 0.90f, size.height * 0.88f),
            radius = size.maxDimension * 0.56f,
        ),
    )
}

/**
 * Frosted glass surface with a top-lit champagne-ivory specular hairline border.
 * Set [strong] for floating bars/docks that need higher contrast over scrolling posters.
 */
fun Modifier.royalGlass(
    shape: Shape,
    strong: Boolean = false,
    accentRim: Boolean = false,
): Modifier = if (onTv) this else clip(shape)
    .background(
        brush = Brush.verticalGradient(
            if (strong) listOf(Palette.GlassDockTop, Palette.GlassDockBottom)
            else listOf(Palette.GlassTop, Palette.GlassBottom),
        ),
        shape = shape,
    )
    .border(
        width = 0.8.dp,
        brush = Brush.verticalGradient(
            if (accentRim) listOf(Palette.Amber.copy(alpha = 0.55f), Palette.GlassRimBottom)
            else listOf(Palette.GlassRimTop, Palette.GlassRimBottom),
        ),
        shape = shape,
    )

/**
 * Subtle BookOrbit-inspired luxury card surface: velvet midnight translucent fill with a whisper-thin
 * top champagne highlight rim so content sits elegantly with clear hierarchy.
 */
fun Modifier.royalCard(shape: Shape = RoundedCornerShape(22.dp)): Modifier = if (onTv) this else clip(shape)
    .background(
        brush = Brush.verticalGradient(listOf(Color(0xD4141C2C), Color(0xBD0D121F))),
        shape = shape,
    )
    .border(
        width = 0.75.dp,
        brush = Brush.verticalGradient(listOf(Palette.CardRimTop, Palette.CardRimBottom)),
        shape = shape,
    )

private fun colors() = darkColorScheme(
    primary = Palette.Amber,
    onPrimary = if (onTv) Stage.Ink else Color(0xFF1B1404),
    primaryContainer = Palette.AmberDeep,
    onPrimaryContainer = Palette.Amber,
    secondary = Palette.Sapphire,
    onSecondary = if (onTv) Stage.Ink else Color(0xFF0A162C),
    secondaryContainer = Color(0xFF1A2540),
    onSecondaryContainer = Palette.Sapphire,
    tertiary = Palette.Mint,
    onTertiary = Color(0xFF04261B),
    background = Palette.Ink,
    onBackground = Palette.Text,
    surface = Palette.Night,
    onSurface = Palette.Text,
    surfaceVariant = Palette.Slate,
    onSurfaceVariant = Palette.TextDim,
    surfaceContainerLowest = Palette.Ink,
    surfaceContainerLow = Palette.Night,
    surfaceContainer = Palette.Slate,
    surfaceContainerHigh = Palette.SlateHigh,
    surfaceContainerHighest = Color(0xFF232E47),
    outline = Palette.Outline,
    outlineVariant = if (onTv) Palette.Line else Color(0xFF2B354D),
    error = Palette.Rose,
    onError = Color(0xFF2A0710),
    errorContainer = Color(0xFF3A1620),
    onErrorContainer = Palette.Rose,
    scrim = Color(0xCC03040A),
    inverseSurface = Palette.SlateHigh,
    inverseOnSurface = Palette.Text,
    inversePrimary = Palette.Amber,
)

private val PhoneType = Typography().let { base ->
    base.copy(
        displaySmall = base.displaySmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, letterSpacing = (-0.025).em),
        headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.025).em),
        headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = (-0.015).em),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.015).em),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.005).em),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        bodyMedium = base.bodyMedium.copy(lineHeight = 20.sp),
        labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.015.em, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
    )
}

private fun tvType(): Typography {
    fun poster(size: Int, line: Int, weight: Int = 700) = TextStyle(fontFamily = PosterFace, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))
    fun words(size: Int, line: Int, weight: Int) = TextStyle(fontFamily = SentenceFace, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))
    return Typography(
        displayLarge = poster(60, 52), displayMedium = poster(52, 45), displaySmall = poster(48, 41),
        headlineLarge = poster(44, 38), headlineMedium = poster(34, 36), headlineSmall = poster(26, 28, 600),
        titleLarge = poster(26, 30, 600), titleMedium = words(17, 22, 600), titleSmall = words(16, 20, 600),
        bodyLarge = words(16, 23, 400), bodyMedium = words(15, 22, 400), bodySmall = words(14, 19, 400),
        labelLarge = words(16, 20, 600), labelMedium = words(15, 20, 600),
        labelSmall = words(14, 19, 500).copy(fontFeatureSettings = "tnum"),
    )
}

private val SentenceFace: FontFamily get() = Platform.current.lettering ?: FontFamily.SansSerif
private val PosterFace: FontFamily get() = Platform.current.posterLettering ?: FontFamily.SansSerif

fun poster(size: Int, line: Int, weight: Int = 700): TextStyle = TextStyle(fontFamily = PosterFace, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

private fun inPosterFace(letter: Char): Boolean = !letter.isLetter() || letter.code < 0x370 || letter.code in 0x400..0x52F || letter.code in 0x1E00..0x1EFF

fun posterFor(text: String, style: TextStyle): TextStyle =
    if (text.all(::inPosterFace)) style else style.copy(fontFamily = FontFamily.SansSerif, fontSize = style.fontSize * 0.72f, fontWeight = FontWeight.Bold)

private val PhoneColors by lazy { colors() }

/** Editorial tracked-out small caps label for cards and sections. */
val Overline = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.13.em, lineHeight = 14.sp)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val TvShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(12.dp),
)

@OptIn(ExperimentalMaterial3Api::class)
private val RemoteMarks by lazy { RippleConfiguration(focus = RippleConfiguration.Focus.InsetRing(outerStrokeColor = Stage.Paper, innerStrokeColor = Stage.Room)) }

@OptIn(ExperimentalMaterial3Api::class)
private val RemoteRing = RippleThemeConfiguration(RippleThemeConfiguration.Focus.InsetRing(outerStrokeInset = 0.dp, outerStrokeWidth = 3.dp, innerStrokeInset = 3.dp, innerStrokeWidth = 2.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamDlTheme(content: @Composable () -> Unit) {
    if (!onTv) return MaterialTheme(colorScheme = PhoneColors, typography = PhoneType, shapes = AppShapes, content = content)
    val type = remember { tvType() }
    MaterialTheme(colorScheme = remember { colors() }, typography = type, shapes = TvShapes) {
        CompositionLocalProvider(LocalRippleThemeConfiguration provides RemoteRing, LocalRippleConfiguration provides RemoteMarks, LocalContentColor provides Stage.Paper, content = content)
    }
}
