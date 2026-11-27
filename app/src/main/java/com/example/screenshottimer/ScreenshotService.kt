package com.example.screenshottimer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore

/** Foreground service: watches MediaStore for new screenshots and shows the popup. */
class ScreenshotService : Service() {

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var popup: Popup
    private val seen = LinkedHashSet<Long>()       // ids we already showed a popup for

    private val scan = Runnable { scanRecentImages() }

    private val observer = object : ContentObserver(ui) {
        override fun onChange(selfChange: Boolean) {
            // MediaStore notifies several times per screenshot: wait a moment, then scan once
            ui.removeCallbacks(scan)
            ui.postDelayed(scan, 500)
        }
    }

    override fun onCreate() {
        super.onCreate()
        popup = Popup(this)
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val channelId = "monitor"
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channelId, "Screenshot watcher", NotificationManager.IMPORTANCE_LOW)
            )
            val open = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            val notification = Notification.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("حذف خودکار اسکرین‌شات")
                .setContentText("فعاله و منتظر اسکرین‌شات بعدیه")
                .setContentIntent(open)
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, notification)
            }
        } catch (e: Exception) {
            stopSelf()
        }
        return START_STICKY
    }

    private fun scanRecentImages() {
        val images = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val since = System.currentTimeMillis() / 1000 - 60
        var newest: Uri? = null
        try {
            contentResolver.query(
                images,
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.RELATIVE_PATH
                ),
                "${MediaStore.Images.Media.DATE_ADDED} >= ?",
                arrayOf(since.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: ""
                    val path = c.getString(2) ?: ""
                    if (!name.contains("screenshot", true) && !path.contains("screenshot", true)) continue
                    val id = c.getLong(0)
                    if (!seen.add(id)) continue
                    if (newest == null) newest = ContentUris.withAppendedId(images, id)
                }
            }
        } catch (e: Exception) {
            return      // photo permission not granted yet
        }
        while (seen.size > 50) seen.remove(seen.first())
        newest?.let { popup.show(it) }
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(observer)
        ui.removeCallbacks(scan)
        popup.dismiss()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(c: Context) {
            c.startForegroundService(Intent(c, ScreenshotService::class.java))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, ScreenshotService::class.java))
        }
    }
}
