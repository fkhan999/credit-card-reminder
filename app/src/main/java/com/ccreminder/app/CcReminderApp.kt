package com.ccreminder.app

import android.app.Application
import com.ccreminder.app.data.remote.ApiClient

class CcReminderApp : Application() {
    lateinit var apiClient: ApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        apiClient = ApiClient(this)
    }
}
