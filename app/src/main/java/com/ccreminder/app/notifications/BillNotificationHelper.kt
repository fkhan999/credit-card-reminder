package com.ccreminder.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ccreminder.app.MainActivity
import com.ccreminder.app.R
import com.ccreminder.app.data.model.JsonHelpers.boolVal
import com.ccreminder.app.data.model.JsonHelpers.doubleVal
import com.ccreminder.app.data.model.JsonHelpers.str
import com.google.gson.JsonObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object BillNotificationHelper {
    const val CHANNEL_ID = "cc_bill_reminders"
    private const val PREFS_NAME = "cc_reminder_prefs"
    private const val KEY_LOCAL_NOTIF_ENABLED = "local_notif_enabled"
    private const val KEY_REMINDER_HOUR = "reminder_hour"
    private const val KEY_REMINDER_MINUTE = "reminder_minute"
    private const val KEY_FREQUENCY_PER_DAY = "reminder_frequency_per_day"
    private const val KEY_ONLY_DUE_UNDER_3_DAYS = "reminder_only_due_under_3_days"
    private const val NOTIF_ID_SUMMARY = 1001
    private const val NOTIF_ID_TEST = 1002

    private val DATE_FORMATTERS = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd")
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOCAL_NOTIF_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOCAL_NOTIF_ENABLED, enabled).apply()
    }

    fun getReminderHour(context: Context): Int =
        prefs(context).getInt(KEY_REMINDER_HOUR, 9)

    fun getReminderMinute(context: Context): Int =
        prefs(context).getInt(KEY_REMINDER_MINUTE, 0)

    fun setReminderTime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit()
            .putInt(KEY_REMINDER_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_REMINDER_MINUTE, minute.coerceIn(0, 59))
            .apply()
    }

    fun getFrequencyPerDay(context: Context): Int =
        prefs(context).getInt(KEY_FREQUENCY_PER_DAY, 1).coerceIn(1, 3)

    fun setFrequencyPerDay(context: Context, count: Int) {
        prefs(context).edit().putInt(KEY_FREQUENCY_PER_DAY, count.coerceIn(1, 3)).apply()
    }

    fun isOnlyDueUnder3Days(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONLY_DUE_UNDER_3_DAYS, false)

    fun setOnlyDueUnder3Days(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONLY_DUE_UNDER_3_DAYS, enabled).apply()
    }

    fun hasPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun createChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Credit Card Bill Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Reminders for unpaid credit card bills and due dates"
        }
        manager.createNotificationChannel(channel)
    }

    fun parseDueDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        val datePart = raw.trim().substringBefore("T").substringBefore(" ")
        for (fmt in DATE_FORMATTERS) {
            val parsed = runCatching { LocalDate.parse(datePart, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun filterBillsForReminder(
        payments: List<JsonObject>,
        onlyDueUnder3Days: Boolean,
        today: LocalDate = LocalDate.now()
    ): List<JsonObject> {
        val unpaid = payments.filter { it.boolVal("is_paid") != true }
        if (!onlyDueUnder3Days) return unpaid
        return unpaid.filter { payment ->
            val due = parseDueDate(payment.str("due_date")) ?: return@filter false
            val daysUntilDue = ChronoUnit.DAYS.between(today, due)
            daysUntilDue < 3
        }
    }

    fun notifyUnpaidBills(context: Context, payments: List<JsonObject>) {
        if (!isEnabled(context) || !hasPermission(context)) return
        val onlyUnder3 = isOnlyDueUnder3Days(context)
        val matching = filterBillsForReminder(payments, onlyDueUnder3Days = onlyUnder3)
        if (matching.isEmpty()) return

        val totalDue = matching.sumOf { it.doubleVal("amount") ?: 0.0 }
        val title = when {
            onlyUnder3 && matching.size == 1 -> "1 Credit Card Bill Due Soon (< 3 days)"
            onlyUnder3 -> "${matching.size} Credit Card Bills Due Soon (< 3 days)"
            matching.size == 1 -> "1 Unpaid Credit Card Bill"
            else -> "${matching.size} Unpaid Credit Card Bills"
        }
        val body = if (totalDue > 0) {
            String.format(Locale.getDefault(), "Total due: ₹%,.2f — tap to view or mark paid", totalDue)
        } else {
            "Tap to view your upcoming credit card bills"
        }
        showNotification(context, NOTIF_ID_SUMMARY, title, body)
    }

    fun sendTestNotification(context: Context): Boolean {
        if (!hasPermission(context)) return false
        showNotification(
            context,
            NOTIF_ID_TEST,
            "CC Reminder Test Alert",
            "Local credit card bill notifications are working!"
        )
        return true
    }

    @SuppressLint("MissingPermission")
    private fun showNotification(context: Context, id: Int, title: String, body: String) {
        if (!hasPermission(context)) return
        createChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
