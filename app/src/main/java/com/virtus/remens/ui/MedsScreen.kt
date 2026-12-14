package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.virtus.remens.data.AppData
import com.virtus.remens.data.DrugList
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import kotlinx.coroutines.launch
import com.virtus.remens.data.DoseStatus
import com.virtus.remens.data.FoodRule
import com.virtus.remens.data.MedCategory
import com.virtus.remens.data.MedDb
import com.virtus.remens.data.Medication
import com.virtus.remens.data.ScheduleType
import com.virtus.remens.domain.Actions
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.scan.Scan
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalDateTime

/** Kategoriye göre simge ve renk. */
fun medStyle(c: MedCategory): Pair<String, androidx.compose.ui.graphics.Color> = when (c) {
    MedCategory.PAIN -> "💊" to androidx.compose.ui.graphics.Color(0xFFE5484D)
    MedCategory.SPASM -> "🌀" to androidx.compose.ui.graphics.Color(0xFFF76707)
    MedCategory.ANTIBIOTIC -> "🦠" to androidx.compose.ui.graphics.Color(0xFF1C7ED6)
    MedCategory.ANTIFUNGAL -> "🍄" to androidx.compose.ui.graphics.Color(0xFF0CA678)
    MedCategory.CONTRACEPTIVE -> "🌸" to androidx.compose.ui.graphics.Color(0xFFD6336C)
    MedCategory.HORMONAL -> "⚖️" to androidx.compose.ui.graphics.Color(0xFF9C36B5)
    MedCategory.VITAMIN -> "🍊" to androidx.compose.ui.graphics.Color(0xFFF59F00)
    MedCategory.MINERAL -> "🧲" to androidx.compose.ui.graphics.Color(0xFF5C7CFA)
    MedCategory.PREGNANCY -> "🤰" to androidx.compose.ui.graphics.Color(0xFFE64980)
    MedCategory.SUPPLEMENT -> "🌿" to androidx.compose.ui.graphics.Color(0xFF37B24D)
    MedCategory.ALLERGY -> "🤧" to androidx.compose.ui.graphics.Color(0xFF15AABF)
    MedCategory.STOMACH -> "🫄" to androidx.compose.ui.graphics.Color(0xFFAE3EC9)
    MedCategory.CHRONIC -> "❤️" to androidx.compose.ui.graphics.Color(0xFFC92A2A)
    MedCategory.PSYCH -> "🧠" to androidx.compose.ui.graphics.Color(0xFF7048E8)
    MedCategory.OTHER -> "💊" to androidx.compose.ui.graphics.Color(0xFF868E96)
}

@Composable
fun MedIcon(medId: String, emoji: String, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val ctx = LocalContext.current
    val bmp = remember(medId) { if (com.virtus.remens.data.MedPhoto.has(ctx, medId)) com.virtus.remens.data.MedPhoto.load(ctx, medId) else null }
    if (bmp != null) androidx.compose.foundation.Image(bmp.asImageBitmap(), null, Modifier.size(size).clip(MaterialTheme.shapes.small),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else Text(emoji, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun Tile(color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, filled: Boolean = false, onClick: (() -> Unit)? = null,
                 content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = if (filled) color else color.copy(alpha = 0.14f)),
        border = if (filled) null else androidx.compose.foundation.BorderStroke(1.5.dp, color.copy(alpha = 0.45f))
    ) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content) }
}

