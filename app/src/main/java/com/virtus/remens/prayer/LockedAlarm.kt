package com.virtus.remens.prayer

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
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
import com.virtus.remens.notify.DueList
import java.io.File

/**
 * Telefon yeniden başlayıp ekran kilidi henüz açılmamışken namaz alarmı (ör. gece güncellenip kendini yeniden başlatan telefon).
 * O sırada uygulamanın şifreli verisi okunamaz; bu yüzden yaklaşan namaz alarmlarının yalnız saati ve yazısı telefonun açılışta
 * okunabilen alanına kopyalanır. Sağlık ve ilaç bilgisi kopyalanmaz. Ayrı süreçte (":kilit") çalışır, Repo'ya hiç dokunmaz.
 * Kilit açılınca Scheduler bu alarmları kaldırıp asıllarını kurar.
 */
object LockedAlarm {
    private const val PLAN = "kilit_plan.txt"
    private const val RUNG = "kilit_calan.txt"
    private const val ARMED = "kilit_kurulu"
    private const val MAX = 16
    const val CH = "prayer_locked"

    data class Item(val at: Long, val key: String, val title: String, val text: String)
    data class Plan(val minutes: Int, val force: Boolean, val stop: String, val channel: String, val items: List<Item>)

    private fun file(ctx: Context, name: String) = File(ctx.createDeviceProtectedStorageContext().filesDir, name)
    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')

    fun encode(p: Plan) = (listOf("${p.minutes}\t${p.force}\t${clean(p.stop)}\t${clean(p.channel)}") + p.items.take(MAX).map { "${it.at}\t${it.key}\t${clean(it.title)}\t${clean(it.text)}" }).joinToString("\n")

    fun decode(s: String): Plan? = runCatching {
        val l = s.lines().filter { it.isNotBlank() }
        val h = l[0].split('\t')
        Plan(h[0].toInt(), h[1].toBoolean(), h[2], h[3], l.drop(1).map { it.split('\t').let { f -> Item(f[0].toLong(), f[1], f[2], f[3]) } })
    }.getOrNull()

    fun save(ctx: Context, p: Plan) { runCatching { file(ctx, PLAN).writeText(encode(p)) } }
    fun load(ctx: Context): Plan? = runCatching { decode(file(ctx, PLAN).readText()) }.getOrNull()
    fun clear(ctx: Context) { cancel(ctx); listOf(PLAN, RUNG).forEach { runCatching { file(ctx, it).delete() } } }

    fun rung(ctx: Context): Set<String> = runCatching { file(ctx, RUNG).readLines().toSet() }.getOrDefault(emptySet())
    fun markRung(ctx: Context, key: String) { runCatching { file(ctx, RUNG).writeText((rung(ctx).toList().takeLast(20) + key).joinToString("\n")) } }

    private fun intent(ctx: Context, i: Int) = Intent(ctx, LockedAlarmReceiver::class.java).setAction("com.virtus.remens.KILIT.$i")

    /** Kilitli açılışta çağrılır; son 30 dakikada kaçan alarm hemen çalar. */
    fun arm(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val done = rung(ctx)
        val items = load(ctx)?.items.orEmpty().filter { it.at > now - DueList.GRACE_MS && it.key !in done }
        if (items.isEmpty()) return
        runCatching { file(ctx, ARMED).writeText("1") }
        items.take(MAX).forEachIndexed { i, it ->
            val p = PendingIntent.getBroadcast(ctx, i, intent(ctx, i).putExtra("key", it.key), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val at = maxOf(it.at, now + 2000)
            runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, p), p) }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
        }
    }

    fun cancel(ctx: Context) {
        val f = file(ctx, ARMED)
        if (!f.exists()) return
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        for (i in 0 until MAX) PendingIntent.getBroadcast(ctx, i, intent(ctx, i), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it) }
        f.delete()
    }
}

class LockedBootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) LockedAlarm.arm(ctx)
    }
}

class LockedAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        if (key in LockedAlarm.rung(ctx)) return
        ctx.startForegroundService(Intent(ctx, LockedAlarmService::class.java).putExtra("key", key))
        LockedAlarm.markRung(ctx, key)
    }
}

class LockedAlarmService : Service() {
    private val ringer by lazy { Ringer(this) }
    private val h = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { end(); return START_NOT_STICKY }
        val plan = LockedAlarm.load(this)
        val item = plan?.items?.firstOrNull { it.key == intent?.getStringExtra("key") }
        val n = notification(plan, item)
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, 7701, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(7701, n)
        val min = (plan?.minutes ?: 3).coerceIn(1, 10)
        ringer.stop()
        // Kendi seçtiği ses dosyası kilit açılmadan okunamaz: telefonun alarm sesi çalar
        ringer.start("", plan?.force ?: true, min)
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ end() }, min * 60_000L)
        return START_NOT_STICKY
    }

    private fun notification(p: LockedAlarm.Plan?, item: LockedAlarm.Item?): Notification {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(LockedAlarm.CH, p?.channel ?: "AKLIMDA", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setBypassDnd(true)
            })
        val stop = PendingIntent.getService(this, 7702, Intent(this, LockedAlarmService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, LockedAlarm.CH).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(item?.title ?: "AKLIMDA").setContentText(item?.text ?: "")
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "🔕 " + (p?.stop ?: "Sustur"), stop).setDeleteIntent(stop).build()
    }

    private fun end() {
        h.removeCallbacksAndMessages(null); ringer.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); ringer.stop(); super.onDestroy() }
}
