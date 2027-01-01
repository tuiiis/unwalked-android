package lt.unwalked.feature.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.data.share.SharedLink

private val day = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

fun linksSummary(count: Int): String = when (count) {
    0 -> "No links made on this phone"
    1 -> "1 link that anyone can open"
    else -> "$count links that anyone can open"
}

@Composable
fun SharedLinksDialog(links: List<SharedLink>, enabled: Boolean, online: Boolean, onDelete: (SharedLink) -> Unit, onDismiss: () -> Unit) {
    var deleting by remember { mutableStateOf<SharedLink?>(null) }
    val asked = deleting
    if (asked != null) {
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this link?") },
            text = { Text("The picture is removed from the server and the link stops opening for everyone. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        deleting = null
                        onDelete(asked)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Danger, contentColor = Palette.OnDanger),
                    modifier = Modifier.testTag("confirmDeleteLink"),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shared links") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                links.forEach { link ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(link.name, style = MaterialTheme.typography.titleSmall)
                            Text(LocalDate.parse(link.sharedOn).format(day), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        TextButton(
                            onClick = { deleting = link },
                            enabled = enabled,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.semantics { contentDescription = "Delete ${link.name}" },
                        ) { Text("Delete") }
                    }
                }
                Text(
                    when {
                        !online -> "Deleting a link needs an internet connection."
                        links.isEmpty() -> "Pictures you share from Stats appear here."
                        else -> "Links made on another phone or before version 0.8.4 are not listed. They are removed when you delete your account."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
