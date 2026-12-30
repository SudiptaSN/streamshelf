package io.github.sudiptasn.streamshelf.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.withFontPadding

/**
 * Dynamic theme palette backing all phone/tablet screens from [ThemeState].
 * Supports 8 curated Starry Night & Noctalia palettes, Light/Dark/System modes,
 * and a True Black (AMOLED) toggle. TV keeps its dedicated [Stage] palette untouched.
 */
object Palette {
    private val t: SchemeTokens get() = ThemeState.tokens
    private fun tone(phone: Color, tv: Color): Color = if (onTv) tv else phone
    private fun light(phone: Color, alpha: Float): Color = if (onTv) Stage.Paper.copy(alpha = alpha).compositeOver(Stage.Room) else phone

    val isLight: Boolean get() = !onTv && t.isLight

    /** Base canvas background. */
    val Ink get() = tone(t.ink, Stage.Room)
    /** Secondary surface. */
    val Night get() = tone(t.night, Stage.Room)
    /** Raised card / sheet surface. */
    val Slate get() = tone(t.slate, Stage.Card)
    /** Highest elevated surface (active menus, floating panels, placeholders). */
    val SlateHigh get() = tone(t.slateHigh, Stage.Panel)

    /** Subtle hairline divider. */
    val Line get() = light(t.line, 0.2f)
    /** Refined outline for inputs and outlined controls. */
    val Outline get() = light(t.outline, 0.5f)

    /** Active palette primary accent (kept named `Amber` for clean compatibility across screens). */
    val Amber get() = tone(t.primary, Stage.Lamp)
    /** Tinted container behind active pills/indicators. */
    val AmberDeep get() = tone(t.primaryDeep, Color(0xFF3A2A1D))
    /** Secondary accent for badges and highlights. */
    val Sapphire get() = tone(t.secondary, Stage.Lamp)

    /** Emerald / healthy status accent. */
    val Mint get() = tone(t.mint, Color(0xFF66D1A8))
    /** Errors / destructive actions. */
    val Rose get() = if (onTv) Color(0xFFFF9C9C) else t.rose

    /** Primary readable text. */
    val Text get() = if (onTv) Stage.Paper else t.text
    /** Secondary text (WCAG AA+). */
    val TextDim get() = tone(t.textDim, Stage.Mid)
    /** Tertiary metadata text. */
    val TextFaint get() = tone(t.textFaint, Stage.Dim)

    // Dynamic glass & surface tokens (phone).
    val GlassTop get() = t.glassTop
    val GlassBottom get() = t.glassBottom
    val GlassDockTop get() = t.glassDockTop
    val GlassDockBottom get() = t.glassDockBottom
    val GlassRimTop get() = t.glassRimTop
    val GlassRimBottom get() = t.glassRimBottom
    val CardTop get() = t.cardTop
    val CardBottom get() = t.cardBottom
    val CardRimTop get() = t.cardRimTop
    val CardRimBottom get() = t.cardRimBottom
    val GlowSapphire get() = t.glowTop
    val GlowGold get() = t.glowBottom
    val RailSurface get() = if (onTv) Stage.Room else t.railSurface
    val SheetSurface get() = if (onTv) Stage.Room else t.sheetSurface
    val DialogSurface get() = if (onTv) Stage.Card else t.dialogSurface
    val InsetSurface get() = if (onTv) Stage.Room else t.insetSurface
    val TrackBg get() = if (onTv) Stage.Paper.copy(alpha = 0.2f).compositeOver(Stage.Room) else t.trackBg
    val BadgeBg get() = if (onTv) Stage.Room.copy(alpha = 0.85f) else t.badgeBg
    val OtherStorage get() = if (onTv) Stage.Dim else t.otherStorage
}

/**
 * Full-bleed atmospheric canvas using the active palette's base color and subtle ambient glows.
 * Automatically flattens to pure `#000000` with zero glow when True Black (AMOLED) is active.
 */
fun Modifier.royalBackdrop(): Modifier = if (onTv) this else drawBehind {
    drawRect(Palette.Ink)
    if (Palette.GlowSapphire.alpha > 0f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Palette.GlowSapphire, Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.08f),
                radius = size.maxDimension * 0.62f,
            ),
        )
    }
    if (Palette.GlowGold.alpha > 0f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Palette.GlowGold, Color.Transparent),
                center = Offset(size.width * 0.90f, size.height * 0.88f),
                radius = size.maxDimension * 0.56f,
            ),
        )
    }
}

/** Frosted translucent glass panel with a subtle palette-tinted specular top border. */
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

/** Subtle luxury card surface that adapts automatically to Dark, Light, and True Black (AMOLED). */
fun Modifier.royalCard(shape: Shape = RoundedCornerShape(22.dp)): Modifier = if (onTv) this else clip(shape)
    .background(
        brush = Brush.verticalGradient(listOf(Palette.CardTop, Palette.CardBottom)),
        shape = shape,
    )
    .border(
        width = 0.75.dp,
        brush = Brush.verticalGradient(listOf(Palette.CardRimTop, Palette.CardRimBottom)),
        shape = shape,
    )

