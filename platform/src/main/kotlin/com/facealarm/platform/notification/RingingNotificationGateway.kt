package com.facealarm.platform.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.facealarm.domain.model.AlarmId
import com.facealarm.platform.PlatformGraph

class RingingNotificationGateway(
    private val context: Context,
) {

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "闹钟响铃",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "闹钟到点响铃与人脸验证提醒"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    /**
     * unlocked == false 时，构建出的通知对象内不存在任何终止/静音/关闭入口。
     */
    fun build(
        alarmId: AlarmId,
        timeText: String,
        label: String,
        unlocked: Boolean,
        elapsedText: String,
    ): Notification {
        ensureChannels()
        val verifyIntent = Intent(context, PlatformGraph.require().verifyActivityClass)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("alarm_id", alarmId.value)
        val fullScreen = PendingIntent.getActivity(
            context,
            1000 + alarmId.value.toInt(),
            verifyIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$timeText 闹钟")
            .setContentText(
                if (unlocked) "$label · 已响铃 $elapsedText，可选择放弃本次唤醒" else "$label · 请完成人脸验证",
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)

        if (unlocked) {
            val abandonIntent = Intent(context, PlatformGraph.require().verifyActivityClass)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("alarm_id", alarmId.value)
                .putExtra("open_force_close", true)
            val abandon = PendingIntent.getActivity(
                context,
                2000 + alarmId.value.toInt(),
                abandonIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, "放弃本次唤醒", abandon)
        }

        return builder.build()
    }

    fun cancel() {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    companion object {
        const val CHANNEL_ID = "face_alarm_ringing"
        const val NOTIFICATION_ID = 4101
    }
}