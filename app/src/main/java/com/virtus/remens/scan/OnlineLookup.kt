package com.virtus.remens.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.virtus.remens.data.DrugList
import com.virtus.remens.data.MedCategory
import com.virtus.remens.data.MedDb
import com.virtus.remens.data.Repo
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

/** Bir ilaç adayı: hangi kaynaktan geldiği ile birlikte. */
data class DrugCandidate(
    val source: String,          // "TİTCK listesi", "İnternet (Gemini)", "AKLIMDA listesi"
    val name: String,
    val ingredient: String = "",
    val strength: String = "",
    val form: String = "",
    val category: MedCategory? = null,
    val note: String = "",
    val atc: String = ""
) { var expiry: String = "" }

/**
 * Hibrit ilaç bulma: 1) cihazdaki TİTCK listesi, 2) Gemini + Google Arama (kullanıcının API anahtarıyla),
 * 3) tarayıcıda web araması. Sonuçlar kullanıcıya seçenek olarak sunulur.
 */
object OnlineLookup {

    /** İlaç adından etken madde/kategori tahmini (ör. "PAROL 500 MG" → parasetamol). */
    fun enrich(name: String): Pair<String, MedCategory?> {
        val low = name.lowercase()
        val hit = MedDb.all.firstOrNull { mi ->
            (mi.keywords.split(' ') + mi.ingredient).filter { it.length >= 4 }.any { low.contains(it) }
        }
        return (hit?.ingredient ?: "") to hit?.category
    }

    private val strengthRe = Regex("(\\d+[.,]?\\d*)\\s?(MG|MCG|µG|G|ML|IU|ME|%)(/\\d*\\s?ML)?", RegexOption.IGNORE_CASE)
    private fun strengthOf(name: String) = strengthRe.find(name)?.value ?: ""
    private fun formOf(name: String): String {
        val u = name.uppercase()
        return when {
            "TABLET" in u || " TB" in u || "FTB" in u -> "Tablet"
            "KAPSUL" in u || "KAPSÜL" in u || " KAP" in u -> "Kapsül"
            "EFERVESAN" in u -> "Efervesan"
            "SURUP" in u || "ŞURUP" in u -> "Şurup"
            "DAMLA" in u -> "Damla"
            "SASE" in u || "SAŞE" in u -> "Saşe"
            "AMPUL" in u || "ENJ" in u -> "Enjeksiyon"
            "KREM" in u || "POMAD" in u || "JEL" in u -> "Krem"
            else -> ""
        }
    }

    fun local(ctx: Context, barcode: String): DrugCandidate? {
        val d = DrugList.byBarcode(ctx, barcode) ?: return null
        val (ing, cat) = enrich(d.name)
        return DrugCandidate("TİTCK listesi", d.name, d.ingredient.ifBlank { ing }.lowercase(), strengthOf(d.name), formOf(d.name), DrugList.categoryOf(d.atc) ?: cat, d.company, d.atc)
    }

    fun localByName(ctx: Context, q: String): List<DrugCandidate> = DrugList.search(ctx, q).map { d ->
        val (ing, cat) = enrich(d.name)
        DrugCandidate("TİTCK listesi", d.name, d.ingredient.ifBlank { ing }.lowercase(), strengthOf(d.name), formOf(d.name), DrugList.categoryOf(d.atc) ?: cat, d.company, d.atc)
    }

    fun geminiAvailable(): Boolean = Repo.data.value.settings.let { it.aiKey.isNotBlank() }

    /** Gemini'ye Google Arama ile barkodu sordurur (IO iş parçacığında çağır). */
    fun gemini(barcode: String): DrugCandidate? =
        geminiQuery("Türkiye'de satılan ve barkodu (GTIN) $barcode olan ilaç/takviye ürününü web'de ara. ")