private fun tvColors() = darkColorScheme(
    primary = Stage.Lamp,
    onPrimary = Stage.Ink,
    primaryContainer = Color(0xFF3A2A1D),
    onPrimaryContainer = Stage.Lamp,
    secondary = Stage.Lamp,
    onSecondary = Stage.Ink,
    background = Stage.Room,
    onBackground = Stage.Paper,
    surface = Stage.Room,
    onSurface = Stage.Paper,
    surfaceVariant = Stage.Card,
    onSurfaceVariant = Stage.Mid,
    surfaceContainerLowest = Stage.Room,
    surfaceContainerLow = Stage.Room,
    surfaceContainer = Stage.Card,
    surfaceContainerHigh = Stage.Panel,
    surfaceContainerHighest = Stage.Panel,
    outline = Stage.Paper.copy(alpha = 0.5f).compositeOver(Stage.Room),
    outlineVariant = Stage.Paper.copy(alpha = 0.2f).compositeOver(Stage.Room),
    error = Color(0xFFFF9C9C),
    onError = Color(0xFF2A0710),
    scrim = Color(0xCC03040A),
)

private fun phoneColors(t: SchemeTokens) = if (t.isLight) {
    lightColorScheme(
        primary = t.primary,
        onPrimary = t.onPrimary,
        primaryContainer = t.primaryDeep,
        onPrimaryContainer = t.primary,
        secondary = t.secondary,
        onSecondary = t.onSecondary,
        secondaryContainer = t.secondaryContainer,
        onSecondaryContainer = t.text,
        tertiary = t.mint,
        onTertiary = t.onMint,
        background = t.ink,
        onBackground = t.text,
        surface = t.night,
        onSurface = t.text,
        surfaceVariant = t.slate,
        onSurfaceVariant = t.textDim,
        surfaceContainerLowest = t.night,
        surfaceContainerLow = t.ink,
        surfaceContainer = t.slate,
        surfaceContainerHigh = t.slateHigh,
        surfaceContainerHighest = t.surfaceHighest,
        outline = t.outline,
        outlineVariant = t.outlineVariant,
        error = t.rose,
        onError = t.onRose,
        errorContainer = t.roseContainer,
        onErrorContainer = t.rose,
        scrim = t.scrim,
        inverseSurface = t.text,
        inverseOnSurface = t.night,
        inversePrimary = t.primary,
    )
} else {
    darkColorScheme(
        primary = t.primary,
        onPrimary = t.onPrimary,
        primaryContainer = t.primaryDeep,
        onPrimaryContainer = t.primary,
        secondary = t.secondary,
        onSecondary = t.onSecondary,
        secondaryContainer = t.secondaryContainer,
        onSecondaryContainer = t.secondary,
        tertiary = t.mint,
        onTertiary = t.onMint,
        background = t.ink,
        onBackground = t.text,
        surface = t.night,
        onSurface = t.text,
        surfaceVariant = t.slate,
        onSurfaceVariant = t.textDim,
        surfaceContainerLowest = t.ink,
        surfaceContainerLow = t.night,
        surfaceContainer = t.slate,
        surfaceContainerHigh = t.slateHigh,
        surfaceContainerHighest = t.surfaceHighest,
        outline = t.outline,
        outlineVariant = t.outlineVariant,
        error = t.rose,
        onError = t.onRose,
        errorContainer = t.roseContainer,
        onErrorContainer = t.rose,
        scrim = t.scrim,
        inverseSurface = t.slateHigh,
        inverseOnSurface = t.text,
        inversePrimary = t.primary,
    )
}

private val PhoneType = Typography().let { base ->
    withFontPadding(
        base.copy(
            displaySmall = base.displaySmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, letterSpacing = 0.sp),
            headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
            headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            bodyMedium = base.bodyMedium.copy(lineHeight = 21.sp),
            bodySmall = base.bodySmall.copy(lineHeight = 18.sp),
            labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.015.em, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
        ),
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
fun StreamShelfTheme(content: @Composable () -> Unit) {
    if (!onTv) {
        val systemDark = isSystemInDarkTheme()
        remember { ThemeState.ensureLoaded(systemDark) }
        LaunchedEffect(systemDark) { ThemeState.syncSystemDark(systemDark) }
        val resolved = ThemeState.resolve(systemDark)
        val scheme = remember(resolved) { phoneColors(resolved) }
        val hasPlatform = remember { runCatching { Platform.current }.isSuccess }
        if (hasPlatform) Platform.current.ApplySystemBars(darkIcons = resolved.isLight)
        return MaterialTheme(colorScheme = scheme, typography = PhoneType, shapes = AppShapes) {
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
    val type = remember { tvType() }
    MaterialTheme(colorScheme = remember { tvColors() }, typography = type, shapes = TvShapes) {
        CompositionLocalProvider(LocalRippleThemeConfiguration provides RemoteRing, LocalRippleConfiguration provides RemoteMarks, LocalContentColor provides Stage.Paper, content = content)
    }
}
