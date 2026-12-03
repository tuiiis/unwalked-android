package lt.ehu.unwalked.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.BottomSheetScaffoldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import lt.ehu.unwalked.core.ui.theme.Palette
import lt.ehu.unwalked.core.ui.theme.glass

val LocalBottomBar = compositionLocalOf { 0.dp }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingSheet(
    scaffold: BottomSheetScaffoldState,
    peek: Dp,
    top: Dp,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
    body: @Composable () -> Unit,
) {
    val bottom = LocalBottomBar.current + SHEET_GAP
    BoxWithConstraints(modifier.fillMaxSize()) {
        val full = maxHeight
        BottomSheetScaffold(
            scaffoldState = scaffold,
            sheetPeekHeight = peek + bottom,
            sheetContainerColor = Color.Transparent,
            sheetContentColor = Palette.Foreground,
            containerColor = Palette.Background,
            sheetShadowElevation = 0.dp,
            sheetTonalElevation = 0.dp,
            sheetDragHandle = null,
            sheetSwipeEnabled = swipeEnabled,
            sheetContent = {
                Box(Modifier.fillMaxWidth().height((full - top).coerceAtLeast(peek + bottom))) {
                    Column(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .layout { measurable, constraints ->
                                val offset = runCatching { scaffold.bottomSheetState.requireOffset() }.getOrElse { (full - peek - bottom).toPx() }
                                val height = (full - bottom).toPx() - offset
                                val fixed = height.toInt().coerceIn(0, constraints.maxHeight)
                                val placeable = measurable.measure(constraints.copy(minHeight = fixed, maxHeight = fixed))
                                layout(placeable.width, fixed) { placeable.place(0, 0) }
                            }
                            .fillMaxWidth()
                            .glass(MaterialTheme.shapes.extraLarge),
                        content = content,
                    )
                }
            },
        ) { body() }
    }
}

@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    Box(modifier.padding(top = 10.dp).size(width = 36.dp, height = 4.dp).background(Palette.Outline, CircleShape))
}

private val SHEET_GAP = 10.dp
