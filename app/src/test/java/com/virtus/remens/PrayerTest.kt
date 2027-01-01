package com.virtus.remens

import com.virtus.remens.data.Settings
import com.virtus.remens.notify.Due
import com.virtus.remens.notify.DueList
import com.virtus.remens.prayer.LockedAlarm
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

    // Trabzon, 1 Ocak 2027: imsak 06:07, güneş 07:39 (öteki vakitler örnek)
    private val trabzon = PrayerDay(LocalDate.of(2027, 1, 1), listOf("06:07", "07:39", "12:28", "14:52", "17:07", "18:33").map { LocalTime.parse(it) }, 23, 7, 1448, "test")

    @Test fun fajrAlarmAtEzanByDefault() {
        val s = Settings(prayerOn = true, prayerBefore = 15)
        val ev = PrayerPlan.events(s, listOf(trabzon), trabzon.date.atStartOfDay()).filter { it.key == "imsak" }
        assertEquals(listOf("ezanPre" to "06:24", "ezan" to "06:39"), ev.map { it.type to it.at.toLocalTime().toString() })
        assertTrue(ev.all { it.time == "06:39" })
        assertEquals(LocalTime.of(6, 39), PrayerPlan.nextOf(s, listOf(trabzon), trabzon.date.atStartOfDay())!!.second.toLocalTime())
        // Öteki vakitler değişmez
        assertEquals(trabzon.times.drop(1), PrayerPlan.times(s, trabzon).drop(1))
    }

    @Test fun fajrAlarmAtImsakWhenChosen() {
        val s = Settings(prayerOn = true, prayerBefore = 15, fajrMode = "imsak")
        val ev = PrayerPlan.events(s, listOf(trabzon), trabzon.date.atStartOfDay()).filter { it.key == "imsak" }
        assertEquals(listOf("pre" to "05:52", "on" to "06:07"), ev.map { it.type to it.at.toLocalTime().toString() })
        assertFalse(PrayerPlan.fajrSplit(s, trabzon))
    }

    @Test fun fajrNeverBeforeImsakAndRamadanAtImsak() {
        for (lead in 30..90) assertFalse(PrayerPlan.fajrAt(Settings(fajrLead = lead), trabzon).isBefore(trabzon.imsak))
        // İmsak ile güneş arası 90 dakikadan kısaysa imsakta kalır; sınır dışı süre kırpılır
        val short = trabzon.copy(times = listOf(LocalTime.of(6, 30)) + trabzon.times.drop(1))
        assertEquals(LocalTime.of(6, 30), PrayerPlan.fajrAt(Settings(fajrLead = 90), short))
        assertEquals(LocalTime.of(6, 9), PrayerPlan.fajrAt(Settings(fajrLead = 500), trabzon))
        // Ramazan: imsak hatırlatması kapalı olsa da sabah alarmı imsakta
        val ram = trabzon.copy(hijriMonth = 9)
        val ev = PrayerPlan.events(Settings(prayerOn = true, imsakOn = false), listOf(ram), ram.date.atStartOfDay()).first { it.key == "imsak" && it.type != "sahur" }
        assertEquals("on" to ram.imsak, ev.type to ev.at.toLocalTime())
    }

    @Test fun oldSavedSettingsGetEzanAndKeepTheirValues() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val s = json.decodeFromString(Settings.serializer(), """{"prayerOn":true,"prayerBefore":30,"prayerKeys":["imsak","aksam"],"sahurLead":60,"cycleOn":false,"gender":"male"}""")
        assertEquals("ezan", s.fajrMode); assertEquals(60, s.fajrLead)
        assertEquals(30, s.prayerBefore); assertEquals(setOf("imsak", "aksam"), s.prayerKeys); assertEquals(60, s.sahurLead)
    }

    @Test fun alarmSecondsAwayIsStillPlanned() {
        val now = trabzon.date.atTime(6, 38, 50)
        assertEquals("ezan", PrayerPlan.events(Settings(prayerOn = true), listOf(trabzon), now).first().type)
    }

    @Test fun missedAlarmIsFoundOnce() {
        val zone = ZoneId.of("Europe/Istanbul")
        fun ms(h: Int, m: Int) = trabzon.date.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        val a = Due(300006, ms(6, 39), "PRAYER", mapOf("pkey" to "imsak", "ptype" to "ezan", "due" to "x"))
        val b = Due(10001, ms(12, 0), "MED", mapOf("medId" to "m1", "slot" to "12:00"))
        val list = DueList.decode(DueList.encode(listOf(a, b)))
        assertEquals(listOf(a, b), list)
        assertEquals(listOf(a), DueList.missed(list, emptySet(), ms(6, 50), zone))
        assertTrue(DueList.missed(list, setOf(a.key), ms(6, 50), zone).isEmpty())
        assertTrue(DueList.missed(list, emptySet(), ms(6, 38), zone).isEmpty())
        assertTrue(DueList.missed(list, emptySet(), ms(7, 10), zone).isEmpty())
        // Gece yarısını geçen ilaç dozu ertesi güne yazılmasın diye telafi edilmez
        val late = b.copy(at = ms(23, 50))
        assertTrue(DueList.missed(listOf(late), emptySet(), late.at + 15 * 60_000, zone).isEmpty())
    }

    @Test fun lockedBootPlanRoundTrip() {
        val p = LockedAlarm.Plan(3, true, "Sustur", "Namaz", listOf(LockedAlarm.Item(5L, "300006@5", "🕌 Sabah ezanı vakti", "Ezan 06:39\t· İmsak")))
        val r = LockedAlarm.decode(LockedAlarm.encode(p))!!
        assertEquals("Ezan 06:39 · İmsak", r.items.single().text); assertEquals(p.items.single().key, r.items.single().key); assertEquals(3, r.minutes)
        assertNull(LockedAlarm.decode(""))
    }
}
