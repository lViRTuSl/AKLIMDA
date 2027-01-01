package com.virtus.remens.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.virtus.remens.data.DoseStatus
import com.virtus.remens.data.FoodRule
import com.virtus.remens.data.Goal
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.RType
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.Actions
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.widget.RemensWidget
import java.time.LocalDate

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val code = intent.getIntExtra("code", 0)
        val pid = intent.getStringExtra("pid") ?: Repo.activeId
        // Aynı alarm (telafisi dahil) yalnız bir kez çalar
        intent.getStringExtra("due")?.let { if (!Scheduler.claim(ctx, it)) return }
        val d = Repo.dataOf(pid)
        val s = d.settings
        val today = LocalDate.now()
        val log = d.logs[today.toString()]
        fun n(ch: String, title: String, text: String, actions: List<NotificationCompat.Action> = emptyList(), tab: Int = 0) =
            Notifier.show(ctx, code, ch, title, text, actions, tab, pid)
        when (intent.getStringExtra("kind")) {
            Scheduler.K_MED, Scheduler.K_MED_SNOOZE -> {
                val medId = intent.getStringExtra("medId") ?: return
                val slot = intent.getStringExtra("slot") ?: return
                val m = d.meds.firstOrNull { it.id == medId } ?: return
                if (s.on(RType.MEDS) && MedEngine.event(d, medId, today, slot) == null) {
                    val nid = Scheduler.offset(pid) + Scheduler.medCode(medId)
                    val followUp = intent.getStringExtra("followUp") == "true"
                    // Sesli bildirim 1 saat önce çaldıysa doz saatinde sessiz: aynı doz için çift ses olmasın
                    val quiet = s.doseBefore && intent.getStringExtra("kind") == Scheduler.K_MED && Scheduler.rang(ctx, pid, medId, today.toString(), slot)
                    if (quiet) Notifier.cancel(ctx, Scheduler.offset(pid) + Scheduler.preCode(medId))
                    // İlk hatırlatmadan 30 dk sonra alınmadıysa otomatik bir kez daha hatırlat
                    if (intent.getStringExtra("kind") == Scheduler.K_MED) Scheduler.snoozeMed(ctx, pid, medId, slot, 30, followUp = true)
                    val food = if (m.food != FoodRule.ANY) " · ${m.food.label}" else ""
                    val stock = if (m.stock in 0..5) " · " + tf("Stok: {0}", m.stock) else ""
                    Notifier.show(
                        ctx, nid, Notifier.CH_MEDS,
                        if (followUp) "⏰ " + tf("Hâlâ işaretlenmedi: {0} ({1})", m.name, slot) else "💊 " + tf("{0} zamanı ({1})", m.name, slot),
                        "${m.doseText}$food$stock",
                        listOf(
                            action(ctx, t("Aldım"), ActionReceiver.TAKE, pid, medId, slot, nid, 1),
                            action(ctx, tf("{0} dk ertele", s.snoozeMin), ActionReceiver.SNOOZE, pid, medId, slot, nid, 2),
                            action(ctx, t("Atla"), ActionReceiver.SKIP, pid, medId, slot, nid, 3)
                        ), tab = 2, pid = pid,
                        picture = com.virtus.remens.data.MedPhoto.load(ctx, medId),
                        extras = mapOf("dose_pid" to pid, "dose_med" to medId, "dose_slot" to slot),
                        fullScreen = s.medAlarm && !followUp && !quiet, silent = quiet
                    )
                }
            }
            Scheduler.K_MED_PRE -> {
                val medId = intent.getStringExtra("medId") ?: return
                val slot = intent.getStringExtra("slot") ?: return
                val date = intent.getStringExtra("date") ?: return
                val m = d.meds.firstOrNull { it.id == medId }
                val day = LocalDate.parse(date)
                // Geç kalan ön uyarı çalmaz; doz saatindeki sesli bildirim devreye girer
                if (m != null && s.doseBefore && s.on(RType.MEDS) && MedEngine.event(d, medId, day, slot) == null &&
                    java.time.LocalDateTime.now().isBefore(java.time.LocalDateTime.of(day, MedEngine.t(slot)))) {
                    // Ayrı kimlik: aynı ilacın henüz işaretlenmemiş önceki dozunun bildirimini silmesin
                    val nid = Scheduler.offset(pid) + Scheduler.preCode(medId)
                    if (Notifier.show(ctx, nid, Notifier.CH_MEDS, "💊 " + tf("1 saat sonra: {0} ({1})", m.name, slot), m.doseText,
                            listOf(action(ctx, t("Aldım"), ActionReceiver.TAKE, pid, medId, slot, nid, 1, date), action(ctx, t("Atla"), ActionReceiver.SKIP, pid, medId, slot, nid, 3, date)),
                            tab = 2, pid = pid)) Scheduler.markRang(ctx, pid, medId, date, slot)
                }
            }
            Scheduler.K_DAILY_CHECK -> Checks.daily(ctx, pid)
            Scheduler.K_DAILY_LOG -> if (log == null) n(Notifier.CH_CYCLE, t("Bugün nasılsın?"), t("10 saniyelik kayıt tahminlerini daha doğru yapar."))
            Scheduler.K_TAMPON -> n(Notifier.CH_CYCLE, t("Ped / tampon değişimi"), tf("{0} saat oldu. Tamponu 8 saatten uzun tutmamaya dikkat et.", s.tamponHours))
            Scheduler.K_WATER -> {
                val w = log?.waterMl ?: 0
                if (w < s.waterGoal) n(Notifier.CH_HEALTH, "💧 " + t("Su zamanı"), tf("Bugün {0} / {1} ml içtin.", w, s.waterGoal),
                    listOf(action(ctx, "+${s.waterStep} ml", ActionReceiver.WATER, pid, "", "", code, 4)))
            }
            Scheduler.K_MOVE -> if ((log?.exerciseMin ?: 0) < 30) n(Notifier.CH_HEALTH, t("Biraz hareket"), t("Kalk, birkaç dakika yürü ve esne."))
            Scheduler.K_BBT -> n(Notifier.CH_CYCLE, "🌡️ " + t("Bazal ateş"), t("Yataktan kalkmadan ateşini ölç ve kaydet."))
            Scheduler.K_SLEEP -> n(Notifier.CH_HEALTH, t("Yatış saati yaklaşıyor"), t("30 dakika içinde ekranları bırakmaya ne dersin?"))
            Scheduler.K_SUMMARY -> Checks.weekly(ctx, pid)
            Scheduler.K_PRAYER -> {
                if (!s.prayerOn) return
                val ptype = intent.getStringExtra("ptype") ?: "on"
                if (ptype != "test" && s.gender != "male" && s.prayerSkipPeriod && s.cycleOn && com.virtus.remens.domain.CycleEngine.analyze(d).inPeriod) return
                // Telefon kapalıyken kaçan vakit: 30 dk'dan geç ise sessiz bildirim
                val late = intent.getStringExtra("pat")?.let { runCatching { java.time.Duration.between(java.time.LocalDateTime.parse(it), java.time.LocalDateTime.now()).toMinutes() }.getOrNull() } ?: 0
                com.virtus.remens.prayer.PrayerNotify.show(ctx, code, s, intent.getStringExtra("pkey") ?: "", ptype, intent.getStringExtra("ptime") ?: "", late > 30)
            }
            Scheduler.K_PRAYER_LOC -> {
                val pr = goAsync()
                Thread {
                    runCatching { com.virtus.remens.prayer.PrayerRepo.refresh(ctx) }
                    Scheduler.rescheduleAll(ctx)
                    pr.finish()
                }.start()
                return
            }
            Scheduler.K_APPT -> {
                val a = d.appointments.firstOrNull { it.id == intent.getStringExtra("apptId") } ?: return
                n(Notifier.CH_CYCLE, "📅 " + tf("Randevu: {0}", a.title), "${t(intent.getStringExtra("when") ?: "")} · ${a.time.replace('T', ' ')} ${a.doctor}".trim(), tab = 4)
            }
        }
        Scheduler.rescheduleAll(ctx)
        RemensWidget.updateAll(ctx)
        StatusService.ensure(ctx)
    }

    private fun action(ctx: Context, title: String, act: String, pid: String, medId: String, slot: String, nid: Int, k: Int, date: String = ""): NotificationCompat.Action {
        val i = Intent(ctx, ActionReceiver::class.java).apply {
            action = "$act.$pid.$medId.$slot"
            putExtra("act", act); putExtra("pid", pid); putExtra("medId", medId); putExtra("slot", slot); putExtra("nid", nid); putExtra("date", date)
        }
        val p = PendingIntent.getBroadcast(ctx, (pid + medId + slot + k).hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Action(0, title, p)
    }
}

