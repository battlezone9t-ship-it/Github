package com.blackbox.bcore.process

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.blackbox.mirror.PendingIntentCompatHelper

/**
 * Typed (`dataSync`) foreground service coordinating active BlackBox container sessions on
 * Android 12–17 while respecting POST_NOTIFICATIONS runtime consent and FGS lifecycle rules.
 */
class VirtualContainerService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP_ALL) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 1) ?: 1
    val latestLabel = intent?.getStringExtra(EXTRA_LATEST_APP) ?: "Virtual Container"

    ensureNotificationChannel(this)
    val notification = buildNotification(latestLabel, activeCount)

    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    }

    return START_NOT_STICKY
  }

  private fun buildNotification(latestLabel: String, activeCount: Int): Notification {
    val launchIntent =
      packageManager.getLaunchIntentForPackage(packageName)?.apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      } ?: Intent()

    val pendingIntent =
      PendingIntentCompatHelper.createActivityPendingIntent(this, 1001, launchIntent)

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle("BlackBox Next Container Active")
      .setContentText("$latestLabel ($activeCount active sandbox)")
      .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
      .setOngoing(true)
      .setContentIntent(pendingIntent)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()
  }

  companion object {
    const val CHANNEL_ID = "blackbox_container_channel"
    const val NOTIFICATION_ID = 4201
    const val ACTION_UPDATE = "com.blackbox.bcore.ACTION_UPDATE_CONTAINER"
    const val ACTION_STOP_ALL = "com.blackbox.bcore.ACTION_STOP_ALL"
    const val EXTRA_ACTIVE_COUNT = "extra_active_count"
    const val EXTRA_LATEST_APP = "extra_latest_app"

    fun canPostNotifications(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    }

    fun ensureNotificationChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
          val channel =
            NotificationChannel(
                CHANNEL_ID,
                "Virtual Container Runtime",
                NotificationManager.IMPORTANCE_LOW,
              )
              .apply { description = "Shows active BlackBox Next isolated sandbox sessions" }
          manager.createNotificationChannel(channel)
        }
      }
    }

    fun syncForegroundState(context: Context, activeCount: Int, latestAppLabel: String?) {
      if (activeCount <= 0) {
        runCatching { context.stopService(Intent(context, VirtualContainerService::class.java)) }
        return
      }
      if (!canPostNotifications(context)) {
        // Without runtime notification permission on Android 13+, skip FGS notification gracefully
        return
      }
      val intent =
        Intent(context, VirtualContainerService::class.java).apply {
          action = ACTION_UPDATE
          putExtra(EXTRA_ACTIVE_COUNT, activeCount)
          putExtra(EXTRA_LATEST_APP, latestAppLabel ?: "Container")
        }
      runCatching { ContextCompat.startForegroundService(context, intent) }
    }
  }
}
