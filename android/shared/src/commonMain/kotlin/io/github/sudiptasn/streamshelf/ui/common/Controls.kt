package io.github.sudiptasn.streamshelf.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sudiptasn.streamshelf.platform.Platform
import io.github.sudiptasn.streamshelf.player.amberChip
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.Stage
import io.github.sudiptasn.streamshelf.ui.theme.lampOf
import io.github.sudiptasn.streamshelf.ui.theme.lamplit
import io.github.sudiptasn.streamshelf.ui.theme.poster
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass
import io.github.sudiptasn.streamshelf.ui.tv.PanelLine
import io.github.sudiptasn.streamshelf.ui.tv.Plan
import io.github.sudiptasn.streamshelf.ui.tv.Scene
import io.github.sudiptasn.streamshelf.ui.tv.SidePanel
import io.github.sudiptasn.streamshelf.ui.tv.keepsRemote

// Material's controls under their own names. A phone gets them as they are. On a television each is
// one flat piece, and the one the remote is on is lit: lamplight, with ink for its words (theme/Lamp.kt).

private val LocalLit = compositionLocalOf { false }

/** [color], but the colour of the words where the remote has lit what they are on. */
@Composable
fun shade(color: Color): Color = if (LocalLit.current) LocalContentColor.current else color

/** The words of what is lit while [on]. */
@Composable
fun Lit(on: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLit provides on, LocalContentColor provides if (on) Stage.Ink else Stage.Paper, content = content)

/** The surface of what the remote can be on. [corner]: half the height and more is round. */
@Composable
fun Modifier.lit(on: Boolean, idle: Color = Color.Transparent, corner: Dp = 12.dp): Modifier = lamplit(lampOf(on), idle, corner)

private val Round = 40.dp

private val ButtonPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp)

@Composable
private fun Piece(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, padding: PaddingValues, idle: Color, content: @Composable RowScope.() -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val on = touches.hasRemote()
    Row(
        modifier.alpha(if (enabled) 1f else 0.5f).lit(on, idle, Round).clickable(touches, null, enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(padding),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { Lit(on) { ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() } } }
}

@Composable
fun Button(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = ButtonDefaults.shape, colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit,
) = if (onTv) Piece(onClick, modifier, enabled, PaddingValues(horizontal = 26.dp, vertical = 8.dp), Stage.Rest, content)
else androidx.compose.material3.Button(onClick, modifier, enabled, shape, colors, contentPadding = contentPadding, content = content)

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    if (onTv) Piece(onClick, modifier, enabled, ButtonPadding, Stage.Rest, content)
    else androidx.compose.material3.OutlinedButton(onClick, modifier, enabled, content = content)

@Composable
fun TextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding, content: @Composable RowScope.() -> Unit,
) = if (onTv && LocalAsked.current) Piece(onClick, modifier, enabled, ButtonPadding, Stage.Rest, content)
else if (onTv) Piece(onClick, modifier, enabled, PaddingValues(horizontal = 14.dp, vertical = 8.dp), Color.Transparent, content)
else androidx.compose.material3.TextButton(onClick, modifier, enabled, contentPadding = contentPadding, content = content)

/** Over a video, whose colours nobody knows. */
@Composable
fun WhiteButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    if (onTv) Piece(onClick, modifier, true, ButtonPadding, Stage.Rest, content)
    else androidx.compose.material3.TextButton(onClick, modifier, colors = ButtonDefaults.textButtonColors(contentColor = Color.White), content = content)

@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (!onTv) return androidx.compose.material3.IconButton(onClick, modifier, content = content)
    val touches = remember { MutableInteractionSource() }
    val on = touches.hasRemote()
    Box(modifier.size(44.dp).lit(on, corner = Round).clickable(touches, null, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Lit(on, content) }
}

/** On a television: words in a line, the chosen one heavier and underlined in the title's colour. */
@Composable
fun FilterChip(
    selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null, colors: SelectableChipColors = amberChip(),
) {
    if (!onTv) return androidx.compose.material3.FilterChip(selected, onClick, label, modifier, enabled, leadingIcon = leadingIcon, trailingIcon = trailingIcon, colors = colors)
    val touches = remember { MutableInteractionSource() }
    TvTab(selected, touches, modifier.selectable(selected, touches, null, enabled = enabled, role = Role.Tab, onClick = onClick), enabled) {
        leadingIcon?.invoke()
        label()
        trailingIcon?.invoke()
    }
}

