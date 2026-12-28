package com.personal.tunog.drive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import com.personal.tunog.ui.MainActivity

/**
 * Keeps the app awake while you sign in to Google in the browser. Without it many phones pause it
 * after some seconds, sooner when saving power, and the browser then waits forever for its answer.
 */
class SignInService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Signing in", NotificationManager.IMPORTANCE_LOW))
            val back = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), PendingIntent.FLAG_IMMUTABLE,
            )
            val n = Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Waiting for Google sign-in").setContentText("Finish in the browser, then tap here to come back.")
                .setContentIntent(back).setOngoing(true).build()
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (e: Exception) {
            Log.w("SignIn", "couldn't stay awake", e) // signing in may still work
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "sign_in"
        private const val ID = 4107

        /** From the front of the screen only, so before the browser opens. */
        fun start(c: Context) { runCatching { c.startService(Intent(c, SignInService::class.java)) } }
        fun stop(c: Context) { runCatching { c.stopService(Intent(c, SignInService::class.java)) } }
    }
}
