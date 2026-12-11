package com.hazem.itqan

import android.app.Application
import com.hazem.itqan.data.Store
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.reminder.Reminder

class ItqanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Reminder.createChannel(this)
        // Once the model is on the phone, load it at launch so the Recite tab is ready to listen straight away.
        if (ReciteEngine.isDownloaded(this)) ReciteEngine.load(this, Store.get(this).current.settings.telemetry)
    }
}
