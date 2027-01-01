package lt.unwalked.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lt.unwalked.core.ui.components.LocalBottomBar
import lt.unwalked.core.ui.components.PlaceThumbnail
import lt.unwalked.core.ui.components.PrimaryButton
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.core.ui.theme.glass
import lt.unwalked.core.ui.theme.glassBackdrop
import lt.unwalked.domain.recommendation.CategoryGroup
import lt.unwalked.domain.recommendation.CategoryNames

@Composable
fun PlacePreviewScreen(
    id: Long,
    name: String,
    category: String,
    reason: String,
    photo: suspend () -> String?,
    onBack: () -> Unit,
    onRoute: () -> Unit,
    origin: String = "Places",
    map: @Composable (Modifier) -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        Box(Modifier.fillMaxSize().glassBackdrop()) { map(Modifier.fillMaxSize()) }
        Row(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(56.dp)
                .glass(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Back to ${origin.lowercase()}", onClick = onBack),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(SoftIcons.Back, contentDescription = "Back to ${origin.lowercase()}") }
            Text(origin, style = MaterialTheme.typography.titleSmall)
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = LocalBottomBar.current + 10.dp)
                .fillMaxWidth()
                .glass(MaterialTheme.shapes.extraLarge)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                PlaceThumbnail(id, CategoryGroup.of(category), photo, size = 72.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    Text("${CategoryNames.pretty(category)} · $reason", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, maxLines = 2)
                }
            }
            PrimaryButton("Build a route here", onRoute)
        }
    }
}
