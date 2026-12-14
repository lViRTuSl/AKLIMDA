package com.virtus.remens.ui

import androidx.compose.runtime.collectAsState
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.virtus.remens.assistant.Assistant
import com.virtus.remens.data.AppData
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.Actions
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.edu.Edu
import com.virtus.remens.health.HealthSync
import com.virtus.remens.importer.Importer
import com.virtus.remens.data.PeriodRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ---------------- Profiller ----------------
@Composable
fun ProfilesSection(nav: Nav) {
    val ctx = LocalContext.current
    val idx by Repo.profiles.collectAsStateWithLifecycle()
    var add by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<String?>(null) }
    Section(t("Profiller")) {
        Text(t("Aynı cihazda birden fazla kişi (ör. anne ve kızı) ayrı, şifreli verilerle kullanabilir. Hatırlatmalar tüm profiller için çalışır."), style = MaterialTheme.typography.bodySmall)
        idx.list.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((if (p.id == idx.active) "● " else "○ ") + p.name, Modifier.weight(1f).clickable {
                    if (p.id != idx.active) {
                        Repo.switchTo(p.id)
                        (ctx as? MainActivity)?.lockIfNeeded()
                    }
                }, fontWeight = if (p.id == idx.active) FontWeight.Bold else FontWeight.Normal)
                if (p.id != "main") TextButton(onClick = { del = p.id }) { Text(t("Sil")) }
            }
        }
        OutlinedButton(onClick = { add = true }) { Text(t("+ Profil ekle")) }
    }
    if (add) AlertDialog(
        onDismissRequest = { add = false }, title = { Text(t("Yeni profil")) },
        text = { TextF(t("Ad"), name) { name = it } },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
            val id = Repo.addProfile(name.trim()); Repo.switchTo(id); add = false; name = ""
        }) { Text(t("Oluştur")) } },
        dismissButton = { TextButton(onClick = { add = false }) { Text(t("Vazgeç")) } }
    )
    del?.let { id ->
        AlertDialog(
            onDismissRequest = { del = null }, title = { Text(t("Profil silinsin mi?")) },
            text = { Text(tf("{0} profilinin tüm verileri kalıcı olarak silinir.", Repo.nameOf(id))) },
            confirmButton = { TextButton(onClick = { Repo.deleteProfile(id); del = null }) { Text(t("Sil"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { del = null }) { Text(t("Vazgeç")) } }
        )
    }
}

// ---------------- Health Connect ----------------
@Composable
fun HealthConnectSection(data: AppData) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = data.settings
    var msg by remember { mutableStateOf("") }
    val status = remember { HealthSync.status(ctx) }
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isNotEmpty()) {
            Actions.settings { it.copy(healthConnect = true) }
            scope.launch { msg = runCatching { HealthSync.sync(ctx) }.getOrElse { t("Eşitleme hatası: ") + (it.message ?: "") } }
        } else msg = t("İzin verilmedi.")
    }
    Section(t("Health Connect")) {
        Text(t("Adım, uyku, kilo ve nabız verilerini Samsung Health, Google Fit, Fitbit, Oura, Garmin gibi uygulamalardan alır; regl kayıtlarını iki yönlü eşitler."), style = MaterialTheme.typography.bodySmall)
        when (status) {
            HealthConnectClient.SDK_AVAILABLE -> {
                SwitchRow(t("Health Connect eşitleme"), s.healthConnect) { on ->
                    if (on) launcher.launch(HealthSync.permissions) else Actions.settings { it.copy(healthConnect = false) }
                }
                if (s.healthConnect) {
                    FilledTonalButton(onClick = {
                        msg = t("Eşitleniyor…")
                        scope.launch { msg = runCatching { HealthSync.sync(ctx) }.getOrElse { t("Eşitleme hatası: ") + (it.message ?: "") } }
                    }) { Text(t("Şimdi eşitle")) }
                    if (s.lastHealthSync > 0) Text(tf("Son eşitleme: {0}", java.time.Instant.ofEpochMilli(s.lastHealthSync).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().replace('T', ' ').take(16)),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                Text(t("Health Connect güncellemesi gerekiyor."))
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.google.android.apps.healthdata")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text(t("Play Store'da aç")) }
            }
            else -> Text(t("Bu cihazda Health Connect kullanılamıyor."))
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

// ---------------- Asistan ----------------
@Composable
fun AssistantScreen(data: AppData) {
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Pair<String, String>>() } // role(user/model), text
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val s = data.settings
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }
    fun ask(text: String) {
        if (text.isBlank() || busy) return
        msgs += "user" to text
        q = ""
        val local = Assistant.local(Repo.data.value, text)
        if (s.aiEnabled && s.aiKey.isNotBlank()) {
            busy = true
            val hist = msgs.dropLast(1).toList()
            scope.launch {
                val r = withContext(Dispatchers.IO) {
                    runCatching { Assistant.gemini(s.aiKey, s.aiModel, Repo.data.value, text, hist) }.getOrElse { t("Bağlantı kurulamadı.") + (local?.let { "\n\n${it}" } ?: "") }
                }
                msgs += "model" to r; busy = false
            }
        } else if (local == null && com.virtus.remens.ai.Nano.ready()) {
            busy = true
            scope.launch {
                val r = com.virtus.remens.assistant.Assistant.nano(Repo.data.value, text)
                msgs += "model" to (r ?: t("Cihazdaki yapay zekâ şu an yanıt veremedi. Biraz sonra tekrar dene."))
                busy = false
            }
        } else {
            msgs += "model" to (local ?: t("Bunu cihaz içi asistanla yanıtlayamıyorum. Şunları sorabilirsin: \"Reglim neden gecikti?\", \"Sonraki regl ne zaman?\", \"Ovulasyon ne zaman?\", \"Bugün hangi ilaçlarım var?\", \"Stoğu biten ilaç var mı?\", \"Ağrım ne zaman artıyor?\", \"Bir uyarı var mı?\". Daha geniş sorular için Ben > Asistan ayarlarından yapay zekâyı açabilirsin."))
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
            item {
                Text(if (s.aiEnabled && s.aiKey.isNotBlank()) t("Yapay zekâ açık: sorun ve anonim döngü özetin Google Gemini'ye gönderilir. Ad, not ve etiketler gönderilmez.")
                else if (com.virtus.remens.ai.Nano.ready()) t("Cihazdaki Gemini Nano yanıtlıyor: hiçbir veri telefondan çıkmaz.")
                else t("Cihaz içi asistan: yanıtlar yalnızca telefonundaki verilerden üretilir, internete bir şey gönderilmez."),
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(t("Sonraki regl ne zaman?"), t("Reglim neden gecikti?"), t("Ovulasyon ne zaman?"), t("Bugün hangi ilaçlarım var?"), t("Bir uyarı var mı?"), t("Ağrım ne zaman artıyor?"))
                        .forEach { s0 -> AssistChip(onClick = { ask(t(s0)) }, label = { Text(t(s0)) }) }
                }
            }
            items(msgs) { (role, text) ->
                val mine = role == "user"
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(
                        containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Text(text, Modifier.padding(12.dp))
                    }
                }
            }
            if (busy) item { Text(t("Düşünüyor…"), Modifier.padding(16.dp)) }
        }
        Text(t("Asistan tıbbi tanı koymaz. Acil durumda 112'yi ara."), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall)
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextF(t("Sorunu yaz"), q, Modifier.weight(1f)) { q = it }
            Button(onClick = { ask(q) }, enabled = !busy, modifier = Modifier.padding(start = 8.dp)) { Text(t("Sor")) }
        }
    }
}

