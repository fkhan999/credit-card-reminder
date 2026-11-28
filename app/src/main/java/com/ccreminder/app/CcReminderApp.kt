package com.ccreminder.app

import android.app.Application
import com.ccreminder.app.data.remote.ApiClient
import com.ccreminder.app.notifications.BillReminderScheduler

class CcReminderApp : Application() {
    lateinit var apiClient: ApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        apiClient = ApiClient(this)
        BillReminderScheduler.reschedule(this)
    }
}
