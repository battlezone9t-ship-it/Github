package com.blackbox.mirror

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object PendingIntentCompatHelper {

  fun immutableActivityFlags(baseFlags: Int = PendingIntent.FLAG_UPDATE_CURRENT): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      baseFlags or PendingIntent.FLAG_IMMUTABLE
    } else {
      baseFlags
    }
  }

  fun createActivityPendingIntent(
    context: Context,
    requestCode: Int,
    intent: Intent,
  ): PendingIntent {
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      immutableActivityFlags(),
    )
  }
}
