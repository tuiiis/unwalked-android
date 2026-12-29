package lt.unwalked.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import lt.unwalked.core.ui.motion.Motion
import lt.unwalked.core.ui.theme.Palette

@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    icon: (T) -> ImageVector? = { null },
) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { option -> SoftChoice(label(option), option == selected, Role.RadioButton, icon(option), Modifier.weight(label(option).length + LABEL_BASE)) { onSelect(option) } }
    }
}

@Composable
fun SoftChoice(
    text: String,
    chosen: Boolean,
    role: Role,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    iconTint: Color = LocalContentColor.current,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    onClick: () -> Unit,
) {
    val fill by animateColorAsState(if (chosen) Palette.Accent.copy(alpha = 0.24f) else Palette.Outline.copy(alpha = 0.16f), tween(Motion.MEDIUM), label = "choice")
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(fill)
            .selectable(chosen, role = role, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, alignment),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, textAlign = if (alignment == Alignment.Start) TextAlign.Start else TextAlign.Center)
    }
}

private const val LABEL_BASE = 16f
