package com.virtus.remens.domain

import com.virtus.remens.data.L.tf
import com.virtus.remens.data.AppData
import com.virtus.remens.data.DoseEvent
import com.virtus.remens.data.DoseStatus
import com.virtus.remens.data.Goal
import com.virtus.remens.data.MedCategory
import com.virtus.remens.data.Medication
import com.virtus.remens.data.ScheduleType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class DoseItem(val med: Medication, val slot: String, val event: DoseEvent?, val time: LocalTime?)
data class MedWarning(val level: Int, val title: String, val text: String)

object MedEngine {

    fun t(s: String): LocalTime = try { LocalTime.parse(s) } catch (e: Exception) { LocalTime.of(9, 0) }

    private fun startOf(m: Medication, fallback: LocalDate): LocalDate =
        if (m.startDate.isBlank()) fallback else LocalDate.parse(m.startDate)

    fun courseEnd(m: Medication): LocalDate? =
        if (m.courseDays > 0 && m.startDate.isNotBlank()) LocalDate.parse(m.startDate).plusDays((m.courseDays - 1).toLong()) else null

    fun isActiveOn(m: Medication, date: LocalDate): Boolean {
        if (!m.active) return false
        if (m.startDate.isNotBlank() && date.isBefore(LocalDate.parse(m.startDate))) return false
        courseEnd(m)?.let { if (date.isAfter(it)) return false }
        return true
    }

    /** Döngü günü (gelecek tarihler için ortalama döngüye göre yaklaşık). */
    fun cycleDayOn(info: CycleInfo, date: LocalDate): Int? {
        val ls = info.lastStart ?: return null
        val raw = ChronoUnit.DAYS.between(ls, date).toInt() + 1
        if (raw < 1) return null
        val c = info.avgCycle.toInt().coerceAtLeast(18)
        return if (raw > c && date.isAfter(info.today)) ((raw - 1) % c) + 1 else raw
    }

    fun slots(m: Medication, date: LocalDate, info: CycleInfo): List<String> {
        if (!isActiveOn(m, date)) return emptyList()
        val start = startOf(m, date)
        val days = ChronoUnit.DAYS.between(start, date).toInt()
        val times = m.times.ifEmpty { listOf("09:00") }.sorted()
        return when (m.type) {
            ScheduleType.DAILY -> times
            ScheduleType.INTERVAL -> {
                val first = t(times.first())
                val step = m.intervalHours.coerceIn(1, 24)
                val out = mutableListOf<String>()
                var h = first.hour
                while (h < 24) { out += "%02d:%02d".format(h, first.minute); h += step }
                out
            }
            ScheduleType.WEEKLY -> if (date.dayOfWeek.value in m.weekdays) times else emptyList()
            ScheduleType.CYCLE_DAYS -> {
                val cd = cycleDayOn(info, date)
                if (cd != null && cd in m.cycleFrom..m.cycleTo) times else emptyList()
            }
            ScheduleType.PACK -> {
                val len = (m.packActive + m.packBreak).coerceAtLeast(1)
                val inPack = days % len
                if (days >= 0 && inPack < m.packActive && inPack % m.packEvery.coerceAtLeast(1) == 0) times else emptyList()
            }
            ScheduleType.EVERY_N_DAYS -> if (days >= 0 && days % m.everyNDays.coerceAtLeast(1) == 0) times.take(1) else emptyList()
            ScheduleType.PRN -> emptyList()
        }
    }

    fun event(d: AppData, medId: String, date: LocalDate, slot: String): DoseEvent? =
        d.doses.lastOrNull { it.medId == medId && it.date == date.toString() && it.slot == slot }

    fun plan(d: AppData, info: CycleInfo, date: LocalDate): List<DoseItem> =
        d.meds.flatMap { m -> slots(m, date, info).map { s -> DoseItem(m, s, event(d, m.id, date, s), t(s)) } }
            .sortedBy { it.slot }

    fun prnToday(d: AppData, date: LocalDate): List<Pair<Medication, Int>> =
        d.meds.filter { it.type == ScheduleType.PRN && isActiveOn(it, date) }.map { m ->
            m to d.doses.count { it.medId == m.id && it.date == date.toString() && it.status == DoseStatus.TAKEN }
        }

