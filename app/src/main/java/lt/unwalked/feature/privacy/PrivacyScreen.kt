package lt.unwalked.feature.privacy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import lt.unwalked.BuildConfig
import lt.unwalked.core.ui.components.LocalBottomBar
import lt.unwalked.core.ui.components.readableWidth
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons
import lt.unwalked.core.ui.theme.glassBackdrop
import lt.unwalked.core.ui.theme.softBackground
import lt.unwalked.core.ui.theme.softCard
import lt.unwalked.data.settings.Retention
import lt.unwalked.data.settings.ThemeMode
import lt.unwalked.data.share.SharedLink

data class PrivacyActions(
    val onBack: () -> Unit = {},
    val onStudyConsent: (Boolean) -> Unit = {},
    val onRecording: (Boolean) -> Unit = {},
    val onRetention: (Retention) -> Unit = {},
    val onExport: () -> Unit = {},
    val onImportTimeline: () -> Unit = {},
    val onOpenLocationSettings: () -> Unit = {},
    val onCancelTask: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSample: () -> Unit = {},
    val onSignIn: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onDeleteAccount: () -> Unit = {},
    val onDeleteLink: (SharedLink) -> Unit = {},
    val onPrivacyPolicy: () -> Unit = {},
    val onInterests: () -> Unit = {},
    val onStudy: () -> Unit = {},
    val unanswered: Int = 0,
    val interests: String = "",
    val theme: ThemeMode = ThemeMode.System,
    val onTheme: (ThemeMode) -> Unit = {},
)