@Composable
fun AssistantSettings(data: AppData) {
    val s = data.settings
    var key by remember(s.aiKey) { mutableStateOf(s.aiKey) }
    var model by remember(s.aiModel) { mutableStateOf(s.aiModel) }
    Section(t("Asistan ve yapay zekâ")) {
        NanoRow(s.nanoOn)
        SwitchRow(t("Yapay zekâ yanıtları (Gemini)"), s.aiEnabled, t("Kapalıyken asistan yalnızca cihaz içinde çalışır")) { on -> Actions.settings { it.copy(aiEnabled = on) } }
        if (s.aiEnabled) {
            TextF(t("Gemini API anahtarı"), key) { key = it.trim() }
            TextF(t("Model"), model) { model = it.trim() }
            Text(t("Anahtarı aistudio.google.com adresinden ücretsiz alabilirsin. Anahtar telefonda şifreli saklanır."), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { Actions.settings { it.copy(aiKey = key, aiModel = model.ifBlank { "gemini-2.5-flash" }) } }) { Text(t("Kaydet")) }
        }
    }
}

// ---------------- İçe aktarma ----------------
@Composable
fun ImportScreen(data: AppData) {
    val ctx = LocalContext.current
    var found by remember { mutableStateOf<List<PeriodRecord>?>(null) }
    var err by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: ""
                found = Importer.newOnly(data.periods, Importer.parse(text)); err = ""
            } catch (e: Exception) { err = t("Dosya okunamadı.") }
        }
    }
    Section(t("Başka uygulamadan regl geçmişi al")) {
        Text(t("Clue, Flo ve benzeri uygulamaların dışa aktarma dosyalarını (JSON) veya tarih içeren CSV/metin dosyalarını okuyabilir. CSV'de her satıra bir kanamalı gün ya da \"başlangıç, bitiş\" yazabilirsin."), style = MaterialTheme.typography.bodySmall)
        Text(t("Clue: Ayarlar > Verilerini dışa aktar. Flo: Ayarlar > Gizlilik > Verilerimi indir."), style = MaterialTheme.typography.bodySmall)
        Button(onClick = { launcher.launch(arrayOf("*/*")) }) { Text(t("Dosya seç")) }
        if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error)
        found?.let { f ->
            if (f.isEmpty()) Text(t("Yeni regl kaydı bulunamadı (mevcut kayıtlarla çakışanlar atlandı)."))
            else {
                Text(tf("{0} yeni regl bulundu: {1} – {2}", f.size, f.first().start, f.last().start), fontWeight = FontWeight.Medium)
                Button(onClick = {
                    Repo.update { it.copy(periods = it.periods + f) }
                    Toast.makeText(ctx, tf("{0} kayıt eklendi", f.size), Toast.LENGTH_SHORT).show()
                    found = null
                }) { Text(t("İçe aktar")) }
            }
        }
    }
}