    private fun geminiQuery(task: String): DrugCandidate? {
        val s = Repo.data.value.settings
        if (s.aiKey.isBlank()) return null
        val prompt = task +
            "Yalnızca şu JSON'u döndür, başka metin yazma: " +
            "{\"name\":\"ticari ad ve ambalaj\",\"ingredient\":\"etken madde (küçük harf, Türkçe)\",\"strength\":\"ör. 500 mg\",\"form\":\"Tablet/Kapsül/Şurup/...\",\"found\":true}. " +
            "Emin değilsen {\"found\":false} döndür. Tahmin uydurma."
        val body = buildJsonObject {
            put("contents", buildJsonArray { add(buildJsonObject { put("role", "user"); put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) }) }) })
            put("tools", buildJsonArray { add(buildJsonObject { put("google_search", buildJsonObject { }) }) })
        }
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${URLEncoder.encode(s.aiModel.ifBlank { "gemini-2.5-flash" }, "UTF-8")}:generateContent")
        val con = url.openConnection() as HttpURLConnection
        con.requestMethod = "POST"; con.connectTimeout = 15_000; con.readTimeout = 60_000; con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json")
        con.setRequestProperty("x-goog-api-key", s.aiKey)
        con.outputStream.use { it.write(body.toString().toByteArray()) }
        if (con.responseCode !in 200..299) return null
        val text = con.inputStream.bufferedReader().use { it.readText() }
        val answer = (Json.parseToJsonElement(text) as JsonObject)["candidates"]?.jsonArray?.getOrNull(0)?.jsonObject
            ?.get("content")?.jsonObject?.get("parts")?.jsonArray?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content ?: "" } ?: return null
        return parse(answer, "İnternet (Gemini)", "Yapay zekâ web sonucudur; kutuyla karşılaştırarak doğrula.")
    }

    private fun parse(answer: String, source: String, note: String): DrugCandidate? {
        val js = Regex("\\{[\\s\\S]*\\}").find(answer)?.value ?: return null
        val o = runCatching { Json.parseToJsonElement(js) as JsonObject }.getOrNull() ?: return null
        fun f(k: String) = o[k]?.jsonPrimitive?.content?.takeIf { it != "null" } ?: ""
        if (f("found") == "false" || f("name").isBlank()) return null
        val (ing, cat) = enrich(f("name") + " " + f("ingredient"))
        return DrugCandidate(source, f("name"), f("ingredient").ifBlank { ing }.lowercase(), f("strength"), f("form"), cat, note).also { it.expiry = f("expiry") }
    }

    /**
     * Cihazdaki Gemini Nano ile kutu fotoğrafı + OCR metninden ürünü tanır (internet gerekmez, veri telefondan çıkmaz).
     * Sonuç TİTCK listesinde eşleştirilir; eşleşme varsa resmi kayıt (ATC dahil) önce gelir.
     */
    suspend fun nano(ctx: Context, ocrText: String, photo: android.graphics.Bitmap?): List<DrugCandidate> {
        val prompt = "Bu bir ilaç veya gıda takviyesi kutusu. Fotoğrafa ve kutudan okunan metne bakarak ürünü belirle. " +
            "Yalnızca şu JSON'u döndür: {\"name\":\"ticari ad\",\"ingredient\":\"etken madde (küçük harf)\",\"strength\":\"ör. 500 mg\"," +
            "\"form\":\"Tablet/Kapsül/Şurup/...\",\"expiry\":\"YYYY-MM veya boş\",\"found\":true}. Emin değilsen {\"found\":false}. Uydurma.\n" +
            "Kutu metni:\n" + ocrText.take(1200)
        val ans = com.virtus.remens.ai.Nano.ask(prompt, photo?.let { com.virtus.remens.data.MedPhoto.scale(it, 768) }) ?: return emptyList()
        val c = parse(ans, "Cihazdaki Gemini Nano", "Cihaz içi yapay zekâ sonucudur; kutuyla karşılaştırarak doğrula.") ?: return emptyList()
        val word = c.name.split(' ', '-').firstOrNull { it.length >= 3 } ?: return listOf(c)
        val st = c.strength.replace(" ", "").replace(",", ".").uppercase()
        val hits = localByName(ctx, word).sortedByDescending { if (st.isNotBlank() && it.name.replace(" ", "").replace(",", ".").uppercase().contains(st)) 1 else 0 }.take(3)
        return (hits.map { it.also { h -> h.expiry = c.expiry } } + c)
    }

    /** Kutu metnindeki ilaç adını cihazdaki TİTCK listesinde bulmaya çalışır. */
    fun fromText(ctx: Context, text: String): List<DrugCandidate> {
        val words = Regex("[A-ZÇĞİÖŞÜ][A-ZÇĞİÖŞÜ0-9-]{3,}").findAll(text.uppercase(java.util.Locale.forLanguageTag("tr-TR"))).map { it.value }
            .filter { it !in setOf("TABLET", "KAPSUL", "KAPSÜL", "FILM", "KAPLI", "ŞURUP", "SURUP", "ORAL", "ADET", "FTB", "EFERVESAN", "LOT", "SERI", "EXP", "TARIHI", "KULLANMA") }
            .distinct().take(12).toList()
        val strength = strengthOf(text).uppercase().replace(",", ".")
        val up = text.uppercase(java.util.Locale.forLanguageTag("tr-TR"))
        val num = Regex("(\\d+)\\s*(TABLET|KAPS|ADET|FTB|DRAJE|SASE|SAŞE)").find(up)?.groupValues?.get(1)
        for (w in words) {
            val hits = DrugList.search(ctx, w, 400)
            if (hits.isEmpty()) continue
            fun score(n: String): Double {
                var sc = 0.0
                if (n.startsWith("$w ") || n == w) sc += 4
                if (strength.isNotBlank() && n.replace(",", ".").contains(strength)) sc += 3
                if (formOf(n).isNotBlank() && up.contains(formOf(n).uppercase(java.util.Locale.forLanguageTag("tr-TR")))) sc += 1
                if (num != null && Regex("\\b$num\\s*(TABLET|KAPS|ADET|FTB|DRAJE|SASE|SAŞE)").containsMatchIn(n)) sc += 1
                return sc - n.length / 200.0
            }
            return hits.sortedByDescending { score(it.name) }.take(4).map { d ->
                val (ing, cat) = enrich(d.name)
                DrugCandidate("TİTCK listesi", d.name, d.ingredient.ifBlank { ing }.lowercase(), strengthOf(d.name), formOf(d.name), DrugList.categoryOf(d.atc) ?: cat, d.company, d.atc)
            }
        }
        return emptyList()
    }

    /** Barkod bulunamadıysa kutu metniyle Gemini + Google Arama (IO iş parçacığında). */
    fun geminiText(ocrText: String): DrugCandidate? = geminiQuery(
        "Aşağıda bir ilaç/takviye kutusunun fotoğrafından okunan metin var. Türkiye'de satılan ürünü web'de ara ve belirle.\n---\n${ocrText.take(1500)}\n---\n")

    fun openWebSearch(ctx: Context, barcode: String) {
        val q = URLEncoder.encode("$barcode ilaç", "UTF-8")
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
