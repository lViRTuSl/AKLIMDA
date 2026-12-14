package com.virtus.remens.report

import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.virtus.remens.data.AppData
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import java.io.File
import java.time.LocalDate

/** Doktora götürülecek PDF raporu. */
object PdfReport {

    private class Writer(val doc: PdfDocument) {
        private val w = 595; private val h = 842; private val m = 40f
        private var page: PdfDocument.Page? = null
        private var y = 0f
        private var n = 0
        val title = Paint().apply { textSize = 18f; isFakeBoldText = true; color = Color.rgb(166, 30, 77) }
        val head = Paint().apply { textSize = 13f; isFakeBoldText = true; color = Color.rgb(40, 40, 40) }
        val body = Paint().apply { textSize = 10.5f; color = Color.rgb(50, 50, 50) }
        val small = Paint().apply { textSize = 8.5f; color = Color.GRAY }

        private fun newPage() {
            page?.let { doc.finishPage(it) }
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create())
            y = m
            page!!.canvas.drawText(tf("AKLIMDA sağlık raporu · sayfa {0}", n), m, h - 20f, small)
        }

        fun line(text: String, p: Paint = body, gap: Float = 4f) {
            if (page == null) newPage()
            // satır kaydırma
            val maxW = w - 2 * m
            var rest = text
            while (rest.isNotEmpty()) {
                var cut = p.breakText(rest, true, maxW, null)
                if (cut < rest.length) {
                    val sp = rest.lastIndexOf(' ', cut)
                    if (sp > 0) cut = sp
                }
                val part = rest.substring(0, cut)
                if (y + p.textSize > h - 40) newPage()
                y += p.textSize
                page!!.canvas.drawText(part, m, y, p)
                y += gap
                rest = rest.substring(cut).trimStart()
            }
        }

