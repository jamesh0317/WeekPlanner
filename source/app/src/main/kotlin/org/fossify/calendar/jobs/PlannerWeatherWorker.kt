package org.fossify.calendar.jobs

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.fossify.calendar.extensions.updatePlannerWidget
import org.fossify.calendar.helpers.PlannerWeather

/** WorkManager defers network work in Doze/offline; the calendar never waits for weather. */
class PlannerWeatherWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        PlannerWeather.refresh(applicationContext)
        applicationContext.updatePlannerWidget()
        return Result.success()
    }
}
