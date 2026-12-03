package lt.ehu.unwalked.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import lt.ehu.unwalked.core.ui.motion.Motion
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.core.ui.theme.glass
import lt.ehu.unwalked.core.ui.theme.softCard

@Composable
fun <T> ChipRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    overMap: Boolean = false,
) {
    val surface = if (overMap) Modifier.glass(CircleShape) else Modifier.softCard(CircleShape)
    val position by animateFloatAsState(options.indexOf(selected).toFloat(), Motion.slide, label = "selection")
    BoxWithConstraints(modifier.fillMaxWidth().then(surface).padding(CHIP_INSET).height(CHIP_HEIGHT)) {
        val width = maxWidth / options.size
        Box(
            Modifier
                .offset { IntOffset((width.toPx() * position).roundToInt(), 0) }
                .width(width)
                .fillMaxHeight()
                .background(Palette.Accent.copy(alpha = 0.24f), CircleShape),
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            options.forEach { option ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .selectable(option == selected, role = Role.Tab, onClick = { onSelect(option) })
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(option), style = MaterialTheme.typography.labelMedium, color = Palette.Foreground, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private val CHIP_INSET = 4.dp
private val CHIP_HEIGHT = 48.dp

@Composable
fun SelectableChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, overMap: Boolean = false) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = if (overMap) Palette.Panel.copy(alpha = 0.9f) else Palette.PanelHigh,
            labelColor = Palette.Foreground,
            selectedContainerColor = Palette.Accent,
            selectedLabelColor = Palette.OnAccent,
        ),
        border = null,
        modifier = modifier,
    )
}
