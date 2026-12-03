package lt.ehu.unwalked.feature.walk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import lt.ehu.unwalked.core.ui.components.LocalBottomBar
import lt.ehu.unwalked.core.ui.components.Panel
import lt.ehu.unwalked.core.ui.components.PrimaryButton
import lt.ehu.unwalked.core.ui.components.SegmentedChoice
import lt.ehu.unwalked.core.ui.components.readableWidth
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.core.ui.theme.SoftIcons
import lt.ehu.unwalked.core.ui.theme.glassBackdrop
import lt.ehu.unwalked.core.ui.theme.softBackground
import lt.ehu.unwalked.domain.route.RoutePreference
import lt.ehu.unwalked.domain.route.RouteShape
import lt.ehu.unwalked.domain.validation.WalkLength

data class WalkActions(
    val onLength: (Double) -> Unit = {},
    val onShape: (RouteShape) -> Unit = {},
    val onPreference: (RoutePreference) -> Unit = {},
    val onBuild: () -> Unit = {},
)

@Composable
fun WalkScreen(state: WalkFormState, actions: WalkActions) {
    val summary = "${WalkLength.kilometres(state.kilometres)} · about ${WalkLength.duration(state.minutes)}"
    Column(
        Modifier
            .fillMaxSize()
            .glassBackdrop()
            .softBackground()
            .readableWidth()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("New walk", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Panel(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(WalkLength.kilometres(state.kilometres), style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"), modifier = Modifier.testTag("lengthValue"))
            Text("about ${WalkLength.duration(state.minutes)} on foot", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = Palette.Muted)
            Slider(
                value = state.kilometres.toFloat(),
                onValueChange = { actions.onLength(it.toDouble()) },
                valueRange = WalkLength.MIN_KM.toFloat()..WalkLength.MAX_KM.toFloat(),
                steps = WalkLength.STEPS,
                colors = SliderDefaults.colors(inactiveTrackColor = Palette.Outline.copy(alpha = 0.3f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                modifier = Modifier.testTag("lengthSlider").semantics {
                    contentDescription = "Walk length"
                    stateDescription = summary
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text("${WalkLength.kilometres(WalkLength.MIN_KM)} · ${WalkLength.duration(WalkLength.minutes(WalkLength.MIN_KM))}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.weight(1f))
                Text("${WalkLength.kilometres(WalkLength.MAX_KM)} · ${WalkLength.duration(WalkLength.minutes(WalkLength.MAX_KM))}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Label("Route shape")
            SegmentedChoice(RouteShape.entries, state.shape, { it.label }, actions.onShape) { if (it == RouteShape.Loop) SoftIcons.Loop else SoftIcons.Next }
        }
        Panel(Modifier.fillMaxWidth()) {
            Label("Prefer")
            SegmentedChoice(RoutePreference.entries, state.preference, { it.label }, actions.onPreference) { if (it == RoutePreference.Places) SoftIcons.Place else SoftIcons.Streets }
        }
        Text("The route starts where you are.", style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp))
        PrimaryButton("Build route", actions.onBuild, modifier = Modifier.testTag("buildRoute"))
        Spacer(Modifier.height(LocalBottomBar.current))
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, modifier = Modifier.padding(bottom = 10.dp))
}
