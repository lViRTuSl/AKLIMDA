package com.virtus.remens.assistant

import com.virtus.remens.data.AppData
import com.virtus.remens.data.DoseStatus
import com.virtus.remens.data.L
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/**
 * Asistan: önce cihaz içi kurallarla kendi verilerinden yanıt verir.
 * Kullanıcı açarsa ve kendi API anahtarını girerse, anonim özet + soru Gemini'ye gönderilir (ad, not ve tarih dışı kimlik bilgisi gönderilmez).
 */
object Assistant {

    private fun has(q: String, vararg k: String) = k.any { q.contains(it) }

    fun local(d: AppData, question: String): String? {
        val q = question.lowercase(L.locale)
        val info = CycleEngine.analyze(d)
        val today = LocalDate.now()
        return when {
            has(q, "gecik", "late") -> when {
                !info.hasData -> t("Önce son regl tarihini girmen gerekiyor.")
                info.lateDays <= 0 -> tf("Gecikme yok. Reglin {0} tarihinde (±{1} gün) bekleniyor.", info.nextStart, info.rangeDays)
                else -> {
                    val week = (0 until 30).mapNotNull { d.logs[today.minusDays(it.toLong()).toString()] }
                    val reasons = mutableListOf<String>()
                    if (week.any { it.stress >= 3 }) reasons += t("yüksek stres kaydın")
                    if (week.any { it.alcohol }) reasons += t("alkol kaydın")
                    if (week.any { "Ateş" in it.symptoms }) reasons += t("hastalık/ateş")
                    if (d.logs.values.any { it.sex == 2 && info.lastStart != null && !LocalDate.parse(it.date).isBefore(info.lastStart) }) reasons += t("korunmasız ilişki kaydın (gebelik testi önerilir)")
                    tf("Reglin {0} gün gecikti.", info.lateDays) + " " +
                        (if (reasons.isEmpty()) t("Kayıtlarında belirgin bir neden yok. Stres, seyahat, kilo değişimi ve hastalık sık nedenlerdir.")
                        else t("Kayıtlarında dikkat çekenler:") + " " + reasons.joinToString() + ".") + " " +
                        t("Gecikme sürerse veya 3 aydan uzun regl görmezsen hekime danış.")
                }
            }
            has(q, "ne zaman", "sonraki", "next", "when") && has(q, "regl", "period", "adet") ->
                if (!info.hasData) t("Tahmin için son regl tarihini gir.")
                else tf("Sonraki regl tahmini: {0} (±{1} gün, güven %{2}).", info.nextStart, info.rangeDays, info.confidence)
            has(q, "ovulasyon", "yumurtlama", "verimli", "ovulation", "fertile") ->
                tf("Ovulasyon tahmini {0} ({1}). Verimli pencere {2} – {3}.", info.ovulation, t(info.ovulationSource), info.fertileStart, info.fertileEnd) +
                    " " + t("Takvim tahmini doğum kontrol yöntemi yerine geçmez.")
            has(q, "faz", "phase") -> "${info.phase.label}: ${info.phase.tip}"
            has(q, "ilaç", "ilac", "vitamin", "takviye", "medic", "pill") -> {
                val plan = MedEngine.plan(d, info, today)
                if (plan.isEmpty()) t("Bugün planlı ilacın yok.")
                else t("Bugünkü planın:") + " " + plan.joinToString { "${it.slot} ${it.med.name}" + if (it.event?.status == DoseStatus.TAKEN) " ✓" else "" }
            }
            has(q, "stok", "bitiyor", "stock") -> {
                val low = d.meds.mapNotNull { m -> MedEngine.stockDaysLeft(m, info)?.let { m.name to it } }.sortedBy { it.second }
                if (low.isEmpty()) t("Stok takibi yapılan ilaç yok.") else low.joinToString { tf("{0}: ~{1} gün", it.first, it.second) }
            }
            has(q, "ağrı", "agri", "kramp", "pain", "cramp") -> {
                val pain = CycleEngine.painByCycleDay(d, 30)
                val peak = pain.indices.maxByOrNull { pain[it] }
                if (peak == null || pain[peak] == 0f) t("Henüz ağrı kaydın yok.")
                else tf("Ağrın en çok döngünün {0}. gününde (ortalama {1}/10).", peak + 1, "%.1f".format(pain[peak])) + " " +
                    t("Ağrı her döngüde 7/10 üzerindeyse veya günlük işlerini engelliyorsa hekime danış.")
            }
            has(q, "semptom", "belirti", "symptom") -> {
                val f = CycleEngine.symptomFrequency(d).take(5)
                if (f.isEmpty()) t("Semptom kaydın yok.") else t("En sık semptomların:") + " " + f.joinToString { "${t(it.first)} (${it.second})" }
            }
            has(q, "uyarı", "risk", "normal mi", "warning") -> {
                val a = CycleEngine.alerts(d, info)
                if (a.isEmpty()) t("Kayıtlarında dikkat gerektiren bir bulgu görünmüyor.") else a.joinToString("\n") { "• ${it.title}: ${it.text}" }
            }
            has(q, "su ", "water") -> tf("Bugün {0} / {1} ml su içtin.", d.logs[today.toString()]?.waterMl ?: 0, d.settings.waterGoal)
            else -> null
        }
    }

