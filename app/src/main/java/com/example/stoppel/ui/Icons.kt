package com.example.stoppel.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object Icons {
    val ThumbsUp by lazy { line("ThumbsUp", "M15 5.88 14 10h5.83a2 2 0 0 1 1.92 2.56l-2.33 8A2 2 0 0 1 17.5 22H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2h2.76a2 2 0 0 0 1.79-1.11L12 2a3.13 3.13 0 0 1 3 3.88 M7 10v12") }
    val ThumbsDown by lazy { line("ThumbsDown", "M9 18.12 10 14H4.17a2 2 0 0 1-1.92-2.56l2.33-8A2 2 0 0 1 6.5 2H20a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.76a2 2 0 0 0-1.79 1.11L12 22a3.13 3.13 0 0 1-3-3.88 M17 14V2") }
    val Grid by lazy { line("Grid", "M4.0 3.0h5.0a1.0 1.0 0 0 1 1.0 1.0v5.0a1.0 1.0 0 0 1 -1.0 1.0h-5.0a1.0 1.0 0 0 1 -1.0 -1.0v-5.0a1.0 1.0 0 0 1 1.0 -1.0z M15.0 3.0h5.0a1.0 1.0 0 0 1 1.0 1.0v5.0a1.0 1.0 0 0 1 -1.0 1.0h-5.0a1.0 1.0 0 0 1 -1.0 -1.0v-5.0a1.0 1.0 0 0 1 1.0 -1.0z M15.0 14.0h5.0a1.0 1.0 0 0 1 1.0 1.0v5.0a1.0 1.0 0 0 1 -1.0 1.0h-5.0a1.0 1.0 0 0 1 -1.0 -1.0v-5.0a1.0 1.0 0 0 1 1.0 -1.0z M4.0 14.0h5.0a1.0 1.0 0 0 1 1.0 1.0v5.0a1.0 1.0 0 0 1 -1.0 1.0h-5.0a1.0 1.0 0 0 1 -1.0 -1.0v-5.0a1.0 1.0 0 0 1 1.0 -1.0z") }
    val Clock by lazy { line("Clock", "M2.0 12.0a10.0 10.0 0 1 0 20.0 0a10.0 10.0 0 1 0 -20.0 0 M12 6v6l4 2") }
    val Sparkles by lazy { line("Sparkles", "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z M20 2v4 M22 4h-4 M2.0 20.0a2.0 2.0 0 1 0 4.0 0a2.0 2.0 0 1 0 -4.0 0") }
    val ListIcon by lazy { line("ListIcon", "M3 5h.01 M3 12h.01 M3 19h.01 M8 5h13 M8 12h13 M8 19h13") }
    val Play by lazy { line("Play", "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z") }
    val Pause by lazy { line("Pause", "M15.0 3.0h3.0a1.0 1.0 0 0 1 1.0 1.0v16.0a1.0 1.0 0 0 1 -1.0 1.0h-3.0a1.0 1.0 0 0 1 -1.0 -1.0v-16.0a1.0 1.0 0 0 1 1.0 -1.0z M6.0 3.0h3.0a1.0 1.0 0 0 1 1.0 1.0v16.0a1.0 1.0 0 0 1 -1.0 1.0h-3.0a1.0 1.0 0 0 1 -1.0 -1.0v-16.0a1.0 1.0 0 0 1 1.0 -1.0z") }
    val Check by lazy { line("Check", "M20 6 9 17l-5-5") }
    val Close by lazy { line("Close", "M18 6 6 18 M6 6 l12 12") }
    val Next by lazy { line("Next", "M9 18 l6-6-6-6") }
    val Back by lazy { line("Back", "M15 18 l-6-6 6-6") }
    val Bluetooth by lazy { line("Bluetooth", "M7 7 l10 10-5 5V2l5 5L7 17") }
    val BluetoothOff by lazy { line("BluetoothOff", "M17 17 l-5 5V12l-5 5 M2 2 l20 20 M14.5 9.5 17 7l-5-5v4.5") }
    val Camera by lazy { line("Camera", "M13.997 4a2 2 0 0 1 1.76 1.05l.486.9A2 2 0 0 0 18.003 7H20a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2h1.997a2 2 0 0 0 1.759-1.048l.489-.904A2 2 0 0 1 10.004 4z M9.0 13.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0") }
    val Image by lazy { line("Image", "M5.0 3.0h14.0a2.0 2.0 0 0 1 2.0 2.0v14.0a2.0 2.0 0 0 1 -2.0 2.0h-14.0a2.0 2.0 0 0 1 -2.0 -2.0v-14.0a2.0 2.0 0 0 1 2.0 -2.0z M7.0 9.0a2.0 2.0 0 1 0 4.0 0a2.0 2.0 0 1 0 -4.0 0 M21 15 l-3.086-3.086a2 2 0 0 0-2.828 0L6 21") }
    val Bell by lazy { line("Bell", "M10.268 21a2 2 0 0 0 3.464 0 M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326") }
    val Droplets by lazy { line("Droplets", "M7 16.3c2.2 0 4-1.83 4-4.05 0-1.16-.57-2.26-1.71-3.19S7.29 6.75 7 5.3c-.29 1.45-1.14 2.84-2.29 3.76S3 11.1 3 12.25c0 2.22 1.8 4.05 4 4.05 M12.56 6.6A11 11 0 0 0 14 3.02c.5 2.5 2 4.9 4 6.5s3 3.5 3 5.5a6.98 6.98 0 0 1-11.91 4.97") }
    val Trash by lazy { line("Trash", "M10 11v6 M14 11v6 M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6 M3 6h18 M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2") }
    val Plus by lazy { line("Plus", "M5 12h14 M12 5v14") }
    val User by lazy { line("User", "M7.0 8.0a5.0 5.0 0 1 0 10.0 0a5.0 5.0 0 1 0 -10.0 0 M20 21a8 8 0 0 0-16 0") }
    val Download by lazy { line("Download", "M12 15V3 M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4 M7 10 l5 5 5-5") }
    val Upload by lazy { line("Upload", "M12 3v12 M17 8 l-5-5-5 5 M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4") }
    val Help by lazy { line("Help", "M2.0 12.0a10.0 10.0 0 1 0 20.0 0a10.0 10.0 0 1 0 -20.0 0 M9 9.5a3 2.5 0 0 1 6 0c0 2-2 2-3 3.5 M12 17h.01") }
    val Sun by lazy { line("Sun", "M8.0 12.0a4.0 4.0 0 1 0 8.0 0a4.0 4.0 0 1 0 -8.0 0 M12 2v2 M12 20v2 M4.93 4.93 l1.41 1.41 M17.66 17.66 l1.41 1.41 M2 12h2 M20 12h2 M6.34 17.66 l-1.41 1.41 M19.07 4.93 l-1.41 1.41") }
    val Warning by lazy { line("Warning", "M21.73 18 l-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3 M12 9v4 M12 17h.01") }
    val Settings by lazy { line("Settings", "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915 M9.0 12.0a3.0 3.0 0 1 0 6.0 0a3.0 3.0 0 1 0 -6.0 0") }
    val Search by lazy { line("Search", "M21 21 l-4.34-4.34 M3.0 11.0a8.0 8.0 0 1 0 16.0 0a8.0 8.0 0 1 0 -16.0 0") }
    val Copy by lazy { line("Copy", "M10.0 8.0h10.0a2.0 2.0 0 0 1 2.0 2.0v10.0a2.0 2.0 0 0 1 -2.0 2.0h-10.0a2.0 2.0 0 0 1 -2.0 -2.0v-10.0a2.0 2.0 0 0 1 2.0 -2.0z M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2") }
    val Info by lazy { line("Info", "M2.0 12.0a10.0 10.0 0 1 0 20.0 0a10.0 10.0 0 1 0 -20.0 0 M12 16v-4 M12 8h.01") }
    val Table by lazy { line("Table", "M12 3v18 M5.0 3.0h14.0a2.0 2.0 0 0 1 2.0 2.0v14.0a2.0 2.0 0 0 1 -2.0 2.0h-14.0a2.0 2.0 0 0 1 -2.0 -2.0v-14.0a2.0 2.0 0 0 1 2.0 -2.0z M3 9h18 M3 15h18") }

    val Trimmer by lazy {
        solid("Trimmer", TRIMMER_HEAD to 1f, TRIMMER_BODY to 1f)
    }
    val ActionShave by lazy { solid("ActionShave", TRIMMER_HEAD to .5f, TRIMMER_BODY to 1f) }
    val ActionBlade by lazy {
        solid(
            "ActionBlade",
            "M3 11h18v6a2.500 2.500 0 0 1-2.500 2.500h-13a2.500 2.500 0 0 1-2.500-2.500z" to 1f,
            "M4 4.500l1.300 5h-2.600zM8 4.500l1.300 5h-2.600zM12 4.500l1.300 5h-2.600zM16 4.500l1.300 5h-2.600zM20 4.500l1.300 5h-2.600z" to .5f,
        )
    }
    val ActionMirror by lazy {
        solid(
            "ActionMirror",
            "M12 2a7 7 0 1 0 0 14a7 7 0 1 0 0-14z" to 1f,
            "M10.700 17.500h2.600v2.300h3.200v2.200h-9v-2.200h3.200z" to .5f,
        )
    }

    private const val TRIMMER_HEAD = "M6.500 2h11a1 1 0 0 1 1 1v2.200a1 1 0 0 1-1 1h-11a1 1 0 0 1-1-1v-2.200a1 1 0 0 1 1-1z"
    private const val TRIMMER_BODY = "M10.500 7.200h3v1.300a2.500 2.500 0 0 1 2.200 2.500l-.4 9a2.200 2.200 0 0 1-2.200 2h-2.200a2.200 2.200 0 0 1-2.200-2l-.4-9a2.500 2.500 0 0 1 2.200-2.500zM12 10.700a1.300 1.300 0 1 0 0 2.600a1.300 1.300 0 1 0 0-2.600z"

    private fun line(name: String, data: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(data),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    private fun solid(name: String, vararg parts: Pair<String, Float>): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            parts.forEach { (data, alpha) ->
                addPath(
                    pathData = addPathNodes(data),
                    pathFillType = PathFillType.EvenOdd,
                    fill = SolidColor(Color.White),
                    fillAlpha = alpha,
                )
            }
        }.build()
}
