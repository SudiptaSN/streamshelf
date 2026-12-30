package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import io.github.sudiptasn.streamshelf.bridge.MetaPreview
import io.github.sudiptasn.streamshelf.bridge.PosterShape
import io.github.sudiptasn.streamshelf.live.Kinds
import io.github.sudiptasn.streamshelf.ui.icons.ArrowBack
import io.github.sudiptasn.streamshelf.ui.icons.CloudOff
import io.github.sudiptasn.streamshelf.ui.icons.House
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.Movie
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass
import io.github.sudiptasn.streamshelf.ui.tv.BarHeight
import io.github.sudiptasn.streamshelf.ui.tv.Front
import io.github.sudiptasn.streamshelf.ui.tv.MessagePage
import io.github.sudiptasn.streamshelf.ui.tv.PosterWidth
import io.github.sudiptasn.streamshelf.ui.tv.PrintedGround
import io.github.sudiptasn.streamshelf.ui.tv.TvTile
import io.github.sudiptasn.streamshelf.ui.tv.front

/**
 * Optimizes oversized CDN poster URLs for card thumbnails.
 * Uses compact sizes for mobile grid/row cards (`small` / `w342`) and larger tiers for wide/TV cards
 * (`medium` / `w500`). Always pair with `fallbackSource = original` so CDNs missing a tier recover cleanly.
 */
fun posterThumbUrl(source: String?, large: Boolean = false): String? {
    if (source.isNullOrBlank() || source.startsWith("/")) return source
    val tmdbTier = if (large) "/t/p/w500/" else "/t/p/w342/"
    val metahubTier = if (large) "/poster/medium/" else "/poster/small/"
    return when {
        source.contains("image.tmdb.org/t/p/original/") -> source.replace("/t/p/original/", tmdbTier)
        source.contains("image.tmdb.org/t/p/w1280/") -> source.replace("/t/p/w1280/", tmdbTier)
        source.contains("image.tmdb.org/t/p/w780/") -> source.replace("/t/p/w780/", tmdbTier)
        !large && source.contains("image.tmdb.org/t/p/w500/") -> source.replace("/t/p/w500/", tmdbTier)
        source.contains("metahub.space/poster/large/") -> source.replace("/poster/large/", metahubTier)
        !large && source.contains("metahub.space/poster/medium/") -> source.replace("/poster/medium/", metahubTier)
        else -> source
    }
}

/** Optimizes oversized hero/featured backdrop URLs (pair with `fallbackSource = original`). */
fun backdropThumbUrl(source: String?): String? {
    if (source.isNullOrBlank() || source.startsWith("/")) return source
    return when {
        source.contains("image.tmdb.org/t/p/original/") -> source.replace("/t/p/original/", "/t/p/w780/")
        source.contains("image.tmdb.org/t/p/w1280/") -> source.replace("/t/p/w1280/", "/t/p/w780/")
        source.contains("metahub.space/background/large/") -> source.replace("/background/large/", "/background/medium/")
        else -> source
    }
}

/** Optimizes episode thumbnail URLs on TMDB and Metahub (pair with `fallbackSource = original`). */
fun episodeThumbUrl(source: String?, large: Boolean = false): String? {
    if (source.isNullOrBlank() || source.startsWith("/")) return source
    val tier = if (large) "w500" else "w300"
    return when {
        source.contains("image.tmdb.org/t/p/original/") -> source.replace("/t/p/original/", "/t/p/$tier/")
        source.contains("image.tmdb.org/t/p/w1280/") -> source.replace("/t/p/w1280/", "/t/p/$tier/")
        source.contains("image.tmdb.org/t/p/w780/") -> source.replace("/t/p/w780/", "/t/p/$tier/")
        !large && source.contains("image.tmdb.org/t/p/w500/") -> source.replace("/t/p/w500/", "/t/p/$tier/")
        source.contains("episodes.metahub.space/") && source.endsWith("/w780.jpg", ignoreCase = true) ->
            source.dropLast("/w780.jpg".length) + "/$tier.jpg"
        !large && source.contains("episodes.metahub.space/") && source.endsWith("/w500.jpg", ignoreCase = true) ->
            source.dropLast("/w500.jpg".length) + "/w300.jpg"
        else -> source
    }
}

