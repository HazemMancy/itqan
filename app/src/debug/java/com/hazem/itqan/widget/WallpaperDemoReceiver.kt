package com.hazem.itqan.widget

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import java.io.File

/**
 * Debug builds only: sets the home and lock screen wallpaper to the picture the launcher check copied into the app's files
 * (a busy made-up room, light and dark areas side by side), so the widget's glass is photographed over a photo-like
 * background as on a phone.
 */
class WallpaperDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // "file": which picture copied into the app's files (busy-wallpaper.jpg by default; light- and dark-wallpaper.jpg).
        val f = File(context.filesDir, intent.getStringExtra("file") ?: "busy-wallpaper.jpg")
        context.getSharedPreferences("gallery", Context.MODE_PRIVATE).edit().putString("wall", f.name).commit()
        val ok = runCatching {
            val b = BitmapFactory.decodeFile(f.path) ?: error("no picture at ${f.path}")
            WallpaperManager.getInstance(context).setBitmap(b, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        }
        android.util.Log.i("ItqanWallpaper", if (ok.isSuccess) "set" else "failed: ${ok.exceptionOrNull()}")
    }
}
