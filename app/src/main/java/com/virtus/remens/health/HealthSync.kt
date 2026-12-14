package com.virtus.remens.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.virtus.remens.data.DayLog
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.PeriodRecord
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.CycleEngine
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Health Connect: adım, uyku, kilo, nabız okunur; regl kayıtları iki yönlü eşitlenir. */
object HealthSync {
    val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(MenstruationPeriodRecord::class),
        HealthPermission.getWritePermission(MenstruationPeriodRecord::class)
    )

    fun status(ctx: Context): Int = HealthConnectClient.getSdkStatus(ctx)
    fun available(ctx: Context) = status(ctx) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(ctx: Context): Set<String> =
        HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions()

    /** Son [days] günü eşitler; kullanıcıya gösterilecek özet döner. */
    suspend fun sync(ctx: Context, days: Long = 30): String {
        val c = HealthConnectClient.getOrCreate(ctx)
        val got = c.permissionController.getGrantedPermissions()
        val zone = ZoneId.systemDefault()
        val end = Instant.now()
        val start = end.minus(Duration.ofDays(days))
        val range = TimeRangeFilter.between(start, end)
        fun day(i: Instant): String = i.atZone(zone).toLocalDate().toString()

        val steps = HashMap<String, Int>()
        val sleep = HashMap<String, Double>()
        val weight = HashMap<String, Double>()
        val hr = HashMap<String, MutableList<Long>>()
        var hcPeriods: List<MenstruationPeriodRecord> = emptyList()

        if (HealthPermission.getReadPermission(StepsRecord::class) in got)
            c.readRecords(ReadRecordsRequest(StepsRecord::class, range)).records.forEach { steps.merge(day(it.startTime), it.count.toInt(), Int::plus) }
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in got)
            c.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.forEach {
                sleep.merge(day(it.endTime), Duration.between(it.startTime, it.endTime).toMinutes() / 60.0, Double::plus)
            }
        if (HealthPermission.getReadPermission(WeightRecord::class) in got)
            c.readRecords(ReadRecordsRequest(WeightRecord::class, range)).records.forEach { weight[day(it.time)] = it.weight.inKilograms }
        if (HealthPermission.getReadPermission(HeartRateRecord::class) in got)
            c.readRecords(ReadRecordsRequest(HeartRateRecord::class, range)).records.forEach { r ->
                r.samples.forEach { hr.getOrPut(day(it.time)) { mutableListOf() }.add(it.beatsPerMinute) }
            }
        if (HealthPermission.getReadPermission(MenstruationPeriodRecord::class) in got)
            hcPeriods = c.readRecords(ReadRecordsRequest(MenstruationPeriodRecord::class, TimeRangeFilter.between(end.minus(Duration.ofDays(400)), end))).records

        // AKLIMDA -> Health Connect (eksik regl kayıtları)
        var written = 0
        val d0 = Repo.data.value
        if (d0.settings.cycleOn && HealthPermission.getWritePermission(MenstruationPeriodRecord::class) in got) {
            val today = LocalDate.now()
            val toWrite = d0.periods.filter { p ->
                val st = LocalDate.parse(p.start)
                p.end != null && hcPeriods.none { abs(CycleEngine.between(it.startTime.atZone(zone).toLocalDate(), st)) <= 2 }
            }.map { p ->
                val st = LocalDate.parse(p.start).atStartOfDay(zone)
                val en = CycleEngine.periodEnd(p, d0, d0.settings.avgPeriod, today).plusDays(1).atStartOfDay(zone)
                MenstruationPeriodRecord(
                    startTime = st.toInstant(), startZoneOffset = st.offset,
                    endTime = en.toInstant(), endZoneOffset = en.offset,
                    metadata = Metadata.manualEntry()
                )
            }
            if (toWrite.isNotEmpty()) { c.insertRecords(toWrite); written = toWrite.size }
        }

        var imported = 0
        Repo.update { d ->
            val logs = d.logs.toMutableMap()
            fun edit(date: String, f: (DayLog) -> DayLog) { logs[date] = f(logs[date] ?: DayLog(date)) }
            steps.forEach { (k, v) -> edit(k) { it.copy(steps = v) } }
            sleep.forEach { (k, v) -> edit(k) { if (it.sleepH == null) it.copy(sleepH = (v * 10).roundToInt() / 10.0) else it } }
            weight.forEach { (k, v) -> edit(k) { if (it.weight == null) it.copy(weight = (v * 10).roundToInt() / 10.0) else it } }
            hr.forEach { (k, v) -> edit(k) { it.copy(heartRate = v.average().roundToInt()) } }
            // Health Connect -> AKLIMDA (eksik regl kayıtları)
            val periods = d.periods.toMutableList()
            if (d.settings.cycleOn) hcPeriods.forEach { r ->
                val st = r.startTime.atZone(zone).toLocalDate()
                val en = r.endTime.atZone(zone).toLocalDate().minusDays(1).let { if (it.isBefore(st)) st else it }
                if (periods.none { abs(CycleEngine.between(LocalDate.parse(it.start), st)) <= 2 }) {
                    periods += PeriodRecord(start = st.toString(), end = en.toString()); imported++
                }
            }
            d.copy(logs = logs, periods = periods, settings = d.settings.copy(lastHealthSync = System.currentTimeMillis()))
        }
        return tf("{0} gün adım, {1} uyku, {2} kilo kaydı alındı; {3} regl içe, {4} regl dışa aktarıldı.",
            steps.size, sleep.size, weight.size, imported, written)
    }
}
