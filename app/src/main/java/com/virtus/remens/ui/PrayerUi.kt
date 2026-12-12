package com.virtus.remens.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.virtus.remens.data.AppData
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.domain.Actions
import com.virtus.remens.notify.Notifier
import com.virtus.remens.notify.Scheduler
import com.virtus.remens.prayer.PrayerCalc
import com.virtus.remens.prayer.PrayerDay
import com.virtus.remens.prayer.PrayerNotify
import com.virtus.remens.prayer.PrayerRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private val hijriMonths = listOf("Muharrem", "Safer", "Rebiülevvel", "Rebiülahir", "Cemaziyelevvel", "Cemaziyelahir", "Recep", "Şaban", "Ramazan", "Şevval", "Zilkade", "Zilhicce")

fun hijriText(d: PrayerDay) = if (d.hijriMonth in 1..12) "${d.hijriDay} ${t(hijriMonths[d.hijriMonth - 1])} ${d.hijriYear}" else ""

/** Başlığına dokunulunca açılıp kapanan bölüm. */
@Composable
fun ExpandSection(title: String, open0: Boolean = false, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(open0) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            trailing()
            Text(if (open) "▴" else "▾", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
private fun SubExpand(title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(if (open) "▴" else "▾")
        }
        AnimatedVisibility(open) { Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
    }
}

/** Ayarlar > Namaz vakitleri (tamamı açılır/kapanır). */
@Composable
fun PrayerSettings(data: AppData) {
    val s = data.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    val loc = remember(tick) { PrayerRepo.loc(ctx) }
    val today = remember(tick, s.hijriAdj) { PrayerRepo.day(ctx, LocalDate.now(), s.hijriAdj) }

    fun refresh(force: Boolean) {
        busy = true; msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { PrayerRepo.refresh(ctx, force) }
            withContext(Dispatchers.IO) { Scheduler.rescheduleAll(ctx) }
            busy = false; tick++
            msg = if (r == "no-location") t("Konum alınamadı. Konumu aç veya şehir gir.") else ""
        }
    }
    val bgPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) refresh(true) else msg = t("Konum izni verilmedi; şehri elle girebilirsin.")
    }

    ExpandSection("🕌 " + t("Namaz vakitleri"), trailing = {
        Switch(checked = s.prayerOn, onCheckedChange = { on ->
            Actions.settings { it.copy(prayerOn = on) }
            if (on) { if (PrayerRepo.hasPermission(ctx)) refresh(false) else perm.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)) }
        })
    }) {
        if (!s.prayerOn) { Text(t("Açınca konumuna göre Diyanet vakitleriyle namaz hatırlatması ve alarm kurulur."), style = MaterialTheme.typography.bodySmall); return@ExpandSection }

        // Bugünün vakitleri
        today?.let { d ->
            Text(listOfNotNull(loc?.place?.takeIf { it.isNotBlank() }, hijriText(d)).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            TimesRow(d)
            Text(tf("Kaynak: {0}", if (d.source == "Diyanet") t("Diyanet İşleri vakit tablosu") else t("Diyanet yöntemiyle cihazda hesap")), style = MaterialTheme.typography.labelSmall)
        } ?: Text(t("Vakitler için konum gerekli."))

        SubExpand("📍 " + t("Konum")) {
            Text(loc?.let { tf("{0} · güncelleme: {1}", it.place.ifBlank { "—" }, if (it.at > 0) java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it.at)) else "—") } ?: t("Konum yok"))
            Text(if (loc?.manual == true) t("Elle girilen şehir kullanılıyor.") else t("Konum 6 saatte bir otomatik güncellenir."), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = {
                    PrayerRepo.useGps(ctx)
                    if (PrayerRepo.hasPermission(ctx)) refresh(true) else perm.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                }) { Text(if (busy) t("Güncelleniyor…") else t("Konumu şimdi güncelle")) }
                if (Build.VERSION.SDK_INT >= 29 && PrayerRepo.hasPermission(ctx) && !PrayerRepo.hasBackground(ctx))
                    OutlinedButton(onClick = { bgPerm.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }) { Text(t("Arka planda da güncelle")) }
            }
            if (Build.VERSION.SDK_INT >= 29 && !PrayerRepo.hasBackground(ctx))
                Text(t("Arka plan izni yoksa konum, uygulamayı açtığında güncellenir (\"Her zaman izin ver\" seçeneği)."), style = MaterialTheme.typography.labelSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(city, { city = it }, Modifier.weight(1f), label = { Text(t("veya şehir / ilçe")) }, singleLine = true)
                TextButton(enabled = city.length >= 3 && !busy, onClick = {
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { PrayerRepo.setManual(ctx, city) }
                        withContext(Dispatchers.IO) { Scheduler.rescheduleAll(ctx) }
                        busy = false; tick++; msg = if (ok) "" else t("Şehir bulunamadı.")
                    }
                }) { Text(t("Ayarla")) }
            }
            if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        SubExpand("🔔 " + t("Hatırlatmalar")) {
            Text(t("Hangi vakitler?"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PrayerCalc.keys.forEach { k ->
                    FilterChip(selected = k in s.prayerKeys, onClick = {
                        Actions.settings { it.copy(prayerKeys = if (k in it.prayerKeys) it.prayerKeys - k else it.prayerKeys + k) }
                    }, label = { Text(PrayerNotify.name(k)) })
                }
            }
            SwitchRow(t("Vaktinde hatırlat"), s.prayerOnTime) { v -> Actions.settings { it.copy(prayerOnTime = v) } }
            Text(t("Vakitten önce"))
            SingleChips(listOf(0 to t("Kapalı"), 15 to t("15 dk"), 30 to t("30 dk")), s.prayerBefore) { v -> Actions.settings { it.copy(prayerBefore = v) } }
            SwitchRow(t("Alarm sesiyle çal"), s.prayerAlarm, t("Vakit girince alarm sesi çalar (Sustur ile durur)")) { v -> Actions.settings { it.copy(prayerAlarm = v) } }
            if (Build.VERSION.SDK_INT >= 26) TextButton(onClick = {
                runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(AndroidSettings.EXTRA_CHANNEL_ID, Notifier.CH_PRAYER)) }
            }) { Text("🎵 " + t("Alarm sesini seç (ör. ezan kaydın)")) }
            if (s.gender != "male" && s.cycleOn)
                SwitchRow(t("Regl günlerinde hatırlatma"), !s.prayerSkipPeriod) { v -> Actions.settings { it.copy(prayerSkipPeriod = !v) } }
        }

        SubExpand("🌙 " + t("Ramazan")) {
            SwitchRow(t("Ramazan hatırlatmaları"), s.ramadanOn, t("Yalnızca Ramazan ayında çalışır")) { v -> Actions.settings { it.copy(ramadanOn = v) } }
            if (s.ramadanOn) {
                SwitchRow(t("Sahur"), s.sahurOn) { v -> Actions.settings { it.copy(sahurOn = v) } }
                if (s.sahurOn) SingleChips(listOf(30 to t("30 dk"), 45 to t("45 dk"), 60 to t("1 sa"), 90 to t("1,5 sa")), s.sahurLead) { v -> Actions.settings { it.copy(sahurLead = v) } }
                SwitchRow(t("İmsak (oruç başlangıcı)"), s.imsakOn) { v -> Actions.settings { it.copy(imsakOn = v) } }
                SwitchRow(t("İftar"), s.iftarOn) { v -> Actions.settings { it.copy(iftarOn = v) } }
                Text(t("Hicri takvim düzeltmesi (yalnızca Diyanet tablosu yokken)"), style = MaterialTheme.typography.bodySmall)
                SingleChips(listOf(-1 to "−1", 0 to "0", 1 to "+1"), s.hijriAdj) { v -> Actions.settings { it.copy(hijriAdj = v) } }
            }
        }
    }
}