    /** Bir sonraki hatırlatma zamanı (en fazla 40 gün ileri bakar). */
    fun next(m: Medication, from: LocalDateTime, info: CycleInfo, d: AppData): Pair<LocalDateTime, String>? {
        // Tüm planlı ilaçlar için hatırlatma otomatik
        if (m.type == ScheduleType.PRN) return null
        for (i in 0..40) {
            val day = from.toLocalDate().plusDays(i.toLong())
            for (s in slots(m, day, info)) {
                val at = LocalDateTime.of(day, t(s))
                if (at.isAfter(from) && event(d, m.id, day, s) == null) return at to s
            }
        }
        return null
    }

    /** Bildirim alanı için: 1 saat içinde alınacak (ya da saati geçeli 1 saat olmamış) en yakın işaretsiz doz; aynı saattekiler birlikte. */
    fun upcoming(d: AppData, info: CycleInfo, now: LocalDateTime): List<DoseItem> {
        for (i in -1L..1L) {
            val day = now.toLocalDate().plusDays(i)
            val due = plan(d, info, day).filter { x ->
                x.event == null && x.time != null && LocalDateTime.of(day, x.time).let { !it.isAfter(now.plusMinutes(60)) && it.isAfter(now.minusMinutes(60)) }
            }
            val first = due.minByOrNull { it.time!! } ?: continue
            return due.filter { it.time == first.time }
        }
        return emptyList()
    }

    fun perDayCount(m: Medication, info: CycleInfo): Double {
        val today = info.today
        val n = (0 until 28).sumOf { slots(m, today.plusDays(it.toLong()), info).size }
        return n / 28.0
    }

    fun stockDaysLeft(m: Medication, info: CycleInfo): Int? {
        if (m.stock < 0 || m.type == ScheduleType.PRN) return null
        val perDay = perDayCount(m, info) * m.perDose
        if (perDay <= 0.0) return null
        return (m.stock / perDay).toInt()
    }

    fun adherence(d: AppData, info: CycleInfo, days: Int): Int? {
        var planned = 0; var taken = 0
        val today = info.today
        for (i in 1..days) {
            val day = today.minusDays(i.toLong())
            plan(d, info, day).forEach { p -> planned++; if (p.event?.status == DoseStatus.TAKEN) taken++ }
        }
        return if (planned == 0) null else taken * 100 / planned
    }

    /** Geçmiş saatte alınmamış dozlar (2 saatten fazla gecikmiş). */
    fun missed(d: AppData, info: CycleInfo, now: LocalDateTime): List<DoseItem> =
        plan(d, info, now.toLocalDate()).filter { it.event == null && it.time != null && LocalDateTime.of(now.toLocalDate(), it.time).plusHours(2).isBefore(now) }

    // ---- Güvenlik / etkileşim kuralları ----
    private val NSAID = listOf("ibuprofen", "naproksen", "deksketoprofen", "diklofenak", "flurbiprofen", "mefenamik", "asetilsalisilik", "etodolak", "meloksikam", "ketoprofen")
    private val CHELATE_DRUG = listOf("doksisiklin", "tetrasiklin", "siprofloksasin", "levofloksasin", "moksifloksasin", "levotiroksin")
    private val POLYVALENT = listOf("demir", "kalsiyum", "magnezyum", "çinko", "antasit")
    private val INDUCERS = listOf("rifampisin", "karbamazepin", "fenitoin", "okskarbazepin", "sarı kantaron")
    private val SSRI = listOf("sertralin", "essitalopram", "sitalopram", "fluoksetin", "paroksetin", "venlafaksin", "duloksetin")
    private val ANTICOAG = listOf("varfarin", "apiksaban", "rivaroksaban")
    private val PREG_AVOID = listOf("doksisiklin", "tetrasiklin", "izotretinoin", "letrozol", "varfarin", "valproik", "metotreksat", "a vitamini")
    private val PENICILLIN = listOf("amoksisilin", "penisilin", "ampisilin")

    private fun Medication.ing(): String = (ingredient.ifBlank { name }).lowercase()
    private fun Medication.isAny(list: List<String>) = list.any { ing().contains(it) || name.lowercase().contains(it) } ||
        (list === NSAID && atc.uppercase().let { a -> a.startsWith("M01A") || a.startsWith("N02BA") })
    private fun Medication.isContraceptive() = category == MedCategory.CONTRACEPTIVE