@Composable
fun PrivacyScreen(state: PrivacyUiState, online: Boolean, actions: PrivacyActions) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmAccountDeletion by rememberSaveable { mutableStateOf(false) }
    var chooseRetention by rememberSaveable { mutableStateOf(false) }
    var chooseTheme by rememberSaveable { mutableStateOf(false) }
    var showLinks by rememberSaveable { mutableStateOf(false) }
    var timelineGuide by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().glassBackdrop().softBackground().readableWidth().statusBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.onBack) { Icon(SoftIcons.Back, contentDescription = "Back") }
            Text("Data and privacy", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        }
        Group("History") {
            SwitchRow(
                "Record walks",
                if (state.recording) "Location is saved on this phone while you move" else "Nothing is being recorded",
                state.recording,
                actions.onRecording,
                Modifier.testTag("recording"),
            )
            Seam()
            LinkRow("Keep history", state.retention.label, onClick = { chooseRetention = true })
            Seam()
            LinkRow("Export my data", "JSON file with your walks, visits, settings and shared links", enabled = !state.busy, onClick = actions.onExport)
            Seam()
            LinkRow(
                "Import Google Timeline",
                "Timeline.json exported from Android settings. Only walks are added",
                enabled = !state.busy,
                onClick = { timelineGuide = true },
            )
            Seam()
            LinkRow(
                "Delete all location history",
                if (online) "Visits, walked streets and statistics" else "Needs an internet connection",
                color = MaterialTheme.colorScheme.error,
                enabled = online && !state.busy,
                onClick = { confirmDelete = true },
                tag = "deleteHistory",
            )
        }
        Group("Study") {
            SwitchRow(
                "Help the study",
                "Send anonymous reactions to recommendations: whether you opened a place, chose Not now or later went there, its category and how new it was for you as low, medium or high. Never your location.",
                state.studyConsent,
                actions.onStudyConsent,
            )
            if (state.studyConsent) {
                Seam()
                LinkRow(
                    "Help my study",
                    when (actions.unanswered) {
                        0 -> "Places the app thinks you visited"
                        1 -> "1 visit waits for your answer"
                        else -> "${actions.unanswered} visits wait for your answer"
                    },
                    onClick = actions.onStudy,
                    tag = "helpMyStudy",
                )
            }
        }
        Group("Appearance") {
            LinkRow("Theme", actions.theme.label, onClick = { chooseTheme = true }, tag = "theme")
        }
        Group("Account") {
            LinkRow("Your interests", actions.interests.ifEmpty { "Not chosen yet" }, onClick = actions.onInterests)
            Seam()
            if (state.guest) {
                LinkRow("Sign in or create an account", "You are using the app without an account", enabled = !state.busy, onClick = actions.onSignIn, tag = "signIn")
            } else {
                LinkRow("Shared links", linksSummary(state.sharedLinks.size), onClick = { showLinks = true }, tag = "sharedLinks")
                Seam()
                LinkRow("Sign out", state.email ?: "", onClick = actions.onSignOut)
                Seam()
                LinkRow(
                    "Delete account",
                    if (online) "Your account and all data on this phone" else "Needs an internet connection",
                    color = MaterialTheme.colorScheme.error,
                    enabled = online && !state.busy,
                    onClick = { confirmAccountDeletion = true },
                    tag = "deleteAccount",
                )
            }
        }
        Group("About") {
            LinkRow("Privacy policy", "What is collected, why and your rights", onClick = actions.onPrivacyPolicy, tag = "privacyPolicy")
        }
        Group("Developer options") {
            LinkRow("Generate sample walks", "Half a year of walks around you and trips to 5 capitals. Needs internet", enabled = !state.busy, onClick = actions.onSample)
        }
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Muted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
        Spacer(Modifier.height(LocalBottomBar.current + 24.dp))
    }
    if (timelineGuide) {
        TimelineGuide(
            onOpenSettings = actions.onOpenLocationSettings,
            onChooseFile = {
                timelineGuide = false
                actions.onImportTimeline()
            },
            onDismiss = { timelineGuide = false },
        )
    }
    state.task?.let { task ->
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            icon = { CircularProgressIndicator(Modifier.size(32.dp).testTag("importProgress")) },
            title = { Text(task.title) },
            text = { Text(task.body) },
            confirmButton = {},
            dismissButton = { TextButton(onClick = actions.onCancelTask) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all history?") },
            text = { Text("All visits, walked streets and your statistics will be removed from this phone. This cannot be undone. Export your data first if you want a copy.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        actions.onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Danger, contentColor = Palette.OnDanger),
                    modifier = Modifier.testTag("confirmDelete"),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (confirmAccountDeletion) {
        AlertDialog(
            onDismissRequest = { confirmAccountDeletion = false },
            title = { Text("Delete your account?") },
            text = { Text("Your account and shared achievements will be removed from the server, and all visits, walked streets, statistics and settings from this phone. Anonymous study answers already sent cannot be found or removed. This cannot be undone. Export your data first if you want a copy.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmAccountDeletion = false
                        actions.onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Danger, contentColor = Palette.OnDanger),
                    modifier = Modifier.testTag("confirmDeleteAccount"),
                ) { Text("Delete account") }
            },
            dismissButton = { TextButton(onClick = { confirmAccountDeletion = false }) { Text("Cancel") } },
        )
    }
    if (showLinks) {
        SharedLinksDialog(state.sharedLinks, enabled = online && !state.busy, online = online, onDelete = actions.onDeleteLink, onDismiss = { showLinks = false })
    }
    if (chooseRetention) {
        ChoiceDialog("Keep history", Retention.entries, state.retention, { it.label }, "Older visits are removed automatically.", { chooseRetention = false }, actions.onRetention)
    }
    if (chooseTheme) {
        ChoiceDialog("Theme", ThemeMode.entries, actions.theme, { it.label }, null, { chooseTheme = false }, actions.onTheme)
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<T>, selected: T, label: (T) -> String, note: String?, onDismiss: () -> Unit, onChoose: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == selected, role = Role.RadioButton) {
                                onDismiss()
                                onChoose(option)
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), modifier = Modifier.padding(start = 12.dp))
                    }
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(title)
    Column(Modifier.padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large).softCard(MaterialTheme.shapes.large), content = content)
}

@Composable
private fun Seam() = HorizontalDivider(color = Palette.Outline.copy(alpha = 0.2f), modifier = Modifier.padding(start = 16.dp))

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Palette.Accent,
        modifier = Modifier.padding(start = 28.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LinkRow(
    title: String,
    subtitle: String,
    color: Color = Palette.Foreground,
    enabled: Boolean = true,
    onClick: () -> Unit,
    tag: String = title,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) color else color.copy(alpha = 0.45f))
            if (subtitle.isNotEmpty()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        Icon(SoftIcons.Next, contentDescription = null, tint = Palette.Muted)
    }
}
