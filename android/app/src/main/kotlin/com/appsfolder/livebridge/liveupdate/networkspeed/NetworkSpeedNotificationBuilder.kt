package com.appsfolder.livebridge.liveupdate.networkspeed

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.appsfolder.livebridge.MainActivity
import com.appsfolder.livebridge.R
import com.appsfolder.livebridge.liveupdate.ConverterPrefs
import com.appsfolder.livebridge.liveupdate.NativeAppStrings
import com.appsfolder.livebridge.liveupdate.WearOsLiveUpdatesPolicy

class NetworkSpeedNotificationBuilder(
    private val context: Context
) {
    private var lastChannelSignature: String? = null
    private var lastChannelCheckedAtMs: Long = 0L

    @Synchronized
    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val text = localizedText()
        val signature = "${NativeAppStrings.language(context)}|${text.channelName}|${text.channelDescription}"
        val now = SystemClock.elapsedRealtime()
        if (signature == lastChannelSignature && now - lastChannelCheckedAtMs < CHANNEL_CHECK_INTERVAL_MS) {
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) {
            val shouldUpdate =
                existing.name?.toString() != text.channelName ||
                    existing.description != text.channelDescription
            if (shouldUpdate) {
                existing.name = text.channelName
                existing.description = text.channelDescription
                manager.createNotificationChannel(existing)
            }
            lastChannelSignature = signature
            lastChannelCheckedAtMs = now
            return
        }

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                text.channelName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = text.channelDescription
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
        )
        lastChannelSignature = signature
        lastChannelCheckedAtMs = now
    }

    fun build(
        sample: NetworkSpeedSample,
        minPromotedBytesPerSecond: Long = 0L,
        allowPromotion: Boolean = true
    ): Notification {
        ensureChannel()
        val text = localizedText()

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailText = buildString {
            append("↓")
            append(NetworkSpeedFormatter.formatCompact(sample.downloadBytesPerSecond))
            append("  ↑")
            append(NetworkSpeedFormatter.formatCompact(sample.uploadBytesPerSecond))
        }
        val shouldPromote =
            allowPromotion && sample.totalBytesPerSecond >= minPromotedBytesPerSecond.coerceAtLeast(0L)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_speed)
            .setContentTitle(text.notificationTitle)
            .setContentText(detailText)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setLocalOnly(WearOsLiveUpdatesPolicy.isLocalOnly(
                Build.VERSION.SDK_INT, ConverterPrefs(context).getWearOsLiveUpdatesEnabled()
            ))
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (shouldPromote) {
            builder
                .setShortCriticalText(NetworkSpeedFormatter.formatCompact(sample.totalBytesPerSecond))
                .setRequestPromotedOngoing(true)
        }

        return builder.build()
    }

    private fun localizedText() = LocalizedText(
        notificationTitle = NativeAppStrings.text(
            context,
            en = "Network speed",
            ru = "Скорость сети",
            es = "Velocidad de red",
            de = "Netzwerkgeschwindigkeit",
            zh = "实时网速"
        ),
        channelName = NativeAppStrings.text(
            context,
            en = "Network speed monitor",
            ru = "Монитор скорости сети",
            es = "Monitor de velocidad de red",
            de = "Netzwerkgeschwindigkeitsmonitor",
            zh = "实时网速监控"
        ),
        channelDescription = NativeAppStrings.text(
            context,
            en = "Shows current network speed in the status bar",
            ru = "Показывает текущую скорость сети в статус-баре",
            es = "Muestra la velocidad de red actual en la barra de estado",
            de = "Zeigt die aktuelle Netzwerkgeschwindigkeit in der Statusleiste an",
            zh = "在状态栏实时显示当前网络速度"
        )
    )

    private data class LocalizedText(
        val notificationTitle: String,
        val channelName: String,
        val channelDescription: String
    )

    companion object {
        const val CHANNEL_ID = "livebridge_network_speed"
        private const val CHANNEL_CHECK_INTERVAL_MS = 60_000L
    }
}