    private val NOTE: String get() = com.virtus.remens.data.L.t(" Doktoruna veya eczacına danış.")

    fun warnings(d: AppData, candidate: Medication? = null): List<MedWarning> {
        val today = LocalDate.now()
        val meds = (d.meds.filter { it.active && (candidate == null || it.id != candidate.id) } + listOfNotNull(candidate))
            .filter { isActiveOn(it, today) || it == candidate }
        val out = mutableListOf<MedWarning>()
        val s = d.settings

        // Aynı etken madde
        meds.groupBy { it.ing() }.filter { it.value.size > 1 && it.key.isNotBlank() }.forEach { (k, v) ->
            out += MedWarning(2, tf("Aynı etken madde: {0}", k), tf("{0} aynı etken maddeyi içeriyor; çift doz riski.", v.joinToString { it.name }) + NOTE)
        }
        // Birden fazla NSAİİ
        val nsaids = meds.filter { it.isAny(NSAID) }.distinctBy { it.ing() }
        if (nsaids.size > 1) out += MedWarning(2, com.virtus.remens.data.L.t("Birden fazla NSAİİ"), tf("{0} birlikte mide kanaması ve böbrek yan etkisi riskini artırır.", nsaids.joinToString { it.name }) + NOTE)
        // Mineral ile emilim etkileşimi
        val chel = meds.filter { it.isAny(CHELATE_DRUG) }
        val poly = meds.filter { it.isAny(POLYVALENT) }
        chel.forEach { a ->
            poly.filter { it.id != a.id }.forEach { b ->
                val sameTime = a.times.any { it in b.times }
                val gap = if (a.ing().contains("levotiroksin")) com.virtus.remens.data.L.t("en az 4 saat") else com.virtus.remens.data.L.t("en az 2-4 saat")
                out += MedWarning(if (sameTime) 2 else 1, "${a.name} + ${b.name}", tf("{0}, {1} emilimini azaltır. Aralarında {2} bırak.", b.name, a.name, gap) +
                        (if (sameTime) com.virtus.remens.data.L.t(" Şu an aynı saate planlanmışlar.") else "") + NOTE)
            }
        }
        val iron = meds.filter { it.ing().contains("demir") }
        val calcium = meds.filter { it.ing().contains("kalsiyum") }
        if (iron.isNotEmpty() && calcium.isNotEmpty() && iron.any { i -> calcium.any { c -> i.times.any { it in c.times } } })
            out += MedWarning(1, com.virtus.remens.data.L.t("Demir + kalsiyum aynı saatte"), com.virtus.remens.data.L.t("Kalsiyum demir emilimini azaltır; en az 2 saat arayla al."))
        // Doğum kontrol etkileşimleri
        if (meds.any { it.isContraceptive() }) {
            meds.filter { it.isAny(INDUCERS) }.forEach {
                out += MedWarning(3, tf("Doğum kontrolü + {0}", it.name), tf("{0}, hormonal doğum kontrolünün etkinliğini azaltabilir; ek koruma gerekebilir.", it.name) + NOTE)
            }
            meds.filter { it.ing().contains("lamotrijin") }.forEach {
                out += MedWarning(2, com.virtus.remens.data.L.t("Doğum kontrolü + lamotrijin"), com.virtus.remens.data.L.t("Hormonal doğum kontrolü lamotrijin kan düzeyini değiştirebilir.") + NOTE)
            }
        }
        // Kanama riski
        val bleed = meds.filter { it.isAny(ANTICOAG) }
        if (bleed.isNotEmpty() && nsaids.isNotEmpty()) out += MedWarning(3, com.virtus.remens.data.L.t("Kanama riski"), tf("{0} ile NSAİİ birlikte ciddi kanama riski oluşturur.", bleed.first().name) + NOTE)
        val ssri = meds.filter { it.isAny(SSRI) }
        if (ssri.isNotEmpty() && nsaids.isNotEmpty()) out += MedWarning(2, com.virtus.remens.data.L.t("SSRI/SNRI + NSAİİ"), com.virtus.remens.data.L.t("Birlikte kullanım kanama (özellikle mide) riskini artırır.") + NOTE)
        // İzotretinoin
        meds.filter { it.ing().contains("izotretinoin") }.forEach { iso ->
            out += MedWarning(2, com.virtus.remens.data.L.t("İzotretinoin kullanımı"), com.virtus.remens.data.L.t("Tedavi süresince ve sonrasında hekimin belirttiği süre boyunca etkili doğum kontrolü gerekir."))
            if (meds.any { it.ing().contains("doksisiklin") || it.ing().contains("tetrasiklin") })
                out += MedWarning(3, com.virtus.remens.data.L.t("İzotretinoin + tetrasiklin grubu"), com.virtus.remens.data.L.t("Bu iki ilaç birlikte kullanılmamalıdır (kafa içi basınç artışı riski).") + NOTE)
        }
        // Gebelik / emzirme
        if (s.goal == Goal.PREGNANT || s.goal == Goal.TTC) {
            meds.filter { it.isAny(PREG_AVOID) }.forEach {
                out += MedWarning(3, tf("Gebelikte riskli: {0}", it.name), com.virtus.remens.data.L.t("Bu ilaç gebelikte riskli kabul edilir. Gebeysen veya gebelik planlıyorsan hekimine hemen bildir."))
            }
            if (s.goal == Goal.PREGNANT) nsaids.forEach {
                out += MedWarning(2, tf("Gebelikte NSAİİ: {0}", it.name), com.virtus.remens.data.L.t("NSAİİ'ler özellikle 20. haftadan sonra önerilmez.") + NOTE)
            }
            if (s.goal == Goal.TTC && meds.none { it.ing().contains("folik") || it.category == MedCategory.PREGNANCY })
                out += MedWarning(1, com.virtus.remens.data.L.t("Folik asit"), com.virtus.remens.data.L.t("Gebelik planlarken folik asit kullanımı önerilir; hekimine sor."))
        }
        if (s.goal == Goal.POSTPARTUM) meds.filter { it.category in setOf(MedCategory.ANTIBIOTIC, MedCategory.PSYCH, MedCategory.HORMONAL) }.forEach {
            out += MedWarning(1, "Emzirirken: ${it.name}", com.virtus.remens.data.L.t("Emzirme döneminde kullanımı hekiminle teyit et."))
        }
        // Alerji
        s.allergies.map { it.trim().lowercase() }.filter { it.isNotBlank() }.forEach { a ->
            meds.filter { m -> m.ing().contains(a) || m.name.lowercase().contains(a) || (a.contains("penisilin") && m.isAny(PENICILLIN)) ||
                    ((a.contains("nsaii") || a.contains("aspirin")) && m.isAny(NSAID)) }.forEach {
                out += MedWarning(3, tf("Alerji uyarısı: {0}", it.name), tf("Alerji listende \"{0}\" var ve bu ilaç ile eşleşiyor. Kullanmadan önce hekimine danış.", a))
            }
        }
        // Alkol ve metronidazol / parasetamol
        val todayLog = d.logs[today.toString()]
        if (todayLog?.alcohol == true) {
            meds.filter { it.ing().contains("metronidazol") }.forEach { out += MedWarning(3, com.virtus.remens.data.L.t("Metronidazol + alkol"), com.virtus.remens.data.L.t("Metronidazol kullanırken ve bitiminden sonraki birkaç gün alkol alma.")) }
            if (meds.any { it.ing().contains("parasetamol") }) out += MedWarning(1, com.virtus.remens.data.L.t("Parasetamol + alkol"), com.virtus.remens.data.L.t("Alkolle birlikte karaciğer yükü artar."))
        }
        // Hap + kusma/ishal
        val pillTaken = d.doses.any { dz -> dz.date == today.toString() && dz.status == DoseStatus.TAKEN && d.meds.any { it.id == dz.medId && it.isContraceptive() } }
        if (pillTaken && todayLog != null && ("Kusma" in todayLog.symptoms || "İshal" in todayLog.symptoms))
            out += MedWarning(2, com.virtus.remens.data.L.t("Hap ve kusma/ishal"), com.virtus.remens.data.L.t("Hapı aldıktan sonraki 3-4 saat içinde kusma veya şiddetli ishal olduysa hap emilmemiş olabilir. Prospektüsteki \"unutulan hap\" talimatına uy.") + NOTE)
        // Antibiyotik kuru
        meds.filter { it.category == MedCategory.ANTIBIOTIC && it.courseDays == 0 }.forEach {
            out += MedWarning(1, tf("Kur süresi girilmemiş: {0}", it.name), com.virtus.remens.data.L.t("Antibiyotiğin kaç gün kullanılacağını gir; kalan doz takibi ve bitiş hatırlatması yapılır."))
        }
        out += atcWarnings(meds, s.goal)
        return out.distinctBy { it.title }.sortedByDescending { it.level }
    }

