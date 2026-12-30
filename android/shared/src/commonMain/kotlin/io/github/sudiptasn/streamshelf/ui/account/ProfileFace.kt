package io.github.sudiptasn.streamshelf.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.sudiptasn.streamshelf.bridge.Profile

internal val ProfileAvatarIndices = 0..11

private val AvatarGradients = listOf(
    Color(0xFF4F46E5) to Color(0xFF7C3AED),
    Color(0xFF0284C7) to Color(0xFF2563EB),
    Color(0xFF0D9488) to Color(0xFF059669),
    Color(0xFFDB2777) to Color(0xFF9333EA),
    Color(0xFFEA580C) to Color(0xFFD97706),
    Color(0xFFE11D48) to Color(0xFFBE123C),
    Color(0xFF6366F1) to Color(0xFF06B6D4),
    Color(0xFF8B5CF6) to Color(0xFFEC4899),
    Color(0xFF14B8A6) to Color(0xFF3B82F6),
    Color(0xFFF59E0B) to Color(0xFFEF4444),
    Color(0xFF64748B) to Color(0xFF334155),
    Color(0xFF10B981) to Color(0xFF0F766E),
)

internal fun profilePictureOf(profile: Profile): String? = profile.picture?.takeIf { it.isNotBlank() }

/** Circular profile avatar with rich gradient fallback + initial, overlaid by custom picture if present. */
@Composable
internal fun ProfileFace(
    name: String,
    picture: String?,
    colorIndex: Int,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val pair = AvatarGradients[kotlin.math.abs(colorIndex) % AvatarGradients.size]
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(pair.first, pair.second)))
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) {
            Text(
                text = initialOf(name.ifBlank { "?" }),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.44f).sp,
            )
        }
        if (!picture.isNullOrBlank()) {
            AsyncImage(
                model = picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
