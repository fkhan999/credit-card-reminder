package com.ccreminder.app.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ccreminder.app.CcReminderApp
import com.ccreminder.app.data.model.JsonHelpers.extractObjectList
import com.ccreminder.app.data.remote.ApiResult
import java.util.Calendar
import java.util.concurrent.TimeUnit

class BillReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!BillNotificationHelper.isEnabled(applicationContext)) {
            return Result.success()
        }
        val apiClient = (applicationContext as CcReminderApp).apiClient
        if (!apiClient.isAuthenticated.value) {
            return Result.success()
        }
        return when (val res = apiClient.safeCall { it.getPayments() }) {
            is ApiResult.Success -> {
                val payments = res.data.extractObjectList("payments")
                BillNotificationHelper.notifyUnpaidBills(applicationContext, payments)
                Result.success()
            }
            is ApiResult.Error -> {
                if (res.isAuthError) Result.success() else Result.retry()
            }
        }
    }
}

object BillReminderScheduler {
    private const val WORK_NAME = "cc_bill_reminder_periodic"

    fun reschedule(context: Context) {
        val workManager = WorkManager.getInstance(context)
        if (!BillNotificationHelper.isEnabled(context)) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }

        val hour = BillNotificationHelper.getReminderHour(context)
        val minute = BillNotificationHelper.getReminderMinute(context)
        val timesPerDay = BillNotificationHelper.getFrequencyPerDay(context).coerceIn(1, 3)
        val repeatHours = (24L / timesPerDay).coerceAtLeast(1L)

        val now = Calendar.getInstance()
        val nextRun = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val initialDelayMs = (nextRun.timeInMillis - now.timeInMillis).coerceAtLeast(0L)

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<BillReminderWorker>(repeatHours, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