    // ---- ATC (Anatomik Terapötik Kimyasal) sınıfına dayalı genişletilmiş kontrol ----
    private fun Medication.atcIs(vararg p: String): Boolean { val a = atc.uppercase(); return a.isNotBlank() && p.any { a.startsWith(it) } }
    private fun List<Medication>.withAtc(vararg p: String) = filter { it.atcIs(*p) }
    private fun names(l: List<Medication>) = l.joinToString { it.name }

    private val ATC_NSAID = arrayOf("M01A", "N02BA")
    private val ATC_ANTICOAG = arrayOf("B01AA", "B01AE", "B01AF")
    private val ATC_ANTIPLATELET = arrayOf("B01AC")
    private val ATC_SEROTONERGIC = arrayOf("N06AB", "N06AX", "N02CC", "N02AX02", "N06AF", "N06AG")
    private val ATC_QT = arrayOf("J01FA", "J01MA", "A04AA01", "N06AB04", "N06AB10", "N05AH04", "N05AX08", "P01BA01")
    private val ATC_CHELATED = arrayOf("J01AA", "J01MA", "H03AA", "M05BA")
    private val ATC_POLYVALENT = arrayOf("A02A", "B03A", "A12AA", "A12CC", "A12CB", "A12AX")
    private val ATC_HC = arrayOf("G03AA", "G03AB", "G03AC")
    private val ATC_INDUCER = arrayOf("J04AB02", "N03AF01", "N03AB02", "N03AF02", "N06AX25")
    private val ATC_BENZO = arrayOf("N05BA", "N05CD", "N05CF")
    private val ATC_OPIOID = arrayOf("N02A")
    private val ATC_RAAS = arrayOf("C09A", "C09B", "C09C", "C09D")
    private val ATC_PREG_X = arrayOf("C09", "C10AA", "D10BA01", "N03AG01", "B01AA", "J01AA", "L01BA01", "L04AX03")