// ---------------- Eğitim ----------------
@Composable
fun EduScreen() {
    var open by remember { mutableStateOf<String?>(null) }
    Column {
        val cyc = Repo.data.value.settings.cycleOn
        Edu.articles.filter { cyc || it.id in setOf("antibiotic", "exercise") }.forEach { a ->
            Section(a.title) {
                if (open == a.id) Text(a.body)
                TextButton(onClick = { open = if (open == a.id) null else a.id }) { Text(if (open == a.id) t("Kapat") else t("Oku")) }
            }
        }
        Text(t("Bu yazılar genel bilgilendirme amaçlıdır; tanı ve tedavi için hekimine danış."), Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------- Partner paylaşımı ----------------
@Composable
fun PartnerSection(data: AppData) {
    val ctx = LocalContext.current
    val s = data.settings
    val opts = listOf("period" to t("Regl tahmini"), "phase" to t("Faz ve öneri"), "mood" to t("Bugünkü ruh hali"), "pain" to t("Bugünkü ağrı"), "meds" to t("İlaç uyumu"), "pregnancy" to t("Gebelik haftası"))
        .filter { s.cycleOn || it.first in setOf("mood", "pain", "meds") }
    Section(t("Partner / aile ile paylaş")) {
        Text(t("Seçtiğin bilgilerden kısa bir özet oluşturur ve istediğin mesajlaşma uygulamasıyla gönderir. Sunucu kullanılmaz; ne paylaşılacağını sen seçersin."), style = MaterialTheme.typography.bodySmall)
        MultiChips(opts.map { it.second }, opts.filter { it.first in s.partnerFields }.map { it.second }.toSet()) { sel ->
            Actions.settings { it.copy(partnerFields = opts.filter { o -> o.second in sel }.map { o -> o.first }.toSet()) }
        }
        Button(onClick = {
            val text = partnerText(data)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), t("Paylaş")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text(t("Özeti paylaş")) }
    }
}

fun partnerText(d: AppData): String {
    val s = d.settings
    val info = CycleEngine.analyze(d)
    val f = s.partnerFields
    val log = d.logs[LocalDate.now().toString()]
    val lines = mutableListOf(tf("AKLIMDA özeti – {0}", LocalDate.now().long()))
    if ("period" in f && info.hasData) lines += when {
        info.inPeriod -> tf("Regl {0}. gün.", info.periodDay)
        info.lateDays > 0 -> tf("Regl {0} gün gecikti.", info.lateDays)
        else -> tf("Sonraki regl yaklaşık {0} ({1} gün sonra).", info.nextStart.short(), info.daysUntil)
    }
    if ("phase" in f && info.hasData) lines += "${info.phase.label}: ${info.phase.tip}"
    if ("mood" in f && log != null && log.moods.isNotEmpty()) lines += t("Bugünkü ruh hali:") + " " + log.moods.joinToString { t(it) }
    if ("pain" in f && log != null && log.pain > 0) lines += tf("Bugünkü ağrı: {0}/10", log.pain)
    if ("meds" in f) MedEngine.adherence(d, info, 7)?.let { lines += tf("Son 7 gün ilaç uyumu: %{0}", it) }
    if ("pregnancy" in f) CycleEngine.pregnancyWeek(d)?.let { if (s.goal == com.virtus.remens.data.Goal.PREGNANT) lines += tf("Gebelik: {0}. hafta {1}. gün", it.first, it.second) }
    return lines.joinToString(t("\n"))
}

// ---------------- Dil ----------------
@Composable
fun LanguageSection(data: AppData) {
    val ctx = LocalContext.current
    Section(t("Dil / Language")) {
        SingleChips(listOf("system" to t("Sistem"), "tr" to t("Türkçe"), "en" to t("English")), data.settings.lang) { v ->
            Actions.settings { it.copy(lang = v) }
            (ctx as? MainActivity)?.recreate()
        }
    }
}

// ---------------- Kullanma kılavuzu ----------------
@Composable
fun GuideScreen() {
    var open by remember { mutableStateOf<Int?>(0) }
    Column {
        Text(t("Bir konuya dokun, adımları gör."), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        val cyc = Repo.data.value.settings.cycleOn
        com.virtus.remens.edu.Guide.items.filter { cyc || it.icon !in setOf("🩸", "🔮") }.forEachIndexed { i, g ->
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clickable { open = if (open == i) null else i },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${g.icon}  ${g.title}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (open == i) "▲" else "▼", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (open == i) g.steps.forEachIndexed { n, st ->
                        Row(Modifier.padding(top = 8.dp)) {
                            Text("${n + 1}.", Modifier.padding(end = 8.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(st)
                        }
                    }
                }
            }
        }
        Text(DISCLAIMER, Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------- TİTCK ilaç listesi ----------------
@Composable
fun DrugListSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var count by remember { mutableStateOf(com.virtus.remens.data.DrugList.count(ctx)) }
    var msg by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            msg = t("Liste okunuyor…")
            scope.launch {
                msg = withContext(Dispatchers.IO) {
                    runCatching {
                        val n = ctx.contentResolver.openInputStream(uri)!!.use { com.virtus.remens.data.DrugList.import(ctx, it, uri.lastPathSegment ?: "") }
                        tf("{0} ilaç yüklendi.", n)
                    }.getOrElse { t("Liste okunamadı: ") + (it.message ?: "") }
                }
                count = com.virtus.remens.data.DrugList.count(ctx)
            }
        }
    }
    Section(t("İlaç listesi (TİTCK)")) {
        Text(t("Karekod okutunca ilacın internetsiz tanınması için TİTCK Ruhsatlı Beşeri Tıbbi Ürünler Listesi (yaklaşık 23.000 ürün, etkin maddeleriyle) kullanılır."), style = MaterialTheme.typography.bodySmall)
        Kv(t("Yüklü ilaç"), if (count > 0) "$count" else t("Yok"))
        val upd = com.virtus.remens.data.DrugList.updatedAt(ctx)
        if (upd > 0) Kv(t("Güncelleme"), java.time.Instant.ofEpochMilli(upd).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString())
        Text(t("Liste TİTCK'den otomatik indirilir ve 30 günde bir yenilenir. TİTCK'ye ulaşılamazsa GitHub'daki kopya kullanılır."), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                msg = t("İndiriliyor…")
                scope.launch {
                    msg = withContext(Dispatchers.IO) {
                        runCatching { com.virtus.remens.data.DrugList.update(ctx) }.fold(
                            { (src, n) -> tf("{0} kaynağından {1} ilaç yüklendi.", src, n) },
                            { t("İndirilemedi. İnternet bağlantını kontrol et ya da dosyadan yükle.") })
                    }
                    count = com.virtus.remens.data.DrugList.count(ctx)
                }
            }) { Text(t("Şimdi güncelle")) }
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text(t("Dosyadan yükle")) }
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

// ---------------- Tema seçici ----------------
@Composable
fun ThemePicker(current: String, onPick: (String) -> Unit) {
    val opts = THEMES.map { Triple(it.id, if (com.virtus.remens.data.L.en) it.nameEn else it.nameTr, it.swatch) } +
        Triple("system", t("Sistem"), listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opts.forEach { (id, name, sw) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(id) }) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(52.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.sweepGradient(sw + sw.first()))
                        .then(if (id == current) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape) else Modifier),
                    contentAlignment = Alignment.Center
                ) { if (id == current) Text("✓", color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold) }
                Text(name, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

// ---------------- Güncellemeler ----------------
@Composable
fun UpdateSection(data: AppData) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var avail by remember { mutableStateOf<com.virtus.remens.data.Updater.Info?>(null) }
    var busy by remember { mutableStateOf(false) }
    Section(t("Güncellemeler")) {
        Kv(t("Sürüm"), com.virtus.remens.BuildConfig.VERSION_NAME)
        SwitchRow(t("Otomatik güncelleme"), data.settings.autoUpdate, t("Yeni sürüm GitHub'da yayımlanınca indirilir, kurulum için onayın istenir")) { on -> Actions.settings { it.copy(autoUpdate = on) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !busy, onClick = {
                busy = true; msg = t("Kontrol ediliyor…")
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { com.virtus.remens.data.Updater.check() } }
                    avail = r.getOrNull()
                    msg = when { r.isFailure -> t("Sunucuya ulaşılamadı."); avail == null -> t("Uygulama güncel."); else -> tf("Yeni sürüm: {0}", avail!!.versionName) }
                    busy = false
                }
            }) { Text(t("Şimdi kontrol et")) }
            avail?.let { info -> Button(enabled = !busy, onClick = { startUpdate(ctx, scope, info) { msg = it } }) { Text(t("Güncelle")) } }
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

fun startUpdate(ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, info: com.virtus.remens.data.Updater.Info, status: (String) -> Unit) {
    if (!com.virtus.remens.data.Updater.canInstall(ctx)) {
        status(t("Kurulum izni gerekiyor: açılan ekranda AKLIMDA için izin ver, sonra tekrar dene."))
        com.virtus.remens.data.Updater.openInstallPermission(ctx); return
    }
    status(t("İndiriliyor…"))
    scope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { com.virtus.remens.data.Updater.download(ctx, info) { p -> scope.launch { status(tf("İndiriliyor… %{0}", p)) } } } }
        r.onSuccess { com.virtus.remens.data.Updater.install(ctx, it); status(t("Kurulum ekranı açıldı.")) }
            .onFailure { status(t("İndirme başarısız.")) }
    }
}

// ---------------- Hatırlatma ekranı (fotoğraflı) ----------------
data class DoseRequest(val pid: String, val medId: String, val slot: String)

@Composable
fun DoseAlert(req: DoseRequest, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val d = Repo.dataOf(req.pid)
    val m = d.meds.firstOrNull { it.id == req.medId } ?: run { onClose(); return }
    val photo = remember(req.medId) { com.virtus.remens.data.MedPhoto.load(ctx, req.medId) }
    val (emoji, col) = medStyle(m.category)
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Card(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("⏰ " + tf("{0} zamanı ({1})", "", req.slot).trim(), style = MaterialTheme.typography.titleMedium, color = col)
                if (photo != null) androidx.compose.foundation.Image(
                    photo.asImageBitmap(), m.name,
                    Modifier.fillMaxWidth().height(260.dp).clip(MaterialTheme.shapes.large),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                ) else Text(emoji, style = MaterialTheme.typography.displaySmall)
                Text(m.name, style = MaterialTheme.typography.headlineSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                val det = listOfNotNull(m.doseText.ifBlank { null }, m.strength.ifBlank { null }, m.food.takeIf { it != com.virtus.remens.data.FoodRule.ANY }?.label).joinToString(" · ")
                if (det.isNotBlank()) Text(det, style = MaterialTheme.typography.titleMedium)
                if (m.notes.isNotBlank()) Text(m.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { Actions.setDose(m.id, LocalDate.now(), req.slot, com.virtus.remens.data.DoseStatus.TAKEN, req.pid); onClose() },
                    modifier = Modifier.fillMaxWidth().height(60.dp)) { Text("✓ " + t("Aldım"), style = MaterialTheme.typography.titleLarge) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = {
                        com.virtus.remens.notify.Scheduler.snoozeMed(ctx, req.pid, m.id, req.slot, d.settings.snoozeMin); onClose()
                    }, modifier = Modifier.weight(1f)) { Text(tf("{0} dk ertele", d.settings.snoozeMin)) }
                    OutlinedButton(onClick = { Actions.setDose(m.id, LocalDate.now(), req.slot, com.virtus.remens.data.DoseStatus.SKIPPED, req.pid); onClose() },
                        modifier = Modifier.weight(1f)) { Text(t("Atla")) }
                }
            }
        }
    }
}

