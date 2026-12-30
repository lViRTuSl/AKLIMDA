package com.virtus.remens.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.virtus.remens.data.Goal
import com.virtus.remens.data.Module
import com.virtus.remens.data.RType
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/** Tüm hatırlatmaları veriden yeniden hesaplar ve AlarmManager'a kurar. */
object Scheduler {
    const val K_DAILY_CHECK = "DAILY_CHECK"
    const val K_DAILY_LOG = "DAILY_LOG"
    const val K_TAMPON = "TAMPON"
    const val K_WATER = "WATER"
    const val K_MOVE = "MOVE"
    const val K_BBT = "BBT"
    const val K_SLEEP = "SLEEP"
    const val K_SUMMARY = "SUMMARY"
    const val K_MED = "MED"
    const val K_MED_SNOOZE = "MED_SNOOZE"
    /** Doza 1 saat kala: bildirim alanı kartını tazeler, ayar "1 saat önce" ise sesli bildirir. */
    const val K_MED_PRE = "MED_PRE"
    const val K_APPT = "APPT"
    const val K_PRAYER = "PRAYER"
    const val K_PRAYER_LOC = "PRAYER_LOC"

    private const val PREFS = "scheduler"
    private const val KEY_CODES = "codes"

    fun medCode(id: String) = 10_000 + abs(id.hashCode() % 40_000)
    fun snoozeCode(id: String) = 60_000 + abs(id.hashCode() % 40_000)
    private fun preCode(id: String) = 400_000 + abs(id.hashCode() % 40_000)
    private fun apptCode(id: String, k: Int) = 100_000 + abs(id.hashCode() % 40_000) * 2 + k
    /** Her profilin alarm/bildirim kimlikleri ayrı aralıkta. */
    fun offset(pid: String): Int = Repo.profiles.value.list.indexOfFirst { it.id == pid }.coerceAtLeast(0) * 1_000_000

    private fun intent(ctx: Context, code: Int, kind: String, extras: Map<String, String> = emptyMap()): Intent =
        Intent(ctx, AlarmReceiver::class.java).apply {
            action = "com.virtus.remens.ALARM.$code"
            putExtra("kind", kind)
            putExtra("code", code)
            extras.forEach { (k, v) -> putExtra(k, v) }
        }

