package org.fossify.calendar.fragments

import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.DatePicker
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.TextClock
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import org.fossify.calendar.R
import org.fossify.calendar.activities.MainActivity
import org.fossify.calendar.extensions.checkViewStrikeThrough
import org.fossify.calendar.extensions.config
import org.fossify.calendar.extensions.eventsHelper
import org.fossify.calendar.extensions.getViewBitmap
import org.fossify.calendar.extensions.launchNewEventIntent
import org.fossify.calendar.extensions.launchNewTaskIntent
import org.fossify.calendar.extensions.printBitmap
import org.fossify.calendar.extensions.seconds
import org.fossify.calendar.extensions.shouldStrikeThrough
import org.fossify.calendar.helpers.DAY_CODE
import org.fossify.calendar.helpers.EVENT_ID
import org.fossify.calendar.helpers.EVENT_OCCURRENCE_TS
import org.fossify.calendar.helpers.Formatter
import org.fossify.calendar.helpers.IS_TASK_COMPLETED
import org.fossify.calendar.helpers.PLANNER_VIEW
import org.fossify.calendar.helpers.PlannerWeather
import org.fossify.calendar.helpers.TYPE_EVENT
import org.fossify.calendar.helpers.TYPE_TASK
import org.fossify.calendar.helpers.getActivityToOpen
import org.fossify.calendar.helpers.plannerAccentColor
import org.fossify.calendar.helpers.plannerDayIndex
import org.fossify.calendar.helpers.plannerEventTouchesDay
import org.fossify.calendar.helpers.plannerWeekStart
import org.fossify.calendar.models.Event
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.models.RadioItem
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.launchViewIntent
import org.fossify.commons.extensions.setupDialogStuff
import org.joda.time.DateTime
import java.util.Locale
import kotlin.math.roundToInt

/** A seven-day, text-first planner. Uses the same event store and editor as every other view. */
class WeekPlannerFragmentsHolder : MyFragmentHolder() {
    companion object {
        private const val PAGE_COUNT = 401
        private const val CENTER_PAGE = PAGE_COUNT / 2
        private const val STATE_WEEK = "planner_week"
    }

    override val viewType = PLANNER_VIEW