/** A remote URL or an absolute local path, as Coil wants it. */
fun imageModel(source: String?, thumb: Boolean = false): Any? = when {
    source.isNullOrBlank() -> null
    source.startsWith("/") -> localImageModel(source)
    thumb -> posterThumbUrl(source)
    else -> source
}

fun PosterShape.ratio(): Float = when (this) {
    PosterShape.POSTER -> 2f / 3f
    PosterShape.LANDSCAPE -> 16f / 9f
    PosterShape.SQUARE -> 1f
}

/** Counts how often connectivity returned: images that failed offline retry automatically. */
val LocalConnections = compositionLocalOf { 0 }

private val PlaceholderBrush: Brush
    get() = Brush.linearGradient(listOf(Palette.SlateHigh, Palette.Slate))

/**
 * An image over a tinted placeholder that shows the title while (or if) there is no picture.
 * [contentScale]: posters fill the cell (Crop); a logo is shown whole (Fit), with [imagePadding].
 */
@Composable
fun Artwork(
    source: String?,
    title: String,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    contentScale: ContentScale = ContentScale.Crop,
    /** What stays of a picture that is cut. */
    keep: Alignment = Alignment.Center,
    imagePadding: Dp = 0.dp,
    tile: Brush = PlaceholderBrush,
    /** Without a title: something quiet to look at when there is no picture. For large ones. */
    mark: Boolean = false,
    /** Retried once if [source] (e.g. a resized CDN thumbnail) fails to load. */
    fallbackSource: String? = null,
    onShown: () -> Unit = {},
    onFailed: () -> Unit = {},
) {
    val connections = LocalConnections.current
    var useFallback by remember(source, fallbackSource, connections) { mutableStateOf(false) }
    val activeSource = if (useFallback) fallbackSource else source
    val model = imageModel(activeSource)
    // Once the picture covers the cell, the title under it is not laid out or drawn any more.
    var loaded by remember(model) { mutableStateOf(false) }
    var failed by remember(model, connections) { mutableStateOf(false) }
    Box(
        modifier.background(tile),
        contentAlignment = Alignment.Center,
    ) {
        if (showTitle && !loaded) {
            // No picture will come: the title is all there is, so it is shown to be read.
            val missing = model == null || failed
            Text(
                if (missing) tileText(title) else title,
                style = MaterialTheme.typography.labelMedium,
                color = if (missing) Palette.TextDim else Palette.TextFaint,
                textAlign = TextAlign.Center,
                maxLines = if (missing) 5 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp),
            )
        }
        if (mark && (model == null || failed)) if (onTv) PrintedGround(title, Modifier.fillMaxSize()) else NoPicture(Modifier.fillMaxSize())
        if (model != null) {
            val context = LocalPlatformContext.current
            val request = remember(context, model) {
                ImageRequest.Builder(context)
                    .data(model)
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = contentScale,
                alignment = keep,
                modifier = Modifier.fillMaxSize().padding(imagePadding),
                onSuccess = {
                    loaded = true
                    onShown()
                },
                onError = {
                    if (!useFallback && !fallbackSource.isNullOrBlank() && fallbackSource != source) {
                        useFallback = true
                    } else {
                        failed = true
                        onFailed()
                    }
                },
            )
        }
    }
}

/**
 * The picture of an episode. Many have none, above all before they are out: then the show's own,
 * [instead], takes its place, darker and with the episode's [number] on it. [title]: what it is of.
 * [onNothing]: there is no picture at all.
 */
