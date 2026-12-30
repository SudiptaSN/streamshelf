package io.github.sudiptasn.streamshelf.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sudiptasn.streamshelf.ui.common.Button
import io.github.sudiptasn.streamshelf.ui.common.TextButton
import io.github.sudiptasn.streamshelf.ui.theme.Palette
import io.github.sudiptasn.streamshelf.ui.theme.royalGlass

@Composable
actual fun InlineTrailerPlayer(
    videoId: String,
    title: String,
    modifier: Modifier,
    onClose: () -> Unit,
    onOpenOutside: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .royalGlass(RoundedCornerShape(18.dp), strong = true)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Inline trailer preview requires Android.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextDim,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClose) { Text("Close") }
        Button(onClick = onOpenOutside) { Text("Open") }
    }
}
