package com.hazem.itqan.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.data.DataRefresh
import com.hazem.itqan.salah.Adhans
import com.hazem.itqan.tafsir.TafsirData

/**
 * Debug builds only, for the self-update check (.github/scripts/self-update.sh): "state" writes to the log which version
 * runs and which copy of some data it reads, "sync" looks for updates now instead of at the next time it would.
 */
class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.getStringExtra("do") == "sync") {
            WorkManager.getInstance(app).enqueueUniqueWork("itqan-check-sync", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().build())
            return
        }
        val done = goAsync()
        Thread {
            fun say(k: String, v: Any?) = Log.i("ItqanState", "$k=$v")
            runCatching {
                say("app", BuildConfig.VERSION_NAME)
                say("adhkar", Adhkar.groups(app).first().chapters.first().items.first().text.take(12).replace('\n', ' '))
                for (id in listOf("muyassar", "mukhtasar")) {
                    say("tafsir-$id", "v${TafsirData.packs.getValue(id).version(app)} ${TafsirData.entry(app, id, 1, 1)?.text?.take(12)}")
                }
                say("adhan", "v${Adhans.Part(Adhans.byId("salawat-v2")!!).version(app)} ${Adhans.uri(app, "salawat-v2")?.lastPathSegment}")
                say("packs", DataRefresh.packs.count { it.version(app) != null })
                say("waiting", Updater.hasWaiting(app))
                say("quiet", AutoUpdate.quietReason(app))
            }.onFailure { say("error", it) }
            say("end", "")
            done.finish()
        }.start()
    }
}
