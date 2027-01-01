package lt.unwalked.feature.stats

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import lt.unwalked.core.ui.theme.Palette

class StatsShare(
    val state: ShareState,
    val signedIn: Boolean,
    val onOpen: () -> Unit,
    val onPage: (Int) -> Unit,
    val onPublish: () -> Unit,
    val onClose: () -> Unit,
    val onSignIn: () -> Unit,
)

@Composable
fun ShareDialog(share: StatsShare) {
    val open = share.state as? ShareState.Open ?: return
    val pager = rememberPagerState(initialPage = open.page) { open.count }
    LaunchedEffect(pager.currentPage) { share.onPage(pager.currentPage) }
    AlertDialog(
        onDismissRequest = share.onClose,
        title = { Text("Share your stats") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalPager(pager, pageSpacing = 12.dp, userScrollEnabled = !open.publishing, modifier = Modifier.fillMaxWidth().testTag("sharePager")) { page ->
                    SharePage(open.pictures[page], page in open.failed)
                }
                if (open.count > 1) Dots(open.count, pager.currentPage)
                Text(
                    if (share.signedIn) "Anyone with the link can see this picture, even without the app." else "Sign in to get a link your friends can open. Your walks stay on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Muted,
                )
                Text(
                    "Heads up: a map can show where you live. That's personal, so share it only with people you trust.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Alert,
                )
                open.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Palette.Danger) }
            }
        },
        confirmButton = {
            when {
                share.signedIn -> Button(onClick = share.onPublish, enabled = open.picture != null && !open.publishing, modifier = Modifier.testTag("publishShare")) { Text(if (open.publishing) "Sharing…" else "Share link") }
                else -> Button(onClick = share.onSignIn, modifier = Modifier.testTag("signInToShare")) { Text("Sign in to share") }
            }
        },
        dismissButton = { TextButton(onClick = share.onClose) { Text("Cancel") } },
    )
}

@Composable
private fun SharePage(picture: SharePicture?, failed: Boolean) {
    Box(Modifier.fillMaxWidth().aspectRatio(CARD_RATIO).clip(MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
        when {
            picture != null -> {
                val preview = remember(picture) { BitmapFactory.decodeByteArray(picture.jpeg, 0, picture.jpeg.size)?.asImageBitmap() }
                preview?.let { Image(it, contentDescription = "Picture to share: ${picture.name}", modifier = Modifier.fillMaxWidth().aspectRatio(CARD_RATIO)) }
            }

            failed -> Text("Could not draw this picture.", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)

            else -> CircularProgressIndicator(Modifier.size(32.dp).testTag("shareProgress"))
        }
    }
}

@Composable
private fun Dots(count: Int, current: Int) {
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = "Picture ${current + 1} of $count" },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            Box(Modifier.size(if (index == current) 8.dp else 6.dp).clip(CircleShape).background(if (index == current) Palette.Accent else Palette.Line))
        }
    }
}

private const val CARD_RATIO = 1080f / 1350f