    fun atcWarnings(meds: List<Medication>, goal: Goal): List<MedWarning> {
        val out = mutableListOf<MedWarning>()
        // Aynı terapötik alt grup (ATC 5 hane) iki farklı ilaçta
        meds.filter { it.atc.length >= 5 }.groupBy { it.atc.uppercase().take(5) }.filter { it.value.distinctBy { m -> m.ing() }.size > 1 }.forEach { (k, v) ->
            out += MedWarning(2, com.virtus.remens.data.L.tf("Aynı ilaç sınıfı ({0})", k), com.virtus.remens.data.L.tf("{0} aynı sınıftan; birlikte kullanım çoğu zaman gereksizdir ve yan etki riskini artırır.", names(v)) + NOTE)
        }
        val nsaid = meds.withAtc(*ATC_NSAID)
        val anticoag = meds.withAtc(*ATC_ANTICOAG)
        val antiplatelet = meds.withAtc(*ATC_ANTIPLATELET)
        if (anticoag.isNotEmpty() && (nsaid.isNotEmpty() || antiplatelet.isNotEmpty()))
            out += MedWarning(3, com.virtus.remens.data.L.t("Ciddi kanama riski"), com.virtus.remens.data.L.tf("{0} ile {1} birlikte ciddi kanama riski oluşturur.", names(anticoag), names(nsaid + antiplatelet)) + NOTE)
        if (antiplatelet.isNotEmpty() && nsaid.isNotEmpty())
            out += MedWarning(2, com.virtus.remens.data.L.t("Kanama riski"), com.virtus.remens.data.L.tf("{0} ile {1} birlikte mide kanaması riskini artırır.", names(antiplatelet), names(nsaid)) + NOTE)
        val sero = meds.withAtc(*ATC_SEROTONERGIC)
        if (sero.distinctBy { it.ing() }.size > 1)
            out += MedWarning(2, com.virtus.remens.data.L.t("Serotonin sendromu riski"), com.virtus.remens.data.L.tf("{0} birlikte serotonin düzeyini aşırı artırabilir (titreme, ateş, huzursuzluk).", names(sero)) + NOTE)
        val qt = meds.withAtc(*ATC_QT)
        if (qt.distinctBy { it.ing() }.size > 1)
            out += MedWarning(2, com.virtus.remens.data.L.t("Kalp ritmi (QT) riski"), com.virtus.remens.data.L.tf("{0} birlikte kalp ritmini etkileyebilir.", names(qt)) + NOTE)
        meds.withAtc(*ATC_CHELATED).forEach { a ->
            meds.withAtc(*ATC_POLYVALENT).filter { it.id != a.id }.forEach { b ->
                out += MedWarning(if (a.times.any { it in b.times }) 2 else 1, "${a.name} + ${b.name}",
                    com.virtus.remens.data.L.tf("{0}, {1} emilimini azaltır. Aralarında en az 2-4 saat bırak.", b.name, a.name) + NOTE)
            }
        }
        if (meds.withAtc(*ATC_HC).isNotEmpty()) meds.withAtc(*ATC_INDUCER).forEach {
            out += MedWarning(3, com.virtus.remens.data.L.tf("Doğum kontrolü + {0}", it.name), com.virtus.remens.data.L.tf("{0}, hormonal doğum kontrolünün etkinliğini azaltabilir; ek koruma gerekebilir.", it.name) + NOTE)
        }
        val benzo = meds.withAtc(*ATC_BENZO); val opioid = meds.withAtc(*ATC_OPIOID)
        if (benzo.isNotEmpty() && opioid.isNotEmpty())
            out += MedWarning(3, com.virtus.remens.data.L.t("Solunum baskılanması riski"), com.virtus.remens.data.L.tf("{0} ile {1} birlikte aşırı uyku hali ve solunum baskılanmasına yol açabilir.", names(benzo), names(opioid)) + NOTE)
        val raas = meds.withAtc(*ATC_RAAS)
        if (raas.isNotEmpty() && meds.withAtc("C03DA").isNotEmpty())
            out += MedWarning(2, com.virtus.remens.data.L.t("Potasyum yükselmesi riski"), com.virtus.remens.data.L.tf("{0} ile potasyum tutucu idrar söktürücü birlikte kanda potasyumu yükseltebilir.", names(raas)) + NOTE)
        if (raas.isNotEmpty() && nsaid.isNotEmpty())
            out += MedWarning(2, com.virtus.remens.data.L.t("Böbrek ve tansiyon"), com.virtus.remens.data.L.tf("{0} ile {1} birlikte böbrek fonksiyonunu bozabilir ve tansiyon ilacının etkisini azaltabilir.", names(raas), names(nsaid)) + NOTE)
        if (meds.withAtc("N05AN").isNotEmpty() && (nsaid.isNotEmpty() || raas.isNotEmpty() || meds.withAtc("C03").isNotEmpty()))
            out += MedWarning(3, com.virtus.remens.data.L.t("Lityum düzeyi riski"), com.virtus.remens.data.L.t("Lityum; NSAİİ, tansiyon ilacı veya idrar söktürücüyle birlikte kan düzeyi tehlikeli şekilde yükselebilir.") + NOTE)
        if (meds.withAtc("G04BE").isNotEmpty() && meds.withAtc("C01DA").isNotEmpty())
            out += MedWarning(3, com.virtus.remens.data.L.t("Ciddi tansiyon düşmesi"), com.virtus.remens.data.L.t("Sildenafil/tadalafil grubu ile nitrat içeren kalp ilaçları birlikte kullanılmamalıdır.") + NOTE)
        if (meds.withAtc("G04BE").isNotEmpty() && meds.withAtc("G04CA", "C02CA").isNotEmpty())
            out += MedWarning(2, com.virtus.remens.data.L.t("Tansiyon düşmesi"), com.virtus.remens.data.L.t("Sildenafil/tadalafil grubu ile alfa blokerler birlikte baş dönmesi ve tansiyon düşmesi yapabilir.") + NOTE)
        if (meds.withAtc("J01FA09").isNotEmpty() && meds.withAtc("C10AA01", "C10AA05", "C10AA02").isNotEmpty())
            out += MedWarning(3, com.virtus.remens.data.L.t("Kas hasarı riski"), com.virtus.remens.data.L.t("Klaritromisin bazı kolesterol ilaçlarının (statin) kan düzeyini çok yükseltir.") + NOTE)
        if (meds.withAtc("A02BC01", "A02BC05").isNotEmpty() && meds.withAtc("B01AC04").isNotEmpty())
            out += MedWarning(2, com.virtus.remens.data.L.t("Klopidogrel etkisi azalabilir"), com.virtus.remens.data.L.t("Omeprazol/esomeprazol, klopidogrelin etkisini azaltabilir.") + NOTE)
        if (meds.withAtc("L01BA01", "L04AX03").isNotEmpty() && (nsaid.isNotEmpty() || meds.withAtc("J01EE").isNotEmpty()))
            out += MedWarning(3, com.virtus.remens.data.L.t("Metotreksat toksisitesi"), com.virtus.remens.data.L.t("Metotreksat; NSAİİ veya trimetoprim içeren ilaçlarla birlikte yan etki riskini ciddi artırır.") + NOTE)
        if (meds.withAtc("M04AA01").isNotEmpty() && meds.withAtc("L04AX01", "L01BB02").isNotEmpty())
            out += MedWarning(3, com.virtus.remens.data.L.t("Allopürinol etkileşimi"), com.virtus.remens.data.L.t("Allopürinol, azatioprin/merkaptopürin düzeyini tehlikeli şekilde artırır.") + NOTE)
        if (anticoag.any { it.atcIs("B01AA") } && meds.withAtc("J01", "J02").isNotEmpty())
            out += MedWarning(2, com.virtus.remens.data.L.t("Varfarin + antibiyotik/antifungal"), com.virtus.remens.data.L.t("Bu ilaçlar varfarin etkisini (INR) değiştirebilir; INR kontrolü gerekebilir.") + NOTE)
        if (goal == Goal.PREGNANT || goal == Goal.TTC) meds.withAtc(*ATC_PREG_X).forEach {
            out += MedWarning(3, com.virtus.remens.data.L.tf("Gebelikte riskli: {0}", it.name), com.virtus.remens.data.L.t("Bu ilaç gebelikte riskli kabul edilir. Gebeysen veya gebelik planlıyorsan hekimine hemen bildir."))
        }
        return out
    }

