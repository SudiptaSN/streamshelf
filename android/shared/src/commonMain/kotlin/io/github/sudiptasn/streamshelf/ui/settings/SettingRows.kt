package io.github.sudiptasn.streamshelf.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.ui.common.AlertDialog
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.DropdownMenuItem
import io.github.sudiptasn.streamshelf.ui.common.Menu
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.common.markIn
import io.github.sudiptasn.streamshelf.ui.common.shade
import io.github.sudiptasn.streamshelf.ui.icons.Icons
import io.github.sudiptasn.streamshelf.ui.icons.KeyboardArrowRight
import io.github.sudiptasn.streamshelf.ui.theme.Overline
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalCard

// Settings are rows: a name, and what is chosen. The choices are in a menu, not on the page.

/** Frosted luxury panel grouping related settings rows. */
@Composable
internal fun Card(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().royalCard(MaterialTheme.shapes.large).padding(vertical = 8.dp)) {
        if (title != null) {
            Text(title.uppercase(), style = Overline, color = Palette.Amber, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 4.dp))
        }
        content()
    }
}

@Composable
private fun SettingRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
private fun Value(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = shade(Palette.TextDim), textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Opens another page. [start]: before the name. */
@Composable
internal fun PageRow(name: String, value: String? = null, start: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    SettingRow(Modifier.clickable(interactionSource = null, indication = markIn(MaterialTheme.shapes.medium), role = Role.Button, onClick = onClick)) {
        start?.invoke()
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (value != null) Value(value)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = shade(Palette.TextFaint))
    }
}

/** What can be picked in the menu of a [MenuRow]. */
internal class MenuItem(val label: String, val chosen: Boolean = false, val run: () -> Unit)

/** A tap opens a menu at the value. */
@Composable
internal fun MenuRow(name: String, value: String, items: List<MenuItem>) {
    var open by remember { mutableStateOf(false) }
    SettingRow(Modifier.clickable(interactionSource = null, indication = markIn(MaterialTheme.shapes.medium), role = Role.DropdownList) { open = true }) {
        Text(name, style = MaterialTheme.typography.titleSmall)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            // The menu opens at the value, not at the empty space before it.
            Box {
                Value(value)
                Menu(expanded = open, onDismiss = { open = false }) {
                    items.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label, color = shade(if (item.chosen) Palette.Amber else Palette.Text)) },
                            onClick = {
                                open = false
                                item.run()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** One of a few fixed values. */
@Composable
internal fun <T> ChoiceRow(name: String, choices: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) =
    MenuRow(name, label(chosen), choices.map { choice -> MenuItem(label(choice), chosen = choice == chosen) { onChoose(choice) } })

/** Integer preset row with a `"Custom…"` keyboard input dialog that shows limits (or allows any integer when [max] is null). */
@Composable
internal fun IntChoiceRow(
    name: String,
    choices: List<Int>,
    chosen: Int,
    label: (Int) -> String,
    min: Int = 0,
    max: Int? = null,
    unit: String = "",
    zeroNote: String? = null,
    onChoose: (Int) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val customChosen = chosen !in choices
    val items = choices.map { choice ->
        MenuItem(label(choice), chosen = choice == chosen) { onChoose(choice) }
    } + MenuItem(
        if (customChosen) "Custom (${label(chosen)})…" else "Custom…",
        chosen = customChosen,
    ) { editing = true }
    MenuRow(name, label(chosen), items)
    if (editing) {
        IntInputDialog(
            title = name,
            initialValue = chosen,
            min = min,
            max = max,
            unit = unit,
            zeroNote = zeroNote,
            onDismiss = { editing = false },
            onConfirm = {
                editing = false
                onChoose(it)
            },
        )
    }
}

internal fun validateIntInput(
    draft: String,
    min: Int,
    max: Int? = null,
    unit: String = "",
): Pair<Int?, String?> {
    val clean = draft.trim()
    val unitSuffix = if (unit.isNotBlank()) " $unit" else ""
    if (clean.isEmpty() || clean.any { !it.isDigit() }) {
        return null to "Enter a valid whole number."
    }
    val asLong = clean.toLongOrNull()
    if (asLong == null || asLong > Int.MAX_VALUE) {
        val upper = max ?: Int.MAX_VALUE
        return null to "Value is too large (maximum is $upper$unitSuffix)."
    }
    val parsed = asLong.toInt()
    if (parsed < min) return null to "Minimum is $min$unitSuffix."
    if (max != null && parsed > max) return null to "Maximum is $max$unitSuffix."
    return parsed to null
}

@Composable
internal fun IntInputDialog(
    title: String,
    initialValue: Int,
    min: Int = 0,
    max: Int? = null,
    unit: String = "",
    zeroNote: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var draft by remember(initialValue) { mutableStateOf(initialValue.toString()) }
    var err by remember { mutableStateOf<String?>(null) }
    val unitSuffix = if (unit.isNotBlank()) " $unit" else ""
    val hint = buildString {
        if (max != null) append("Limit: $min–$max$unitSuffix.")
        else append("No upper limit — enter any integer ≥ $min (up to ${Int.MAX_VALUE})$unitSuffix.")
        if (!zeroNote.isNullOrBlank()) append(" ($zeroNote)")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.DialogSurface,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.TextDim)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { raw ->
                        draft = raw.filter { it.isDigit() }
                        err = null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = if (unit.isNotBlank()) ({ Text(unit) }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Rose) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = shade(Palette.TextDim)) }
        },
        confirmButton = {
            Button(onClick = {
                val (parsed, errorMsg) = validateIntInput(draft, min, max, unit)
                if (parsed != null) onConfirm(parsed) else err = errorMsg
            }) { Text("Save") }
        },
    )
}

/** On or off: the whole row is the switch. */
@Composable
internal fun SwitchRow(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(Modifier.toggleable(on, interactionSource = null, indication = markIn(MaterialTheme.shapes.medium), role = Role.Switch, onValueChange = onChange)) {
        Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null)
    }
}