@Composable
fun MedsScreen(data: AppData, nav: Nav, modifier: Modifier) {
    val ctx = LocalContext.current
    val info = remember(data) { CycleEngine.analyze(data) }
    val today = info.today
    var tab by remember { mutableIntStateOf(0) }
    val warnings = remember(data) { MedEngine.warnings(data) }
    var prnAsk by remember { mutableStateOf<Pair<Medication, String>?>(null) }
    val plan = remember(data) { MedEngine.plan(data, info, today) }
    val prn = remember(data) { MedEngine.prnToday(data, today) }
    val now = LocalDateTime.now()
    val white = androidx.compose.ui.graphics.Color.White

    fun takePrn(m: Medication) {
        val w = MedEngine.prnCheck(data, m, LocalDateTime.now())
        if (w == null) { Actions.takePrn(m.id); Toast.makeText(ctx, "${m.name} ✓", Toast.LENGTH_SHORT).show() } else prnAsk = m to w
    }

    Column(modifier) {
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            listOf(t("Bugün"), t("İlaçlarım"), t("Uyarılar ({0})").replace("{0}", "${warnings.size}")).forEachIndexed { i, tt ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(tt, style = MaterialTheme.typography.titleSmall) })
            }
        }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (tab) {
                0 -> {
                    // Özet kutusu
                    item {
                        val taken = plan.count { it.event?.status == DoseStatus.TAKEN }
                        val hero = LocalHeroColors.current
                        Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent)) {
                            Row(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(hero)).padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        progress = { if (plan.isEmpty()) 0f else taken / plan.size.toFloat() },
                                        modifier = androidx.compose.ui.Modifier.size(72.dp), color = white, trackColor = white.copy(alpha = 0.3f), strokeWidth = 8.dp)
                                    Text(if (plan.isEmpty()) "—" else "$taken/${plan.size}", color = white, style = MaterialTheme.typography.titleLarge)
                                }
                                Column(Modifier.padding(start = 16.dp).weight(1f)) {
                                    Text(t("Bugünkü dozlar"), color = white, style = MaterialTheme.typography.titleLarge)
                                    val a7 = MedEngine.adherence(data, info, 7)
                                    Text(if (a7 != null) tf("Son 7 gün uyum: %{0}", a7) else t("Dozu aldığında kutuya dokun"), color = white.copy(alpha = 0.9f))
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            androidx.compose.material3.FilledTonalButton(onClick = {
                                Scan.barcode(ctx) { code ->
                                    if (code == null) return@barcode
                                    val m = data.meds.firstOrNull { it.barcode.isNotBlank() && it.barcode == code }
                                    if (m == null) { nav.push(Route.MedEdit("barcode:$code")); return@barcode }
                                    if (m.type == ScheduleType.PRN) takePrn(m) else {
                                        val due = plan.firstOrNull { it.med.id == m.id && it.event == null }
                                        if (due != null) { Actions.setDose(m.id, today, due.slot, DoseStatus.TAKEN); Toast.makeText(ctx, "${m.name} ${due.slot} ✓", Toast.LENGTH_SHORT).show() }
                                        else Toast.makeText(ctx, tf("{0}: bugün bekleyen doz yok", m.name), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }, modifier = Modifier.weight(1f)) { Text("📷 " + t("Karekodla işaretle")) }
                            Button(onClick = { nav.push(Route.MedEdit(null)) }, modifier = Modifier.weight(1f)) { Text("＋ " + t("İlaç ekle")) }
                        }
                    }
                    if (plan.isEmpty() && prn.isEmpty()) item {
                        Tile(MaterialTheme.colorScheme.primary) {
                            Text("💊", style = MaterialTheme.typography.headlineMedium)
                            Text(t("Bugün planlı doz yok"), style = MaterialTheme.typography.titleMedium)
                            Text(t("İlaç, vitamin veya takviye eklediğinde hatırlatmalar otomatik kurulur."))
                        }
                    }
                    plan.chunked(2).forEach { row ->
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { p ->
                                    val st = p.event?.status
                                    val (emoji, col) = medStyle(p.med.category)
                                    val late = st == null && p.time != null && LocalDateTime.of(today, p.time).plusMinutes(30).isBefore(now)
                                    val c = when { st == DoseStatus.TAKEN -> Pal.ok; st == DoseStatus.SKIPPED -> androidx.compose.ui.graphics.Color(0xFF868E96); late -> Pal.warn; else -> col }
                                    Tile(c, Modifier.weight(1f), filled = st == DoseStatus.TAKEN,
                                        onClick = { Actions.setDose(p.med.id, today, p.slot, if (st == DoseStatus.TAKEN) null else DoseStatus.TAKEN) }) {
                                        val fg = if (st == DoseStatus.TAKEN) white else MaterialTheme.colorScheme.onSurface
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            MedIcon(p.med.id, emoji)
                                            Spacer(Modifier.weight(1f))
                                            Text(p.slot, style = MaterialTheme.typography.titleLarge, color = if (st == DoseStatus.TAKEN) white else c)
                                        }
                                        Text(p.med.name, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 2)
                                        Text(listOfNotNull(p.med.doseText.ifBlank { null }, p.med.food.takeIf { it != FoodRule.ANY }?.label).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.85f), maxLines = 2)
                                        Text(when { st == DoseStatus.TAKEN -> "✓ " + t("Alındı"); st == DoseStatus.SKIPPED -> t("Atlandı"); late -> "⏰ " + t("Gecikti"); else -> t("Dokun: aldım") },
                                            style = MaterialTheme.typography.labelLarge, color = if (st == DoseStatus.TAKEN) white else c)
                                        if (st == null) Text(t("Atla"), Modifier.clickable { Actions.setDose(p.med.id, today, p.slot, DoseStatus.SKIPPED) }.padding(top = 2.dp),
                                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (prn.isNotEmpty()) item { Text(t("Gerektiğinde kullanılanlar"), style = MaterialTheme.typography.titleMedium) }
                    prn.chunked(2).forEach { row ->
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { (m, c) ->
                                    val (emoji, col) = medStyle(m.category)
                                    Tile(col, Modifier.weight(1f), onClick = { takePrn(m) }) {
                                        Text(emoji, style = MaterialTheme.typography.titleLarge)
                                        Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                                        Text(tf("Bugün {0} doz", c) + if (m.maxPerDay > 0) " / ${m.maxPerDay}" else "", style = MaterialTheme.typography.bodySmall)
                                        Text("＋ " + t("Aldım"), style = MaterialTheme.typography.labelLarge, color = col)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                1 -> {
                    if (data.meds.isEmpty()) item {
                        Tile(MaterialTheme.colorScheme.primary, onClick = { nav.push(Route.MedEdit(null)) }) {
                            Text("＋", style = MaterialTheme.typography.headlineMedium)
                            Text(t("Henüz ilaç yok. Eklemek için dokun."), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    data.meds.sortedWith(compareBy({ !it.active }, { it.category.ordinal }, { it.name })).chunked(2).forEach { row ->
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { m ->
                                    val (emoji, col) = medStyle(m.category)
                                    Tile(if (m.active) col else androidx.compose.ui.graphics.Color(0xFF868E96), Modifier.weight(1f), onClick = { nav.push(Route.MedEdit(m.id)) }) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            MedIcon(m.id, emoji, 52.dp)
                                            Spacer(Modifier.weight(1f))
                                            if (!m.active) Text(t("Pasif"), style = MaterialTheme.typography.labelMedium)
                                        }
                                        Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                                        Text(when (m.type) {
                                            ScheduleType.PRN -> t("Gerektiğinde")
                                            ScheduleType.DAILY -> tf("Günde {0}", m.times.size) + " · " + m.times.joinToString()
                                            ScheduleType.INTERVAL -> tf("Her {0} saatte bir", m.intervalHours)
                                            else -> m.type.label
                                        }, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                        val badges = mutableListOf<String>()
                                        if (m.type != ScheduleType.PRN && m.active) badges += "🔔"
                                        MedEngine.courseEnd(m)?.let { e -> val left = CycleEngine.between(today, e) + 1; badges += if (left > 0) tf("{0} gün", left) else t("Kur bitti") }
                                        MedEngine.stockDaysLeft(m, info)?.let { badges += "📦 " + tf("{0} gün", it) }
                                        if (m.expiry.isNotBlank()) badges += "⌛ " + m.expiry.take(7)
                                        if (badges.isNotEmpty()) Text(badges.joinToString("  "), style = MaterialTheme.typography.labelMedium, color = col)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                else -> {
                    if (warnings.isEmpty()) item {
                        Tile(Pal.ok) {
                            Text("✅", style = MaterialTheme.typography.headlineSmall)
                            Text(t("Kayıtlı ilaçların arasında bilinen bir uyarı bulunamadı."), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    warnings.forEach { w ->
                        item {
                            val c = when (w.level) { 3 -> Pal.red; 2 -> Pal.warn; else -> Pal.follicular }
                            Tile(c) {
                                Text((if (w.level >= 3) "⛔ " else if (w.level == 2) "⚠️ " else "ℹ️ ") + w.title, style = MaterialTheme.typography.titleMedium, color = c)
                                Text(w.text)
                            }
                        }
                    }
                    item {
                        Text(t("Uyarılar yaygın bilinen etkileşimleri kapsar; tam liste değildir. Yeni ilaca başlamadan önce eczacına danış."),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    prnAsk?.let { (m, w) ->
        AlertDialog(
            onDismissRequest = { prnAsk = null }, title = { Text(tf("Dikkat: {0}", m.name)) },
            text = { Text(tf("{0}\n\nYine de kaydetmek istiyor musun?", w)) },
            confirmButton = { TextButton(onClick = { Actions.takePrn(m.id); prnAsk = null }) { Text(t("Kaydet")) } },
            dismissButton = { TextButton(onClick = { prnAsk = null }) { Text(t("Vazgeç")) } }
        )
    }
}

@Composable
fun MedEditScreen(data: AppData, id: String?, nav: Nav) {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val newBarcode = id?.takeIf { it.startsWith("barcode:") }?.removePrefix("barcode:")
    val editId = if (newBarcode != null) null else id
    val s = data.settings
    val wake = MedEngine.t(s.wake); val sleep = MedEngine.t(s.sleep)
    fun fmt(t: java.time.LocalTime) = "%02d:%02d".format(t.hour, t.minute)
    val defTimes = mapOf(
        1 to listOf(fmt(wake.plusHours(1))),
        2 to listOf(fmt(wake.plusHours(1)), fmt(sleep.minusHours(2))),
        3 to listOf(fmt(wake.plusHours(1)), "15:00", fmt(sleep.minusHours(2)))
    )
    val orig = remember(id) {
        data.meds.firstOrNull { it.id == editId }
            ?: Medication(startDate = LocalDate.now().toString(), barcode = newBarcode ?: "", times = defTimes[1]!!, doseText = "")
    }
    var m by remember(id) { mutableStateOf(orig) }
    var query by remember { mutableStateOf("") }
    var stockText by remember(id) { mutableStateOf(if (orig.stock >= 0) orig.stock.toString() else "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(editId != null && (orig.type !in setOf(ScheduleType.DAILY, ScheduleType.PRN) || orig.times.size > 3)) }
    // Hibrit arama durumu
    var lookupCode by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<com.virtus.remens.scan.DrugCandidate>>(emptyList()) }
    var geminiBusy by remember { mutableStateOf(false) }
    var ocr by remember { mutableStateOf<Scan.OcrResult?>(null) }
    var ocrBusy by remember { mutableStateOf(false) }

    var autoFilled by remember { mutableStateOf("") }
    fun apply(c: com.virtus.remens.scan.DrugCandidate, keepList: Boolean = false) {
        m = m.copy(name = c.name, ingredient = c.ingredient.ifBlank { m.ingredient }, strength = c.strength.ifBlank { m.strength },
            form = c.form.ifBlank { m.form }, category = c.category ?: m.category, atc = c.atc.ifBlank { m.atc })
        if (keepList) autoFilled = c.source else { lookupCode = null; candidates = emptyList(); autoFilled = "" }
    }
    /** Barkoddan arama; auto=true ise en iyi sonuç forma otomatik doldurulur. */
    fun lookup(code: String, auto: Boolean = false) {
        lookupCode = code
        m = m.copy(barcode = code)
        candidates = listOfNotNull(com.virtus.remens.scan.OnlineLookup.local(ctx, code))
        if (auto) candidates.firstOrNull()?.let { apply(it, keepList = true) }
        if (com.virtus.remens.scan.OnlineLookup.geminiAvailable()) {
            geminiBusy = true
            scope.launch {
                val g = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.virtus.remens.scan.OnlineLookup.gemini(code) }.getOrNull() }
                if (g != null) { candidates = candidates + g; if (auto && autoFilled.isEmpty()) apply(g, keepList = true) }
                geminiBusy = false
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(newBarcode) { if (newBarcode != null) lookup(newBarcode) }
    // Kutu fotoğrafı: kaydedilene kadar bellekte; kayıtta şifreli olarak saklanır
    var photoBmp by remember(id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var photoRemoved by remember(id) { mutableStateOf(false) }
    val existingPhoto = remember(id) { editId?.let { com.virtus.remens.data.MedPhoto.load(ctx, it) } }
    val camFile = remember { java.io.File(java.io.File(ctx.cacheDir, "camera").apply { mkdirs() }, "box.jpg") }
    val camUri = remember { androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", camFile) }
    fun handlePhoto(full: android.graphics.Bitmap) {
        ocrBusy = true
        Scan.analyzePhoto(com.virtus.remens.data.MedPhoto.scale(full, 2000)) { r ->
            ocrBusy = false; ocr = r
            photoBmp = r?.cropped ?: full; photoRemoved = false
            if (r == null) return@analyzePhoto
            m = m.copy(strength = m.strength.ifBlank { r.strength }, expiry = m.expiry.ifBlank { r.expiry })
            val code = r.barcode
            if (code != null) {
                lookup(code, auto = true)
                if (candidates.isNotEmpty()) return@analyzePhoto
            }
            val local = com.virtus.remens.scan.OnlineLookup.fromText(ctx, r.text)
            if (local.isNotEmpty()) { lookupCode = "📷"; candidates = local; apply(local.first(), keepList = true) }
            if (com.virtus.remens.ai.Nano.ready()) {
                lookupCode = "📷"; geminiBusy = true
                val shot = r.cropped ?: full
                scope.launch {
                    val n = com.virtus.remens.scan.OnlineLookup.nano(ctx, r.text, shot)
                    geminiBusy = false
                    n.firstOrNull { it.expiry.isNotBlank() }?.let { m = m.copy(expiry = m.expiry.ifBlank { it.expiry }) }
                    if (n.isNotEmpty()) {
                        candidates = (n + candidates).distinctBy { it.name.uppercase() }
                        if (local.isEmpty()) apply(n.first(), keepList = true)
                    } else if (local.isEmpty() && com.virtus.remens.scan.OnlineLookup.geminiAvailable() && r.text.isNotBlank()) {
                        geminiBusy = true
                        val g = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.virtus.remens.scan.OnlineLookup.geminiText(r.text) }.getOrNull() }
                        geminiBusy = false
                        if (g != null) { candidates = listOf(g); apply(g, keepList = true) }
                    }
                }
            }
            else if (local.isNotEmpty()) {}
            else if (com.virtus.remens.scan.OnlineLookup.geminiAvailable() && r.text.isNotBlank()) {
                lookupCode = "📷"; candidates = emptyList(); geminiBusy = true
                scope.launch {
                    val g = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.virtus.remens.scan.OnlineLookup.geminiText(r.text) }.getOrNull() }
                    geminiBusy = false
                    if (g != null) { candidates = listOf(g); apply(g, keepList = true) }
                }
            } else r.matches.firstOrNull()?.let { mi -> m = m.copy(name = mi.name, ingredient = mi.ingredient, category = mi.category, form = mi.form); autoFilled = "AKLIMDA listesi" }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            val raw = android.graphics.BitmapFactory.decodeFile(camFile.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })
            if (raw != null) {
                val rot = runCatching { android.media.ExifInterface(camFile.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
                val deg = when (rot) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
                val fixed = if (deg == 0f) raw else android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
                handlePhoto(fixed)
            }
        }
    }
    val warnings = remember(m, data) { MedEngine.warnings(data, m).filter { w -> m.name.isNotBlank() && (w.text.contains(m.name) || w.title.contains(m.name)) } }
    val info = MedDb.infoFor(m)
    val freq = when { m.type == ScheduleType.PRN -> 0; m.type == ScheduleType.DAILY && m.times.size in 1..3 -> m.times.size; else -> -1 }
    val valid = m.name.isNotBlank() && (m.type == ScheduleType.PRN || m.times.isNotEmpty())

    // ---------- Yeni ilaç: sade sihirbaz (fotoğraf → seç → günde kaç kez / kaç gün → kaydet) ----------
    var step by remember(id) { mutableStateOf(if (editId == null) "scan" else "form") }
    var chosenTimes by remember { mutableIntStateOf(2) }       // 0 = gerektiğinde
    var chosenDays by remember { mutableIntStateOf(0) }        // 0 = sürekli
    fun saveQuick() {
        val med = m.copy(
            type = if (chosenTimes == 0) ScheduleType.PRN else ScheduleType.DAILY,
            times = if (chosenTimes == 0) emptyList() else defTimes[chosenTimes] ?: defTimes[2]!!,
            courseDays = chosenDays, stock = stockText.toIntOrNull() ?: -1,
            startDate = m.startDate.ifBlank { LocalDate.now().toString() })
        Actions.saveMed(med)
        photoBmp?.let { b -> Thread { com.virtus.remens.data.MedPhoto.save(ctx.applicationContext, med.id, b) }.start() }
        Toast.makeText(ctx, tf("{0} eklendi", med.name), Toast.LENGTH_SHORT).show()
        nav.pop()
    }
    if (editId == null && step != "form") {
        val busy = ocrBusy || geminiBusy
        val found = candidates.ifEmpty {
            if (m.name.isNotBlank() && autoFilled.isNotEmpty()) listOf(com.virtus.remens.scan.DrugCandidate(autoFilled, m.name, m.ingredient, m.strength, m.form, m.category, atc = m.atc)) else emptyList()
        }.distinctBy { it.name.uppercase() }
        Scaffold(topBar = { BackBar(if (step == "ask") t("Nasıl kullanacaksın?") else t("İlaç ekle"), { if (step == "ask") step = "scan" else nav.pop() }) {} }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (step == "scan") {
                    val shown = photoBmp
                    Surface(onClick = { if (!busy) camera.launch(camUri) }, Modifier.fillMaxWidth().height(if (shown == null) 150.dp else 190.dp),
                        shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primary) {
                        if (shown != null) Box {
                            androidx.compose.foundation.Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            Surface(Modifier.align(Alignment.BottomCenter).padding(10.dp), shape = MaterialTheme.shapes.large, color = Color.Black.copy(alpha = 0.55f)) {
                                Text("📷 " + t("Tekrar çek"), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Color.White, style = MaterialTheme.typography.titleMedium)
                            }
                        } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("📷", style = MaterialTheme.typography.displaySmall)
                            Text(t("Kutunun fotoğrafını çek"), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    // Ne yapılacağını tek cümleyle söyle
                    val msg = when {
                        ocrBusy -> "⏳ " + t("Kutu inceleniyor, lütfen bekle…")
                        geminiBusy && found.isEmpty() -> "🔎 " + t("İlaç aranıyor, lütfen bekle…")
                        found.isNotEmpty() -> "👇 " + t("Bulunan ilaçlar aşağıda. Doğru olana dokun.")
                        ocr != null || lookupCode != null -> "❗ " + t("İlaç bulunamadı. Daha yakından, ışıkta tekrar çek ya da adını aşağıya yaz.")
                        else -> "ℹ️ " + t("Karekod ya da ilacın adı görünecek şekilde çek. Gerisini ben bulurum.")
                    }
                    Text(msg, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    found.take(5).forEach { c ->
                        Surface(onClick = { apply(c, keepList = true); step = "ask" }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    val det = listOf(c.ingredient, c.strength, c.form).filter { it.isNotBlank() }.joinToString(" · ")
                                    if (det.isNotBlank()) Text(det, style = MaterialTheme.typography.bodyLarge)
                                }
                                Text(t("Seç") + " ›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    HorizontalDivider()
                    Text(t("veya ilacın adını yaz"), style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = MaterialTheme.typography.titleLarge,
                        placeholder = { Text(t("ör. Parol")) })
                    if (query.length >= 2) {
                        val sugg = (MedDb.search(query).map { com.virtus.remens.scan.DrugCandidate("AKLIMDA listesi", it.name, it.ingredient, "", it.form, it.category) } +
                            com.virtus.remens.scan.OnlineLookup.localByName(ctx, query)).distinctBy { it.name.uppercase() }.take(6)
                        sugg.forEach { c ->
                            Surface(onClick = { apply(c); query = ""; step = "ask" }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Text(c.name, Modifier.padding(14.dp), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Button(onClick = { m = m.copy(name = query.trim()); query = ""; step = "ask" }, Modifier.fillMaxWidth().height(56.dp)) {
                            Text(tf("\"{0}\" adıyla ekle", query.trim()), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    TextButton(onClick = { step = "form" }) { Text(t("Ayrıntılı form ile ekle")) }
                } else {
                    // Adım 2: eklensin mi + günde kaç kez + kaç gün
                    photoBmp?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.large), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                    Text(tf("{0} eklensin mi?", m.name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    val det = listOf(m.ingredient, m.strength, m.form).filter { it.isNotBlank() }.joinToString(" · ")
                    if (det.isNotBlank()) Text(det, style = MaterialTheme.typography.bodyLarge)
                    @Composable fun bigChoices(title: String, opts: List<Pair<Int, String>>, sel: Int, onSel: (Int) -> Unit) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        opts.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { (v, l) ->
                                    val on = v == sel
                                    Surface(onClick = { onSel(v) }, Modifier.weight(1f).height(60.dp), shape = MaterialTheme.shapes.large,
                                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(l, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    bigChoices(t("Günde kaç kez?"), listOf(1 to t("1 kez"), 2 to t("2 kez"), 3 to t("3 kez"), 0 to t("Gerektiğinde")), chosenTimes) { chosenTimes = it }
                    if (chosenTimes > 0) Text((defTimes[chosenTimes] ?: emptyList()).joinToString(" · ") { "⏰ $it" }, style = MaterialTheme.typography.titleMedium)
                    bigChoices(t("Kaç gün kullanacaksın?"), listOf(0 to t("Sürekli"), 5 to t("5 gün"), 7 to t("7 gün"), 10 to t("10 gün"), 14 to t("14 gün"), 30 to t("30 gün")), chosenDays) { chosenDays = it }
                    Button(onClick = { saveQuick() }, Modifier.fillMaxWidth().height(64.dp), shape = MaterialTheme.shapes.large) {
                        Text("✅ " + t("Evet, ekle"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step = "scan" }, Modifier.weight(1f).height(52.dp)) { Text(t("Hayır, başka seç")) }
                        OutlinedButton(onClick = {
                            m = m.copy(type = if (chosenTimes == 0) ScheduleType.PRN else ScheduleType.DAILY,
                                times = if (chosenTimes == 0) emptyList() else defTimes[chosenTimes] ?: m.times, courseDays = chosenDays)
                            step = "form"
                        }, Modifier.weight(1f).height(52.dp)) { Text(t("Saatleri ayarla")) }
                    }
                    warnings.forEach { AlertCard(it.level, it.title, it.text) }
                }
            }
        }
        return
    }

    Scaffold(topBar = {
        BackBar(if (editId == null) t("İlaç / takviye ekle") else t("Düzenle"), nav.pop) {
            TextButton(enabled = valid, onClick = {
                Actions.saveMed(m.copy(stock = stockText.toIntOrNull() ?: -1, startDate = m.startDate.ifBlank { LocalDate.now().toString() }))
                photoBmp?.let { b -> Thread { com.virtus.remens.data.MedPhoto.save(ctx.applicationContext, m.id, b) }.start() }
                if (photoRemoved && photoBmp == null) com.virtus.remens.data.MedPhoto.delete(ctx, m.id)
                nav.pop()
            }) { Text(t("Kaydet")) }
        }
    }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            val shown = if (photoRemoved) null else photoBmp ?: existingPhoto
            val busy = ocrBusy || geminiBusy
            // Tek adım: kutunun fotoğrafı → karekod/barkod + yazı (OCR) + yapay zekâ birlikte; sonuç forma kendiliğinden dolar
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (shown != null) androidx.compose.foundation.Image(shown.asImageBitmap(), m.name, Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.large),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    // Durum: kullanıcıya ne yapacağını tek cümleyle söyle
                    val (icon, msg) = when {
                        ocrBusy -> "⏳" to t("Kutu inceleniyor, lütfen bekle…")
                        geminiBusy -> "🔎" to t("İlaç aranıyor, lütfen bekle…")
                        autoFilled.isNotEmpty() && m.name.isNotBlank() -> "✅" to tf("Bulundu: {0}. Aşağıda saatleri kontrol edip Kaydet'e dokun.", m.name)
                        ocr != null && m.name.isBlank() -> "❗" to t("İlaç tanınamadı. Kutuyu daha yakından, ışıkta tekrar çek ya da adını aşağıya yaz.")
                        lookupCode != null && candidates.isEmpty() && m.name.isBlank() -> "❗" to t("Karekod okundu ama ilaç bulunamadı. Adını aşağıya yaz.")
                        editId != null -> "📷" to t("Fotoğrafı değiştirmek için dokun.")
                        else -> "📷" to t("İlacın kutusunun fotoğrafını çek. Karekod ya da ilaç adı görünsün; gerisini ben bulurum.")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(icon, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.width(10.dp))
                        Text(msg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Button(enabled = !busy, onClick = { camera.launch(camUri) }, modifier = Modifier.fillMaxWidth().height(64.dp), shape = MaterialTheme.shapes.large) {
                        Text("📷  " + if (shown == null) t("Kutunun fotoğrafını çek") else t("Tekrar çek"), style = MaterialTheme.typography.titleMedium)
                    }
                    // Birden çok sonuç varsa sade seçenekler
                    val others = candidates.filter { it.name != m.name }.take(3)
                    if (others.isNotEmpty() && !busy) {
                        Text(t("Bu değil mi? Doğru olana dokun:"), style = MaterialTheme.typography.bodyMedium)
                        others.forEach { c ->
                            Surface(Modifier.fillMaxWidth().clickable { apply(c, keepList = true) }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(c.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                                    val det = listOf(c.ingredient, c.strength, c.form).filter { it.isNotBlank() }.joinToString(" · ")
                                    if (det.isNotBlank()) Text(det, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    if (ocr != null && m.name.isBlank() && !busy)
                        TextButton(onClick = { Scan.barcode(ctx) { c -> if (c != null) lookup(c, auto = true) } }) { Text("▦ " + t("Sadece karekodu okut")) }
                    if (shown != null && !busy) TextButton(onClick = { photoBmp = null; photoRemoved = true }) { Text(t("Fotoğrafı kaldır")) }
                }
            }
            Section(t("İlacın adı")) {
                TextF(t("Fotoğraf yerine adını da yazabilirsin"), m.name) { m = m.copy(name = it); query = it }
                if (editId == null && query.length >= 2) {
                    val sugg = MedDb.search(query).map { com.virtus.remens.scan.DrugCandidate("AKLIMDA listesi", it.name, it.ingredient, "", it.form, it.category) } +
                        com.virtus.remens.scan.OnlineLookup.localByName(ctx, query)
                    sugg.take(8).forEach { c ->
                        Text("${c.name}  ·  ${t(c.source)}", Modifier.fillMaxWidth().clickable { apply(c); query = "" }.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (sugg.isEmpty() && query.length >= 4) {
                        var rxBusy by remember { mutableStateOf(false) }
                        var rxMsg by remember(query) { mutableStateOf("") }
                        OutlinedButton(enabled = !rxBusy, onClick = {
                            rxBusy = true
                            scope.launch {
                                val c = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.virtus.remens.scan.RxNorm.lookup(query) }
                                rxBusy = false
                                if (c != null) { apply(c.copy(name = m.name.ifBlank { c.name })); autoFilled = c.source; query = "" } else rxMsg = t("Uluslararası kaynakta da bulunamadı.")
                            }
                        }) { Text(if (rxBusy) t("Aranıyor…") else "🌐 " + t("Uluslararası kaynakta ara")) }
                        if (rxMsg.isNotEmpty()) Text(rxMsg, style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextF(t("Doz (ör. 1 tablet, 500 mg, 5 ml)"), m.doseText) { m = m.copy(doseText = it) }
                info?.info?.takeIf { it.isNotBlank() }?.let { Text("ℹ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }
            Section(t("Ne sıklıkla?")) {
                SingleChips(listOf(1 to t("Günde 1"), 2 to t("Günde 2"), 3 to t("Günde 3"), 0 to t("Gerektiğinde")), freq) { f ->
                    m = if (f == 0) m.copy(type = ScheduleType.PRN) else m.copy(type = ScheduleType.DAILY, times = defTimes[f]!!)
                }
                if (m.type != ScheduleType.PRN) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.times.forEachIndexed { i, tm ->
                        TimeButton("", tm) { nt -> m = m.copy(times = m.times.toMutableList().also { it[i] = nt }.distinct().sorted()) }
                    }
                }
            }
            Section(t("Kaç gün kullanılacak?")) {
                SingleChips(listOf(0 to t("Sürekli"), 3 to "3", 5 to "5", 7 to "7", 10 to "10", 14 to "14", 30 to "30"), m.courseDays) { m = m.copy(courseDays = it) }
                Stepper(t("Gün sayısı (0 = sürekli)"), m.courseDays, 0..365, suffix = t(" gün")) { m = m.copy(courseDays = it) }
                MedEngine.courseEnd(m.copy(startDate = m.startDate.ifBlank { LocalDate.now().toString() }))?.let {
                    Text(tf("Son doz günü: {0}", it.long()), style = MaterialTheme.typography.bodySmall)
                }
            }
            warnings.forEach { AlertCard(it.level, it.title, it.text) }
            TextButton(onClick = { advanced = !advanced }, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(if (advanced) t("▲ Gelişmiş ayarları gizle") else t("▼ Gelişmiş ayarlar (plan türü, stok, son kullanma, barkod…)"))
            }
            if (advanced) {
                Section(t("Bilgiler")) {
                    TextF(t("Etken madde"), m.ingredient) { m = m.copy(ingredient = it) }
                    TextF(t("Güç (ör. 500 mg)"), m.strength) { m = m.copy(strength = it) }
                    Text(t("Kategori"))
                    SingleChips(MedCategory.entries.map { it to it.label }, m.category) { m = m.copy(category = it) }
                    Text(t("Form"))
                    SingleChips(MedDb.forms.map { it to it }, m.form) { m = m.copy(form = it) }
                }
                Section(t("Kullanım planı")) {
                    SingleChips(ScheduleType.entries.map { it to it.label }, m.type) { m = m.copy(type = it) }
                    when (m.type) {
                        ScheduleType.INTERVAL -> Stepper(t("Kaç saatte bir"), m.intervalHours, 1..24, suffix = t(" sa")) { m = m.copy(intervalHours = it) }
                        ScheduleType.WEEKLY -> {
                            val days = listOf(1 to t("Pt"), 2 to t("Sa"), 3 to t("Ça"), 4 to t("Pe"), 5 to t("Cu"), 6 to t("Ct"), 7 to t("Pz"))
                            MultiChips(days.map { it.second }, days.filter { it.first in m.weekdays }.map { it.second }.toSet()) { sel ->
                                m = m.copy(weekdays = days.filter { it.second in sel }.map { it.first }.toSet())
                            }
                        }
                        ScheduleType.CYCLE_DAYS -> {
                            Stepper(t("Döngünün başlangıç günü"), m.cycleFrom, 1..60) { m = m.copy(cycleFrom = it, cycleTo = maxOf(it, m.cycleTo)) }
                            Stepper(t("Döngünün bitiş günü"), m.cycleTo, 1..60) { m = m.copy(cycleTo = maxOf(it, m.cycleFrom)) }
                        }
                        ScheduleType.PACK -> {
                            Stepper(t("Aktif gün"), m.packActive, 1..84) { m = m.copy(packActive = it) }
                            Stepper(t("Ara gün"), m.packBreak, 0..28) { m = m.copy(packBreak = it) }
                            Stepper(t("Aktif dönemde kaç günde bir"), m.packEvery, 1..28) { m = m.copy(packEvery = it) }
                        }
                        ScheduleType.EVERY_N_DAYS -> Stepper(t("Kaç günde bir"), m.everyNDays, 1..365) { m = m.copy(everyNDays = it) }
                        ScheduleType.PRN -> {
                            Stepper(t("Günlük üst sınır (0 = yok)"), m.maxPerDay, 0..12) { m = m.copy(maxPerDay = it) }
                            Stepper(t("İki doz arası en az"), m.minHoursBetween, 0..24, suffix = t(" sa")) { m = m.copy(minHoursBetween = it) }
                        }
                        ScheduleType.DAILY -> {}
                    }
                    if (m.type != ScheduleType.PRN) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        m.times.forEachIndexed { i, tm ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TimeButton("", tm) { nt -> m = m.copy(times = m.times.toMutableList().also { it[i] = nt }.distinct().sorted()) }
                                if (m.times.size > 1) IconButton(onClick = { m = m.copy(times = m.times.filterIndexed { j, _ -> j != i }) }) { Icon(Icons.Default.Close, t("Sil")) }
                            }
                        }
                        if (m.type != ScheduleType.INTERVAL) OutlinedButton(onClick = { m = m.copy(times = (m.times + "21:00").distinct().sorted()) }) { Text(t("+ Saat")) }
                    }
                    Text(t("Yemekle ilişkisi"))
                    SingleChips(FoodRule.entries.map { it to it.label }, m.food) { m = m.copy(food = it) }
                    DateButton(t("Başlangıç"), m.startDate.toDate()) { m = m.copy(startDate = it.toString()) }
                    SwitchRow(t("Aktif"), m.active) { m = m.copy(active = it) }
                }
                Section(t("Stok ve son kullanma")) {
                    NumField(t("Elimdeki adet (boş = takip etme)"), stockText, Modifier.fillMaxWidth(), decimal = false) { stockText = it }
                    Stepper(t("Her dozda kullanılan adet"), m.perDose, 1..10) { m = m.copy(perDose = it) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DateButton(t("Son kullanma"), m.expiry.toDate()) { m = m.copy(expiry = it.toString()) }
                        DateButton(t("Reçete bitişi"), m.rxUntil.toDate()) { m = m.copy(rxUntil = it.toString()) }
                        if (m.rxUntil.isNotBlank()) TextButton(onClick = { m = m.copy(rxUntil = "") }) { Text("✕") }
                        if (m.expiry.isNotBlank()) TextButton(onClick = { m = m.copy(expiry = "") }) { Text(t("Temizle")) }
                    }
                }
                Section(t("Barkod")) {
                    Text(if (m.barcode.isBlank()) t("Barkod eşlenmedi. Eşlersen kutuyu okutarak dozu işaretleyebilirsin.") else tf("Barkod: {0}", m.barcode), style = MaterialTheme.typography.bodySmall)
                }
                Section(t("Not")) { TextF(t("Not (ör. doktorun talimatı)"), m.notes, singleLine = false) { m = m.copy(notes = it) } }
            }
            if (editId != null) OutlinedButton(onClick = { confirmDelete = true }, Modifier.fillMaxWidth().padding(16.dp)) { Text(t("İlacı sil")) }
            Button(enabled = valid, onClick = {
                Actions.saveMed(m.copy(stock = stockText.toIntOrNull() ?: -1, startDate = m.startDate.ifBlank { LocalDate.now().toString() }))
                photoBmp?.let { b -> Thread { com.virtus.remens.data.MedPhoto.save(ctx.applicationContext, m.id, b) }.start() }
                if (photoRemoved && photoBmp == null) com.virtus.remens.data.MedPhoto.delete(ctx, m.id)
                nav.pop()
            }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text(t("Kaydet")) }
            Spacer(Modifier.height(40.dp))
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, title = { Text(t("Silinsin mi?")) },
        text = { Text(tf("{0} ve tüm doz geçmişi silinecek.", m.name)) },
        confirmButton = { TextButton(onClick = { Actions.deleteMed(m.id); confirmDelete = false; nav.pop() }) { Text(t("Sil")) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(t("Vazgeç")) } }
    )
}
