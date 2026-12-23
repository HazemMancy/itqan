package com.hazem.itqan

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.hazem.itqan.salah.PrayerCounter
import com.hazem.itqan.salah.Salah
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * 1.10.0: the prayer counter can't be put away before its time is over. On Android 14 and later a swipe can take any
 * notification away, so the counter comes back at once; before Android 14 it can't be swiped away at all. "Clear all"
 * leaves it too. Run on several Android versions by counter-test.yml; results go to logcat under ItqanCounterTest.
 */
@RunWith(AndroidJUnit4::class)
class CounterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val nm = context.getSystemService(NotificationManager::class.java)

    private fun log(s: String) = Log.i("ItqanCounterTest", s)

    private fun shown() = nm.activeNotifications.any { it.id == 130 }

    private fun waitShown(ms: Long): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) {
            if (shown()) return true
            Thread.sleep(100)
        }
        return shown()
    }

    @After
    fun done() {
        PrayerCounter.testDue = null
        PrayerCounter.refresh(context)
        device.pressHome()
    }

    @Test
    fun counterComesBack() {
        val sdk = android.os.Build.VERSION.SDK_INT
        if (sdk >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        PrayerCounter.createChannel(context)
        PrayerCounter.testDue = Triple(Salah.FAJR, Instant.now().plusSeconds(600), false)
        PrayerCounter.refresh(context)
        assertTrue("the counter didn't show", waitShown(5_000))
        log("Android $sdk: counter shown")

        // A swipe across the counter's row in the shade.
        val name = context.getString(Salah.nameOf(Salah.FAJR))
        // The shade redraws while it opens, which can leave a found row stale, or not yet there: look again, up to 3 times.
        var r: android.graphics.Rect? = null
        for (attempt in 1..3) {
            device.openNotification()
            r = runCatching { device.wait(Until.findObject(By.textContains(name)), 10_000)?.visibleBounds }.getOrNull()
            if (r != null) break
            device.pressBack()
            Thread.sleep(1_000)
        }
        assertTrue("the counter's row isn't in the shade", r != null)
        val row = r!!
        device.swipe(device.displayWidth / 10, row.centerY(), device.displayWidth * 9 / 10, row.centerY(), 15)
        Thread.sleep(600)
        val gone = !shown()
        val back = waitShown(5_000)
        log("Android $sdk: after a swipe, ${if (gone) "taken away and " else "never taken away, "}${if (back) "shown" else "NOT SHOWN"}")
        assertTrue("the counter didn't come back after a swipe", back)

        // "Clear all", where the shade has it.
        device.openNotification()
        val clear = device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("(?i)clear all|dismiss all"))), 5_000)
        if (clear != null) {
            clear.click()
            Thread.sleep(600)
            val back2 = waitShown(5_000)
            log("Android $sdk: after Clear all, ${if (back2) "shown" else "NOT SHOWN"}")
            assertTrue("the counter didn't stay after Clear all", back2)
        } else log("Android $sdk: no Clear all button in the shade")
        device.pressBack()

        // Its time over: it goes and doesn't come back.
        PrayerCounter.testDue = null
        PrayerCounter.refresh(context)
        Thread.sleep(2_000)
        log("Android $sdk: after its time, ${if (shown()) "STILL SHOWN" else "gone"}")
        assertTrue("the counter stayed after its time", !shown())
        log("SUMMARY Android $sdk: all as expected")
    }
}
