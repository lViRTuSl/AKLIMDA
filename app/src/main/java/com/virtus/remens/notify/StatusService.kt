package com.virtus.remens.notify

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.virtus.remens.R
import com.virtus.remens.data.L
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.prayer.PrayerCalc
import com.virtus.remens.prayer.PrayerNotify
import com.virtus.remens.prayer.PrayerPlan
import com.virtus.remens.prayer.PrayerRepo
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Bildirim alanında kalıcı, sessiz durum kartı. Ön plan hizmeti olduğu için Xiaomi/Oppo/Huawei gibi
 * telefonlarda uygulamanın arka planda kapatılmasını engeller; ayrıca alarmları düzenli olarak yeniden kurar
 * (bazı telefonlar uygulamayı "temizleyince" kurulu alarmları da siler).
 * İçerik: namaz açıksa sıradaki vakit ve geri sayım, kapalıysa sıradaki ilaç dozu ve günün özeti.
 */
class StatusService : Service() {
    companion object {
        const val NID = 7600

        fun ensure(ctx: Context) {
            val s = runCatching { Repo.data.value.settings }.getOrNull() ?: return
            if (!s.keepAlive || !s.onboarded) { stop(ctx); return }
            runCatching {
                val i = Intent(ctx, StatusService::class.java)
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            }
        }

        fun stop(ctx: Context) { runCatching { ctx.stopService(Intent(ctx, StatusService::class.java)) } }

        /** Bildirim içeriği: (başlık, kısa metin, uzun metin, açılacak sekme). */
        fun content(ctx: Context): Array<Any> {
            val d = Repo.data.value
            val s = d.settings
            if (s.pinHash.isNotEmpty() && s.discreet) return arrayOf<Any>(L.brand, t("Hatırlatmalar açık"), "", 0)
            val now = LocalDateTime.now()
            if (s.prayerOn) {
                val days = (0..1L).mapNotNull { PrayerRepo.day(ctx, LocalDate.now().plusDays(it), s.hijriAdj) }
                val next = PrayerPlan.nextOf(days, now)
                if (days.isNotEmpty() && next != null) {
                    val (i, at) = next
                    val left = Duration.between(now, at)
                    val h = left.toHours(); val m = left.toMinutes() % 60
                    val d0 = days.first()
                    val name = when {
                        d0.ramadan && i == 4 && s.iftarOn -> t("İftar")
                        d0.ramadan && i == 0 && s.imsakOn -> t("İmsak")
                        else -> PrayerNotify.name(PrayerCalc.keys[i]).substringBefore(" (")
                    }
                    val title = "🕌 " + tf("Sıradaki: {0} · {1}", name, at.toLocalTime().toString())
                    val text = if (h > 0) tf("{0} sa {1} dk kaldı", h, m) else tf("{0} dk kaldı", m)
                    val all = PrayerCalc.keys.mapIndexed { k, key -> PrayerNotify.name(key).substringBefore(" (") + " " + d0.times[k] }.joinToString(" · ")
                    val place = PrayerRepo.loc(ctx)?.place?.substringBefore(',') ?: ""
                    return arrayOf<Any>(title, "$text · $place", "$text · $place\n$all", 5)
                }
            }
            // Namaz kapalı: sıradaki ilaç ve günün özeti
            val info = CycleEngine.analyze(d)
            val plan = MedEngine.plan(d, info, LocalDate.now())
            val nowT = LocalTime.now()
            val pending = plan.filter { it.event == null }.sortedBy { it.time ?: LocalTime.MAX }
            val nextDose = pending.firstOrNull { (it.time ?: LocalTime.MAX) >= nowT.minusMinutes(60) } ?: pending.firstOrNull()
            val title = when {
                nextDose != null -> "💊 " + tf("Sıradaki doz: {0} · {1}", nextDose.slot, nextDose.med.name)
                plan.isNotEmpty() -> "💊 " + t("Bugünkü ilaçlar tamamlandı ✓")
                else -> L.brand
            }
            val parts = mutableListOf<String>()
            if (plan.isNotEmpty()) parts += tf("{0} / {1} alındı", plan.count { it.event != null }, plan.size)
            if (s.cycleOn && info.hasData) parts += when {
                s.goal == com.virtus.remens.data.Goal.PREGNANT -> CycleEngine.pregnancyWeek(d)?.let { tf("{0}. hafta", it.first) } ?: ""
                info.inPeriod -> tf("Regl {0}. gün", info.periodDay)
                else -> tf("Döngü {0}. gün", info.cycleDay)
            }
            val text = parts.filter { it.isNotBlank() }.joinToString(" · ").ifBlank { t("Hatırlatmalar açık") }
            return arrayOf<Any>(title, text, text, if (nextDose != null) 2 else 0)
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var ticks = 0

    private fun build(): Notification {
        val c = runCatching { content(this) }.getOrElse { arrayOf<Any>(L.brand, t("Hatırlatmalar açık"), "", 0) }
        return NotificationCompat.Builder(this, Notifier.CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(c[0] as String).setContentText(c[1] as String)
            .setStyle(NotificationCompat.BigTextStyle().bigText((c[2] as String).ifBlank { c[1] as String }))
            .setOngoing(true).setSilent(true).setShowWhen(false).setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW).setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(Notifier.openApp(this, c[3] as Int, req = 7601))
            .build()
    }

    private val tick = object : Runnable {
        override fun run() {
            runCatching { androidx.core.app.NotificationManagerCompat.from(this@StatusService).notify(NID, build()) }
            // 30 dakikada bir alarmları tazele (bazı telefonlar uygulamayı temizlerken alarmları da siler)
            if (++ticks % 30 == 0) Thread { runCatching { Scheduler.rescheduleAll(applicationContext) } }.start()
            val delay = 60_000L - (System.currentTimeMillis() % 60_000L) + 500
            h.postDelayed(this, delay)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = build()
        try {
            if (Build.VERSION.SDK_INT >= 34) ServiceCompat.startForeground(this, NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NID, n)
        } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        h.removeCallbacks(tick); h.post(tick)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Son uygulamalardan kaydırılınca bazı telefonlar hizmeti öldürür: kısa süre sonra yeniden başlat
        runCatching {
            val am = getSystemService(android.app.AlarmManager::class.java)
            val pi = android.app.PendingIntent.getForegroundService(this, 7602, Intent(this, StatusService::class.java),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            am?.set(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + 3000, pi)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
}
