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
import com.virtus.remens.domain.DoseItem
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.prayer.PrayerNotify
import com.virtus.remens.prayer.PrayerPlan
import com.virtus.remens.prayer.PrayerRepo
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Bildirim alanında kalıcı, sessiz durum kartı. Ön plan hizmeti olduğu için Xiaomi/Oppo/Huawei gibi
 * telefonlarda uygulamanın arka planda kapatılmasını engeller; ayrıca alarmları düzenli olarak yeniden kurar
 * (bazı telefonlar uygulamayı "temizleyince" kurulu alarmları da siler).
 * İçerik: namaz açıksa sıradaki vakit ve geri sayım; sıradaki ilaç dozu yalnız son 1 saatte (ayarı açıksa) yazılır.
 * "Sürekli kal" kapalıysa kart yalnız doza 1 saat kala çıkar, sonra kaybolur.
 */
class StatusService : Service() {
    companion object {
        const val NID = 7600

        fun ensure(ctx: Context) {
            val s = runCatching { Repo.data.value.settings }.getOrNull() ?: return
            if (!s.onboarded || (!s.keepAlive && doses().isEmpty())) { stop(ctx); return }
            runCatching {
                val i = Intent(ctx, StatusService::class.java)
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            }
        }

        fun stop(ctx: Context) { runCatching { ctx.stopService(Intent(ctx, StatusService::class.java)) } }

        /** Bildirim alanında gösterilecek dozlar: ayar kapalıysa ya da doza 1 saatten çok varsa boş. */
        private fun doses(): List<DoseItem> = runCatching {
            val d = Repo.data.value
            val hidden = d.settings.pinHash.isNotEmpty() && d.settings.discreet
            if (d.settings.doseCard && !hidden) MedEngine.upcoming(d, CycleEngine.analyze(d), LocalDateTime.now()) else emptyList()
        }.getOrDefault(emptyList())

        /** Bildirim içeriği: (başlık, kısa metin, uzun metin, açılacak sekme). */
        fun content(ctx: Context): Array<Any> {
            val d = Repo.data.value
            val s = d.settings
            if (s.pinHash.isNotEmpty() && s.discreet) return arrayOf<Any>(L.brand, t("Hatırlatmalar açık"), "", 0)
            val now = LocalDateTime.now()
            val dose = doses()
            val names = dose.joinToString(", ") { it.med.name }
            if (s.prayerOn) {
                val days = (0..1L).mapNotNull { PrayerRepo.day(ctx, LocalDate.now().plusDays(it), s.hijriAdj) }
                val next = PrayerPlan.nextOf(s, days, now)
                if (days.isNotEmpty() && next != null) {
                    val (i, at) = next
                    val left = Duration.between(now, at)
                    val h = left.toHours(); val m = left.toMinutes() % 60
                    val d0 = days.first()
                    val dn = days.firstOrNull { it.date == at.toLocalDate() } ?: d0
                    val name = when {
                        d0.ramadan && i == 4 && s.iftarOn -> t("İftar")
                        dn.ramadan && i == 0 && s.imsakOn -> t("İmsak")
                        else -> PrayerNotify.label(i, PrayerPlan.fajrSplit(s, dn))
                    }
                    val title = "🕌 " + tf("Sıradaki: {0} · {1}", name, at.toLocalTime().toString())
                    val text = if (h > 0) tf("{0} sa {1} dk kaldı", h, m) else tf("{0} dk kaldı", m)
                    val split0 = PrayerPlan.fajrSplit(s, d0)
                    val all = (if (split0) tf("İmsak {0}", d0.imsak) + " · " else "") +
                        PrayerPlan.times(s, d0).mapIndexed { k, tm -> PrayerNotify.label(k, split0) + " " + tm }.joinToString(" · ")
                    val place = PrayerRepo.loc(ctx)?.place?.substringBefore(',') ?: ""
                    if (dose.isNotEmpty()) return arrayOf<Any>(title, "$text · 💊 ${dose.first().slot} $names",
                        "$text · $place\n💊 " + tf("Sıradaki doz: {0} · {1}", dose.first().slot, names) + "\n$all", 5)
                    return arrayOf<Any>(title, "$text · $place", "$text · $place\n$all", 5)
                }
            }
            // Namaz kapalı: son 1 saatte sıradaki ilaç, yoksa yalnız günün özeti
            val info = CycleEngine.analyze(d)
            val plan = MedEngine.plan(d, info, LocalDate.now())
            val title = when {
                dose.isNotEmpty() -> "💊 " + tf("Sıradaki doz: {0} · {1}", dose.first().slot, names)
                s.doseCard && plan.isNotEmpty() && plan.all { it.event != null } -> "💊 " + t("Bugünkü ilaçlar tamamlandı ✓")
                else -> L.brand
            }
            val parts = mutableListOf<String>()
            if (dose.isNotEmpty() && plan.isNotEmpty()) parts += tf("{0} / {1} alındı", plan.count { it.event != null }, plan.size)
            if (s.cycleOn && info.hasData) parts += when {
                s.goal == com.virtus.remens.data.Goal.PREGNANT -> CycleEngine.pregnancyWeek(d)?.let { tf("{0}. hafta", it.first) } ?: ""
                info.inPeriod -> tf("Regl {0}. gün", info.periodDay)
                else -> tf("Döngü {0}. gün", info.cycleDay)
            }
            val text = parts.filter { it.isNotBlank() }.joinToString(" · ").ifBlank { t("Hatırlatmalar açık") }
            return arrayOf<Any>(title, text, text, if (dose.isNotEmpty()) 2 else 0)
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
            // "Sürekli kal" kapalıyken kart yalnız doz için açılır; doz bitince kapanır
            if (!Repo.data.value.settings.keepAlive && doses().isEmpty()) { stopSelf(); return }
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