// ---------------- Erkek sağlık taramaları ----------------
@Composable
fun ScreeningScreen(data: AppData) {
    val s = data.settings
    var birth by remember(s.birthYear) { mutableStateOf(if (s.birthYear > 0) s.birthYear.toString() else "") }
    Column {
        Text(t("Yaşına göre önerilen taramalar. Yaptırdığında tarihini işaretle; zamanı gelince hatırlatılır."), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        if (com.virtus.remens.domain.Screenings.age(s) == null) Section(t("Doğum yılın")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumField(t("Doğum yılı"), birth, Modifier.weight(1f), decimal = false) { birth = it.take(4) }
                TextButton(onClick = { birth.toIntOrNull()?.let { y -> Actions.settings { it.copy(birthYear = y) } } }) { Text(t("Kaydet")) }
            }
        }
        com.virtus.remens.domain.Screenings.status(s).forEach { st ->
            val c = if (st.due) Pal.warn else Pal.ok
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = c.copy(alpha = 0.12f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text((if (st.due) "⏰ " else "✅ ") + st.s.title, style = MaterialTheme.typography.titleMedium, color = c)
                    Text(st.s.info, style = MaterialTheme.typography.bodySmall)
                    Text(if (st.last == null) t("Henüz kayıt yok") else tf("Son: {0} · Sonraki: {1}", st.last.short() + " " + st.last.year, st.next.short() + " " + st.next.year),
                        style = MaterialTheme.typography.labelLarge)
                    DateButton(t("Yaptırdım"), st.last ?: LocalDate.now(), max = LocalDate.now()) { d ->
                        Actions.settings { it.copy(screenings = it.screenings + (st.s.id to d.toString())) }
                    }
                }
            }
        }
        Text(t("Bu öneriler geneldir; kişisel risklerine göre hekimin farklı bir takvim önerebilir."), Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NanoRow(on: Boolean) {
    val st by com.virtus.remens.ai.Nano.state.collectAsState()
    val bytes by com.virtus.remens.ai.Nano.progress.collectAsState()
    LaunchedEffect(on) { if (on) com.virtus.remens.ai.Nano.refresh() }
    SwitchRow(t("Cihazdaki Gemini Nano"), on, when (st) {
        com.virtus.remens.ai.Nano.State.READY -> t("Hazır: fotoğraf tanıma ve asistan internetsiz, telefonda çalışır")
        com.virtus.remens.ai.Nano.State.DOWNLOADING -> tf("Model indiriliyor… {0} MB", (bytes / 1_048_576).toString())
        com.virtus.remens.ai.Nano.State.DOWNLOADABLE -> t("Model telefona indirilebilir (Wi-Fi önerilir)")
        com.virtus.remens.ai.Nano.State.UNAVAILABLE -> t("Bu telefon desteklemiyor; bulut Gemini veya yerel yöntem kullanılır")
        else -> t("Kontrol ediliyor…")
    }) { v -> Actions.settings { it.copy(nanoOn = v) }; if (v) com.virtus.remens.ai.Nano.onForeground() }
    if (on && st == com.virtus.remens.ai.Nano.State.DOWNLOADABLE)
        TextButton(onClick = { com.virtus.remens.ai.Nano.download() }) { Text(t("Modeli indir")) }
}
