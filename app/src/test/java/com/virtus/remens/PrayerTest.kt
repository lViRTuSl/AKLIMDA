package com.virtus.remens

import com.virtus.remens.data.Settings
import com.virtus.remens.prayer.PrayerCalc
import com.virtus.remens.prayer.PrayerDay
import com.virtus.remens.prayer.PrayerPlan
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class PrayerTest {
    // Diyanet İstanbul (ilçe 9541) resmî tablosundan örnekler
    private val ref = listOf(
        "2026-12-08" to listOf("06:37", "08:09", "13:01", "15:22", "17:43", "19:09"),
        "2026-12-12" to listOf("06:40", "08:12", "13:03", "15:22", "17:43", "19:09"),
        "2026-12-16" to listOf("06:43", "08:15", "13:04", "15:23", "17:44", "19:10"),
        "2026-12-20" to listOf("06:45", "08:18", "13:06", "15:25", "17:45", "19:12"),
        "2026-12-24" to listOf("06:47", "08:20", "13:08", "15:27", "17:47", "19:14"),
        "2026-12-28" to listOf("06:49", "08:21", "13:10", "15:29", "17:50", "19:16"),
        "2027-01-01" to listOf("06:50", "08:22", "13:12", "15:32", "17:53", "19:19"),
        "2027-01-05" to listOf("06:51", "08:22", "13:14", "15:35", "17:56", "19:22")
    )

    @Test fun matchesDiyanetWithinOneMinute() {
        var exact = 0; var total = 0
        ref.forEach { (date, times) ->
            val c = PrayerCalc.compute(LocalDate.parse(date), 41.0082, 28.9784, ZoneId.of("Europe/Istanbul"))
            times.forEachIndexed { i, s ->
                val diff = Math.abs(c.times[i].toSecondOfDay() - LocalTime.parse(s).toSecondOfDay()) / 60
                assertTrue("$date ${PrayerCalc.keys[i]} ${c.times[i]} vs $s", diff <= 1)
                total++; if (diff == 0) exact++
            }
        }
        assertTrue(exact * 100 / total >= 75)
    }

    @Test fun ramadanPlan() {
        val d = LocalDate.of(2027, 2, 20)
        val t = listOf("06:10", "07:35", "13:10", "16:05", "18:35", "19:55").map { LocalTime.parse(it) }
        val day = PrayerDay(d, t, 13, 9, 1448, "test")
        val s = Settings(prayerOn = true, prayerBefore = 15)
        val ev = PrayerPlan.events(s, listOf(day), d.atStartOfDay())
        val types = ev.map { it.key + ":" + it.type }
        assertTrue("imsak:sahur" in types && "imsak:imsak" in types && "aksam:iftar" in types && "aksam:iftarPre" in types)
        assertFalse("aksam:on" in types || "imsak:on" in types || "aksam:pre" in types)
        assertEquals(d.atTime(5, 25), ev.first { it.type == "sahur" }.at)
        assertEquals(ev.size, ev.map { it.code }.toSet().size)
        val normal = PrayerPlan.events(s, listOf(day.copy(hijriMonth = 8)), d.atStartOfDay()).map { it.key + ":" + it.type }
        assertTrue("aksam:on" in normal && "ogle:pre" in normal && "sahur" !in normal.joinToString())
        assertTrue(PrayerPlan.events(s.copy(prayerOn = false), listOf(day), d.atStartOfDay()).isEmpty())
    }
}
