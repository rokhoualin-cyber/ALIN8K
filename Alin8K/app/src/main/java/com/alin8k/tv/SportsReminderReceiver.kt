package com.alin8k.tv

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver as AndroidBroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

fun scheduleSportsReminder(context: Context, channel: TvChannel) {
    val intent = Intent(context, SportsReminderReceiver::class.java).apply {
        putExtra("channel_name", channel.name)
        putExtra("channel_category", channel.category)
    }
    val requestCode = channel.url.hashCode()
    val pending = PendingIntent.getBroadcast(
        context, requestCode, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarm.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 15 * 60 * 1000L, pending)
    android.widget.Toast.makeText(context, "تم ضبط تذكير بعد 15 دقيقة", android.widget.Toast.LENGTH_SHORT).show()
}

class SportsReminderReceiver : AndroidBroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!context.getSharedPreferences("alin8k_ui", Context.MODE_PRIVATE)
                .getBoolean("notifications_enabled", true)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "rokhou_sports_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, "Rappels sportifs", NotificationManager.IMPORTANCE_DEFAULT
            ))
        }
        val name = intent.getStringExtra("channel_name") ?: "Chaîne sportive"
        val content = "Votre rappel ROKHOU CINEMA"
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, channelId) else Notification.Builder(context)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(content)
            .setContentText("وقت التذكير: $name")
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) manager.notify(name.hashCode(), notification)
    }
}