@Composable
fun EpisodeArtwork(
    picture: String?, instead: String?, title: String, modifier: Modifier = Modifier, number: String? = null, showTitle: Boolean = true, onNothing: () -> Unit = {},
) {
    val thumbPicture = remember(picture) { episodeThumbUrl(picture) }
    val thumbInstead = remember(instead) { episodeThumbUrl(instead)?.let { posterThumbUrl(it, large = true) } }
    var missing by remember(picture) { mutableStateOf(imageModel(picture) == null) }
    val quiet = !showTitle || number != null
    if (!missing) {
        Artwork(thumbPicture, title, modifier, showTitle = !quiet, mark = quiet, fallbackSource = picture, onFailed = {
            missing = true
            if (imageModel(instead) == null) onNothing()
        })
        return
    }
    Box(modifier) {
        Artwork(thumbInstead, title, Modifier.fillMaxSize(), showTitle = !quiet, mark = quiet, fallbackSource = instead, onFailed = onNothing)
        if (!number.isNullOrEmpty()) {
            Box(Modifier.fillMaxSize().background(Palette.Ink.copy(alpha = 0.4f)))
            Text(
                "E$number", style = MaterialTheme.typography.labelSmall, color = Palette.Text, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Palette.Ink.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * A tile for something that has no poster of its own: a file of the user's own, a
 * title an addon lists by name only, a poster that could not be loaded. The name is the content, so
 * it is set large enough to read and wraps; a picture, if there is one, stays behind it as a dim
 * backdrop. [icon]: for what is not a film.
 */
@Composable
fun TextTile(name: String, modifier: Modifier = Modifier, backdrop: String? = null, icon: ImageVector? = null) {
    val model = imageModel(posterThumbUrl(backdrop), thumb = false)
    Box(modifier.background(PlaceholderBrush).border(0.75.dp, Brush.verticalGradient(listOf(Palette.CardRimTop, Palette.CardRimBottom)), MaterialTheme.shapes.small)) {
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.18f, modifier = Modifier.fillMaxSize())
        }
        if (icon != null) Icon(icon, contentDescription = null, tint = Palette.TextFaint, modifier = Modifier.padding(10.dp).size(18.dp))
        // The ellipsis falls on the last line that fits.
        Text(
            tileText(name),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Palette.Text,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, top = if (icon != null) 34.dp else 10.dp, bottom = 10.dp).semantics { contentDescription = name },
        )
    }
}

private val ReleaseWords = Regex("""(?i)(\b(2160|1080|720|480)p\b|\bx26[45]\b|\bh\.?26[45]\b|\bweb-?(dl|rip)\b|\bblu-?ray\b|\.(mkv|mp4|avi|m4v|webm|iso|zip|rar)$)""")

/**
 * True for what is shown as a [TextTile]: no poster, or a file rather than a title (Stremio
 * type "other" with a release-style name, as in a list of files). Such a "poster"
 * is at best a generic picture.
 */
fun MetaPreview.showsAsText(): Boolean {
    if (poster.isNullOrBlank()) return true
    if (kind != "other") return false
    val fileLike = name.none { it.isWhitespace() } && name.count { it == '.' || it == '_' } >= 2
    return fileLike || name.length > 60 || ReleaseWords.containsMatchIn(name)
}

/**
 * Under a tile: the name (unless the tile itself shows it) and the year, which tells titles with the
 * same name apart. [room]: as high as with the name, for a tile that only now turned out to have no picture.
 */
@Composable
private fun TileCaption(name: String?, year: Int?, room: Boolean = false) {
    val first = name ?: year?.toString() ?: if (room) "" else return
    Text(
        first, style = MaterialTheme.typography.bodySmall, color = if (name != null) Palette.TextDim else Palette.TextFaint,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
    )
    if (year != null && (name != null || room)) {
        Text(
            if (name != null) year.toString() else "", style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint,
            maxLines = 1, modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** A title's tile with what is under it. The name is there once: under the picture, or in its place. */
@Composable
private fun Tile(name: String, year: Int?, kind: String, shape: PosterShape, source: String?, asText: Boolean, progress: Float? = null, remote: Boolean = false) {
    val connections = LocalConnections.current
    var failed by remember(source, connections) { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(Kinds.shape(kind, shape).ratio()).remoteFrame(remote, MaterialTheme.shapes.small).clip(MaterialTheme.shapes.small)
            .then(if (onTv) Modifier else Modifier.border(0.6.dp, Brush.verticalGradient(listOf(Palette.CardRimTop, Palette.CardRimBottom)), MaterialTheme.shapes.small)),
    ) {
        if (asText || failed) TextTile(name, Modifier.fillMaxSize(), backdrop = source.takeIf { !failed }, icon = kindIcon(kind).takeIf { it != Icons.Rounded.Movie })
        else TitlePicture(kind, posterThumbUrl(source), name, shape, Modifier.fillMaxSize(), showTitle = false, fallbackSource = source, onFailed = { failed = true })
        if (progress != null && progress > 0f) ThinProgress(progress, Modifier.align(Alignment.BottomCenter))
    }
    TileCaption(name.takeIf { !asText && !failed }, year, room = failed)
}

@Composable
fun PosterCard(item: MetaPreview, width: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (onTv) return TvTile(remember(item) { item.front() }, item.posterShape, onClick, modifier, width = PosterWidth, asText = remember(item) { item.showsAsText() })
    val touches = remember { MutableInteractionSource() }
    Column(modifier.width(width).expectPictures(item.poster, item.background).posterClick(touches, onClick)) {
        val asText = remember(item.poster, item.name, item.kind) { item.showsAsText() }
        Tile(item.name, item.year, item.kind, item.posterShape, item.poster, asText, remote = touches.hasRemote())
    }
}

/** Fills the cell of a grid (the grid decides the width). */
@Composable
fun PosterTile(
    source: String?, name: String, shape: PosterShape, onClick: () -> Unit, modifier: Modifier = Modifier,
    progress: Float? = null, year: Int? = null, asFile: Boolean = false, kind: String = "",
    /** On a television: what the title card says while the remote is on it. */
    front: Front? = null, fresh: Int = 0, watched: Boolean = false,
) {
    if (onTv) return TvTile(front ?: Front(name, kind, name, poster = source), shape, onClick, modifier, progress = progress ?: 0f, fresh = fresh, asText = asFile, watched = watched)
    val touches = remember { MutableInteractionSource() }
    Column(modifier.posterClick(touches, onClick)) { Tile(name, year, kind, shape, source, asText = asFile || source.isNullOrBlank(), progress, remote = touches.hasRemote()) }
}

/** On a television the frame around the picture says where the remote is: nothing over the picture and its name. */
@Composable
fun Modifier.posterClick(touches: MutableInteractionSource, onClick: () -> Unit): Modifier =
    clickable(touches, if (onTv) null else LocalIndication.current, onClick = onClick)

@Composable
fun MutableInteractionSource.hasRemote(): Boolean = onTv && collectIsFocusedAsState().value

/** A flat progress line (no animation, cheap in lists). */
@Composable
fun ThinProgress(progress: Float, modifier: Modifier = Modifier, color: Color = Palette.Amber, height: Dp = 3.dp) {
    Box(modifier.fillMaxWidth().height(height).background(if (Palette.isLight) Color(0x33000000) else Color(0x55000000))) {
        // A title only just started still shows that it was: a sliver, never nothing.
        val shown = progress.coerceIn(0f, 1f).let { if (it > 0f) it.coerceAtLeast(0.04f) else 0f }
        Box(Modifier.fillMaxWidth(shown).height(height).background(color))
    }
}

@Composable
fun RoundProgress(progress: Float, modifier: Modifier = Modifier, color: Color = Palette.Amber, height: Dp = 5.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(if (onTv) Palette.Line else Palette.TrackBg)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
    }
}

@Composable
fun MessageBox(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    if (compact) {
        CompactMessage(icon, title, modifier, detail, actionLabel, onAction)
        return
    }
    if (onTv) return MessagePage(title, detail, actionLabel, onAction, modifier, lit = icon != Icons.Rounded.CloudOff && icon != House.offline)
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = Palette.TextFaint, modifier = Modifier.size(44.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim, textAlign = TextAlign.Center)
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onAction, modifier = Modifier.remotePlace(rememberRemotePlace(), "action", first = true)) { Text(actionLabel) }
            }
        }
    }
}

