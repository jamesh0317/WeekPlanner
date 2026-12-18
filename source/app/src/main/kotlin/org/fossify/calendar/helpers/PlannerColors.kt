package org.fossify.calendar.helpers

import android.graphics.Color
import androidx.core.graphics.ColorUtils

/** Preserve the chosen accent hue where possible while making small planner text legible. */
internal fun plannerAccentColor(primary: Int, background: Int): Int {
    val surface = ColorUtils.setAlphaComponent(background, 255)
    val whiteContrast = ColorUtils.calculateContrast(Color.WHITE, surface)
    val blackContrast = ColorUtils.calculateContrast(Color.BLACK, surface)
    val target = if (whiteContrast >= blackContrast) Color.WHITE else Color.BLACK
    val minimum = minOf(7.0, maxOf(whiteContrast, blackContrast))
    val color = ColorUtils.setAlphaComponent(primary, 255)
    for (step in 0..10) {
        val candidate = ColorUtils.blendARGB(color, target, step / 10f)
        if (ColorUtils.calculateContrast(candidate, surface) >= minimum) return candidate
    }
    return target
}
