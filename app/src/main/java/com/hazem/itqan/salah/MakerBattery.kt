package com.hazem.itqan.salah

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import com.hazem.itqan.R

/**
 * Many phone makers stop apps in the background with a battery manager of their own, on top of Android's: then the
 * adhan comes late or not at all and the prayer counter disappears. Android's own exemption ([SalahAlarms.askUnrestricted])
 * is not always enough there. This opens, in one tap, the maker's own screen where Itqan is let run in the background
 * (auto-start, protected or unrestricted apps), trying each screen that maker has shipped across its versions, and the
 * app's own Android settings page (where the Battery entry is) when none of them is on this phone. Google, Motorola and
 * Nokia are not listed: on them Android's own exemption is the whole setting. Samsung is listed since 1.12.1 for its
 * "Never sleeping apps" list, which its own developer pages describe and give an action for.
 */
object MakerBattery {
    /**
     * A maker with a battery manager of its own: its name, its screens (best first), what to turn on there ([how], from the
     * maker's own support pages), and for Samsung the action that opens its list of never sleeping apps.
     */
    @VisibleForTesting
    class Maker(val ar: Int, val screens: List<ComponentName>, val how: Int = R.string.maker_how_generic, val neverSleeping: Boolean = false)

    private fun c(pkg: String, cls: String) = ComponentName(pkg, if (cls.startsWith(".")) pkg + cls else cls)

    @VisibleForTesting
    fun of(manufacturer: String, brand: String = ""): Maker? {
        val m = (manufacturer + " " + brand).lowercase()
        return when {
            "xiaomi" in m || "redmi" in m || "poco" in m -> Maker(R.string.maker_xiaomi, listOf(
                c("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                c("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"),
            ), R.string.maker_how_xiaomi)
            "huawei" in m -> Maker(R.string.maker_huawei, listOf(
                c("com.huawei.systemmanager", ".startupmgr.ui.StartupNormalAppListActivity"),
                c("com.huawei.systemmanager", ".appcontrol.activity.StartupAppControlActivity"),
                c("com.huawei.systemmanager", ".optimize.process.ProtectActivity"),
            ), R.string.maker_how_huawei)
            "honor" in m -> Maker(R.string.maker_honor, listOf(
                c("com.hihonor.systemmanager", ".startupmgr.ui.StartupNormalAppListActivity"),
                c("com.huawei.systemmanager", ".startupmgr.ui.StartupNormalAppListActivity"),
                c("com.huawei.systemmanager", ".optimize.process.ProtectActivity"),
            ), R.string.maker_how_honor)
            "oppo" in m || "realme" in m || "oneplus" in m -> Maker(
                if ("realme" in m) R.string.maker_realme else if ("oneplus" in m) R.string.maker_oneplus else R.string.maker_oppo, listOf(
                    c("com.coloros.safecenter", ".permission.startup.StartupAppListActivity"),
                    c("com.coloros.safecenter", ".startupapp.StartupAppListActivity"),
                    c("com.oplus.safecenter", ".permission.startup.StartupAppListActivity"),
                    c("com.oppo.safe", ".permission.startup.StartupAppListActivity"),
                    c("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity"),
                ))
            "vivo" in m || "iqoo" in m -> Maker(R.string.maker_vivo, listOf(
                c("com.vivo.permissionmanager", ".activity.BgStartUpManagerActivity"),
                c("com.iqoo.secure", ".ui.phoneoptimize.BgStartUpManager"),
                c("com.iqoo.secure", ".ui.phoneoptimize.AddWhiteListActivity"),
            ))
            "asus" in m -> Maker(R.string.maker_asus, listOf(
                c("com.asus.mobilemanager", ".autostart.AutoStartActivity"),
                c("com.asus.mobilemanager", ".powersaver.PowerSaverSettings"),
            ))
            "meizu" in m -> Maker(R.string.maker_meizu, listOf(c("com.meizu.safe", ".permission.SmartBGActivity")))
            "tecno" in m || "infinix" in m || "itel" in m -> Maker(R.string.maker_transsion, listOf(
                c("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"),
            ))
            // Samsung's own developer pages: apps not used for some days sleep, and their alarms are held back; the
            // reader can add an app to "Never sleeping apps" (Settings > Device care > Battery > Background usage limits).
            "samsung" in m -> Maker(R.string.maker_samsung, emptyList(), R.string.maker_how_samsung, neverSleeping = true)
            else -> null
        }
    }

    /** This phone's maker, when it has a battery manager of its own. */
    fun maker(): Maker? = of(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())

    /** The maker's name for the button ("Xiaomi"), or null on a phone with Android's battery settings only. */
    fun makerName(context: Context): String? = maker()?.let { context.getString(it.ar) }

    /**
     * Opens the maker's own screen for running in the background; where this phone has none of them, the app's own
     * Android settings page. True when something opened.
     */
    fun open(context: Context): Boolean {
        if (maker()?.neverSleeping == true) {
            // Samsung's own action for its list of never sleeping apps (activity_type 2).
            val list = Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage("com.samsung.android.lool")
                .putExtra("activity_type", 2).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(list) }.isSuccess) return true
        }
        val screens = maker()?.screens.orEmpty()
        for (cn in screens) {
            val i = Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("package_name", context.packageName)
                .putExtra("package_label", context.applicationInfo.loadLabel(context.packageManager).toString())
            if (runCatching { context.startActivity(i) }.isSuccess) return true
        }
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(details) }.isSuccess
    }
}
