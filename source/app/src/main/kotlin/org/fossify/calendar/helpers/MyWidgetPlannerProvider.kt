package org.fossify.calendar.helpers

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import org.fossify.calendar.R
import org.fossify.calendar.activities.SplashActivity
import org.fossify.calendar.extensions.config
import org.fossify.calendar.extensions.eventsHelper
import org.fossify.calendar.extensions.getWidgetFontSize
import org.fossify.calendar.extensions.seconds
import org.fossify.calendar.models.Event
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.joda.time.DateTime
import java.util.Locale
import kotlin.math.roundToInt

/** Current calendar week, laid out like a paper planner. All queries use the local calendar store. */
class MyWidgetPlannerProvider : AppWidgetProvider() {
    private val cells = intArrayOf(R.id.planner_widget_day_0, R.id.planner_widget_day_1,
        R.id.planner_widget_day_2, R.id.planner_widget_day_3, R.id.planner_widget_day_4,
        R.id.planner_widget_day_5, R.id.planner_widget_day_6)
    private val headers = intArrayOf(R.id.planner_widget_header_0, R.id.planner_widget_header_1,
        R.id.planner_widget_header_2, R.id.planner_widget_header_3, R.id.planner_widget_header_4,
        R.id.planner_widget_header_5, R.id.planner_widget_header_6)
    private val lists = intArrayOf(R.id.planner_widget_events_0, R.id.planner_widget_events_1,
        R.id.planner_widget_events_2, R.id.planner_widget_events_3, R.id.planner_widget_events_4,
        R.id.planner_widget_events_5, R.id.planner_widget_events_6)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, manager, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        update(context, manager, intArrayOf(id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in listOf(Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            val manager = AppWidgetManager.getInstance(context)
            update(context, manager, manager.getAppWidgetIds(ComponentName(context, javaClass)))
        } else {
            super.onReceive(context, intent)
        }
    }

    private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        val app = context.applicationContext
        if (app.config.plannerShowWeather) PlannerWeather.ensureScheduled(app)
        val now = DateTime.now()
        val week = plannerWeekStart(now, app.config.firstDayOfWeek)
        try {
            app.eventsHelper.getEvents(week.seconds(), week.plusDays(7).seconds() - 1) { events ->
                try {
                    val sorted = events.distinctBy { it.id to it.startTS }
                        .sortedWith(compareBy<Event>({ !it.getIsAllDay() }, { it.startTS }, { it.endTS }, { it.title }))
                    ids.forEach { id -> render(app, manager, id, week, now, sorted) }
                } finally {
                    pending?.finish()
                }
            }
        } catch (e: Exception) {
            pending?.finish()
            throw e
        }
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int, week: DateTime, now: DateTime, events: List<Event>) {
        val config = context.config
        val layout = when (config.plannerPanelPosition) {
            PLANNER_PANEL_TOP_LEFT -> R.layout.widget_week_planner_top_left
            PLANNER_PANEL_BOTTOM_LEFT -> R.layout.widget_week_planner_bottom_left
            PLANNER_PANEL_BOTTOM_RIGHT -> R.layout.widget_week_planner_bottom_right
            else -> R.layout.widget_week_planner
        }
        val views = RemoteViews(context.packageName, layout)
        val foreground = config.widgetTextColor
        val primary = context.getProperPrimaryColor()
        val accent = widgetAccentColor(primary, config.widgetBgColor, foreground)
        val font = (context.getWidgetFontSize() - 2f).coerceIn(10f, 15f)
        val options = manager.getAppWidgetOptions(id)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 320)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val rowHeight = (height - 12) / 4
        val eventFont = plannerWidgetEventFont(font, width)
        // Count complete rows in pixels, including the actual (scaled) font
        // metrics, root/cell insets, header padding and event-chip margins.
        // Measuring the full font extent conservatively allows for glyphs
        // with larger descenders and avoids relying on a fixed sp-to-dp ratio.
        val metrics = context.resources.displayMetrics
        fun dp(value: Int) = (value * metrics.density).roundToInt()
        fun textHeight(size: Float, bold: Boolean): Int {
            val paint = Paint().apply {
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, metrics)
            }
            return paint.fontMetricsInt.let { it.bottom - it.top }
        }
        val rowHeightPx = ((height * metrics.density).toInt() - 2 * dp(4)) / 4
        val capacity = plannerWidgetEventCapacity(
            rowHeightPx = rowHeightPx,
            cellInsetsPx = 4 * dp(2) + dp(2), // margins, padding and safety allowance
            headingHeightPx = textHeight(font, true) + 2 * dp(3),
            eventRowHeightPx = textHeight(eventFont, false) + 2 * dp(2) + dp(1)
        )
        views.setInt(R.id.planner_widget_root, "setBackgroundColor", config.widgetBgColor)
        repeat(7) { i ->
            val date = week.plusDays(i)
            val dayCode = Formatter.getDayCodeFromDateTime(date)
            val start = date.seconds()
            val next = date.plusDays(1).seconds()
            val today = date.toLocalDate() == now.toLocalDate()
            views.setTextViewText(headers[i], date.toString("EEE, MMM d", Locale.getDefault()))
            views.setTextColor(headers[i], if (today) accent else foreground)
            views.setTextViewTextSize(headers[i], android.util.TypedValue.COMPLEX_UNIT_SP, font)
            val dayIntent = openDay(context, dayCode)
            views.setOnClickPendingIntent(cells[i], dayIntent)
            views.setOnClickPendingIntent(headers[i], dayIntent)
            views.removeAllViews(lists[i])
            val dayEvents = events.filter { plannerEventTouchesDay(it.startTS, it.endTS, it.getIsAllDay(), start, next) }
            val visible = if (dayEvents.size > capacity) (capacity - 1).coerceAtLeast(0) else capacity
            dayEvents.take(visible).forEach { event ->
                val color = if (event.color == 0) primary else event.color or 0xFF000000.toInt()
                val label = if (event.getIsAllDay()) "" else {
                    val startText = if (event.startTS < start) "↤" else Formatter.getTimeFromTS(context, event.startTS)
                    "$startText "
                }
                val title = event.title.ifBlank { context.getString(R.string.planner_untitled_event) }
                val chip = RemoteViews(context.packageName, R.layout.widget_planner_event).apply {
                    setTextViewText(R.id.planner_widget_event, label + (if (event.isTaskCompleted()) "✓ " else "") + title)
                    setTextColor(R.id.planner_widget_event, color.getContrastColor())
                    setTextViewTextSize(R.id.planner_widget_event, TypedValue.COMPLEX_UNIT_SP, eventFont)
                    setInt(R.id.planner_widget_event, "setBackgroundColor", color)
                    setOnClickPendingIntent(R.id.planner_widget_event, openEvent(context, event, dayCode))
                }
                views.addView(lists[i], chip)
            }
            if (capacity > 0 && dayEvents.size > visible) {
                val more = RemoteViews(context.packageName, R.layout.widget_planner_event).apply {
                    setTextViewText(R.id.planner_widget_event, context.getString(R.string.planner_widget_more, dayEvents.size - visible))
                    setTextColor(R.id.planner_widget_event, foreground)
                    setTextViewTextSize(R.id.planner_widget_event, TypedValue.COMPLEX_UNIT_SP, eventFont)
                    setOnClickPendingIntent(R.id.planner_widget_event, dayIntent)
                }
                views.addView(lists[i], more)
            }
        }
        // Keep the information panel compact enough for the resizable widget.
        // TextClock updates the minute/date in the launcher without a scheduled broadcast.
        val lineCount = listOf(config.plannerShowTodayShortcut, config.plannerShowClock,
            config.plannerShowDate, config.plannerShowWeekNumber, config.plannerShowWeather,
            config.plannerShowWeather).count { it }
        val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val available = (rowHeight - 4).coerceAtLeast(18)
        val panelFont = (available / (lineCount.coerceAtLeast(1) * 1.25f + if (config.plannerShowClock) 0.5f else 0f) / scale)
            .coerceIn(7f, 12f)
        fun line(viewId: Int, show: Boolean, color: Int, size: Float = panelFont) {
            views.setViewVisibility(viewId, if (show) View.VISIBLE else View.GONE)
            views.setTextColor(viewId, color)
            views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, size)
        }
        line(R.id.planner_widget_today, config.plannerShowTodayShortcut, accent)
        views.setOnClickPendingIntent(R.id.planner_widget_today, openDay(context, Formatter.getTodayCode()))
        line(R.id.planner_widget_clock, config.plannerShowClock, foreground, (panelFont * 1.4f).coerceAtMost(20f))
        val timePattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (config.use24HourFormat) "Hm" else "hm")
        views.setCharSequence(R.id.planner_widget_clock, "setFormat12Hour", timePattern)
        views.setCharSequence(R.id.planner_widget_clock, "setFormat24Hour", timePattern)
        line(R.id.planner_widget_date, config.plannerShowDate, foreground)
        val datePattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd")
        views.setCharSequence(R.id.planner_widget_date, "setFormat12Hour", datePattern)
        views.setCharSequence(R.id.planner_widget_date, "setFormat24Hour", datePattern)
        line(R.id.planner_widget_week, config.plannerShowWeekNumber, foreground)
        views.setTextViewText(R.id.planner_widget_week, context.getString(R.string.planner_iso_week, now.weekOfWeekyear))
        line(R.id.planner_widget_weather, config.plannerShowWeather, foreground)
        line(R.id.planner_widget_weather_credit, config.plannerShowWeather, accent, (panelFont - 1f).coerceAtLeast(7f))
        if (config.plannerShowWeather) {
            val place = PlannerWeather.selectedPlace(context)
            val summary = PlannerWeather.summary(context)
            views.setTextViewText(R.id.planner_widget_weather, summary)
            views.setContentDescription(R.id.planner_widget_weather, listOfNotNull(summary, place?.label).joinToString(" · "))
            val credit = context.getString(R.string.planner_weather_short_credit)
            views.setTextViewText(R.id.planner_widget_weather_credit,
                if (place == null) credit else "$credit · ${place.label.substringBefore(',')}")
            views.setContentDescription(R.id.planner_widget_weather_credit, context.getString(R.string.planner_weather_credits))
            val attribution = Intent(Intent.ACTION_VIEW, Uri.parse(PlannerWeather.LICENSE_URL))
            views.setOnClickPendingIntent(R.id.planner_widget_weather_credit,
                PendingIntent.getActivity(context, 61, attribution, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        manager.updateAppWidget(id, views)
    }

    // The launcher wallpaper is not known to RemoteViews. Estimate the surface
    // from the widget tint over neutral gray; nearly transparent widgets use the
    // chosen text color as a hint about whether the wallpaper is light or dark.
    private fun widgetAccentColor(primary: Int, background: Int, foreground: Int): Int {
        val surface = if (Color.alpha(background) < 128) {
            if (ColorUtils.calculateLuminance(foreground) >= 0.179) 0xFF333333.toInt() else 0xFFEEEEEE.toInt()
        } else {
            ColorUtils.compositeColors(background, 0xFF808080.toInt())
        }
        return plannerAccentColor(primary, surface)
    }

    private fun openDay(context: Context, code: String): PendingIntent {
        val intent = Intent(context, SplashActivity::class.java).apply {
            data = Uri.parse("weekplanner://widget/day/$code")
            putExtra(DAY_CODE, code)
            putExtra(VIEW_TO_OPEN, PLANNER_VIEW)
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun openEvent(context: Context, event: Event, code: String): PendingIntent {
        val eventId = event.id ?: return openDay(context, code)
        val intent = Intent(context, SplashActivity::class.java).apply {
            data = Uri.parse("weekplanner://widget/event/$eventId/${event.startTS}")
            putExtra(EVENT_ID, eventId)
            putExtra(EVENT_OCCURRENCE_TS, event.startTS)
            putExtra(IS_TASK, event.isTask())
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
