package lt.ehu.unwalked.feature.interests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import lt.ehu.unwalked.core.ui.components.PrimaryButton
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.domain.recommendation.Interest

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsScreen(initial: Set<Interest>, onSave: (Set<Interest>) -> Unit, onSkip: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(initial.map { it.name }.toSet()) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("What do you like to find?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            "Pick a few. Places like these come first in your recommendations. You can change this later in Data and privacy.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Muted,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            Interest.entries.forEach { interest ->
                val selected = interest.name in chosen
                FilterChip(
                    selected = selected,
                    onClick = { chosen = if (selected) chosen - interest.name else chosen + interest.name },
                    label = { Text(interest.label, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Palette.Background,
                        labelColor = Palette.Foreground,
                        selectedContainerColor = Palette.AccentDeep,
                        selectedLabelColor = Palette.Foreground,
                    ),
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selected, borderColor = Palette.Line, selectedBorderColor = Palette.Accent),
                    modifier = Modifier.testTag("interest-${interest.name}"),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(
            if (chosen.isEmpty()) "Pick at least one" else "Save",
            { onSave(Interest.entries.filter { it.name in chosen }.toSet()) },
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.testTag("saveInterests"),
        )
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
    }
}