        fun space(px: Float = 8f) { y += px }
        /** Sağ üst köşeye görsel (ilk sayfa QR). */
        fun corner(b: android.graphics.Bitmap, size: Float) {
            if (page == null) newPage()
            page!!.canvas.drawBitmap(b, null, android.graphics.RectF(w - m - size, m - 8f, w - m, m - 8f + size), null)
        }
        fun finish() { page?.let { doc.finishPage(it) } }
    }

    fun create(ctx: Context, d: AppData, months: Int): File {
        val info = CycleEngine.analyze(d)
        val today = LocalDate.now()
        val from = today.minusMonths(months.toLong())
        val doc = PdfDocument()
        val wr = Writer(doc)
        val s = d.settings

        runCatching { wr.corner(qr(summaryText(d), 300), 92f) }
        wr.line(com.virtus.remens.data.L.brand + " · " + t("Sağlık Raporu"), wr.title, 6f)
        wr.line(tf("Oluşturma: {0} · Kapsam: son {1} ay ({2} – {3})", today, months, from, today), wr.small)
        wr.line(t("Bu rapor kullanıcının kendi kayıtlarından oluşturulmuştur; tanı amacı taşımaz."), wr.small)
        wr.space()
        wr.line(t("Profil"), wr.head)
        wr.line(tf("Ad: {0} · Doğum yılı: {1} · Mod: {2}", s.name.ifBlank { "-" }, if (s.birthYear > 0) s.birthYear else "-", s.goal.label))
        if (s.allergies.isNotEmpty()) wr.line("Alerjiler: ${s.allergies.joinToString()}")
        val e = d.emergency
        if (e.bloodType.isNotBlank() || e.conditions.isNotBlank()) wr.line(tf("Kan grubu: {0} · Bilinen durumlar: {1}", e.bloodType.ifBlank { "-" }, e.conditions.ifBlank { "-" }))
        wr.space()

        if (s.cycleOn) wr.line(t("Döngü özeti"), wr.head)
        if (!s.cycleOn) { } else if (info.hasData) {
            wr.line(tf("Ortalama döngü: {0} gün (±{1}) · Ortalama regl: {2} gün · Kayıtlı döngü: {3}", "%.1f".format(info.avgCycle), "%.1f".format(info.sd), info.avgPeriod, info.cycleLengths.size))
            wr.line(tf("Son regl başlangıcı: {0} · Tahmini sonraki: {1} (±{2} gün) · Ovulasyon: {3} ({4})", info.lastStart, info.nextStart, info.rangeDays, info.ovulation, com.virtus.remens.data.L.t(info.ovulationSource)))
        } else wr.line(t("Döngü verisi yok."))
        val periods = if (!s.cycleOn) emptyList() else d.periods.filter { !LocalDate.parse(it.start).isBefore(from) }.sortedBy { it.start }
        if (periods.isNotEmpty()) {
            wr.space(4f)
            wr.line(t("Regl kayıtları (başlangıç → bitiş, süre, döngü):"), wr.body)
            val all = CycleEngine.starts(d)
            periods.forEach { p ->
                val st = LocalDate.parse(p.start)
                val en = CycleEngine.periodEnd(p, d, info.avgPeriod, today)
                val idx = all.indexOf(st)
                val cyc = if (idx >= 0 && idx < all.size - 1) tf("{0} gün", CycleEngine.between(st, all[idx + 1])) else "-"
                val logs = (0..9).mapNotNull { d.logs[st.plusDays(it.toLong()).toString()] }
                val maxPain = logs.maxOfOrNull { it.pain } ?: 0
                val maxFlow = logs.maxOfOrNull { it.flow } ?: 0
                wr.line(tf("• {0} → {1} · {2} gün · döngü {3} · en yoğun akış {4}/5 · en yüksek ağrı {5}/10", p.start, en, CycleEngine.between(st, en) + 1, cyc, maxFlow, maxPain))
            }
        }
        wr.space()

        val alerts = CycleEngine.alerts(d, info)
        if (alerts.isNotEmpty()) {
            wr.line(t("Dikkat edilmesi gereken bulgular"), wr.head)
            alerts.forEach { wr.line("• ${it.title}: ${it.text}") }
            wr.space()
        }

        val periodLogs = d.logs.values.filter { !LocalDate.parse(it.date).isBefore(from) }
        wr.line(t("Semptomlar (gün sayısı)"), wr.head)
        val sym = HashMap<String, Int>()
        periodLogs.forEach { l -> l.symptoms.forEach { sym[it] = (sym[it] ?: 0) + 1 } }
        wr.line(sym.toList().sortedByDescending { it.second }.take(20).joinToString { "${com.virtus.remens.data.L.t(it.first)} (${it.second})" }.ifBlank { t("Kayıt yok") })
        val moods = HashMap<String, Int>()
        periodLogs.forEach { l -> l.moods.forEach { moods[it] = (moods[it] ?: 0) + 1 } }
        if (moods.isNotEmpty()) wr.line(t("Ruh hali: ") + moods.toList().sortedByDescending { it.second }.take(12).joinToString { "${com.virtus.remens.data.L.t(it.first)} (${it.second})" })
        CycleEngine.insights(d, info).forEach { wr.line("• ${it}") }
        val pats = com.virtus.remens.domain.Patterns.find(d) .map { it.text } + com.virtus.remens.domain.Patterns.lifestyle(d)
        if (pats.isNotEmpty()) { wr.space(4f); wr.line(t("Tekrarlayan örüntüler"), wr.head); pats.forEach { wr.line("• $it") } }
        if (s.goal == com.virtus.remens.data.Goal.PREGNANT) CycleEngine.pregnancyWeek(d)?.let { w ->
            wr.space(4f); wr.line(t("Gebelik"), wr.head)
            wr.line(tf("{0}. hafta {1}. gün · Tahmini doğum: {2}", w.first, w.second, CycleEngine.dueDate(d) ?: "-"))
            com.virtus.remens.domain.Pregnancy.visits.forEach { v -> wr.line("${if (v.id in s.pregDone) "✓" else "○"} ${v.title} (${v.from}–${v.to})") }
        }
        if (s.goal == com.virtus.remens.data.Goal.PERIMENOPAUSE) {
            val mp = com.virtus.remens.domain.Menopause.summary(d)
            wr.space(4f); wr.line(t("Menopoz geçişi"), wr.head)
            wr.line(tf("Son reglden bu yana: {0} gün · Sıcak basması: günde {1} · Gece terlemesi (7 gün): {2}", mp.daysSinceLast ?: "-", "%.1f".format(mp.flashesWeek), mp.sweatNights))
            if (mp.postMenoBleed) wr.line("‼ " + t("12 ay aradan sonra kanama kaydı var."))
        }
        if (s.gender == "male") {
            val sc = com.virtus.remens.domain.Screenings.status(s)
            if (sc.isNotEmpty()) { wr.space(4f); wr.line(t("Sağlık taramaları"), wr.head); sc.forEach { wr.line("${if (it.due) "○" else "✓"} ${it.s.title}") } }
        }
        wr.space()

        wr.line(t("İlaçlar ve takviyeler"), wr.head)
        val active = d.meds.filter { it.active }
        if (active.isEmpty()) wr.line(t("Kayıtlı ilaç yok."))
        active.forEach { m ->
            val plan = if (m.type == com.virtus.remens.data.ScheduleType.PRN) t("gerektiğinde") else "${m.type.label}: ${m.times.joinToString()}"
            val prnCount = d.doses.count { it.medId == m.id && !LocalDate.parse(it.date).isBefore(from) && it.status == com.virtus.remens.data.DoseStatus.TAKEN }
            wr.line(tf("• {0}{1} ({2}) · {3} · {4} · dönemde alınan: {5}", m.name, if (m.strength.isNotBlank()) " ${m.strength}" else "", m.ingredient.ifBlank { "-" }, m.doseText, plan, prnCount))
        }
        MedEngine.adherence(d, info, 30)?.let { wr.line(tf("Son 30 gün ilaç uyumu: %{0}", it)) }
        MedEngine.warnings(d).filter { it.level >= 1 }.sortedByDescending { it.level }.forEach { wr.line((if (it.level >= 3) "‼ " else "⚠ ") + "${it.title}: ${it.text}") }
        active.filter { it.rxUntil.isNotBlank() }.forEach { wr.line(tf("Reçete bitişi – {0}: {1}", it.name, it.rxUntil)) }
        wr.space()

        val bp = periodLogs.filter { it.sys != null }.sortedBy { it.date }.takeLast(10)
        val wt = periodLogs.filter { it.weight != null }.sortedBy { it.date }
        if (bp.isNotEmpty() || wt.isNotEmpty()) {
            wr.line(t("Vital bulgular"), wr.head)
            bp.forEach { wr.line(tf("• {0}: {1}/{2} mmHg{3}", it.date, it.sys, it.dia, it.pulse?.let { p -> tf(", nabız {0}", p) } ?: "")) }
            if (wt.isNotEmpty()) wr.line(tf("Kilo: {0} kg ({1}) → {2} kg ({3})", wt.first().weight, wt.first().date, wt.last().weight, wt.last().date))
            wr.space()
        }
        val labs = d.labs.filter { !LocalDate.parse(it.date).isBefore(from) }.sortedBy { it.date }
        if (labs.isNotEmpty()) {
            wr.line(t("Tahliller"), wr.head)
            labs.forEach { r -> wr.line(tf("• {0} {1}: {2} {3} (ref {4}–{5})", r.date, r.name, r.value, r.unit, r.low ?: "-", r.high ?: "-")) }
        }
        wr.finish()

        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, "AKLIMDA_rapor_${today}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return f
    }

    /** QR için kısa, okunabilir özet (≈1000 karakter sınırı). */
    fun summaryText(d: AppData): String {
        val s = d.settings
        val info = CycleEngine.analyze(d)
        val sb = StringBuilder()
        sb.append(com.virtus.remens.data.L.brand).append(" · ").append(LocalDate.now()).append('\n')
        if (s.birthYear > 0) sb.append(t("Doğum yılı")).append(": ").append(s.birthYear).append('\n')
        if (s.allergies.isNotEmpty()) sb.append(t("Alerjiler")).append(": ").append(s.allergies.joinToString()).append('\n')
        if (d.emergency.bloodType.isNotBlank()) sb.append(t("Kan grubu")).append(": ").append(d.emergency.bloodType).append('\n')
        if (s.cycleOn && s.goal == com.virtus.remens.data.Goal.PREGNANT) CycleEngine.pregnancyWeek(d)?.let { sb.append(tf("Gebelik: {0}. hafta", it.first)).append('\n') }
        else if (s.cycleOn && info.hasData) sb.append(tf("SAT: {0} · Döngü ort. {1} gün", info.lastStart, "%.0f".format(info.avgCycle))).append('\n')
        val meds = d.meds.filter { it.active }
        if (meds.isNotEmpty()) {
            sb.append(t("İlaçlar")).append(":\n")
            meds.take(12).forEach { m -> sb.append("- ").append(m.name.take(40)).append(if (m.ingredient.isNotBlank()) " (${m.ingredient.take(30)})" else "").append(" ").append(m.doseText.take(20)).append('\n') }
        }
        MedEngine.warnings(d).filter { it.level >= 2 }.take(3).forEach { sb.append("! ").append(it.title).append('\n') }
        val sym = d.logs.values.filter { LocalDate.parse(it.date).isAfter(LocalDate.now().minusMonths(3)) }.flatMap { it.symptoms }.groupingBy { it }.eachCount()
            .toList().sortedByDescending { it.second }.take(5)
        if (sym.isNotEmpty()) sb.append(t("Sık belirtiler")).append(": ").append(sym.joinToString { "${t(it.first)} (${it.second})" }).append('\n')
        return sb.toString().take(1100)
    }

    /** ZXing ile QR bitmap. */
    fun qr(text: String, size: Int): android.graphics.Bitmap {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
            mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8", com.google.zxing.EncodeHintType.MARGIN to 1))
        val px = IntArray(size * size) { i -> if (m[i % size, i / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        return android.graphics.Bitmap.createBitmap(px, size, size, android.graphics.Bitmap.Config.ARGB_8888)
    }

    fun share(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, t("Raporu paylaş")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
