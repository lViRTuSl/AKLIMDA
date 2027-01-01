package com.virtus.remens.ui

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.virtus.remens.data.AppData
import com.virtus.remens.data.DayLog
import com.virtus.remens.data.Goal
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.Actions
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.domain.Menopause
import com.virtus.remens.domain.Patterns
import com.virtus.remens.domain.Pregnancy
import com.virtus.remens.domain.Voice
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
private fun GlassCard(colors: List<Color>, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(colors)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    }
}

/** Gebelik: bebek boyutu ve doğum öncesi kontrol takvimi. */
@Composable
fun PregnancyExtras(data: AppData) {
    val w = CycleEngine.pregnancyWeek(data)?.first ?: return
    GlassCard(listOf(Color(0xFF7950F2), Color(0xFFE599F7))) {
        Text(tf("{0}. trimester", Pregnancy.trimester(w)), style = MaterialTheme.typography.labelLarge)
        Pregnancy.size(w)?.let { Text(it, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        val left = 40 - w
        if (left > 0) Text(tf("Doğuma yaklaşık {0} hafta", left), style = MaterialTheme.typography.bodyMedium)
    }
    Section("🗓️ " + t("Doğum öncesi kontroller")) {
        Pregnancy.visits.forEach { v ->
            val done = v.id in data.settings.pregDone
            val state = when { done -> "✅"; w in v.from..v.to -> "🔔"; w > v.to -> "⚠️"; else -> "⏳" }
            Row(Modifier.fillMaxWidth().clickable {
                Actions.settings { it.copy(pregDone = if (done) it.pregDone - v.id else it.pregDone + v.id) }
            }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(state, Modifier.width(32.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.title, fontWeight = if (w in v.from..v.to && !done) FontWeight.Bold else FontWeight.Normal)
                    Text(tf("{0}–{1}. hafta", v.from, v.to), style = MaterialTheme.typography.labelSmall)
                }
                Checkbox(checked = done, onCheckedChange = null)
            }
        }
        Text(t("Takvim T.C. Sağlık Bakanlığı doğum öncesi bakım rehberine göre özetlenmiştir; hekiminin planı esastır."), style = MaterialTheme.typography.labelSmall)
    }
}

/** Menopoz: sıcak basması eğilimi, son regl, uyku. */
@Composable
fun MenopauseCard(data: AppData, onLog: () -> Unit) {
    val m = Menopause.summary(data)
    GlassCard(listOf(Color(0xFF0B7285), Color(0xFF66D9E8))) {
        Text("🌙 " + t("Menopoz geçişi"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        m.daysSinceLast?.let {
            Text(tf("Son reglden bu yana {0} gün", it), style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress = { (it / 365f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Color.White, trackColor = Color.White.copy(alpha = 0.3f))
            Text(if (it >= 365) t("12 aydır regl olmadın: menopoz dönemi kabul edilir.") else tf("12 ay regl olmadığında menopoz kabul edilir ({0} gün kaldı).", 365 - it), style = MaterialTheme.typography.bodySmall)
        }
        val trend = when {
            m.flashesWeek == 0.0 && m.flashesPrev == 0.0 -> t("Bu hafta sıcak basması kaydı yok")
            m.flashesWeek < m.flashesPrev -> tf("Sıcak basması: günde {0} (geçen hafta {1}) ↓", "%.1f".format(m.flashesWeek), "%.1f".format(m.flashesPrev))
            else -> tf("Sıcak basması: günde {0} (geçen hafta {1}) ↑", "%.1f".format(m.flashesWeek), "%.1f".format(m.flashesPrev))
        }
        Text("🔥 $trend")
        if (m.sweatNights > 0) Text("💦 " + tf("Bu hafta {0} gece terlemesi", m.sweatNights))
        m.sleepAvg?.let { Text("😴 " + tf("Uyku kalitesi ort. {0}/5", "%.1f".format(it))) }
        FilledTonalButton(onClick = onLog) { Text(t("Bugünü kaydet")) }
    }
    if (m.postMenoBleed) AlertCard(3, t("Menopoz sonrası kanama"), t("12 ay aradan sonra kanama kaydın var. Bu durum mutlaka hekim tarafından değerlendirilmelidir."))
}

@Composable
fun MenopauseLogSection(l: DayLog, onChange: (DayLog) -> Unit) {
    Section("🌙 " + t("Menopoz belirtileri")) {
        Stepper(t("Sıcak basması (kez)"), l.hotFlashes, 0..50) { onChange(l.copy(hotFlashes = it)) }
        Text(t("Gece terlemesi"))
        SingleChips(listOf(0 to t("Yok"), 1 to t("Hafif"), 2 to t("Orta"), 3 to t("Şiddetli")), l.nightSweat) { onChange(l.copy(nightSweat = it)) }
        Text(t("Uyku kalitesi"))
        SingleChips(listOf(1 to "😫", 2 to "😕", 3 to "😐", 4 to "🙂", 5 to "😴"), l.sleepQ) { onChange(l.copy(sleepQ = it)) }
    }
}

/** Kişisel örüntüler (+ isteğe bağlı Nano yorumu). */
@Composable
fun PatternsCard(data: AppData, max: Int = 3) {
    val pats = remember(data.logs.size, data.periods.size) { Patterns.find(data) }
    val life = remember(data.logs.size) { Patterns.lifestyle(data) }
    if (pats.isEmpty() && life.isEmpty()) return
    val scope = rememberCoroutineScope()
    var ai by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Section("🔍 " + t("Senin örüntülerin"), accent = Pal.luteal) {
        pats.take(max).forEach { Text("• " + it.text) }
        life.take(2).forEach { Text("• $it") }
        if (com.virtus.remens.ai.Nano.ready()) {
            if (ai.isNotBlank()) Text("✨ $ai", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            else TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    ai = com.virtus.remens.ai.Nano.ask("Kullanıcının döngü örüntüleri: " + (pats.map { it.text } + life).joinToString("; ") +
                        ". Türkçe, en fazla 3 kısa cümleyle pratik öneri ver. Tanı koyma, ilaç önerme.", maxTokens = 160, temp = 0.3f) ?: t("Şu an yorumlanamadı.")
                    busy = false
                }
            }) { Text(if (busy) t("Düşünüyor…") else "✨ " + t("Yapay zekâ ile yorumla")) }
        }
        Text(t("Örüntüler en az 3 döngülük kayıttan hesaplanır; tanı değildir."), style = MaterialTheme.typography.labelSmall)
    }
}

/** Eczane hatırlatma kartı: stok veya reçete bitiyor. */
@Composable
fun PharmacyCard(data: AppData) {
    val ctx = LocalContext.current
    val info = CycleEngine.analyze(data)
    val today = LocalDate.now()
    val items = data.meds.filter { it.active }.mapNotNull { m ->
        val left = MedEngine.stockDaysLeft(m, info)
        val rx = m.rxUntil.toDate()?.let { CycleEngine.between(today, it) }
        when {
            rx != null && rx in 0..7 -> "📄 " + tf("{0}: reçete {1} gün içinde bitiyor", m.name, rx)
            left != null && left <= 7 -> "📦 " + tf("{0}: ~{1} günlük kaldı", m.name, left)
            else -> null
        }
    }
    if (items.isEmpty()) return
    Section("🛒 " + t("Eczaneye uğra"), accent = Pal.warn) {
        items.forEach { Text(it) }
        OutlinedButton(onClick = {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(t("nöbetçi eczane"))))) }
        }) { Text("🗺️ " + t("Yakın eczane")) }
    }
}

