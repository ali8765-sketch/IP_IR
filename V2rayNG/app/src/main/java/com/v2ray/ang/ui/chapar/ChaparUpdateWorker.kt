package com.v2ray.ang.ui.chapar

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import com.v2ray.ang.AppConfig
import com.v2ray.ang.BuildConfig
import com.v2ray.ang.R
import com.v2ray.ang.handler.AppLocaleManager
import com.v2ray.ang.helper.NotificationHelper
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Asks our website once a day whether there is a newer version and shows one notification per version (D-086).
 * A tap opens the file in the browser; the user installs it. The request carries nothing about the user. The app
 * asks by itself too whenever it is opened (ChaparViewModel), so a phone without this permission still learns it.
 */
class ChaparUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val update = try {
            check()
        } catch (_: ChaparApiException) {
            null // tomorrow again
        }
        val store = MmkvUpdateNoticeStore()
        if (update != null && store.lastNotified() != update.version && notify(applicationContext, update)) {
            store.setNotified(update.version)
        }
        Result.success()
    }

    companion object {
        private const val WORK_NAME = "chapar_update_check"
        private const val CHANNEL_ID = "chapar_update_channel"
        private const val NOTIFICATION_ID = 14

        /** The newer version, or null. Blocking; a failure is logged and passed on as [ChaparApiException]. */
        fun check(): AppUpdate? = try {
            ChaparApi(BuildConfig.CHAPAR_API_URL).newerVersion(BuildConfig.VERSION_NAME, Build.SUPPORTED_ABIS.asList())
        } catch (e: ChaparApiException) {
            LogUtil.w(AppConfig.TAG, "Chapar: update check failed (${e.code})")
            throw e
        }

        /** Keeps the daily check that is already planned. The first one runs after a day: opening the app checks now. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ChaparUpdateWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            RemoteWorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Opens the file in the browser, which downloads it. */
        fun downloadIntent(update: AppUpdate): Intent =
            Intent(Intent.ACTION_VIEW, update.url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** False when the user does not allow notifications. */
        fun notify(context: Context, update: AppUpdate): Boolean {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return false
            NotificationHelper.ensureNotificationChannel(
                context, CHANNEL_ID, R.string.chapar_update_channel, NotificationManager.IMPORTANCE_DEFAULT
            )
            val texts = AppLocaleManager.localizedContext(context)
            val open = PendingIntent.getActivity(
                context, 0, downloadIntent(update), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_name)
                .setContentTitle(texts.getString(R.string.chapar_update_title, update.version))
                .setContentText(texts.getString(R.string.chapar_update_notice))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            return try {
                manager.notify(NOTIFICATION_ID, notification)
                true
            } catch (e: SecurityException) { // the permission was taken away a moment ago
                LogUtil.w(AppConfig.TAG, "Chapar: update notification not allowed", e)
                false
            }
        }

        /** The app is up to date: an old notice must not offer the version that is already installed. */
        fun cancelNotice(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}
