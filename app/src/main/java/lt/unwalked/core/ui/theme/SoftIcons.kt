package lt.unwalked.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object SoftIcons {
    val Search = icon("search", "M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14zM16 16l5 5")
    val Filter = icon("filter", "M4 7h9M17 7h3M4 17h3M11 17h9M15 4v6M9 14v6")
    val Profile = icon("profile", "M12 5.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 0 0 0-7zM5 20c1-4 4-5 7-5s6 1 7 5")
    val Map = icon("map", "M4 6l5-2l6 2l5-2v14l-5 2l-6-2l-5 2zM9 4v14M15 6v14")
    val Stats = icon("stats", "M6 20V10M12 20V4M18 20v-7")
    val Walk = icon("walk", "M13 2.2a1.8 1.8 0 1 0 0 3.6a1.8 1.8 0 0 0 0-3.6zM9 21l3-7l-2-3l1-4l4 3l3 1M12 14l3 7")
    val Culture = icon("culture", "M4 20h16M6 20V9l6-5l6 5v11M10 20v-6h4v6")
    val Park = icon("park", "M12 21v-6M12 15c-5 0-7-3-6-6c1-4 4-5 6-5s5 1 6 5c1 3-1 6-6 6z")
    val Food = icon("food", "M6 8h11v6a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM17 9h2a2 2 0 0 1 0 5h-2")
    val Shops = icon("shops", "M6 8h12l1 12H5zM9 8a3 3 0 0 1 6 0")
    val Place = icon("place", "M12 21c-4-5-6-8-6-11a6 6 0 0 1 12 0c0 3-2 6-6 11zM12 7.8a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 0 0 0-4.4z")
    val Streets = icon("streets", "M5 19c4 0 3-7 7-7s3-7 7-7")
    val Calendar = icon("calendar", "M7 6h10a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3zM4 11h16M8 3v4M16 3v4")
    val Clock = icon("clock", "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16zM12 8v4l3 2")
    val Share = icon("share", "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16zM12 12V4M12 12l5.600 5.600")
    val ShareLink = icon("share link", "M18 3a2.500 2.500 0 1 0 0 5a2.500 2.500 0 0 0 0-5zM6 9.500a2.500 2.500 0 1 0 0 5a2.500 2.500 0 0 0 0-5zM18 16a2.500 2.500 0 1 0 0 5a2.500 2.500 0 0 0 0-5zM8.200 10.800l7.600-4.400M8.200 13.200l7.600 4.400")
    val Loop = icon("loop", "M19.5 12a7.5 7.5 0 1 1-2.2-5.3L19.5 9M19.5 4v5h-5")
    val Record = icon("record", "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16zM12 9a3 3 0 1 0 0 6a3 3 0 0 0 0-6z")
    val Sun = icon("sun", "M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M18.700 5.300l-1.400 1.400M6.700 17.300l-1.400 1.400")
    val Moon = icon("moon", "M20 14.500a8 8 0 0 1-10.500-10.500a8 8 0 1 0 10.500 10.500z")
    val Close = icon("close", "M6 6l12 12M18 6l-12 12")
    val Back = icon("back", "M19 12H5M11 18l-6-6l6-6", mirrored = true)
    val Up = icon("up", "M6 15l6-6l6 6")
    val Down = icon("down", "M6 9l6 6l6-6")
    val Next = icon("next", "M9 18l6-6l-6-6", mirrored = true)

    private fun icon(name: String, path: String, mirrored: Boolean = false): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirrored)
        .addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()
}