/**
 * A [MessageBox] for little room (under filters, a phone on its side): the icon beside the
 * text, the button right under it, so the button is on screen without scrolling.
 */
@Composable
private fun CompactMessage(icon: ImageVector, title: String, modifier: Modifier, detail: String?, actionLabel: String?, onAction: (() -> Unit)?) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, tint = Palette.TextFaint, modifier = Modifier.size(32.dp))
        Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Palette.TextDim)
            if (actionLabel != null && onAction != null) {
                Button(onClick = onAction, modifier = Modifier.padding(top = 6.dp)) { Text(actionLabel) }
            }
        }
    }
}

/**
 * For the frame around the pages. Android 8 gives a focus that was cleared to the first thing that takes one.
 * By touch that was a text field, and the keyboard came up again: the frame takes it. Not with keys, it would be one more stop.
 */
@Composable
fun Modifier.takesClearedFocus(): Modifier {
    val input = LocalInputModeManager.current
    return focusProperties { canFocus = input.inputMode == InputMode.Touch }.focusTarget()
}

/** Total bottom clearance reserved for the floating glass navigation capsule on top-level tabs. */
val LocalFloatingBarBottom = compositionLocalOf { 0.dp }

/** Height of the floating glass header capsule (excluding system status bar inset). */
val FloatingHeaderSpace = 72.dp