class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val TAKE = "TAKE"; const val SNOOZE = "SNOOZE"; const val SKIP = "SKIP"; const val WATER = "WATER"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val pid = intent.getStringExtra("pid") ?: Repo.activeId
        val medId = intent.getStringExtra("medId") ?: ""
        val slot = intent.getStringExtra("slot") ?: ""
        val nid = intent.getIntExtra("nid", 0)
        val today = intent.getStringExtra("date")?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: LocalDate.now()
        when (intent.getStringExtra("act")) {
            TAKE -> Actions.setDose(medId, today, slot, DoseStatus.TAKEN, pid)
            SKIP -> Actions.setDose(medId, today, slot, DoseStatus.SKIPPED, pid)
            SNOOZE -> Scheduler.snoozeMed(ctx, pid, medId, slot, Repo.dataOf(pid).settings.snoozeMin)
            WATER -> Actions.addWater(Repo.dataOf(pid).settings.waterStep, pid)
        }
        Notifier.cancel(ctx, nid)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Scheduler.rescheduleAll(ctx)
        RemensWidget.updateAll(ctx)
        StatusService.ensure(ctx)
    }
}

/** Günlük ve haftalık akıllı kontroller (profil bazında). */
object Checks {
    fun daily(ctx: Context, pid: String) {
        val d = Repo.dataOf(pid)
        val s = d.settings
        val info = CycleEngine.analyze(d)
        val today = info.today
        var id = Scheduler.offset(pid) + 200
        fun n(ch: String, title: String, text: String, tab: Int = 0) = Notifier.show(ctx, id++, ch, title, text, tab = tab, pid = pid)
        val pharmacy = NotificationCompat.Action(0, "🗺️ " + t("Yakın eczane"), android.app.PendingIntent.getActivity(ctx, 9100,
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(t("nöbetçi eczane")))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE))
        fun np(title: String, text: String) = Notifier.show(ctx, id++, Notifier.CH_MEDS, title, text, listOf(pharmacy), tab = 2, pid = pid)

