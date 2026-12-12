package com.virtus.remens.prayer

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.*

/** Bir günün vakitleri: imsak, güneş, öğle, ikindi, akşam, yatsı. */
data class PrayerDay(val date: LocalDate, val times: List<LocalTime>, val hijriDay: Int, val hijriMonth: Int, val hijriYear: Int, val source: String) {
    val imsak get() = times[0]; val gunes get() = times[1]; val ogle get() = times[2]
    val ikindi get() = times[3]; val aksam get() = times[4]; val yatsi get() = times[5]
    val ramadan get() = hijriMonth == 9
}

/**
 * Çevrimdışı hesap: Diyanet İşleri parametreleri (imsak 18°, yatsı 17°, ikindi Şafii gölge 1x,
 * temkin: güneş −7, öğle +5, ikindi +4, akşam +7 dk). Diyanet tablosuyla genellikle aynı, en fazla ±1 dk fark.
 */
object PrayerCalc {
    val keys = listOf("imsak", "gunes", "ogle", "ikindi", "aksam", "yatsi")
    private val temkin = doubleArrayOf(0.0, -7.0, 5.0, 4.0, 7.0, 0.0)

    private fun jd(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100; val b = 2 - a + a / 4
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private fun sun(j: Double): Pair<Double, Double> {
        val dd = j - 2451545.0
        val g = Math.toRadians((357.529 + 0.98560028 * dd).mod(360.0))
        val q = (280.459 + 0.98564736 * dd).mod(360.0)
        val l = Math.toRadians((q + 1.915 * sin(g) + 0.020 * sin(2 * g)).mod(360.0))
        val e = Math.toRadians(23.439 - 0.00000036 * dd)
        val ra = (Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15).mod(24.0)
        val dec = Math.toDegrees(asin(sin(e) * sin(l)))
        val eqt = (q / 15 - ra + 12).mod(24.0) - 12
        return dec to eqt
    }

    fun compute(date: LocalDate, lat: Double, lon: Double, zone: ZoneId = ZoneId.systemDefault()): PrayerDay {
        val tz = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val j = jd(date.year, date.monthValue, date.dayOfMonth) - lon / (15 * 24)
        val la = Math.toRadians(lat)
        fun noon(t: Double) = 12 - sun(j + t / 24).second
        fun angle(a: Double, t: Double, before: Boolean): Double {
            val (dec, eqt) = sun(j + t / 24)
            val dr = Math.toRadians(dec)
            val c = ((-sin(Math.toRadians(a)) - sin(dr) * sin(la)) / (cos(dr) * cos(la))).coerceIn(-1.0, 1.0)
            val h = Math.toDegrees(acos(c)) / 15
            return 12 - eqt + if (before) -h else h
        }
        fun asr(t: Double): Double {
            val dec = sun(j + t / 24).first
            val a = -Math.toDegrees(atan(1 / (1 + tan(Math.toRadians(abs(lat - dec))))))
            return angle(a, t, false)
        }
        var tt = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            tt = doubleArrayOf(angle(18.0, tt[0], true), angle(0.833, tt[1], true), noon(tt[2]), asr(tt[3]), angle(0.833, tt[4], false), angle(17.0, tt[5], false))
        }
        val times = tt.mapIndexed { i, t ->
            val m = floor((t + tz - lon / 15) * 60 + temkin[i] + 0.3).toInt().mod(1440)
            LocalTime.of(m / 60, m % 60)
        }
        val h = hijri(date)
        return PrayerDay(date, times, h[0], h[1], h[2], "hesap")
    }

    /** Hicri tarih (Ümmü'l-Kura); [gün, ay, yıl]. adj: ±gün düzeltme. */
    fun hijri(date: LocalDate, adj: Int = 0): IntArray = runCatching {
        val h = HijrahDate.from(date.plusDays(adj.toLong()))
        intArrayOf(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }.getOrDefault(intArrayOf(0, 0, 0))
}