/** Top content padding so scrollable content starts cleanly below the floating [ScreenHeader] and scrolls behind it. */
@Composable
fun floatingHeaderPadding(extra: Dp = 6.dp): Dp =
    if (onTv) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + FloatingHeaderSpace + extra

/** Floating translucent glass screen title bar with optional actions; pads for the status bar. [titleAlpha]: read when it is drawn. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, titleAlpha: (() -> Float)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    // The menu says which page it is, and a remote has a button for Back.
    if (onTv) return Row(
        modifier.fillMaxWidth().padding(start = PageSide, end = PageSide - 14.dp, top = if (onBack == null) BarHeight else PageTop, bottom = 8.dp).heightIn(min = if (onBack == null) 0.dp else 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack == null) Spacer(Modifier.weight(1f)) else Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
    val pillShape = RoundedCornerShape(26.dp)
    val glassAlpha = if (titleAlpha != null) titleAlpha() else 1f
    Box(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = 0.22f),
                    spotColor = Color.Black.copy(alpha = 0.30f),
                )
                .royalGlass(pillShape, strong = true)
                .padding(start = if (onBack != null) 6.dp else 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            }
            Text(
                title,
                style = if (onBack != null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
                    .graphicsLayer { alpha = glassAlpha },
            )
            actions()
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = PageSide, end = PageSide - 12.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/** A small rounded tag, e.g. the download state on an episode row. */
@Composable
fun Tag(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).border(0.6.dp, color.copy(alpha = 0.28f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/**
 * A [MessageBox] inside a list of one item: it can be pulled down, so pull-to-refresh also
 * works on an empty or failed screen.
 */
@Composable
fun PullableMessage(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { MessageBox(icon, title, Modifier.fillParentMaxSize(), detail, actionLabel, onAction) }
    }
}

/** A local file for Coil (Android: `java.io.File`, iOS: an okio `Path`). */
expect fun localImageModel(path: String): Any

/** Applies platform font padding on Android phone typography to avoid vertical glyph clipping. */
expect fun withFontPadding(typography: Typography): Typography
