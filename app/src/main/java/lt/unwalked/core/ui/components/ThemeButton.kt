package lt.unwalked.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import lt.unwalked.core.ui.theme.LocalPalette
import lt.unwalked.core.ui.theme.Palette
import lt.unwalked.core.ui.theme.SoftIcons

@Composable
fun ThemeButton(onTheme: (dark: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val dark = LocalPalette.current.isDark
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        IconButton(onClick = { onTheme(!dark) }, modifier = Modifier.testTag("theme")) {
            Icon(if (dark) SoftIcons.Sun else SoftIcons.Moon, contentDescription = if (dark) "Use the light theme" else "Use the dark theme", tint = Palette.Foreground)
        }
    }
}