    private lateinit var root: LinearLayout
    private lateinit var pager: ViewPager
    private lateinit var dateLabel: TextView
    private lateinit var currentWeek: DateTime
    private lateinit var anchorWeek: DateTime
    private val activePages = mutableMapOf<Int, PlannerPage>()
    private val panelHandler = Handler(Looper.getMainLooper())
    private val panelRefresh = object : Runnable {
        override fun run() {
            refreshInfoPanels()
            panelHandler.postDelayed(this, 30_000L)
        }
    }
    private val weatherListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        refreshInfoPanels()
    }

    private data class InfoPanel(
        val root: View,
        val week: TextView?,
        val weather: TextView?,
        val city: TextView?
    )


    private data class PlannerPage(
        val week: DateTime,
        val root: LinearLayout,
        val eventLists: List<LinearLayout>,
        val infoPanel: InfoPanel,
        var generation: Int = 0
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
    private fun weekOf(date: DateTime): DateTime = plannerWeekStart(date, requireContext().config.firstDayOfWeek)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dayCode = savedInstanceState?.getString(STATE_WEEK) ?: arguments?.getString(DAY_CODE)
        currentWeek = weekOf(dayCode?.let { Formatter.getLocalDateTimeFromCode(it) } ?: DateTime())
        anchorWeek = currentWeek
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_WEEK, Formatter.getDayCodeFromDateTime(currentWeek))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val textColor = context.getProperTextColor()
        root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(context.getProperBackgroundColor())
        }
        val header = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), 0, dp(4), 0)
        }
        header.addView(navButton(false))
        dateLabel = TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textColor)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            minHeight = dp(48)
            setOnClickListener { showGoToDateDialog() }
        }
        header.addView(dateLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(navButton(true))
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        pager = ViewPager(context).apply {
            id = View.generateViewId()
            offscreenPageLimit = 1
            isSaveEnabled = false // currentWeek is saved explicitly, not by a generated view ID
            addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
                override fun onPageSelected(position: Int) {
                    currentWeek = anchorWeek.plusWeeks(position - CENTER_PAGE)
                    updateTitle()
                }
            })
        }
        root.addView(pager, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        resetPager(currentWeek)
        return root
    }

    private fun navButton(next: Boolean): ImageButton = ImageButton(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        setPadding(dp(12), dp(12), dp(12), dp(12))
        val icon = if (next) org.fossify.commons.R.drawable.ic_chevron_right_vector else org.fossify.commons.R.drawable.ic_chevron_left_vector
        setImageDrawable(requireContext().getDrawable(icon)?.apply { isAutoMirrored = true })
        setColorFilter(requireContext().getProperTextColor())
        background = RippleDrawable(ColorStateList.valueOf(0x33666666), null, null)
        contentDescription = getString(if (next) R.string.planner_next_week else R.string.planner_previous_week)
        setOnClickListener {
            val target = pager.currentItem + if (next) 1 else -1
            if (target in 0 until PAGE_COUNT) {
                pager.setCurrentItem(target, true)
            } else {
                resetPager(currentWeek.plusWeeks(if (next) 1 else -1))
            }
        }
    }

    private fun resetPager(date: DateTime) {
        currentWeek = weekOf(date)
        anchorWeek = currentWeek
        pager.adapter = null
        activePages.clear()
        pager.adapter = object : PagerAdapter() {
            override fun getCount() = PAGE_COUNT
            override fun isViewFromObject(view: View, obj: Any) = view === obj

            override fun instantiateItem(container: ViewGroup, position: Int): Any {
                val page = makePage(anchorWeek.plusWeeks(position - CENTER_PAGE))
                activePages[position] = page
                container.addView(page.root)
                loadEvents(page)
                return page.root
            }

            override fun destroyItem(container: ViewGroup, position: Int, obj: Any) {
                activePages.remove(position)?.generation = -1
                container.removeView(obj as View)
            }
        }
        pager.setCurrentItem(CENTER_PAGE, false)
        updateTitle()
    }

    private fun updateTitle() {
        val last = currentWeek.plusDays(6)
        val locale = Locale.getDefault()
        val firstText = currentWeek.toString(if (currentWeek.year == last.year) "MMM d" else "MMM d, yyyy", locale)
        dateLabel.text = "$firstText – ${last.toString("MMM d, yyyy", locale)}"
        (activity as? MainActivity)?.toggleGoToTodayVisibility(shouldGoToTodayBeVisible())
    }

    private fun cardBackground(color: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(8).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun makePage(week: DateTime): PlannerPage {
        val context = requireContext()
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), dp(4))
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val lists = mutableListOf<LinearLayout>()
        val infoPanel = makeInfoPanel()
        val panelPosition = context.config.plannerPanelPosition
        // Four rows of two equally sized cells, including the final day.
        repeat(4) { rowIndex ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LTR
            }
            page.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            repeat(2) { column ->
                val slot = rowIndex * 2 + column
                val index = plannerDayIndex(slot, panelPosition)
                val card = if (index != null) {
                    val (day, list) = makeDay(week.plusDays(index))
                    lists.add(list)
                    day
                } else {
                    infoPanel.root
                }
                card.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                row.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(dp(2), dp(2), dp(2), dp(2))
                })
            }
        }
        return PlannerPage(week, page, lists, infoPanel)
    }

    private fun makeInfoPanel(): InfoPanel {
        val context = requireContext()
        val config = context.config
        val textColor = context.getProperTextColor()
        val accent = plannerAccentColor(context.getProperPrimaryColor(), context.getProperBackgroundColor())
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), 0, dp(5), dp(2))
        }
        fun label(size: Float) = TextView(context).apply {
            textSize = size
            setTextColor(textColor)
            setPadding(0, dp(1), 0, dp(1))
        }
        fun clock(pattern: String, size: Float) = TextClock(context).apply {
            // Both patterns are the same so the calendar's preference overrides the system setting.
            format12Hour = pattern
            format24Hour = pattern
            textSize = size
            setTextColor(textColor)
            setPadding(0, dp(1), 0, dp(1))
        }

        if (config.plannerShowTodayShortcut) {
            val today = label(12f).apply {
                text = getString(R.string.go_to_today)
                setTextColor(accent)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTypeface(typeface, Typeface.BOLD)
                minHeight = dp(40)
                background = RippleDrawable(ColorStateList.valueOf(0x33666666), null, null)
                setOnClickListener { goToToday() }
            }
            content.addView(today, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        if (config.plannerShowClock) {
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (config.use24HourFormat) "Hm" else "hm")
            content.addView(clock(pattern, 23f).apply { setTypeface(typeface, Typeface.BOLD) })
        }
        if (config.plannerShowDate) {
            content.addView(clock(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd"), 12f))
        }
        val week = if (config.plannerShowWeekNumber) label(12f).also { content.addView(it) } else null
        val weather = if (config.plannerShowWeather) label(13f).also { content.addView(it) } else null
        val city = if (config.plannerShowWeather) label(10f).also { content.addView(it) } else null
        if (config.plannerShowWeather) {
            content.addView(label(10f).apply {
                text = getString(R.string.planner_weather_credits)
                setTextColor(accent)
                setOnClickListener { activity?.launchViewIntent(PlannerWeather.LICENSE_URL) }
            })
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return InfoPanel(scroll, week, weather, city).also { refreshInfoPanel(it) }
    }

    private fun refreshInfoPanel(panel: InfoPanel) {
        val context = context ?: return
        panel.week?.text = getString(R.string.planner_iso_week, DateTime.now().weekOfWeekyear)
        panel.weather?.text = PlannerWeather.summary(context)
        panel.city?.apply {
            val selected = PlannerWeather.selectedPlace(context)
            text = selected?.label.orEmpty()
            visibility = if (selected == null) View.GONE else View.VISIBLE
        }
    }

    private fun refreshInfoPanels() {
        if (view == null) return
        activePages.values.toList().forEach { refreshInfoPanel(it.infoPanel) }
    }

    private fun makeDay(date: DateTime): Pair<LinearLayout, LinearLayout> {
        val context = requireContext()
        val textColor = context.getProperTextColor()
        val base = context.getProperBackgroundColor()
        val accent = plannerAccentColor(context.getProperPrimaryColor(), base)
        val today = date.toLocalDate() == DateTime().toLocalDate()
        val outline = if (today) accent else Color.argb(72, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBackground(base, outline)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        val dayCode = Formatter.getDayCodeFromDateTime(date)
        val dayHeader = TextView(context).apply {
            text = date.toString("EEE, MMM d", Locale.getDefault())
            textSize = 12f
            setTextColor(if (today) accent else textColor)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(5), dp(5), dp(4), dp(5))
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            contentDescription = getString(R.string.planner_add_event, date.toString("EEEE, MMMM d", Locale.getDefault()))
            setOnClickListener { openNewEntry(dayCode) }
        }
        card.addView(dayHeader, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
        }
        val events = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setOnClickListener { openNewEntry(dayCode) }
        }
        scroll.addView(events, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return Pair(card, events)
    }

    private fun openNewEntry(dayCode: String) {
        val context = requireContext()
        if (context.config.allowCreatingTasks) {
            val items = arrayListOf(
                RadioItem(TYPE_EVENT, getString(R.string.event)),
                RadioItem(TYPE_TASK, getString(R.string.task))
            )
            RadioGroupDialog(requireActivity(), items) {
                if (it as Int == TYPE_TASK) context.launchNewTaskIntent(dayCode, false)
                else context.launchNewEventIntent(dayCode, false)
            }
        } else {
            context.launchNewEventIntent(dayCode, false)
        }
    }

    private fun loadEvents(page: PlannerPage) {
        val context = context ?: return
        val generation = ++page.generation
        context.eventsHelper.getEvents(page.week.seconds(), page.week.plusDays(7).seconds() - 1) { events ->
            activity?.runOnUiThread {
                if (!isAdded || view == null || page.generation != generation || !activePages.containsValue(page)) return@runOnUiThread
                val sorted = events.sortedWith(compareBy<Event>({ !it.getIsAllDay() }, { it.startTS }, { it.endTS }, { it.title }))
                repeat(7) { index ->
                    val date = page.week.plusDays(index)
                    val start = date.seconds()
                    val next = date.plusDays(1).seconds()
                    val list = page.eventLists[index]
                    list.removeAllViews()
                    sorted.filter { plannerEventTouchesDay(it.startTS, it.endTS, it.getIsAllDay(), start, next) }
                        .forEach { event -> list.addView(eventChip(event, start, next)) }
                }
            }
        }
    }

    private fun eventChip(event: Event, dayStart: Long, nextDayStart: Long): TextView {
        val context = requireContext()
        val color = if (event.color == 0) context.getProperPrimaryColor() else event.color or 0xFF000000.toInt()
        val prefix = if (event.getIsAllDay()) "" else {
            val start = if (event.startTS < dayStart) "↤" else Formatter.getTimeFromTS(context, event.startTS)
            val end = if (event.endTS >= nextDayStart) "↦" else Formatter.getTimeFromTS(context, event.endTS)
            if (event.endTS > event.startTS) "$start–$end  " else "$start  "
        }
        val title = event.title.ifBlank { getString(R.string.planner_untitled_event) }
        return TextView(context).apply {
            text = prefix + (if (event.isTaskCompleted()) "✓ " else "") + title
            textSize = 12f
            setTextColor(color.getContrastColor())
            background = cardBackground(color, color)
            setPadding(dp(5), dp(4), dp(5), dp(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            checkViewStrikeThrough(event.shouldStrikeThrough())
            val config = context.config
            if ((event.isTask() && config.dimCompletedTasks && event.isTaskCompleted()) ||
                (!event.isTask() && config.dimPastEvents && event.isPastEvent)) {
                alpha = 0.65f
            }
            setOnClickListener {
                Intent(context, getActivityToOpen(event.isTask())).apply {
                    putExtra(EVENT_ID, event.id)
                    putExtra(EVENT_OCCURRENCE_TS, event.startTS)
                    putExtra(IS_TASK_COMPLETED, event.isTaskCompleted())
                    startActivity(this)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshEvents()
        PlannerWeather.preferences(requireContext()).registerOnSharedPreferenceChangeListener(weatherListener)
        panelHandler.removeCallbacks(panelRefresh)
        panelRefresh.run()
    }

    override fun onPause() {
        panelHandler.removeCallbacks(panelRefresh)
        context?.let { PlannerWeather.preferences(it).unregisterOnSharedPreferenceChangeListener(weatherListener) }
        super.onPause()
    }

    override fun onDestroyView() {
        panelHandler.removeCallbacks(panelRefresh)
        activePages.values.forEach { it.generation = -1 }
        activePages.clear()
        if (::pager.isInitialized) pager.adapter = null
        super.onDestroyView()
    }

    override fun goToToday() = resetPager(DateTime())

    override fun showGoToDateDialog() {
        val picker: DatePicker = getDatePickerView()
        picker.init(currentWeek.year, currentWeek.monthOfYear - 1, currentWeek.dayOfMonth, null)
        requireActivity().getAlertDialogBuilder()
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .setPositiveButton(org.fossify.commons.R.string.ok) { _, _ ->
                resetPager(currentWeek.withDate(picker.year, picker.month + 1, picker.dayOfMonth))
            }.apply { requireActivity().setupDialogStuff(picker, this) }
    }

    override fun refreshEvents() {
        if (view == null) return
        activePages.values.toList().forEach(::loadEvents)
    }

    override fun shouldGoToTodayBeVisible() = currentWeek.toLocalDate() != weekOf(DateTime()).toLocalDate()

    override fun getNewEventDayCode() = Formatter.getDayCodeFromDateTime(if (shouldGoToTodayBeVisible()) currentWeek else DateTime())

    override fun getCurrentDate(): DateTime = currentWeek

    override fun printView() {
        if (::root.isInitialized && root.width > 0 && root.height > 0) requireContext().printBitmap(root.getViewBitmap())
    }
}
