package lt.unwalked.feature.map

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

@Composable
fun KeepRecordingDialog(onContinue: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Keep recording after a restart?") },
        text = { Text("Choose \"Allow all the time\" on the next screen. Unwalked will then record your walks when it is closed and after your phone restarts. Your history stays on this phone.") },
        confirmButton = { Button(onClick = onContinue, modifier = Modifier.testTag("allowAlways")) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onLater) { Text("Not now") } },
    )
}
