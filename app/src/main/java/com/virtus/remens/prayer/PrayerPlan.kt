package com.virtus.remens.prayer

import com.virtus.remens.data.Settings
import java.time.LocalDate
import java.time.LocalDateTime

/** Ayarlara göre kurulacak hatırlatmalar. type: on (vaktinde), pre (önce), sahur, imsak, iftar, iftarPre. */
object PrayerPlan {
    data class Ev(val at: LocalDateTime, val key: String, val type: String, val time: String, val code: Int)

    private val typeIdx = listOf("on", "pre", "sahur", "imsak", "iftar", "iftarPre")

    fun events(s: Settings, days: List<PrayerDay>, now: LocalDateTime): List<Ev> {
        if (!s.prayerOn) return emptyList()
        val out = mutableListOf<Ev>()
        days.forEachIndexed { di, d ->
            fun add(at: LocalDateTime, keyIdx: Int, type: String) {
                if (at.isAfter(now)) out += Ev(at, PrayerCalc.keys[keyIdx], type, d.times[keyIdx].toString(), 300_000 + di * 100 + keyIdx * 10 + typeIdx.indexOf(type))
            }
            val ramadan = s.ramadanOn && d.ramadan
            PrayerCalc.keys.forEachIndexed { i, k ->
                if (k !in s.prayerKeys) return@forEachIndexed
                val t = d.date.atTime(d.times[i])
                // Ramazan'da imsak/akşam ayrı (imsak/iftar) olarak verilir; çift bildirim olmasın
                val merged = ramadan && ((i == 0 && s.imsakOn) || (i == 4 && s.iftarOn))
                if (s.prayerOnTime && !merged) add(t, i, "on")
                if (s.prayerBefore > 0 && i != 1 && !(ramadan && i == 4 && s.iftarOn)) add(t.minusMinutes(s.prayerBefore.toLong()), i, "pre")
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

    fun nextOf(days: List<PrayerDay>, now: LocalDateTime): Pair<Int, LocalDateTime>? =
        days.flatMap { d -> d.times.mapIndexed { i, t -> i to d.date.atTime(t) } }.firstOrNull { it.second.isAfter(now) }

}