    /** Gerektiğinde (PRN) alınan dozdan önce kontrol. */
    fun prnCheck(d: AppData, m: Medication, now: LocalDateTime): String? {
        val today = now.toLocalDate().toString()
        val takenToday = d.doses.filter { it.medId == m.id && it.date == today && it.status == DoseStatus.TAKEN }
        if (m.maxPerDay > 0 && takenToday.size >= m.maxPerDay)
            return tf("Bugün {0} doz aldın; belirlediğin günlük üst sınır {1}.", takenToday.size, m.maxPerDay)
        val last = d.doses.filter { it.medId == m.id && it.status == DoseStatus.TAKEN }.maxOfOrNull { it.at }
        if (m.minHoursBetween > 0 && last != null) {
            val h = (System.currentTimeMillis() - last) / 3_600_000.0
            if (h < m.minHoursBetween) return tf("Son dozdan bu yana {0} saat geçti; belirlediğin en kısa ara {1} saat.", "%.1f".format(h), m.minHoursBetween)
        }
        val ing = m.ingredient.lowercase()
        if (ing.isNotBlank()) {
            val sixH = System.currentTimeMillis() - 6 * 3_600_000L
            val other = d.doses.filter { it.at > sixH && it.status == DoseStatus.TAKEN && it.medId != m.id }
                .mapNotNull { e -> d.meds.firstOrNull { it.id == e.medId } }
                .firstOrNull { it.ingredient.lowercase() == ing }
            if (other != null) return tf("Son 6 saatte aynı etken maddeyi içeren {0} aldın. Çift doz riski.", other.name)
        }
        val nsaidRecent = d.doses.any { it.at > System.currentTimeMillis() - 6 * 3_600_000L && it.status == DoseStatus.TAKEN && it.medId != m.id &&
                d.meds.firstOrNull { x -> x.id == it.medId }?.isAny(NSAID) == true }
        if (m.isAny(NSAID) && nsaidRecent) return com.virtus.remens.data.L.t("Son 6 saatte başka bir NSAİİ aldın. Birlikte kullanım önerilmez.")
        return null
    }
}
