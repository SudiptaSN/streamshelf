package dev.streamdl.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import dev.streamdl.app.platform.SimilarItem
import dev.streamdl.app.ui.common.PageSide
import dev.streamdl.app.ui.common.imageModel
import dev.streamdl.app.ui.theme.Palette

/**
 * Netflix-style 2:3 poster grid for "More Like This" on title detail pages.
 * Automatically trims to balanced full rows so there are no trailing empty slots.
 */
@Composable
fun MoreLikeThisSection(
    items: List<SimilarItem>,
    onOpen: (kind: String, metaId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val context = LocalPlatformContext.current
    LaunchedEffect(items) {
        val loader = SingletonImageLoader.get(context)
        items.forEach { item ->
            val model = imageModel(item.poster, thumb = true) ?: return@forEach
            loader.enqueue(ImageRequest.Builder(context).data(model).size(360, 540).build())
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth().padding(horizontal = PageSide, vertical = 18.dp)) {
        val cols = when {
            maxWidth >= 900.dp -> 6
            maxWidth >= 640.dp -> 5
            maxWidth >= 460.dp -> 4
            else -> 3
        }
        val balancedCount = (items.size / cols) * cols
        val shown = if (balancedCount >= cols) items.take(balancedCount) else items.take(cols)
        val rows = shown.chunked(cols)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    "More Like This",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Palette.Text,
                )
                Text(
                    "${shown.size} titles",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextDim,
                )
            }
            rows.forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { item ->
                        SimilarPosterCard(
                            item = item,
                            onClick = { onOpen(item.kind, item.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(cols - rowItems.size) {
                        Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SimilarPosterCard(
    item: SimilarItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Palette.SlateHigh, Palette.Slate)))
                .border(0.65.dp, Brush.verticalGradient(listOf(Palette.CardRimTop, Palette.CardRimBottom)), RoundedCornerShape(12.dp)),
        ) {
            if (!item.poster.isNullOrBlank()) {
                AsyncImage(
                    model = imageModel(item.poster, thumb = true),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val rating = item.rating?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }
            if (rating != null) {
                Text(
                    "★ $rating",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Palette.Amber,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.BadgeBg)
                        .border(0.6.dp, Palette.Amber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp),
                )
            }
        }
        Text(
            item.name,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = Palette.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.year.isNullOrBlank()) {
            Text(
                item.year,
                style = MaterialTheme.typography.labelSmall,
                color = Palette.TextDim,
                maxLines = 1,
            )
        }
    }
}