/** Sesle kayıt: konuş → (Nano/kurallar) → onayla → kaydet. */
@Composable
fun VoiceButton() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var parsed by remember { mutableStateOf<Voice.Parsed?>(null) }
    var busy by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return@rememberLauncherForActivityResult
        busy = true
        scope.launch { parsed = Voice.parse(Repo.data.value, text); busy = false }
    }
    AssistChip(onClick = {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (com.virtus.remens.data.L.en) "en-US" else "tr-TR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, t("Örn: \"Başım ağrıyor, parol içtim, 2 bardak su\""))
        try { launcher.launch(i) } catch (e: Exception) { Toast.makeText(ctx, t("Ses tanıma bu cihazda yok"), Toast.LENGTH_SHORT).show() }
    }, label = { Text(if (busy) t("Anlaşılıyor…") else "🎙️ " + t("Sesle kaydet")) })
    parsed?.let { p ->
        AlertDialog(onDismissRequest = { parsed = null },
            title = { Text(t("Bunları kaydedeyim mi?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("“${p.note}”", style = MaterialTheme.typography.bodySmall)
                    if (p.empty) Text(t("Anlaşılan bir kayıt yok; cümle günlüğe not olarak eklenecek."))
                    p.lines(Repo.data.value).forEach { Text(it) }
                }
            },
            confirmButton = { Button(onClick = { Voice.apply(p); parsed = null; Toast.makeText(ctx, t("Kaydedildi"), Toast.LENGTH_SHORT).show() }) { Text(t("Kaydet")) } },
            dismissButton = { TextButton(onClick = { parsed = null }) { Text(t("İptal")) } })
    }
}

/** Doktora QR: telefon kamerasıyla okunabilen kısa özet. */
@Composable
fun QrDialog(onDismiss: () -> Unit) {
    val text = remember { com.virtus.remens.report.PdfReport.summaryText(Repo.data.value) }
    val bmp = remember(text) { com.virtus.remens.report.PdfReport.qr(text, 720) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(t("Doktora göster")) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(bmp.asImageBitmap(), null, Modifier.size(260.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(8.dp))
                Text(t("Hekim telefon kamerasıyla okutunca özet metni görür. İnternet gerekmez, veri bir sunucuya gitmez."), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Kapat")) } })
}
