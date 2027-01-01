package com.virtus.remens.prayer

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.virtus.remens.R
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.Settings
import com.virtus.remens.notify.ActionReceiver
import com.virtus.remens.notify.Notifier

object PrayerNotify {
    fun name(key: String) = t(when (key) {
        "imsak" -> "Sabah (İmsak)"; "gunes" -> "Güneş"; "ogle" -> "Öğle"; "ikindi" -> "İkindi"; "aksam" -> "Akşam"; else -> "Yatsı"
    })

    /** Ekran adı: Sabah alarmı ezan saatindeyse "Sabah ezanı", değilse vakit adı. */
    fun label(i: Int, split: Boolean) = if (i == 0 && split) t("Sabah ezanı") else name(PrayerCalc.keys[i]).substringBefore(" (")

    /** Bu hatırlatma alarm sesiyle mi çalar? (test hariç) */
    fun rings(s: Settings, key: String, type: String) = s.prayerAlarm && type != "pre" && type != "iftarPre" && type != "ezanPre" && key != "gunes"

    fun texts(ctx: Context, s: Settings, key: String, type: String, time: String, date: java.time.LocalDate = java.time.LocalDate.now()): Pair<String, String> {
        val place = PrayerRepo.loc(ctx)?.place ?: ""
        val imsak = if (type == "ezan" || type == "ezanPre") runCatching { PrayerRepo.day(ctx, date, s.hijriAdj)?.imsak }.getOrNull() else null
        val ezanText = tf("Ezan {0}", time) + (imsak?.let { " · " + tf("İmsak {0}", it) } ?: "") + " · $place"
        return when (type) {
            "ezan" -> "🕌 " + t("Sabah ezanı vakti") to ezanText
            "ezanPre" -> "🕌 " + tf("Sabah ezanına {0} dk", s.prayerBefore) to ezanText
            "pre" -> "🕌 " + tf("{0} vaktine {1} dk", name(key), s.prayerBefore) to "$time · $place"
            "sahur" -> "🌙 " + t("Sahur vakti") to tf("İmsaka {0} dk kaldı ({1})", s.sahurLead, time)
            "imsak" -> "🌙 " + t("İmsak vakti: oruç başladı") to tf("Sabah namazı vakti girdi · {0}", time)
            "iftar" -> "🍽️ " + t("İftar vakti! Hayırlı iftarlar") to tf("Akşam namazı vakti · {0}", time)
            "iftarPre" -> "🍽️ " + tf("İftara {0} dk", s.prayerBefore) to "$time · $place"
            "test" -> "🕌 " + t("Test alarmı") to t("Namaz alarmı çalışıyor. Sustur ile durdur.")
            else -> if (key == "gunes") "🌅 " + t("Güneş doğuyor") to tf("Sabah namazının vakti çıkıyor · {0}", time)
                    else "🕌 " + tf("{0} vakti", name(key)) to "$time · $place"
        }
    }

    @SuppressLint("MissingPermission")
    fun show(ctx: Context, id: Int, s: Settings, key: String, type: String, time: String, late: Boolean = false) {
        val (title, text) = texts(ctx, s, key, type, time)
        val alarm = (type == "test" || rings(s, key, type)) && !late
        // Asıl yol: alarm servisi (kanal ayarından bağımsız ses + tam ekran). Başlatılamazsa bildirim alarmına düş.
        if (alarm && PrayerAlarmService.start(ctx, title, text, s.prayerSound, s.prayerAlarmMin, s.prayerForceVol)) {
            val rec = NotificationCompat.Builder(ctx, Notifier.CH_PRAYER_INFO).setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title).setContentText(text).setSilent(true).setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(Notifier.openApp(ctx, 5, req = 8800)).build()
            runCatching { NotificationManagerCompat.from(ctx).notify(id, rec) }
            return
        }
        val mute = PendingIntent.getBroadcast(ctx, id, Intent(ctx, ActionReceiver::class.java).apply {
            action = "MUTE.$id"; putExtra("act", "MUTE"); putExtra("nid", id)
        }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, if (alarm) Notifier.CH_PRAYER else Notifier.CH_PRAYER_INFO)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(Notifier.openApp(ctx, 5, req = 8800))
            .addAction(0, t("Sustur"), mute)
            .setTimeoutAfter(if (alarm) 3 * 60_000L else 30 * 60_000L)
        val n = b.build()
        if (alarm) n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}
