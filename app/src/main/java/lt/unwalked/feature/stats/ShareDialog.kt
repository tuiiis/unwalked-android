package lt.unwalked.feature.stats

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import lt.unwalked.core.ui.theme.Palette

class StatsShare(
    val state: ShareState,
    val signedIn: Boolean,
    val onOpen: () -> Unit,
    val onPublish: () -> Unit,
    val onClose: () -> Unit,
    val onSignIn: () -> Unit,
)

@Composable
fun ShareDialog(share: StatsShare) {
    val ready = share.state as? ShareState.Ready
    if (ready == null && share.state != ShareState.Preparing) return
    AlertDialog(
        onDismissRequest = share.onClose,
        title = { Text("Share your stats") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ready == null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(CARD_RATIO), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp).testTag("shareProgress"))
                    }
                } else {
                    val preview = remember(ready.picture) { BitmapFactory.decodeByteArray(ready.picture.jpeg, 0, ready.picture.jpeg.size)?.asImageBitmap() }
                    preview?.let { Image(it, contentDescription = "Picture to share: ${ready.picture.name}", modifier = Modifier.fillMaxWidth().aspectRatio(CARD_RATIO).clip(MaterialTheme.shapes.medium)) }
                    Text(
                        if (share.signedIn) "Anyone with the link can see this picture. The area around your home is blurred." else "Sharing makes a public link, so it needs an account. Your walks stay on this phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Palette.Muted,
                    )
                    ready.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Danger) }
                }
            }
        },
        confirmButton = {
            when {
                ready == null -> Unit
                share.signedIn -> Button(onClick = share.onPublish, enabled = !ready.publishing, modifier = Modifier.testTag("publishShare")) { Text(if (ready.publishing) "Sharing…" else "Share link") }
                else -> Button(onClick = share.onSignIn, modifier = Modifier.testTag("signInToShare")) { Text("Sign in to share") }
            }
        },
        dismissButton = { TextButton(onClick = share.onClose) { Text("Cancel") } },
    )
}

private const val CARD_RATIO = 1080f / 1350f
