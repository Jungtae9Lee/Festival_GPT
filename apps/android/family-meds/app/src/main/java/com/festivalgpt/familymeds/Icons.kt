package com.festivalgpt.familymeds

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 앱 전용 선 아이콘 (24 격자, 1.8 두께). 아이콘 라이브러리 없이 필요한 것만 그린다. [PersonAdd]만 Material Symbols. */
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
    val ChevronDown = line("down", "M5 9l7 7 7-7")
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

    // v0.9
    val TextSize = line("text_size", "M3 18L8 6l5 12M4.8 14h6.4M14.5 18l3-7.5 3 7.5M15.6 15.5h3.8")
    val Copy = line("copy", "M9 8.5A1.5 1.5 0 0 1 10.5 7h8A1.5 1.5 0 0 1 20 8.5v10a1.5 1.5 0 0 1-1.5 1.5h-8A1.5 1.5 0 0 1 9 18.5zM15 4H5.5A1.5 1.5 0 0 0 4 5.5V15")
    val Info = line("info", "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v5.5M12 7.6v.4", 2f)
    val Lock = line("lock", "M6.5 11h11a1.5 1.5 0 0 1 1.5 1.5v6a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 18.5v-6A1.5 1.5 0 0 1 6.5 11zM8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    val Layout = line("layout", "M5 4h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM14 4h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM5 13h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1zM14 13h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1z")
    val Key = line("key", "M8 16a4 4 0 1 1 3.6-5.7H20v3h-2v2.2h-3v-2.2h-3.4A4 4 0 0 1 8 16zM7 12h.01", 1.8f)
    val Logout = line("logout", "M10 4.5H6.5A1.5 1.5 0 0 0 5 6v12a1.5 1.5 0 0 0 1.5 1.5H10M15 8l4 4-4 4M19 12H9.5")
    val Tag = line("tag", "M4 12.2V5.5A1.5 1.5 0 0 1 5.5 4h6.7l8 8-8.2 8.2zM8.5 8.5h.01", 1.8f)
    // round2
    val Cloud = line("cloud", "M7 18.5h10.5a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.6 9.1 4.75 4.75 0 0 0 7 18.5z")
    val Restore = line("restore", "M4 12a8 8 0 1 0 2.6-5.9M4 4.5v4h4M12 8v4.5l3 1.8")
    val Wifi = line("wifi_off", "M3 3l18 18M8.5 16.5a5 5 0 0 1 7 0M5 12.9a10 10 0 0 1 4.2-2.4M19 12.9a10 10 0 0 0-3-1.9M2 9.3a14.5 14.5 0 0 1 4.2-2.6M22 9.3A14.5 14.5 0 0 0 11 5.6M12 20h.01")
    // v0.9.3 물·음료
    val WaterCup = line("water_cup", "M5.5 4h13l-1.6 15.2A1.5 1.5 0 0 1 15.4 20.5H8.6a1.5 1.5 0 0 1-1.5-1.3zM6.4 10.5c2-1 3.8-1 5.6 0s3.6 1 5.6 0")
    val Mug = line("mug", "M5 8h11v7.5A4.5 4.5 0 0 1 11.5 20h-2A4.5 4.5 0 0 1 5 15.5zM16 10h1.5a2.5 2.5 0 0 1 0 5H16M8.5 3.5c-.6 1 .6 1.6 0 2.6M12 3.5c-.6 1 .6 1.6 0 2.6")

    /**
     * 가족 추가: Google Material Symbols Rounded `person_add` (weight 400, fill 0, 24px) 원본 경로 그대로.
     * https://github.com/google/material-design-icons · Apache License 2.0 (`licenses/MaterialSymbols-Apache-2.0.txt`).
     * 원본 viewBox가 `0 -960 960 960`이라 그룹을 960만큼 내려 0~960 격자에 맞춘다.
     */
    val PersonAdd: ImageVector = ImageVector.Builder(
        name = "person_add", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 960f, viewportHeight = 960f,
    ).addGroup(translationY = 960f)
        .addPath(
            pathData = addPathNodes(
                "M720-520h-80q-17 0-28.5-11.5T600-560q0-17 11.5-28.5T640-600h80v-80q0-17 11.5-28.5T760-720q17 0 28.5 11.5T800-680v80h80q17 0 28.5 11.5T920-560q0 17-11.5 28.5T880-520h-80v80q0 17-11.5 28.5T760-400q-17 0-28.5-11.5T720-440v-80Zm-360 40q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47ZM40-240v-32q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240Zm80 0h480v-32q0-11-5.5-20T580-306q-54-27-109-40.5T360-360q-56 0-111 13.5T140-306q-9 5-14.5 14t-5.5 20v32Zm240-320q33 0 56.5-23.5T440-640q0-33-23.5-56.5T360-720q-33 0-56.5 23.5T280-640q0 33 23.5 56.5T360-560Zm0-80Zm0 400Z",
            ),
            fill = SolidColor(Color.Black),
        )
        .clearGroup()
        .build()
}