        if (s.cycleOn && info.hasData && s.goal != Goal.PREGNANT) {
            if (s.on(RType.PERIOD_SOON) && info.daysUntil == s.periodSoonDays && !info.inPeriod)
                n(Notifier.CH_CYCLE, tf("Reglin {0} gün sonra bekleniyor", s.periodSoonDays), t("Çantana ped/tampon ve ağrı kesicini koymayı unutma."))
            if (s.on(RType.PERIOD_START_ASK) && info.daysUntil == 0 && !info.inPeriod)
                n(Notifier.CH_CYCLE, t("Bugün başladı mı?"), t("Tahmini regl günün bugün. Başladıysa tek dokunuşla kaydet."), 1)
            if (s.on(RType.PERIOD_LATE) && info.lateDays in setOf(3, 7, 14)) {
                val unprotected = d.logs.values.any { it.sex == 2 && info.lastStart != null && !LocalDate.parse(it.date).isBefore(info.lastStart) }
                val extra = if (unprotected && s.on(RType.PREG_TEST)) " " + t("Korunmasız ilişki kaydın olduğu için gebelik testi önerilir.") else ""
                n(Notifier.CH_CYCLE, tf("Regl {0} gün gecikti", info.lateDays), t("Stres, seyahat ve hastalık gecikmeye yol açabilir.") + extra)
            }
            if (s.on(RType.PERIOD_END_ASK) && info.cycleDay == info.avgPeriod + 1 && d.periods.maxByOrNull { it.start }?.end == null)
                n(Notifier.CH_CYCLE, t("Reglin bitti mi?"), t("Bittiyse bitiş gününü kaydet; regl süre tahminin iyileşir."), 1)
            if (s.on(RType.PMS) && info.daysUntil == 5)
                n(Notifier.CH_CYCLE, t("PMS dönemine giriyorsun"), t("Tuz, şeker ve kafeini azalt; uykuna ve su tüketimine dikkat et."))
            if (s.on(RType.FERTILE) && today == info.fertileStart)
                n(Notifier.CH_CYCLE, t("Verimli pencere başladı"),
                    if (s.goal == Goal.TTC) tf("Önümüzdeki 6 gün gebelik şansının en yüksek olduğu dönem. Ovulasyon tahmini: {0}", info.ovulation)
                    else t("Bu takvim tahminidir, doğum kontrol yöntemi yerine geçmez."))
            if (s.on(RType.SYMPTOM_FORECAST)) {
                val f = CycleEngine.forecast(d, info, today.plusDays(1))
                if (f.isNotEmpty()) n(Notifier.CH_CYCLE, t("Yarın için tahmin"),
                    f.joinToString { "${t(it.first)} %${it.second}" } + (if (f.any { it.first == "Kramp" || it.first == "Ağrı" }) ". " + t("Ağrı kesicin yanında mı?") else ""))
            }
            if (s.on(RType.SCREENING) && info.cycleDay == 5)
                n(Notifier.CH_CYCLE, t("Aylık meme kendi muayenesi"), t("Regl başlangıcından sonraki bu günler muayene için uygundur. Değişiklik fark edersen hekime başvur."))
        }
        if (s.on(RType.SCREENING) && s.gender != "male" && today.dayOfMonth == 1) {
            val last = s.lastGyneco.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
            if (last == null || last.plusYears(1).isBefore(today))
                n(Notifier.CH_CYCLE, if (s.gender == "male") t("Yıllık sağlık kontrolü") else t("Yıllık jinekolog kontrolü"),
                    t("Son kontrolünün üzerinden 1 yıl geçti ya da tarih girilmedi. Randevu almayı düşün."), 4)
        }
        if (s.on(RType.SCREENING) && s.gender == "male" && today.dayOfMonth == 1) {
            val due = com.virtus.remens.domain.Screenings.status(s, today).filter { it.due }
            if (due.isNotEmpty()) n(Notifier.CH_CYCLE, t("Sağlık taraması zamanı"), due.joinToString { it.s.title } + ". " + t("Ayarlar > Sağlık > Sağlık taramaları bölümünden işaretleyebilirsin."), 4)
        }
        if (s.on(RType.STOCK)) d.meds.filter { it.active }.forEach { m ->
            val left = MedEngine.stockDaysLeft(m, info)
            if (left != null && left in setOf(7, 3, 1, 0)) np("🛒 " + tf("{0} stoğu azalıyor", m.name), tf("Yaklaşık {0} günlük kaldı ({1} adet). Eczaneye uğramayı unutma.", left, m.stock))
            if (m.rxUntil.isNotBlank()) {
                val rd = CycleEngine.between(today, LocalDate.parse(m.rxUntil))
                if (rd in setOf(14, 7, 3, 0)) np("📄 " + tf("{0} reçetesi bitiyor", m.name),
                    if (rd == 0) t("Reçetenin son günü. Yenilemek için hekimine başvur.") else tf("Reçetenin bitmesine {0} gün kaldı. Yenileme randevusunu planla.", rd))
            }
            if (m.expiry.isNotBlank()) {
                val days = CycleEngine.between(today, LocalDate.parse(m.expiry))
                if (days in setOf(30, 7, 1, 0)) n(Notifier.CH_MEDS, tf("{0} son kullanma tarihi", m.name),
                    if (days == 0) t("Bugün son kullanma günü.") else tf("{0} gün sonra son kullanma tarihi doluyor.", days), 2)
            }
            MedEngine.courseEnd(m)?.let { e ->
                if (e == today) n(Notifier.CH_MEDS, tf("{0} kurunun son günü", m.name), t("Bugünkü dozları tamamla. Doktorun aksini söylemedikçe kuru yarıda bırakma."), 2)
            }
        }
        if (s.gender != "male" && s.goal == Goal.PREGNANT && s.on(RType.APPOINTMENT))
            com.virtus.remens.domain.Pregnancy.startingThisWeek(d).forEach { v ->
                n(Notifier.CH_CYCLE, "🤰 " + t("Gebelik kontrolü zamanı"), tf("{0} ({1}–{2}. haftalar). Randevunu planla.", v.title, v.from, v.to), 0)
            }
        if (s.on(RType.RED_FLAG)) {
            val fresh = CycleEngine.alerts(d, info).filter { it.level >= 2 && it.key !in s.alertedKeys }
            fresh.forEach { n(Notifier.CH_ALERT, it.title, it.text) }
            if (fresh.isNotEmpty()) Actions.settings(pid) { it.copy(alertedKeys = (it.alertedKeys + fresh.map { a -> a.key }).toList().takeLast(300).toSet()) }
        }
        val missed = MedEngine.plan(d, info, today.minusDays(1)).filter { it.event == null }
        if (missed.isNotEmpty() && s.on(RType.MEDS))
            n(Notifier.CH_MEDS, tf("Dün {0} doz işaretlenmedi", missed.size), missed.joinToString { "${it.med.name} ${it.slot}" }.take(200), 2)
        // Haftalık otomatik yedek
        if (s.on(RType.AUTO_BACKUP) && s.autoBackupUri.isNotBlank() && System.currentTimeMillis() - s.lastAutoBackup > 7L * 86_400_000) {
            if (!Repo.autoBackup(ctx, pid)) n(Notifier.CH_HEALTH, t("Otomatik yedek alınamadı"), t("Yedek dosyasına erişilemedi. Ayarlar > Güvenlik bölümünden dosyayı yeniden seç."), 4)
        }
    }

    fun weekly(ctx: Context, pid: String) {
        val d = Repo.dataOf(pid)
        val info = CycleEngine.analyze(d)
        val today = info.today
        val week = (0..6).mapNotNull { d.logs[today.minusDays(it.toLong()).toString()] }
        val parts = mutableListOf<String>()
        if (week.isNotEmpty()) parts += tf("{0}/7 gün kayıt", week.size)
        val pains = week.filter { it.pain > 0 }.map { it.pain }
        if (pains.isNotEmpty()) parts += tf("ort. ağrı {0}/10", "%.1f".format(pains.average()))
        MedEngine.adherence(d, info, 7)?.let { parts += tf("ilaç uyumu %{0}", it) }
        val water = week.filter { it.waterMl > 0 }.map { it.waterMl }
        if (water.isNotEmpty()) parts += tf("ort. su {0} ml", water.average().toInt())
        val ex = week.sumOf { it.exerciseMin }
        if (ex > 0) parts += tf("{0} dk egzersiz", ex)
        val steps = week.sumOf { it.steps }
        if (steps > 0) parts += tf("{0} adım", steps)
        if (info.hasData) parts += if (info.inPeriod) t("reglin sürüyor") else tf("sonraki regl {0}", info.nextStart)
        Notifier.show(ctx, Scheduler.offset(pid) + 8, Notifier.CH_HEALTH, t("Haftalık özetin"),
            parts.joinToString(" · ").ifBlank { t("Bu hafta kayıt yok. Günlük kayıt tahminlerini güçlendirir.") }, tab = 3, pid = pid)
    }
}
