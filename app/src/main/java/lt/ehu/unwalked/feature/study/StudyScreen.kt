package lt.ehu.unwalked.feature.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import lt.ehu.unwalked.core.ui.components.LocalBottomBar
import lt.ehu.unwalked.core.ui.components.MessageState
import lt.ehu.unwalked.core.ui.components.PrimaryButton
import lt.ehu.unwalked.core.ui.components.SecondaryButton
import lt.ehu.unwalked.core.ui.components.readableWidth
import lt.ehu.unwalked.core.ui.theme.LocalPalette
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.core.ui.theme.SoftIcons
import lt.ehu.unwalked.core.ui.theme.glassBackdrop
import lt.ehu.unwalked.core.ui.theme.softBackground
import lt.ehu.unwalked.core.ui.theme.softCard
import lt.ehu.unwalked.data.local.GuessedVisitEntity

@Composable
fun StudyScreen(visits: List<GuessedVisitEntity>, onBack: () -> Unit, onAnswer: (Long, Boolean, Int?) -> Unit) {
    Column(Modifier.fillMaxSize().glassBackdrop().softBackground().readableWidth().statusBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(SoftIcons.Back, contentDescription = "Back") }
            Text("Help my study", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        if (visits.isEmpty()) {
            MessageState(
                Icons.Outlined.Verified,
                "No visits to check yet",
                "When the app thinks you went to a place you opened, it asks here whether you were there.",
                Modifier.weight(1f),
            )
            return@Column
        }
        LazyColumn(
            Modifier.weight(1f).testTag("guessedVisits"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalBottomBar.current + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "The app thinks you visited these places. Were you there?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Muted,
                )
            }
            items(visits.sortedBy { it.answer != null }, key = { it.placeId }) { visit ->
                Column(
                    Modifier.fillMaxWidth().softCard(MaterialTheme.shapes.large).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(visit.name, style = MaterialTheme.typography.titleSmall)
                    Text(day(visit.visitedAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    when (visit.answer) {
                        null -> VisitQuestion(compact = true) { wasThere, rating -> onAnswer(visit.placeId, wasThere, rating) }

                        "confirmed" -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("You were there", style = MaterialTheme.typography.labelLarge, color = LocalPalette.current.nature)
                            visit.rating?.let { Stars(it, Modifier.padding(start = 8.dp)) }
                        }

                        else -> Text("You were not there", style = MaterialTheme.typography.labelLarge, color = Palette.Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun VisitQuestion(compact: Boolean = false, onAnswer: (Boolean, Int?) -> Unit) {
    var confirmed by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!confirmed) {
            if (!compact) Text("Were you here?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Yes", { confirmed = true }, Modifier.weight(1f).testTag("visitYes"))
                SecondaryButton("No", { onAnswer(false, null) }, Modifier.weight(1f).testTag("visitNo"))
            }
        } else {
            Text("How was it?", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                (1..5).forEach { stars ->
                    IconButton(onClick = { onAnswer(true, stars) }, modifier = Modifier.testTag("rate$stars")) {
                        Icon(Icons.Outlined.StarOutline, contentDescription = "$stars of 5", tint = LocalPalette.current.pin)
                    }
                }
                TextButton(onClick = { onAnswer(true, null) }) { Text("Skip", color = Palette.Muted) }
            }
        }
    }
}

@Composable
private fun Stars(count: Int, modifier: Modifier = Modifier) {
    Row(modifier) {
        (1..5).forEach { Icon(if (it <= count) Icons.Outlined.Star else Icons.Outlined.StarOutline, contentDescription = null, tint = LocalPalette.current.pin) }
    }
}

private fun day(millis: Long) = SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(millis))
