package lt.ehu.unwalked.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import lt.ehu.unwalked.core.ui.theme.Palette

@Composable
fun <T> ChipRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    overMap: Boolean = false,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val isSelected = option == selected
            Surface(
                selected = isSelected,
                onClick = { onSelect(option) },
                shape = CircleShape,
                color = when {
                    isSelected -> Palette.Accent
                    overMap -> Palette.Panel.copy(alpha = 0.9f)
                    else -> Palette.PanelHigh
                },
                contentColor = if (isSelected) Palette.OnAccent else Palette.Foreground,
                modifier = Modifier.weight(1f).heightIn(min = 36.dp).semantics { role = Role.Tab },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
                    Text(label(option), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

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
