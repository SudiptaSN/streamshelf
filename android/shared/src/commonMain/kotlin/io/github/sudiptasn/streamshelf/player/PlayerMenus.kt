package io.github.sudiptasn.streamshelf.player

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.ui.common.FilterChip
import io.github.sudiptasn.streamshelf.ui.common.IconButton
import io.github.sudiptasn.streamshelf.ui.common.Lit
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.hasRemote
import io.github.sudiptasn.streamshelf.ui.common.lit
import io.github.sudiptasn.streamshelf.ui.common.onTv
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.icons.Check
import io.github.sudiptasn.streamshelf.ui.icons.Close
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.theme.Overline
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.roundToInt

/** The player's own menus, opened by the controller's subtitle (CC), audio, and settings (gear) buttons. */
enum class PlayerMenu { SUBTITLES, AUDIO, SETTINGS }

/**
 * One line of a track menu. [id] is what the activity knows the choice by (-1: "Off" or
 * "Auto"); [detail] is a second, dimmer line.
 */
data class MenuChoice(val id: Int, val title: String, val detail: String?, val selected: Boolean)

/** What an open menu lists; filled by the activity when the menu is opened. */
data class PlayerMenuContent(
    val subtitles: List<MenuChoice> = emptyList(),
    val audio: List<MenuChoice> = emptyList(),
    val speeds: List<Float> = emptyList(),
    val speed: Float = 1f,
)

// Cinema-grade dark frosted overlay palette derived from the active theme palette.
private val PanelBg: Color get() = PlayerOverlayTheme.panelBg
private val PanelRim: Color get() = PlayerOverlayTheme.rim
private val PanelText: Color get() = PlayerOverlayTheme.text
private val PanelTextDim: Color get() = PlayerOverlayTheme.textDim
private val PanelInset: Color get() = PlayerOverlayTheme.insetBg
private val PanelChipSelectedBg: Color get() = PlayerOverlayTheme.accentBg
private val SUBTITLE_OFFSET_CHOICES = listOf(0, 5, 10, 15, 20, 25)

