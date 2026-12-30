package com.virtus.remens.notify

import com.virtus.remens.data.L.t
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.virtus.remens.R
import com.virtus.remens.data.Repo
import com.virtus.remens.ui.MainActivity

object Notifier {
    const val CH_MEDS = "meds"
    const val CH_CYCLE = "cycle"
    const val CH_HEALTH = "health"
    const val CH_ALERT = "alerts"
    const val CH_PRAYER = "prayer_alarm"
    const val CH_PRAYER_INFO = "prayer_info"
    const val CH_PRAYER_RING = "prayer_ring"
    const val CH_STATUS = "status"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)!!
        nm.createNotificationChannel(NotificationChannel(CH_MEDS, t("İlaç ve takviye"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_CYCLE, t("Döngü hatırlatmaları"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_HEALTH, t("Su, hareket, uyku"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, t("Önemli sağlık uyarıları"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER, t("Namaz vakti alarmı"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CH_STATUS, t("Durum (sıradaki vakit / ilaç)"), NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false); setSound(null, null); enableVibration(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        })
        // Çalan alarm: sesi servis çalar, kanal sessiz (çift ses olmasın)
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER_RING, t("Namaz alarmı (çalıyor)"), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC; setBypassDnd(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER_INFO, t("Namaz vakti hatırlatmaları"), NotificationManager.IMPORTANCE_HIGH))
    }

    fun openApp(ctx: Context, tab: Int = 0, extras: Map<String, String> = emptyMap(), req: Int = tab): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("tab", tab)
            extras.forEach { (k, v) -> putExtra(k, v) }
        }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @SuppressLint("MissingPermission")
    fun show(
        ctx: Context, id: Int, channel: String, rawTitle: String, text: String,
        actions: List<NotificationCompat.Action> = emptyList(), tab: Int = 0, pid: String = Repo.activeId,
        picture: android.graphics.Bitmap? = null, extras: Map<String, String> = emptyMap(), fullScreen: Boolean = false, silent: Boolean = false
    ): Boolean {
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return false
        val discreet = Repo.dataOf(pid).settings.discreet
        val multi = Repo.profiles.value.list.size > 1
        val title = if (multi) "${Repo.nameOf(pid)} · ${rawTitle}" else rawTitle
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFFD6336C.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(if (picture != null) NotificationCompat.BigPictureStyle().bigPicture(picture).setSummaryText(text)
                      else NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setSilent(silent)
            .setContentIntent(openApp(ctx, tab, extras, if (extras.isEmpty()) tab else id))
        if (picture != null) b.setLargeIcon(picture)
        b
            .setPriority(if (channel == CH_MEDS || channel == CH_ALERT) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        actions.forEach { b.addAction(it) }
        if (fullScreen) b.setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(openApp(ctx, tab, extras, id + 50_000), true)
        if (discreet) {
            b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // Kilit ekranında içerik gizli kalır ama hızlı işlem düğmeleri kullanılabilir
            b.setPublicVersion(
                NotificationCompat.Builder(ctx, channel)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(com.virtus.remens.data.L.brand)
                    .setContentText(t("Bir hatırlatman var"))
                    .also { pb -> actions.forEach { pb.addAction(it) } }
                    .build()
            )
        } else b.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        return try { nmc.notify(id, b.build()); true } catch (_: SecurityException) { false }
    }

    fun cancel(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(id)
}
