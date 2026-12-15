package dev.nibir.ciglog

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import java.time.Instant
import java.time.ZoneId

class Reminders : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (minute(context) < 0) return
        if (intent.action == CHECK_IN && allowed(context)) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Daily check-in", NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(context, 8,
                Intent(context, MainActivity::class.java).setAction(OPEN_TODAY), PendingIntent.FLAG_IMMUTABLE)
            manager.notify(8, Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_check_in)
                .setContentTitle("A moment for yourself")
                .setContentText("Check in when you have a moment.")
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build())
        }
        schedule(context)
    }

    companion object {
        private const val CHECK_IN = "dev.nibir.ciglog.CHECK_IN"
        private const val CHANNEL = "check_in"
        private fun prefs(context: Context) = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
        fun minute(context: Context) = prefs(context).getInt("check_in", -1)
        fun allowed(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            return (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }
        fun set(context: Context, minute: Int) {
            prefs(context).edit { putInt("check_in", minute) }
            schedule(context)
        }
        fun restoreIfMissing(context: Context) {
            if (minute(context) < 0) return
            val pending = PendingIntent.getBroadcast(context, 8, Intent(context, Reminders::class.java)
                .setAction(CHECK_IN), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)
            if (pending == null) schedule(context)
        }
        private fun schedule(context: Context) {
            val alarm = context.getSystemService(AlarmManager::class.java)
            val action = PendingIntent.getBroadcast(context, 8, Intent(context, Reminders::class.java)
                .setAction(CHECK_IN), PendingIntent.FLAG_IMMUTABLE)
            val value = minute(context)
            if (value < 0) {
                alarm.cancel(action)
                context.getSystemService(NotificationManager::class.java).cancel(8)
            } else {
                val next = nextReminder(Instant.now(), ZoneId.systemDefault(), value)
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), action)
            }
        }
    }
}
