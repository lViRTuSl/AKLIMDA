package com.virtus.remens.prayer

import com.virtus.remens.data.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Ayarlara göre kurulacak hatırlatmalar. type: on (vaktinde), pre (önce), sahur, imsak, iftar, iftarPre, ezan (sabah, ezan saatinde), ezanPre (ezandan önce). */
object PrayerPlan {
    data class Ev(val at: LocalDateTime, val key: String, val type: String, val time: String, val code: Int)

    private val typeIdx = listOf("on", "pre", "sahur", "imsak", "iftar", "iftarPre", "ezan", "ezanPre")

    const val LEAD_MIN = 30
    const val LEAD_MAX = 90

    /**
     * Sabah alarmının saati. "ezan": güneşten fajrLead dk önce; Ramazan'da ezan imsakta okunduğu için imsak.
     * Hiçbir zaman imsaktan önce değildir.
     */
    fun fajrAt(s: Settings, d: PrayerDay): LocalTime {
        if (s.fajrMode != "ezan" || d.ramadan) return d.imsak
        val e = d.gunes.minusMinutes(s.fajrLead.coerceIn(LEAD_MIN, LEAD_MAX).toLong())
        return if (e.isAfter(d.imsak) && e.isBefore(d.gunes)) e else d.imsak
    }

    /** Sabah alarmı imsaktan ayrı bir saatte mi? */
    fun fajrSplit(s: Settings, d: PrayerDay) = fajrAt(s, d) != d.imsak

    /** Ekranda ve alarmda kullanılan saatler: Sabah için seçilen saat, ötekiler tablodaki gibi. */
    fun times(s: Settings, d: PrayerDay): List<LocalTime> = d.times.mapIndexed { i, t -> if (i == 0) fajrAt(s, d) else t }

    fun events(s: Settings, days: List<PrayerDay>, now: LocalDateTime): List<Ev> {
        if (!s.prayerOn) return emptyList()
        val out = mutableListOf<Ev>()
        days.forEachIndexed { di, d ->
            val times = times(s, d)
            val split = fajrSplit(s, d)
            fun add(at: LocalDateTime, keyIdx: Int, type: String) {
                if (at.isAfter(now)) out += Ev(at, PrayerCalc.keys[keyIdx], type, times[keyIdx].toString(), 300_000 + di * 100 + keyIdx * 10 + typeIdx.indexOf(type))
            }
            val ramadan = s.ramadanOn && d.ramadan
            PrayerCalc.keys.forEachIndexed { i, k ->
                if (k !in s.prayerKeys) return@forEachIndexed
                val t = d.date.atTime(times[i])
                // Ramazan'da imsak/akşam ayrı (imsak/iftar) olarak verilir; çift bildirim olmasın
                val merged = ramadan && ((i == 0 && s.imsakOn) || (i == 4 && s.iftarOn))
                if (s.prayerOnTime && !merged) add(t, i, if (i == 0 && split) "ezan" else "on")
                if (s.prayerBefore > 0 && i != 1 && !(ramadan && i == 4 && s.iftarOn)) add(t.minusMinutes(s.prayerBefore.toLong()), i, if (i == 0 && split) "ezanPre" else "pre")
            }
            if (ramadan) {
                val imsak = d.date.atTime(d.imsak); val aksam = d.date.atTime(d.aksam)
                if (s.sahurOn) add(imsak.minusMinutes(s.sahurLead.toLong()), 0, "sahur")
                if (s.imsakOn) add(imsak, 0, "imsak")
                if (s.iftarOn) {
                    add(aksam, 4, "iftar")
                    if (s.prayerBefore > 0) add(aksam.minusMinutes(s.prayerBefore.toLong()), 4, "iftarPre")
                }
            }
        }
        return out.sortedBy { it.at }
    }

    /** Ramazan'ın ilk günü (bayram değil) yarın mı? Bilgilendirme için. */
    fun ramadanStartsTomorrow(today: PrayerDay?, tomorrow: PrayerDay?) = today?.ramadan == false && tomorrow?.ramadan == true

    /** Sıradaki vakit; Sabah için seçilen alarm saati esas alınır. */
    fun nextOf(s: Settings, days: List<PrayerDay>, now: LocalDateTime): Pair<Int, LocalDateTime>? =
        days.flatMap { d -> times(s, d).mapIndexed { i, t -> i to d.date.atTime(t) } }.firstOrNull { it.second.isAfter(now) }

}
