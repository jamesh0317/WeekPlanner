package org.fossify.calendar.helpers

/**
 * Keep appointments visually subordinate to the day headings and close to
 * the information panel's normal 12sp text. Narrow widgets use up to 1sp
 * less; the user's smaller existing widget font preference is respected.
 */
internal fun plannerWidgetEventFont(headerFont: Float, widthDp: Int): Float {
    val preferred = (headerFont - 1f).coerceIn(9f, 12f)
    val compactReduction = ((300f - widthDp) / 120f).coerceIn(0f, 1f)
    return (preferred - compactReduction).coerceAtLeast(9f)
}

/** Whole event rows that fit, including the row used for an overflow count. */
internal fun plannerWidgetEventCapacity(
    rowHeightPx: Int,
    cellInsetsPx: Int,
    headingHeightPx: Int,
    eventRowHeightPx: Int
): Int {
    val available = (rowHeightPx - cellInsetsPx - headingHeightPx).coerceAtLeast(0)
    return (available / eventRowHeightPx.coerceAtLeast(1)).coerceAtMost(8)
}
