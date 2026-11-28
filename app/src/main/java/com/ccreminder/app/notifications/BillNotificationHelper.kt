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
import com.google.gson.JsonObject
import java.util.Locale

object BillNotificationHelper {
    const val CHANNEL_ID = "cc_bill_reminders"
    private const val PREFS_NAME = "cc_reminder_prefs"
    private const val KEY_LOCAL_NOTIF_ENABLED = "local_notif_enabled"
    private const val NOTIF_ID_SUMMARY = 1001
    private const val NOTIF_ID_TEST = 1002

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_LOCAL_NOTIF_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LOCAL_NOTIF_ENABLED, enabled)
            .apply()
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

    fun notifyUnpaidBills(context: Context, payments: List<JsonObject>) {
        if (!isEnabled(context) || !hasPermission(context)) return
        val unpaid = payments.filter { it.boolVal("is_paid") != true }
        if (unpaid.isEmpty()) return

        val totalDue = unpaid.sumOf { it.doubleVal("amount") ?: 0.0 }
        val title = if (unpaid.size == 1) {
            "1 Unpaid Credit Card Bill"
        } else {
            "${unpaid.size} Unpaid Credit Card Bills"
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
