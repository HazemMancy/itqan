package com.hazem.itqan

import android.app.Application
import com.hazem.itqan.reminder.Reminder

class ItqanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Reminder.createChannel(this)
    }
}
