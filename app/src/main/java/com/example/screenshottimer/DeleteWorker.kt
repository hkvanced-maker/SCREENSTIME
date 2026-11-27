package com.example.screenshottimer

import android.content.Context
import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Deletes one screenshot when its timer is up. WorkManager keeps the schedule across reboots. */
class DeleteWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val uri = inputData.getString(KEY_URI)?.let { Uri.parse(it) } ?: return Result.failure()
        return try {
            // 0 rows = the user already deleted it, which is fine
            applicationContext.contentResolver.delete(uri, null, null)
            Result.success()
        } catch (e: SecurityException) {
            Result.retry()      // "All files access" missing - try again later
        } catch (e: Exception) {
            Result.failure()
        }
    }

    companion object {
        private const val KEY_URI = "uri"

        fun schedule(ctx: Context, uri: Uri, minutes: Int) {
            val request = OneTimeWorkRequestBuilder<DeleteWorker>()
                .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_URI to uri.toString()))
                .build()
            WorkManager.getInstance(ctx.applicationContext)
                .enqueueUniqueWork("delete_$uri", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