@Composable
private fun TimesRow(d: PrayerDay, next: Int? = null, light: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        PrayerCalc.keys.forEachIndexed { i, k ->
            val sel = i == next
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) Color.White.copy(alpha = if (light) 0.28f else 0f) else Color.Transparent).padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PrayerNotify.name(k).substringBefore(" ("), style = MaterialTheme.typography.labelSmall, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                Text(d.times[i].toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Bugün ekranı: sıradaki vakit ve geri sayım; Ramazan'da imsak/iftar. */
@Composable
fun PrayerCard(data: AppData) {
    val s = data.settings
    if (!s.prayerOn) return
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = LocalDateTime.now() } }
    val days = remember(now.toLocalDate(), s.hijriAdj) { (0..1L).mapNotNull { PrayerRepo.day(ctx, LocalDate.now().plusDays(it), s.hijriAdj) } }
    val d = days.firstOrNull() ?: return
    val next = com.virtus.remens.prayer.PrayerPlan.nextOf(days, now)
    val colors = if (d.ramadan) listOf(Color(0xFF3B1F6B), Color(0xFF9C36B5)) else listOf(Color(0xFF0B7285), Color(0xFF2F9E44))
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(colors)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (d.ramadan) "🌙 " + t("Ramazan") + " · " else "🕌 ") + hijriText(d), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text(PrayerRepo.loc(ctx)?.place?.substringBefore(',') ?: "", style = MaterialTheme.typography.labelMedium)
                }
                next?.let { (i, at) ->
                    val left = Duration.between(now, at)
                    val h = left.toHours(); val m = left.toMinutes() % 60
                    val label = when {
                        d.ramadan && i == 4 && s.iftarOn -> t("İftara")
                        d.ramadan && i == 0 && s.imsakOn -> t("İmsaka")
                        else -> tf("{0} vaktine", PrayerNotify.name(PrayerCalc.keys[i]).substringBefore(" ("))
                    }
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    Text(if (h > 0) tf("{0} sa {1} dk", h, m) else tf("{0} dk", m), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                }
                TimesRow(d, next?.takeIf { it.second.toLocalDate() == d.date }?.first, light = true)
            }
        }
    }
}
