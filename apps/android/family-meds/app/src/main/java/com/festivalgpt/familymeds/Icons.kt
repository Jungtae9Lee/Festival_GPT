package com.festivalgpt.familymeds

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 앱 전용 선 아이콘 (24 격자, 1.8 두께). 아이콘 라이브러리 없이 필요한 것만 그린다. */
object AppIcons {
    private fun line(name: String, d: String, width: Float = 1.8f) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(d),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    val Check = line("check", "M5 12.5l4.5 4.5L19 7.5", 2.4f)
    val Plus = line("plus", "M12 5v14M5 12h14")
    val ChevronLeft = line("left", "M15 5l-7 7 7 7")
    val ChevronRight = line("right", "M9 5l7 7-7 7")
    val Back = line("back", "M19 12H5M11 6l-6 6 6 6")
    val Close = line("close", "M6 6l12 12M18 6L6 18")
    val Share = line(
        "share",
        "M18 8a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM18 22a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM8.6 13.5l6.8 4M15.4 6.5l-6.8 4",
    )
    val Pill = line("pill", "M4.9 12.1L12.1 4.9a5.05 5.05 0 0 1 7.1 7.1L12.1 19.1a5.05 5.05 0 0 1-7.1-7.1zM8.5 8.5l7 7")
    val Calendar = line("calendar", "M4 6.5A1.5 1.5 0 0 1 5.5 5h13A1.5 1.5 0 0 1 20 6.5v12a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18.5zM4 10h16M8 3v4M16 3v4")
    val People = line(
        "people",
        "M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6M16 4.3a3.5 3.5 0 0 1 0 6.4M18 14.4c2 .7 3.5 2.7 3.5 5.6",
    )
    val Sliders = line("sliders", "M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4")
    val Bell = line("bell", "M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0")
    val Trash = line("trash", "M4 7h16M9 7V4.5h6V7M6 7l1 13h10l1-13M10 11v5M14 11v5")
    val Pencil = line("pencil", "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4")
    val Clock = line("clock", "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5l3 2")
    val Flame = line(
        "flame",
        "M12 21c-3.9 0-6.5-2.6-6.5-6.2 0-3.4 2.4-5.3 3.6-8.3.9 1.6 1.8 2.5 2.9 2.9C12.4 6.8 13.4 4.4 15 3c.3 3.3 3.5 5.6 3.5 10.8 0 4.4-2.6 7.2-6.5 7.2z",
    )
}
