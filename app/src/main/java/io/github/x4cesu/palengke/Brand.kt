package io.github.x4cesu.palengke

import androidx.compose.ui.graphics.Color
import io.github.x4cesu.palengke.kit.AppColors

/** What makes this app look like itself. Values come from design/DESIGN.md. */
object Brand {
    const val NAME = "Palengke"

    /** Ending of backup files. */
    const val FILE_ENDING = "palengke"

    val light = AppColors(
        background = Color(0xFFEAF4E4), bar = Color.White, ink = Color(0xFF17301F), soft = Color(0xFF4C6653), line = Color(0xFFC3D8C0),
        main = Color(0xFF23703F), onMain = Color.White, highlight = Color(0xFFF0A332), bad = Color(0xFFB5301C),
    )
    val dark = AppColors(
        background = Color.Black, bar = Color(0xFF0F1C13), ink = Color(0xFFEAF6EA), soft = Color(0xFFA2B9A6), line = Color(0xFF26382B),
        main = Color(0xFF7ED598), onMain = Color(0xFF06250F), highlight = Color(0xFFF5B44E), bad = Color(0xFFFF9A87),
    )
}
