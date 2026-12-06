package com.alin8k.tv

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

fun scheduleEpgProgramReminder(context: Context, channel: TvChannel, program: EpgProgram): Boolean {
    val startsAt = program.startTimeMillis ?: return false
    if (startsAt <= System.currentTimeMillis()) return false
    val intent = Intent(context, EpgProgramReminderReceiver::class.java).apply {
        putExtra("channel_name", channel.name)
        putExtra("program_title", program.title)
        putExtra("program_start", program.startLabel)
    }
    val requestCode = (channel.url + "|" + program.title + "|" + startsAt).hashCode()
    val pending = PendingIntent.getBroadcast(context, requestCode, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, startsAt, pending)
    return true
}

class EpgProgramReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!context.getSharedPreferences("alin8k_ui", Context.MODE_PRIVATE)
                .getBoolean("notifications_enabled", true)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "rokhou_epg_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, "Rappels des programmes", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val program = intent.getStringExtra("program_title") ?: "Programme TV"
        val channel = intent.getStringExtra("channel_name") ?: "ROKHOU CINEMA"
        val start = intent.getStringExtra("program_start").orEmpty()
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(context, channelId) else Notification.Builder(context)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Bientôt à l'antenne • $program")
            .setContentText(if (start.isBlank()) channel else "$channel • $start")
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) manager.notify((channel + program).hashCode(), notification)
    }
}
