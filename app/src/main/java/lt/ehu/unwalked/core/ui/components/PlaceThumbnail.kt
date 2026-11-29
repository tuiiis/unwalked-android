package lt.ehu.unwalked.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Museum
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.domain.recommendation.CategoryGroup

@Composable
fun PlaceThumbnail(id: Long, group: CategoryGroup, photo: suspend () -> String?, size: Dp = 64.dp) {
    Box(
        Modifier
            .size(size)
            .background(Brush.linearGradient(listOf(Palette.AccentDeep, Palette.PanelHigh)), MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Icon(group.icon(), contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(size * 0.44f))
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
    CategoryGroup.Food -> Icons.Outlined.LocalCafe
    CategoryGroup.Nature -> Icons.Outlined.Park
    CategoryGroup.Culture -> Icons.Outlined.Museum
    CategoryGroup.Shops -> Icons.Outlined.Storefront
    else -> Icons.Outlined.Place
}