/**
 * The open menu: a frosted obsidian panel at the right edge, full height, over a tap-to-close scrim.
 * Keeps dark translucent contrast over video in both Dark and Light app modes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.PlayerMenuPanel(
    menu: PlayerMenu,
    content: PlayerMenuContent,
    onSubtitle: (Int) -> Unit,
    onAudio: (Int) -> Unit,
    onSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
    subtitleStyle: SubtitleStyle? = null,
    onSubtitleStyle: (SubtitleStyle) -> Unit = {},
    styleBackground: Boolean = true,
    otherPlayer: String? = null,
    onOtherPlayer: () -> Unit = {},
    subtitleDelayMs: Long = 0L,
    onSubtitleDelay: ((Long) -> Unit)? = null,
    audioDelayMs: Long = 0L,
    onAudioDelay: ((Long) -> Unit)? = null,
    resizeLabel: String? = null,
    onCycleResize: (() -> Unit)? = null,
    preferSoftware: Boolean? = null,
    onToggleSoftware: (() -> Unit)? = null,
    autoplayNext: Boolean? = null,
    onToggleAutoplay: (() -> Unit)? = null,
    subtitlesOffByDefault: Boolean? = null,
    onToggleSubtitlesOffDefault: (() -> Unit)? = null,
    onOpenSubtitlesTab: (() -> Unit)? = null,
) {
    MenuBackHandler(onBack = onDismiss)
    val accent = PlayerOverlayTheme.accent
    val accentBg = PlayerOverlayTheme.accentBg
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close the menu", onClick = onDismiss),
    )
    val panelShape = if (onTv) RectangleShape else RoundedCornerShape(24.dp)
    Surface(
        color = if (onTv) Palette.Night else PanelBg,
        contentColor = if (onTv) Palette.Text else PanelText,
        shape = panelShape,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(if (onTv) 0.dp else 12.dp)
            .width(if (onTv) 440.dp else 360.dp)
            .fillMaxHeight()
            .then(if (onTv) Modifier else Modifier.border(0.8.dp, PanelRim, panelShape)),
    ) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = if (onTv) 28.dp else 20.dp, end = 4.dp, top = if (onTv) 28.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (menu) {
                        PlayerMenu.SUBTITLES -> "Subtitles"
                        PlayerMenu.AUDIO -> "Audio"
                        PlayerMenu.SETTINGS -> "Playback settings"
                    },
                    style = if (onTv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (onTv) Palette.Text else PanelText,
                    modifier = Modifier.weight(1f),
                )
                if (!onTv) IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close the menu", tint = PanelText) }
            }
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
                when (menu) {
                    PlayerMenu.SUBTITLES -> {
                        choices(content.subtitles, accent, onSubtitle)
                        if (content.subtitles.size <= 1) {
                            item(key = "no-subs") {
                                Text(
                                    "No built-in or addon subtitles found for this stream yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (onTv) Palette.TextDim else PanelTextDim,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                )
                            }
                        }
                        if (subtitleStyle != null) {
                            subtitleStyleItems(subtitleStyle, onSubtitleStyle, styleBackground, accent, accentBg)
                        }
                        if (onSubtitleDelay != null) {
                            subtitleDelayItem(subtitleDelayMs, onSubtitleDelay, accent)
                        }
                    }
                    PlayerMenu.AUDIO -> {
                        if (content.audio.isEmpty()) {
                            item(key = "single-audio") {
                                Text(
                                    "Only one audio track in this stream.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (onTv) Palette.TextDim else PanelTextDim,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                )
                            }
                        } else {
                            choices(content.audio, accent, onAudio)
                        }
                        if (onAudioDelay != null) {
                            audioDelayItem(audioDelayMs, onAudioDelay, accent)
                        }
                    }
                    PlayerMenu.SETTINGS -> {
                        if (content.speeds.isNotEmpty()) {
                            item(key = "speed-h") { SectionTitle("Speed", accent) }
                            item(key = "speed") {
                                FlowRow(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    for (speed in content.speeds) {
                                        FilterChip(
                                            selected = speed == content.speed,
                                            onClick = { onSpeed(speed) },
                                            label = { Text(speedLabel(speed)) },
                                            colors = playerChipColors(accent, accentBg),
                                        )
                                    }
                                }
                            }
                        }
                        if (resizeLabel != null && onCycleResize != null) {
                            item(key = "resize-h") { SectionTitle("Aspect ratio", accent) }
                            item(key = "resize") {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PanelInset)
                                        .clickable(onClick = onCycleResize)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Video fit", style = MaterialTheme.typography.bodyLarge, color = PanelText)
                                    Text(resizeLabel, style = MaterialTheme.typography.labelLarge, color = accent)
                                }
                            }
                        }
                        if (!onTv && (subtitleStyle != null || onSubtitleDelay != null || onOpenSubtitlesTab != null)) {
                            item(key = "quick-subs-h") {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("SUBTITLES", style = Overline, color = accent)
                                    if (onOpenSubtitlesTab != null) {
                                        TextButton(onClick = onOpenSubtitlesTab, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                            Text("More options ›", color = accent, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                            item(key = "quick-subs") {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PanelInset)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (content.subtitles.isNotEmpty()) {
                                        val activeSub = content.subtitles.firstOrNull { it.selected }?.title ?: "Off"
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Track", style = MaterialTheme.typography.bodyMedium, color = PanelTextDim)
                                            Text(activeSub, style = MaterialTheme.typography.labelLarge, color = PanelText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
                                        }
                                    }
                                    if (subtitleStyle != null) {
                                        var showSizeInput by remember { mutableStateOf(false) }
                                        if (showSizeInput) {
                                            SubtitleSizeInputDialog(
                                                currentSp = subtitleStyle.fontSizeSp,
                                                accent = accent,
                                                onDismiss = { showSizeInput = false },
                                                onConfirm = { sp ->
                                                    showSizeInput = false
                                                    onSubtitleStyle(subtitleStyle.copy(size = SubtitleSize.nearest(sp), fontSizeSp = sp))
                                                },
                                            )
                                        }
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("Size", style = MaterialTheme.typography.bodyMedium, color = PanelTextDim)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(
                                                    enabled = subtitleStyle.fontSizeSp > SubtitleStyle.MIN_FONT_SP,
                                                    onClick = {
                                                        val next = (subtitleStyle.fontSizeSp - 1).coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                                                        onSubtitleStyle(subtitleStyle.copy(size = SubtitleSize.nearest(next), fontSizeSp = next))
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                ) { Text("−", color = PanelText, style = MaterialTheme.typography.titleMedium) }
                                                Text(
                                                    "${subtitleStyle.fontSizeSp} sp",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = accent,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable(role = Role.Button) { showSizeInput = true }
                                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                                )
                                                TextButton(
                                                    enabled = subtitleStyle.fontSizeSp < SubtitleStyle.MAX_FONT_SP,
                                                    onClick = {
                                                        val next = (subtitleStyle.fontSizeSp + 1).coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                                                        onSubtitleStyle(subtitleStyle.copy(size = SubtitleSize.nearest(next), fontSizeSp = next))
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                ) { Text("+", color = PanelText, style = MaterialTheme.typography.titleMedium) }
                                            }
                                        }
                                    }
                                    if (onSubtitleDelay != null) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("Sync", style = MaterialTheme.typography.bodyMedium, color = PanelTextDim)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(
                                                    onClick = { onSubtitleDelay((subtitleDelayMs - 250L).coerceIn(-10_000L, 10_000L)) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                ) { Text("−0.25s", color = PanelText, style = MaterialTheme.typography.labelMedium) }
                                                TextButton(
                                                    onClick = { onSubtitleDelay(0L) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                ) { Text(formatDelaySeconds(subtitleDelayMs), color = if (subtitleDelayMs == 0L) PanelTextDim else accent, style = MaterialTheme.typography.labelMedium) }
                                                TextButton(
                                                    onClick = { onSubtitleDelay((subtitleDelayMs + 250L).coerceIn(-10_000L, 10_000L)) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                ) { Text("+0.25s", color = PanelText, style = MaterialTheme.typography.labelMedium) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val hasPlaybackToggles = (autoplayNext != null && onToggleAutoplay != null) ||
                            (subtitlesOffByDefault != null && onToggleSubtitlesOffDefault != null) ||
                            (preferSoftware != null && onToggleSoftware != null)
                        if (hasPlaybackToggles) {
                            item(key = "playback-h") { SectionTitle("Playback", accent) }
                            item(key = "playback-toggles") {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PanelInset),
                                ) {
                                    if (autoplayNext != null && onToggleAutoplay != null) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .toggleable(value = autoplayNext, role = Role.Switch, onValueChange = { onToggleAutoplay() })
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Autoplay next episode", style = MaterialTheme.typography.bodyMedium, color = PanelText, modifier = Modifier.weight(1f).padding(end = 12.dp))
                                            Switch(checked = autoplayNext, onCheckedChange = null)
                                        }
                                    }
                                    if (subtitlesOffByDefault != null && onToggleSubtitlesOffDefault != null) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .toggleable(value = subtitlesOffByDefault, role = Role.Switch, onValueChange = { onToggleSubtitlesOffDefault() })
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Subtitles off by default", style = MaterialTheme.typography.bodyMedium, color = PanelText, modifier = Modifier.weight(1f).padding(end = 12.dp))
                                            Switch(checked = subtitlesOffByDefault, onCheckedChange = null)
                                        }
                                    }
                                    if (preferSoftware != null && onToggleSoftware != null) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .toggleable(value = preferSoftware, role = Role.Switch, onValueChange = { onToggleSoftware() })
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                                Text("Prefer software (FFmpeg)", style = MaterialTheme.typography.bodyMedium, color = PanelText)
                                                Text(
                                                    "Helpful for 10-bit/HDR glitches. Reopens at current position.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = PanelTextDim,
                                                )
                                            }
                                            Switch(checked = preferSoftware, onCheckedChange = null)
                                        }
                                    }
                                }
                            }
                        }
                        if (content.audio.isNotEmpty()) {
                            item(key = "audio-h") { SectionTitle("Audio", accent) }
                            choices(content.audio, accent, onAudio)
                        }
                        if (otherPlayer != null) item(key = "other") {
                            TextButton(onClick = onOtherPlayer, modifier = Modifier.padding(start = 8.dp, top = 12.dp)) {
                                Text(otherPlayer, color = accent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.subtitleStyleItems(
    style: SubtitleStyle,
    onChange: (SubtitleStyle) -> Unit,
    withBackground: Boolean,
    accent: Color,
    accentBg: Color,
) {
    item(key = "style-h") { SectionTitle("Style", accent) }
    item(key = "style-size") {
        var showSizeInput by remember { mutableStateOf(false) }
        if (showSizeInput) {
            SubtitleSizeInputDialog(
                currentSp = style.fontSizeSp,
                accent = accent,
                onDismiss = { showSizeInput = false },
                onConfirm = { sp ->
                    showSizeInput = false
                    onChange(style.copy(size = SubtitleSize.nearest(sp), fontSizeSp = sp))
                },
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Font size", style = MaterialTheme.typography.bodyMedium, color = if (onTv) Palette.TextDim else PanelTextDim)
                Text(
                    "${style.fontSizeSp} sp",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                    modifier = if (onTv) Modifier else Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { showSizeInput = true }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = {
                        val next = (style.fontSizeSp - 1).coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                        onChange(style.copy(size = SubtitleSize.nearest(next), fontSizeSp = next))
                    },
                    enabled = style.fontSizeSp > SubtitleStyle.MIN_FONT_SP,
                ) { Text("−", color = PanelText, style = MaterialTheme.typography.titleMedium) }
                Slider(
                    value = style.fontSizeSp.toFloat(),
                    onValueChange = { raw ->
                        val next = raw.roundToInt().coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                        onChange(style.copy(size = SubtitleSize.nearest(next), fontSizeSp = next))
                    },
                    valueRange = SubtitleStyle.MIN_FONT_SP.toFloat()..SubtitleStyle.MAX_FONT_SP.toFloat(),
                    steps = SubtitleStyle.MAX_FONT_SP - SubtitleStyle.MIN_FONT_SP - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = PanelRim,
                    ),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Subtitle font size ${style.fontSizeSp} sp" },
                )
                TextButton(
                    onClick = {
                        val next = (style.fontSizeSp + 1).coerceIn(SubtitleStyle.MIN_FONT_SP, SubtitleStyle.MAX_FONT_SP)
                        onChange(style.copy(size = SubtitleSize.nearest(next), fontSizeSp = next))
                    },
                    enabled = style.fontSizeSp < SubtitleStyle.MAX_FONT_SP,
                ) { Text("+", color = PanelText, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
    if (!onTv) {
        item(key = "style-color") {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
                Text("Text color", style = MaterialTheme.typography.bodyMedium, color = PanelTextDim)
                FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in SubtitleColor.entries) {
                        val selected = style.color == c
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) accentBg else PanelInset)
                                .border(if (selected) 1.dp else 0.6.dp, if (selected) accent else PanelRim, RoundedCornerShape(10.dp))
                                .clickable { onChange(style.copy(color = c)) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(c.argb)).border(0.5.dp, Color.Black.copy(alpha = 0.4f), CircleShape))
                            Text(c.label, style = MaterialTheme.typography.labelMedium, color = if (selected) accent else PanelText)
                        }
                    }
                }
            }
        }
    }
    if (withBackground) {
        if (onTv) {
            item(key = "style-bg") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = style.background, role = Role.Switch, onValueChange = { onChange(style.copy(background = it, bgStyle = if (it) SubtitleBgStyle.SHADOW_BOX else SubtitleBgStyle.OUTLINE)) })
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Background", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 16.dp))
                    Switch(checked = style.background, onCheckedChange = null)
                }
            }
        } else {
            item(key = "style-bg-style") {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
                    Text("Background", style = MaterialTheme.typography.bodyMedium, color = PanelTextDim)
                    FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (bg in SubtitleBgStyle.entries) {
                            FilterChip(
                                selected = style.bgStyle == bg,
                                onClick = { onChange(style.copy(background = bg != SubtitleBgStyle.OUTLINE, bgStyle = bg)) },
                                label = { Text(bg.label) },
                                colors = playerChipColors(accent, accentBg),
                            )
                        }
                    }
                }
            }
        }
    }
    if (!onTv) {
        item(key = "style-bold") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = style.bold, role = Role.Switch, onValueChange = { onChange(style.copy(bold = it)) })
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Bold text", style = MaterialTheme.typography.bodyLarge, color = PanelText, modifier = Modifier.weight(1f).padding(end = 16.dp))
                Switch(checked = style.bold, onCheckedChange = null)
            }
        }
        item(key = "style-offset") {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp)) {
                Text("Vertical position", style = MaterialTheme.typography.bodyMedium, color = PanelTextDim)
                FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (pct in SUBTITLE_OFFSET_CHOICES) {
                        FilterChip(
                            selected = style.bottomOffsetPct == pct,
                            onClick = { onChange(style.copy(bottomOffsetPct = pct)) },
                            label = { Text("$pct%") },
                            colors = playerChipColors(accent, accentBg),
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.subtitleDelayItem(delayMs: Long, onChange: (Long) -> Unit, accent: Color) {
    item(key = "sub-delay-h") { SectionTitle("Sync / delay", accent) }
    item(key = "sub-delay") {
        val label = formatDelaySeconds(delayMs)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PanelInset)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { onChange((delayMs - 250L).coerceIn(-10_000L, 10_000L)) }) {
                Text("−0.25s", color = PanelText)
            }
            TextButton(onClick = { onChange(0L) }) {
                Text(label, color = if (delayMs == 0L) PanelTextDim else accent, style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = { onChange((delayMs + 250L).coerceIn(-10_000L, 10_000L)) }) {
                Text("+0.25s", color = PanelText)
            }
        }
    }
}

private fun LazyListScope.audioDelayItem(delayMs: Long, onChange: (Long) -> Unit, accent: Color) {
    item(key = "audio-delay-h") { SectionTitle("Audio sync / delay", accent) }
    item(key = "audio-delay") {
        val label = formatAudioDelayMs(delayMs)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PanelInset)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { onChange((delayMs - 50L).coerceIn(-1_000L, 1_000L)) }) {
                Text("−50ms", color = PanelText)
            }
            TextButton(onClick = { onChange(0L) }) {
                Text(label, color = if (delayMs == 0L) PanelTextDim else accent, style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = { onChange((delayMs + 50L).coerceIn(-1_000L, 1_000L)) }) {
                Text("+50ms", color = PanelText)
            }
        }
    }
}

private fun formatAudioDelayMs(delayMs: Long): String = when {
    delayMs == 0L -> "0 ms"
    delayMs > 0L -> "+${delayMs} ms"
    else -> "−${abs(delayMs)} ms"
}

private fun formatDelaySeconds(delayMs: Long): String {
    if (delayMs == 0L) return "0.00s"
    val sign = if (delayMs > 0L) "+" else "−"
    val hundredths = ((abs(delayMs) / 10.0).roundToInt())
    val whole = hundredths / 100
    val frac = (hundredths % 100).toString().padStart(2, '0')
    return "$sign$whole.${frac}s"
}

private fun LazyListScope.choices(list: List<MenuChoice>, accent: Color, onChoose: (Int) -> Unit) {
    items(list, key = { "c:${it.id}" }) { choice -> ChoiceRow(choice, accent, onClick = { onChoose(choice.id) }) }
}

@Composable
private fun SectionTitle(text: String, accent: Color) {
    Text(
        if (onTv) text else text.uppercase(),
        style = if (onTv) MaterialTheme.typography.titleMedium else Overline,
        color = if (onTv) Palette.Text else accent,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp),
    )
}

@Composable
private fun ChoiceRow(choice: MenuChoice, accent: Color, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val on = touches.hasRemote()
    val normalText = if (onTv) Palette.Text else PanelText
    val dimText = if (onTv) Palette.TextDim else PanelTextDim
    val active = if (onTv) Palette.Amber else accent
    Row(
        Modifier
            .padding(horizontal = if (onTv) 12.dp else 0.dp)
            .fillMaxWidth()
            .then(if (onTv) Modifier.lit(on) else Modifier)
            .selectable(selected = choice.selected, interactionSource = touches, indication = if (onTv) null else LocalIndication.current, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (onTv) 16.dp else 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Lit(on) {
        Column(Modifier.weight(1f)) {
            Text(
                choice.title,
                style = MaterialTheme.typography.bodyLarge,
                color = shade(if (choice.selected) active else normalText),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            choice.detail?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = shade(dimText), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (choice.selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = shade(active))
        }
    } }
}

/** "Normal", "1.25x", "0.5x", "2x". */
fun speedLabel(speed: Float): String =
    if (speed == 1f) "Normal" else (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0')) + "x"

@Composable
private fun playerChipColors(accent: Color, accentBg: Color) = FilterChipDefaults.filterChipColors(
    containerColor = if (onTv) Color.Transparent else PanelInset,
    labelColor = if (onTv) Palette.Text else PanelText,
    selectedContainerColor = if (onTv) Palette.AmberDeep else accentBg,
    selectedLabelColor = if (onTv) Palette.Amber else accent,
    selectedTrailingIconColor = if (onTv) Palette.Amber else accent,
)

/** A chosen chip, the same all over the app: accent words on a tinted container. */
@Composable
fun amberChip() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Palette.AmberDeep,
    selectedLabelColor = Palette.Amber,
    selectedTrailingIconColor = Palette.Amber,
)

@Composable
private fun SubtitleSizeInputDialog(
    currentSp: Int,
    accent: Color,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var draft by remember(currentSp) { mutableStateOf(currentSp.toString()) }
    val parsed = draft.trim().toIntOrNull()
    val valid = parsed != null && parsed in SubtitleStyle.MIN_FONT_SP..SubtitleStyle.MAX_FONT_SP
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subtitle font size") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter a size between ${SubtitleStyle.MIN_FONT_SP} and ${SubtitleStyle.MAX_FONT_SP} sp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PanelTextDim,
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { next ->
                        if (next.length <= 3 && next.all { it.isDigit() }) draft = next
                    },
                    singleLine = true,
                    suffix = { Text("sp") },
                    isError = draft.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let(onConfirm) }, enabled = valid) {
                Text("Apply", color = if (valid) accent else PanelTextDim)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = PanelTextDim) }
        },
        containerColor = PanelBg,
    )
}

/** The system back gesture closes a menu (Android). iOS has no system back: menus close by a tap. */
@Composable
expect fun MenuBackHandler(onBack: () -> Unit)