/** Under the place that is open: a short line of lamplight. */
fun DrawScope.placeLine() {
    val wide = 18.dp.toPx()
    drawRoundRect(Stage.Lamp, Offset((size.width - wide) / 2, size.height), Size(wide, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
}

/** Words that lead somewhere: the menu's, a season, a kind. [press]: what makes them do it. */
@Composable
internal fun TvTab(
    selected: Boolean, touches: MutableInteractionSource, press: Modifier, enabled: Boolean = true, style: TextStyle = poster(26, 30, if (selected) 700 else 500),
    corner: Dp = 10.dp, rest: Color = Stage.Dim, content: @Composable () -> Unit,
) {
    val on = touches.hasRemote()
    Row(
        Modifier.lit(on, corner = corner).then(press).height(34.dp).padding(horizontal = 12.dp).drawBehind { if (selected && !on) placeLine() },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Lit(on) {
            val words = if (!enabled) Stage.Dim.copy(alpha = 0.6f) else if (selected) Stage.Paper else rest
            CompositionLocalProvider(LocalContentColor provides if (on) LocalContentColor.current else words) { ProvideTextStyle(if (on && style.fontWeight?.weight == 500 && style.fontSize < 20.sp) style.copy(fontWeight = FontWeight.SemiBold) else style) { content() } }
        }
    }
}

@Composable
fun DropdownMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null) {
    if (!onTv) {
        Row(
            modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leadingIcon != null) CompositionLocalProvider(LocalContentColor provides Palette.TextDim) { leadingIcon() }
            Box(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalContentColor provides Palette.Text) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)) { text() }
                }
            }
            if (trailingIcon != null) CompositionLocalProvider(LocalContentColor provides Palette.TextDim) { trailingIcon() }
        }
        return
    }
    PanelLine(onClick, modifier, begins = trailingIcon != null) {
        leadingIcon?.invoke()
        Box(Modifier.weight(1f)) { ProvideTextStyle(MaterialTheme.typography.labelLarge) { text() } }
        trailingIcon?.invoke()
    }
}

private val PanelWidth: Dp = 504.dp
private val Beside = Brush.horizontalGradient(0f to Stage.Room.copy(alpha = 0.72f), 0.3f to Stage.Room.copy(alpha = 0.8f), 0.46f to Stage.Room.copy(alpha = 0.97f), 1f to Stage.Room)

/** From below on a phone. On a television from the right, as high as the screen: the title stays in sight beside it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit, sheetState: SheetState, sheetGesturesEnabled: Boolean = true, dragHandle: (@Composable () -> Unit)? = null,
    containerColor: Color = if (onTv) Palette.Night else Palette.SheetSurface, contentColor: Color = Palette.Text,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!onTv) {
        val handle: (@Composable () -> Unit)? = dragHandle ?: {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 38.dp, height = 4.dp).clip(CircleShape).background(Palette.Outline.copy(alpha = 0.55f)))
            }
        }
        val scrim = if (Palette.isLight) Color(0x52000000) else Color(0x9902040A)
        return androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            sheetGesturesEnabled = sheetGesturesEnabled,
            dragHandle = handle,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tonalElevation = 0.dp,
            scrimColor = scrim,
            containerColor = containerColor,
            contentColor = contentColor,
            content = content,
        )
    }
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false)) {
        // The page gives way to it: the picture moves to the left, and the title under it.
        DisposableEffect(Unit) {
            Scene.aside = true
            onDispose { Scene.aside = false }
        }
        Platform.current.Undimmed()
        val here = remember { Animatable(0f) }
        LaunchedEffect(Unit) { here.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
        // Over a page without a picture it brings its own dark.
        val bare = remember { Scene.plan == Plan.Dark }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = here.value }.drawBehind { if (bare) drawRect(Beside) },
            contentAlignment = Alignment.CenterEnd,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Column(
                    Modifier.width(PanelWidth).fillMaxHeight().graphicsLayer { translationX = (1 - here.value) * 24.dp.toPx() }.padding(end = 56.dp).keepsRemote(),
                    content = content,
                )
            }
        }
    }
}

/** In a question on a television: its answers are keys, all alike. */
private val LocalAsked = compositionLocalOf { false }

/** A question. Modern frosted glass dialog on phones; side panel on televisions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier, dismissButton: (@Composable () -> Unit)? = null, icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null, text: (@Composable () -> Unit)? = null, containerColor: Color = if (onTv) Palette.Slate else Palette.DialogSurface,
) {
    if (!onTv) {
        return Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(min = 280.dp, max = 440.dp)
                    .fillMaxWidth()
                    .royalGlass(RoundedCornerShape(26.dp), strong = true)
                    .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides Palette.Amber) { icon() }
                    }
                }
                if (title != null) {
                    CompositionLocalProvider(LocalContentColor provides Palette.Text) {
                        ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) { title() }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(LocalContentColor provides Palette.TextDim) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
    SidePanel(null, onDismissRequest) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) ProvideTextStyle(MaterialTheme.typography.headlineMedium) { title() }
            if (text != null) CompositionLocalProvider(LocalContentColor provides Stage.Read) { ProvideTextStyle(MaterialTheme.typography.bodyLarge) { text() } }
        }
        CompositionLocalProvider(LocalAsked provides true) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}
