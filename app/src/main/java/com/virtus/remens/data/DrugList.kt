package com.virtus.remens.data

import android.content.Context
import org.xmlpull.v1.XmlPullParserFactory
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * TİTCK ilaç listesi (resmi fiyat listesi / ruhsatlı ürünler Excel'i) — cihazda, internetsiz arama.
 * Kullanıcı Excel (.xlsx) veya CSV dosyasını bir kez yükler; barkod → ilaç adı/etkin madde/firma.
 */
object DrugList {
    data class Drug(val barcode: String, val name: String, val ingredient: String, val company: String, val atc: String = "")

    private const val FILE = "ilac_listesi.tsv"
    @Volatile private var cache: Map<String, Drug>? = null
    @Volatile private var cachePath: String = ""

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    fun count(ctx: Context): Int = load(ctx).size
    fun updatedAt(ctx: Context): Long = file(ctx).takeIf { it.exists() }?.lastModified() ?: 0L

    private fun load(ctx: Context): Map<String, Drug> {
        val f = file(ctx)
        if (cachePath == f.path) cache?.let { return it }
        val m = HashMap<String, Drug>()
        if (f.exists()) f.forEachLine { line ->
            val p = line.split('\t')
            if (p.size >= 4) m[p[0]] = Drug(p[0], p[1], p[2], p[3], p.getOrElse(4) { "" })
        }
        cache = m; cachePath = f.path
        return m
    }

    /** Barkod/GTIN ile ara (baştaki sıfırlar ve 14 haneli GTIN farkı tolere edilir). */
    fun byBarcode(ctx: Context, code: String): Drug? {
        val m = load(ctx)
        val c = code.trim().trimStart('0')
        return m[c] ?: m[code.trim()] ?: m.values.firstOrNull { it.barcode.trimStart('0') == c }
    }

    fun search(ctx: Context, q: String, limit: Int = 8): List<Drug> {
        val k = q.trim().uppercase(java.util.Locale.forLanguageTag("tr-TR"))
        if (k.length < 3) return emptyList()
        return load(ctx).values.asSequence().filter { it.name.uppercase(java.util.Locale.forLanguageTag("tr-TR")).contains(k) }.take(limit).toList()
    }

    /** Excel (.xlsx) veya CSV/TSV içe aktarır; eklenen kayıt sayısını döndürür. */
    fun import(ctx: Context, input: InputStream, fileName: String): Int {
        val bytes = input.readBytes()
        val rows: List<List<String>> =
            if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) readXlsx(bytes)
            else readCsv(bytes.decodeToString())
        // Başlık satırını bul
        val hi = rows.indexOfFirst { r -> r.any { norm(it).contains("BARKOD") } }
        require(hi >= 0) { "Barkod sütunu bulunamadı ($fileName)" }
        val h = rows[hi].map { norm(it) }
        val bc = h.indexOfFirst { it.contains("BARKOD") }
        val nm = h.indexOfFirst { it.contains("ADI") && (it.contains("ILAC") || it.contains("URUN") || it == "ADI") }.let { if (it < 0) h.indexOfFirst { x -> x.contains("ADI") } else it }
        val ing = h.indexOfFirst { it.contains("ETKIN") || it.contains("ETKEN") }
        val co = h.indexOfFirst { it.contains("FIRMA") || it.contains("RUHSAT SAHIBI") }
        val atc = h.indexOfFirst { it.startsWith("ATC KOD") }
        require(nm >= 0) { "İlaç adı sütunu bulunamadı" }
        val out = StringBuilder()
        var n = 0
        val seen = HashSet<String>()
        for (r in rows.drop(hi + 1)) {
            val raw = r.getOrNull(bc)?.trim() ?: continue
            val plain = if (raw.contains('E', true)) runCatching { java.math.BigDecimal(raw).toPlainString() }.getOrDefault(raw) else raw
            val b = plain.substringBefore('.').filter { it.isDigit() }
            if (b.length < 8 || !seen.add(b)) continue
            val name = clean(r.getOrNull(nm)); if (name.isEmpty()) continue
            out.append(b.trimStart('0')).append('\t').append(name).append('\t')
                .append(clean(r.getOrNull(ing))).append('\t').append(clean(r.getOrNull(co))).append('\t').append(clean(r.getOrNull(atc))).append('\n')
            n++
        }
        require(n > 0) { "Listede ilaç bulunamadı" }
        file(ctx).writeText(out.toString())
        cache = null
        return n
    }

    const val TITCK_PAGE = "https://titck.gov.tr/dinamikmodul/85"
    const val GITHUB_TSV = "https://raw.githubusercontent.com/lViRTuSl/AKLIMDA/main/data/ilac_listesi.tsv"

    private fun open(url: String): java.net.HttpURLConnection =
        (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 120_000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) AKLIMDA")
        }

    /** TİTCK "Ruhsatlı Beşeri Tıbbi Ürünler Listesi" sayfasındaki en güncel Excel'i indirip yükler. */
    fun downloadFromTitck(ctx: Context): Int {
        val html = open(TITCK_PAGE).inputStream.bufferedReader().use { it.readText() }
        val link = Regex("href=\"([^\"]+?/storage/[^\"]+?\\.xlsx)\"", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
            ?: error("TİTCK sayfasında liste bulunamadı")
        val url = (if (link.startsWith("http")) link else "https://titck.gov.tr" + link).replace("://www.", "://")
        return open(url).inputStream.use { import(ctx, it, "titck.xlsx") }
    }

    /** Yedek kaynak: GitHub deposundaki (her hafta otomatik güncellenen) liste. */
    fun downloadFromGithub(ctx: Context): Int {
        val text = open(GITHUB_TSV).inputStream.bufferedReader().use { it.readText() }
        val n = text.lineSequence().count { it.split('\t').size >= 4 }
        require(n > 1000) { "GitHub listesi geçersiz" }
        file(ctx).writeText(text)
        cache = null
        return n
    }

    /** Önce TİTCK, olmazsa GitHub. Kaynak adı ve kayıt sayısını döndürür. */
    fun update(ctx: Context): Pair<String, Int> =
        try { "TİTCK" to downloadFromTitck(ctx) }
        catch (e: Exception) { "GitHub" to downloadFromGithub(ctx) }

    /** Liste yoksa veya 30 günden eskiyse arka planda günceller. */
    fun updateIfStale(ctx: Context) {
        val age = System.currentTimeMillis() - updatedAt(ctx)
        if (count(ctx) > 0 && age < 30L * 86_400_000) return
        runCatching { update(ctx) }
    }

    /** İlacın ATC kodunu barkod, tam ad veya etkin maddeden bulur (yoksa boş). */
    fun findAtc(ctx: Context, name: String, ingredient: String, barcode: String): String {
        val m = load(ctx)
        if (barcode.isNotBlank()) byBarcode(ctx, barcode)?.atc?.takeIf { it.isNotBlank() }?.let { return it }
        val tr = java.util.Locale.forLanguageTag("tr-TR")
        val n = name.uppercase(tr).trim()
        if (n.length >= 3) m.values.firstOrNull { it.name.uppercase(tr) == n }?.atc?.takeIf { it.isNotBlank() }?.let { return it }
        val ing = ingredient.lowercase(tr).trim()
        if (ing.length >= 4) m.values.firstOrNull { it.ingredient.lowercase(tr) == ing && it.atc.isNotBlank() }?.let { return it.atc }
        if (n.length >= 4) m.values.firstOrNull { it.name.uppercase(tr).startsWith(n.substringBefore(' ') + " ") && it.atc.isNotBlank() }?.let { return it.atc }
        return ""
    }

    /** ATC koduna göre kategori. */
    fun categoryOf(atc: String): MedCategory? {
        val a = atc.uppercase()
        return when {
            a.startsWith("G03A") -> MedCategory.CONTRACEPTIVE
            a.startsWith("G03") || a.startsWith("H03") || a.startsWith("G02") -> MedCategory.HORMONAL
            a.startsWith("J01") -> MedCategory.ANTIBIOTIC
            a.startsWith("J02") || a.startsWith("D01") || a.startsWith("G01") -> MedCategory.ANTIFUNGAL
            a.startsWith("M01") || a.startsWith("N02") -> MedCategory.PAIN
            a.startsWith("A03") -> MedCategory.SPASM
            a.startsWith("A11") -> MedCategory.VITAMIN
            a.startsWith("A12") || a.startsWith("B03") -> MedCategory.MINERAL
            a.startsWith("R06") -> MedCategory.ALLERGY
            a.startsWith("A02") || a.startsWith("A04") || a.startsWith("A06") || a.startsWith("A07") -> MedCategory.STOMACH
            a.startsWith("N05") || a.startsWith("N06") || a.startsWith("N03") -> MedCategory.PSYCH
            a.startsWith("A10") || a.startsWith("C") || a.startsWith("R03") || a.startsWith("B01") -> MedCategory.CHRONIC
            else -> null
        }
    }

    private fun clean(s: String?) = (s ?: "").replace('\t', ' ').replace('\n', ' ').trim()

    private fun norm(s: String) = s.uppercase(java.util.Locale.forLanguageTag("tr-TR"))
        .replace('İ', 'I').replace('Ş', 'S').replace('Ğ', 'G').replace('Ü', 'U').replace('Ö', 'O').replace('Ç', 'C').trim()

    private fun readCsv(text: String): List<List<String>> {
        val sep = if (text.lineSequence().take(5).any { it.count { c -> c == '\t' } > 1 }) '\t'
            else if (text.lineSequence().take(5).any { it.count { c -> c == ';' } > 1 }) ';' else ','
        return text.lines().map { line ->
            val out = mutableListOf<String>(); val cur = StringBuilder(); var q = false
            for (c in line) when {
                c == '"' -> q = !q
                c == sep && !q -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            out += cur.toString(); out
        }
    }

    /** Minimal .xlsx okuyucu (ilk çalışma sayfası, paylaşılan metinler ve satır içi metin). */
    private fun readXlsx(bytes: ByteArray): List<List<String>> {
        var shared: ByteArray? = null
        var sheet: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                when {
                    e.name == "xl/sharedStrings.xml" -> shared = z.readBytes()
                    e.name == "xl/worksheets/sheet1.xml" -> sheet = z.readBytes()
                    sheet == null && e.name.startsWith("xl/worksheets/sheet") && e.name.endsWith(".xml") -> sheet = z.readBytes()
                }
                e = z.nextEntry
            }
        }
        val strings = mutableListOf<String>()
        shared?.let { b ->
            val p = XmlPullParserFactory.newInstance().newPullParser(); p.setInput(ByteArrayInputStream(b), "UTF-8")
            val cur = StringBuilder(); var inT = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                when (p.eventType) {
                    XmlPullParser.START_TAG -> if (p.name == "si") cur.clear() else if (p.name == "t") inT = true
                    XmlPullParser.TEXT -> if (inT) cur.append(p.text)
                    XmlPullParser.END_TAG -> if (p.name == "t") inT = false else if (p.name == "si") strings += cur.toString()
                }
            }
        }
        val rows = mutableListOf<List<String>>()
        val sb = sheet ?: return rows
        val p = XmlPullParserFactory.newInstance().newPullParser(); p.setInput(ByteArrayInputStream(sb), "UTF-8")
        var row = ArrayList<String>()
        var col = 0; var type = ""; val v = StringBuilder(); var inV = false
        fun colIndex(ref: String): Int { var n = 0; for (ch in ref) { if (!ch.isLetter()) break; n = n * 26 + (ch.uppercaseChar() - 'A' + 1) }; return n - 1 }
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> row = ArrayList()
                    "c" -> { col = p.getAttributeValue(null, "r")?.let { colIndex(it) } ?: row.size; type = p.getAttributeValue(null, "t") ?: ""; v.clear() }
                    "v", "t" -> inV = true
                }
                XmlPullParser.TEXT -> if (inV) v.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> inV = false
                    "c" -> {
                        val text = if (type == "s") strings.getOrElse(v.toString().trim().toIntOrNull() ?: -1) { "" } else v.toString()
                        while (row.size < col) row += ""
                        if (row.size == col) row += text else row[col] = text
                    }
                    "row" -> rows += row
                }
            }
        }
        return rows
    }
}
