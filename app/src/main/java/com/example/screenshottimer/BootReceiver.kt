package com.example.screenshottimer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the watcher after reboot / app update if the user had it switched on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.enabled(context)) {
            try {
                ScreenshotService.start(context)
            } catch (e: Exception) {
                // system refused to start it in the background; opening the app starts it again
            }
        }
    }
}