    /** Yapay zekâya gönderilecek anonim özet (ad, not ve etiketler gönderilmez). */
    fun context(d: AppData): String {
        val info = CycleEngine.analyze(d)
        val today = LocalDate.now()
        val last = (0 until 14).mapNotNull { d.logs[today.minusDays(it.toLong()).toString()] }
        return buildString {
            appendLine("Mode: ${d.settings.goal.name}")
            if (info.hasData) {
                appendLine("Cycle day ${info.cycleDay}, phase ${info.phase.name}, avg cycle ${"%.1f".format(info.avgCycle)}±${"%.1f".format(info.sd)} d, avg period ${info.avgPeriod} d")
                appendLine("Next period ${info.nextStart} (±${info.rangeDays}), late ${info.lateDays} d, ovulation ${info.ovulation} (${info.ovulationSource})")
                appendLine("Recent cycle lengths: ${info.cycleLengths.takeLast(6)}")
            }
            appendLine("Active meds: " + d.meds.filter { it.active }.joinToString { "${it.ingredient.ifBlank { it.name }} (${it.type.name})" })
            appendLine("Allergies: ${d.settings.allergies.joinToString()}")
            last.forEach { l ->
                appendLine("${l.date}: flow ${l.flow}/5, pain ${l.pain}/10, symptoms ${l.symptoms.joinToString()}, mood ${l.moods.joinToString()}" +
                        (l.bbt?.let { ", bbt $it" } ?: "") + (l.sleepH?.let { ", sleep $it h" } ?: ""))
            }
            CycleEngine.alerts(d, info).forEach { appendLine("Alert: ${it.title}") }
        }
    }

    private val sys get() = (if (com.virtus.remens.data.Repo.data.value.settings.cycleOn) "You are the AKLIMDA women's health assistant inside a period tracking app. "
        else "You are the AKLIMDA health and medication assistant. ") + "Answer in the user's language (Turkish or English), " +
            "briefly and kindly, using the provided anonymous data. You are not a doctor: never diagnose, never prescribe doses; for red flags " +
            "(very heavy bleeding, severe pain, bleeding in pregnancy or after menopause, no period >90 days, fever) advise seeing a doctor. " +
            "Never present calendar predictions as contraception. In emergencies tell them to call 112."

    /** Cihazdaki Gemini Nano ile yanıt (ön planda, internetsiz). */
    suspend fun nano(d: AppData, question: String): String? =
        com.virtus.remens.ai.Nano.ask(sys + " Reply in at most 6 short sentences.\n\nUser data:\n" + context(d).take(5000) + "\n\nQuestion: " + question, maxTokens = 400, temp = 0.3f)

    /** Gemini API çağrısı (IO iş parçacığında çağrılmalı). */
    fun gemini(apiKey: String, model: String, d: AppData, question: String, history: List<Pair<String, String>>): String {
        val body = buildJsonObject {
            put("systemInstruction", buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", sys + "\n\nUser data:\n" + context(d)) }) }) })
            put("contents", buildJsonArray {
                history.takeLast(8).forEach { (role, text) ->
                    add(buildJsonObject { put("role", role); put("parts", buildJsonArray { add(buildJsonObject { put("text", text) }) }) })
                }
                add(buildJsonObject { put("role", "user"); put("parts", buildJsonArray { add(buildJsonObject { put("text", question) }) }) })
            })
        }
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${URLEncoder.encode(model, "UTF-8")}:generateContent")
        val con = url.openConnection() as HttpURLConnection
        con.requestMethod = "POST"
        con.connectTimeout = 15_000; con.readTimeout = 60_000
        con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json")
        con.setRequestProperty("x-goog-api-key", apiKey)
        con.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = con.responseCode
        val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) return tf("Yapay zekâ hatası ({0}). API anahtarını ve model adını kontrol et.", code)
        return try {
            val root = Json.parseToJsonElement(text) as JsonObject
            root["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray
                .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" }.trim()
        } catch (e: Exception) { t("Yanıt okunamadı.") }
    }
}
