package com.virtus.remens.notify

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Kurulmuş ve mutlaka çalması gereken bir alarm (namaz, ilaç). */
data class Due(val code: Int, val at: Long, val kind: String, val extras: Map<String, String>) {
    val key get() = "$code@$at"
}

/**
 * Kurulan alarmların listesi saklanır; saati geçtiği hâlde çalmamış olan (telefon kapalıydı, saat ileri alındı,
 * üretici alarmı sildi, tam o anda yeniden kuruldu) 30 dakika içinde hemen çalınır. Çalan alarm anahtarıyla işaretlenir, iki kez çalmaz.
 */
object DueList {
    const val GRACE_MS = 30 * 60_000L
    private const val F = "\u0001"
    private const val P = "\u0002"

    fun encode(l: List<Due>): String = l.joinToString("\n") { d -> (listOf(d.code.toString(), d.at.toString(), d.kind) + d.extras.map { (k, v) -> k + P + v }).joinToString(F) }

    fun decode(s: String): List<Due> = s.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        runCatching {
            val f = line.split(F)
            Due(f[0].toInt(), f[1].toLong(), f[2], f.drop(3).associate { it.substringBefore(P) to it.substringAfter(P) })
        }.getOrNull()
    }

    fun missed(l: List<Due>, done: Set<String>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Due> {
        fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        // İlaç dozu gününe yazılır: gece yarısını geçen doz ertesi güne kaymasın
        return l.filter { it.at <= now && now - it.at <= GRACE_MS && it.key !in done && (it.kind != Scheduler.K_MED || day(it.at) == day(now)) }
    }
}