    private fun pi(ctx: Context, code: Int, i: Intent) =
        PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun nextAt(now: LocalDateTime, time: LocalTime): LocalDateTime {
        val today = LocalDateTime.of(now.toLocalDate(), time)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** [from, to] penceresinde her N saatte bir. */
    private fun nextInWindow(now: LocalDateTime, from: LocalTime, to: LocalTime, everyH: Int): LocalDateTime {
        val step = everyH.coerceIn(1, 12).toLong()
        var x = LocalDateTime.of(now.toLocalDate(), from)
        while (true) {
            if (x.toLocalTime().isAfter(to) || x.toLocalDate() != now.toLocalDate()) {
                return LocalDateTime.of(now.toLocalDate().plusDays(1), from)
            }
            if (x.isAfter(now)) return x
            x = x.plusHours(step)
        }
    }

    fun setAlarm(ctx: Context, code: Int, at: LocalDateTime, i: Intent) {
        val am = ctx.getSystemService(AlarmManager::class.java)!!
        val p = pi(ctx, code, i)
        val t = millis(at)
        try {
            // Namaz alarmı: "alarm saati" olarak kurulur (Doze/pil tasarrufundan etkilenmez, durum çubuğunda alarm simgesi)
            if (i.getStringExtra("kind") == K_PRAYER && (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())) {
                val show = PendingIntent.getActivity(ctx, 8801, Intent(ctx, com.virtus.remens.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                am.setAlarmClock(AlarmManager.AlarmClockInfo(t, show), p)
                return
            }
            // Yalnız kart tazeleme: telefonu uyandırmaz; Doze'daki "boşta alarm" hakkını ilaç alarmından çalmaz
            if (i.getStringExtra("soft") == "1") {
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.set(AlarmManager.RTC, t, p) else am.setExact(AlarmManager.RTC, t, p)
                return
            }
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
        }
    }

    /** Namaz alarmı testi: 10 sn sonra gerçek alarm yolunu çalıştırır. */
    fun testPrayer(ctx: Context) {
        val now = LocalDateTime.now()
        setAlarm(ctx, 299_998, now.plusSeconds(10), intent(ctx, 299_998, K_PRAYER, mapOf("pid" to Repo.activeId, "pkey" to "ogle", "ptype" to "test",
            "ptime" to now.plusSeconds(10).toLocalTime().withNano(0).toString().take(5), "pat" to now.plusSeconds(10).toString())))
    }

    fun snoozeMed(ctx: Context, pid: String, medId: String, slot: String, minutes: Int, followUp: Boolean = false) {
        val code = offset(pid) + snoozeCode(medId)
        setAlarm(ctx, code, LocalDateTime.now().plusMinutes(minutes.toLong()),
            intent(ctx, code, K_MED_SNOOZE, mapOf("medId" to medId, "slot" to slot, "pid" to pid, "followUp" to followUp.toString())))
    }

    /** 1 saat önce sesi çalan doz; yalnız o doz saatinde sessiz geçer (ön uyarı kaçtıysa doz saatinde ses çıkar). */
    private fun rangKey(pid: String, medId: String) = "pre_${pid}_$medId"
    fun markRang(ctx: Context, pid: String, medId: String, date: String, slot: String) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(rangKey(pid, medId), "$date $slot").apply()
    fun rang(ctx: Context, pid: String, medId: String, date: String, slot: String): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(rangKey(pid, medId), "") == "$date $slot"

    @Synchronized
    fun rescheduleAll(ctx: Context) {
        val want = LinkedHashMap<Int, Pair<LocalDateTime, Intent>>()
        Repo.profiles.value.list.forEach { p -> collect(ctx, p.id, want) }
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val prev = prefs.getStringSet(KEY_CODES, emptySet())!!.mapNotNull { it.toIntOrNull() }
        val am = ctx.getSystemService(AlarmManager::class.java)!!
        prev.filter { it !in want.keys }.forEach { code ->
            am.cancel(pi(ctx, code, Intent(ctx, AlarmReceiver::class.java).apply { action = "com.virtus.remens.ALARM.$code" }))
        }
        want.forEach { (code, v) -> setAlarm(ctx, code, v.first, v.second) }
        prefs.edit().putStringSet(KEY_CODES, want.keys.map { it.toString() }.toSet()).apply()
    }

    private fun collect(ctx: Context, pid: String, want: LinkedHashMap<Int, Pair<LocalDateTime, Intent>>) {
        val d = Repo.dataOf(pid)
        val s = d.settings
        if (!s.onboarded) return
        val off = offset(pid)
        val now = LocalDateTime.now().plusSeconds(30)
        val wake = MedEngine.t(s.wake)
        val sleep = MedEngine.t(s.sleep)
        val info = CycleEngine.analyze(d)
        fun add(code: Int, at: LocalDateTime, kind: String, extras: Map<String, String> = emptyMap()) {
            want[off + code] = at to intent(ctx, off + code, kind, extras + ("pid" to pid))
        }
        add(1, nextAt(now, wake.plusHours(1)), K_DAILY_CHECK)
        if (s.on(RType.DAILY_LOG)) add(2, nextAt(now, MedEngine.t(s.dailyLogTime)), K_DAILY_LOG)
        val tampon = d.logs[LocalDate.now().toString()]?.tamponAt ?: 0L
        if (s.cycleOn && s.on(RType.TAMPON) && tampon > 0) {
            val at = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(tampon), ZoneId.systemDefault()).plusHours(s.tamponHours.toLong())
            if (at.isAfter(now)) add(3, at, K_TAMPON)
        }
        if (s.has(Module.WATER) && s.on(RType.WATER)) add(4, nextInWindow(now, wake.plusHours(1), sleep.minusHours(1), s.waterEveryH), K_WATER)
        if (s.has(Module.EXERCISE) && s.on(RType.MOVE)) add(5, nextInWindow(now, LocalTime.of(10, 0), LocalTime.of(19, 0), s.moveEveryH), K_MOVE)
        if (s.cycleOn && (s.on(RType.BBT) || (s.goal == Goal.TTC && s.reminders[RType.BBT] == null))) add(6, nextAt(now, wake), K_BBT)
        if (s.has(Module.SLEEP) && s.on(RType.SLEEP)) add(7, nextAt(now, sleep.minusMinutes(30)), K_SLEEP)
        if (s.on(RType.SUMMARY)) {
            var sun = LocalDateTime.of(now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)), LocalTime.of(19, 0))
            if (!sun.isAfter(now)) sun = sun.plusWeeks(1)
            add(8, sun, K_SUMMARY)
        }
        if (s.on(RType.MEDS)) d.meds.forEach { m ->
            MedEngine.next(m, now, info, d)?.let { (at, slot) -> add(medCode(m.id), at, K_MED, mapOf("medId" to m.id, "slot" to slot)) }
        }
        val ringBefore = s.doseBefore && s.on(RType.MEDS)
        if (s.doseCard || ringBefore) d.meds.forEach { m ->
            MedEngine.next(m, now.plusHours(1), info, d)?.let { (at, slot) ->
                add(preCode(m.id), at.minusHours(1), K_MED_PRE, mapOf("medId" to m.id, "slot" to slot, "date" to at.toLocalDate().toString(), "soft" to if (ringBefore) "0" else "1"))
            }
        }
        if (s.prayerOn) {
            val days = (0..1L).mapNotNull { com.virtus.remens.prayer.PrayerRepo.day(ctx, LocalDate.now().plusDays(it), s.hijriAdj) }
            com.virtus.remens.prayer.PrayerPlan.events(s, days, now).forEach { e ->
                add(e.code, e.at, K_PRAYER, mapOf("pkey" to e.key, "ptype" to e.type, "ptime" to e.time, "pat" to e.at.toString()))
            }
            // Konum ve Diyanet tablosu 6 saatte bir yenilenir
            val last = com.virtus.remens.prayer.PrayerRepo.loc(ctx)?.at ?: 0L
            val at = java.time.Instant.ofEpochMilli(maxOf(last + com.virtus.remens.prayer.PrayerRepo.REFRESH_MS, System.currentTimeMillis() + 60_000))
            add(299_999, LocalDateTime.ofInstant(at, ZoneId.systemDefault()), K_PRAYER_LOC)
        }
        if (s.on(RType.APPOINTMENT)) d.appointments.forEach { a ->
            val t = try { LocalDateTime.parse(a.time) } catch (e: Exception) { return@forEach }
            val dayBefore = LocalDateTime.of(t.toLocalDate().minusDays(1), LocalTime.of(20, 0))
            val twoH = t.minusHours(2)
            if (dayBefore.isAfter(now)) add(apptCode(a.id, 0), dayBefore, K_APPT, mapOf("apptId" to a.id, "when" to "Yarın"))
            if (twoH.isAfter(now)) add(apptCode(a.id, 1), twoH, K_APPT, mapOf("apptId" to a.id, "when" to "2 saat sonra"))
        }
    }

    fun cancelAll(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val am = ctx.getSystemService(AlarmManager::class.java)!!
        prefs.getStringSet(KEY_CODES, emptySet())!!.mapNotNull { it.toIntOrNull() }.forEach { code ->
            am.cancel(pi(ctx, code, Intent(ctx, AlarmReceiver::class.java).apply { action = "com.virtus.remens.ALARM.$code" }))
        }
        prefs.edit().clear().apply()
    }
}
