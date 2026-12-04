package lt.unwalked.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.PaletteColors
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.domain.recommendation.CategoryGroup

@Composable
fun PlaceThumbnail(id: Long, group: CategoryGroup, photo: suspend () -> String?, size: Dp = 64.dp) {
    val color = LocalPalette.current.colorOf(group)
    Box(
        Modifier
            .size(size)
            .background(color.copy(alpha = 0.18f).compositeOver(Palette.Panel), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Icon(group.icon(), contentDescription = null, tint = color, modifier = Modifier.size(size * 0.44f))
        val url by produceState<String?>(null, id) { value = photo() }
        url?.let {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(it).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(MaterialTheme.shapes.small),
            )
        }
    }
}

fun CategoryGroup.icon(): ImageVector = when (this) {
    CategoryGroup.Food -> SoftIcons.Food
    CategoryGroup.Nature -> SoftIcons.Park
    CategoryGroup.Culture -> SoftIcons.Culture
    CategoryGroup.Shops -> SoftIcons.Shops
    else -> SoftIcons.Place
}

fun PaletteColors.colorOf(group: CategoryGroup): Color = when (group) {
    CategoryGroup.Food -> food
    CategoryGroup.Nature -> nature
    CategoryGroup.Culture -> culture
    CategoryGroup.Shops -> shops
    else -> otherPlace
}
