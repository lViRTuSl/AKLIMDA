package com.virtus.remens.ui

import android.Manifest
import android.annotation.SuppressLint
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
            CompositionLocalProvider(LocalNested provides true) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            }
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
fun PrayerSettings(data: AppData, open0: Boolean = false) {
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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        @Suppress("DEPRECATION") val u = r.data?.getParcelableExtra<android.net.Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (r.resultCode == android.app.Activity.RESULT_OK) Actions.settings { it.copy(prayerSound = u?.toString() ?: "") }
    }
    val fileSound = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            Actions.settings { it.copy(prayerSound = u.toString()) }
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) refresh(true) else msg = t("Konum izni verilmedi; şehri elle girebilirsin.")
    }

    ExpandSection("⚙️ " + t("Namaz ayarları"), open0 = open0, trailing = {
        Switch(checked = s.prayerOn, onCheckedChange = { on ->
            Actions.settings { it.copy(prayerOn = on) }
            if (on) {
                val req = mutableListOf<String>()
                if (!PrayerRepo.hasPermission(ctx)) req += listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33 && !Reliability.notifPerm(ctx)) req += Manifest.permission.POST_NOTIFICATIONS
                if (req.isEmpty()) refresh(false) else perm.launch(req.toTypedArray())
            }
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
            if (s.prayerAlarm) {
                Text(t("Alarm sesi"))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(soundName(ctx, s.prayerSound), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        picker.launch(Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALARM or android.media.RingtoneManager.TYPE_RINGTONE)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, s.prayerSound.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }))
                    }) { Text("🎵 " + t("Seç")) }
                    TextButton(onClick = { fileSound.launch(arrayOf("audio/*")) }) { Text("📁 " + t("Dosya")) }
                }
                Text(t("Alarm süresi"))
                SingleChips(listOf(1 to t("1 dk"), 3 to t("3 dk"), 5 to t("5 dk"), 10 to t("10 dk")), s.prayerAlarmMin) { v -> Actions.settings { it.copy(prayerAlarmMin = v) } }
                SwitchRow(t("Ses kısıksa yükselt"), s.prayerForceVol, t("Alarm sesi %70'in altındaysa çalarken yükseltilir, sonra eski haline döner")) { v -> Actions.settings { it.copy(prayerForceVol = v) } }
            }
            if (s.gender != "male" && s.cycleOn)
                SwitchRow(t("Regl günlerinde hatırlatma"), !s.prayerSkipPeriod) { v -> Actions.settings { it.copy(prayerSkipPeriod = !v) } }
        }

        ReliabilityBox(tick) { tick++ }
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
                if (!Reliability.allOk(ctx)) Text("⚠️ " + t("Alarm çalmayabilir: Ben > Namaz vakitleri > Alarm güvenilirliği bölümünden düzelt."), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun soundName(ctx: android.content.Context, uri: String): String =
    if (uri.isBlank()) t("Varsayılan alarm sesi")
    else runCatching { android.media.RingtoneManager.getRingtone(ctx, android.net.Uri.parse(uri))?.getTitle(ctx) }.getOrNull()
        ?: runCatching { ctx.contentResolver.query(android.net.Uri.parse(uri), arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()
        ?: t("Seçili ses")

/** Alarmın kesin çalması için gereken izin/ayar kontrolleri. */
object Reliability {
    fun notifPerm(ctx: android.content.Context) = Build.VERSION.SDK_INT < 33 ||
        androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun notifOn(ctx: android.content.Context): Boolean {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java) ?: return true
        if (!nm.areNotificationsEnabled()) return false
        return listOf(Notifier.CH_PRAYER_RING, Notifier.CH_PRAYER_INFO).all { (nm.getNotificationChannel(it)?.importance ?: 4) != android.app.NotificationManager.IMPORTANCE_NONE }
    }
    fun exact(ctx: android.content.Context) = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() != false
    fun battery(ctx: android.content.Context) = ctx.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) != false
    fun fullScreen(ctx: android.content.Context) = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(android.app.NotificationManager::class.java)?.canUseFullScreenIntent() != false
    fun volume(ctx: android.content.Context) = (ctx.getSystemService(android.media.AudioManager::class.java)?.getStreamVolume(android.media.AudioManager.STREAM_ALARM) ?: 1) > 0
    fun allOk(ctx: android.content.Context) = notifPerm(ctx) && notifOn(ctx) && exact(ctx) && battery(ctx) && fullScreen(ctx)
}

@Composable
fun ReliabilityBox(tick: Int, onChange: () -> Unit) {
    val ctx = LocalContext.current
    var r by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) r++ }
        lifecycle.lifecycle.addObserver(o); onDispose { lifecycle.lifecycle.removeObserver(o) }
    }
    val notifReq = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { r++; onChange() }
    fun open(i: Intent) { runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
    val pkg = android.net.Uri.parse("package:" + ctx.packageName)
    key(r, tick) {
        val ok = Reliability.allOk(ctx)
        SubExpand((if (ok) "✅ " else "⚠️ ") + t("Alarm güvenilirliği")) {
            @Composable fun row(good: Boolean, label: String, fix: () -> Unit) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (good) "✅" else "❌", Modifier.width(30.dp))
                    Text(label, Modifier.weight(1f))
                    if (!good) TextButton(onClick = fix) { Text(t("Düzelt")) }
                }
            }
            row(Reliability.notifPerm(ctx), t("Bildirim izni")) {
                if (Build.VERSION.SDK_INT >= 33) notifReq.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            row(Reliability.notifOn(ctx), t("Namaz bildirim kanalları açık")) {
                open(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
            row(Reliability.exact(ctx), t("Tam zamanında alarm izni")) {
                if (Build.VERSION.SDK_INT >= 31) open(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
            }
            row(Reliability.battery(ctx), t("Pil kısıtlaması yok")) {
                @SuppressLint("BatteryLife") val i = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
                open(i)
            }
            row(Reliability.fullScreen(ctx), t("Kilit ekranında tam ekran alarm")) {
                if (Build.VERSION.SDK_INT >= 34) open(Intent(AndroidSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
            }
            row(Reliability.volume(ctx), t("Alarm sesi açık")) {
                ctx.getSystemService(android.media.AudioManager::class.java)?.adjustStreamVolume(android.media.AudioManager.STREAM_ALARM, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI); r++
            }
            val keep = com.virtus.remens.data.Repo.data.value.settings.keepAlive
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (keep) "✅" else "❌", Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Bildirim alanında sürekli kal"))
                    Text(t("Uygulamanın arka planda kapatılmasını önler"), style = MaterialTheme.typography.labelSmall)
                }
                Switch(checked = keep, onCheckedChange = { on ->
                    Actions.settings { it.copy(keepAlive = on) }
                    if (on) com.virtus.remens.notify.StatusService.ensure(ctx) else com.virtus.remens.notify.StatusService.stop(ctx)
                    r++
                })
            }
            OemAutostart.intent(ctx)?.let { i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⚙️", Modifier.width(30.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tf("{0}: Otomatik başlatma", OemAutostart.brand()))
                        Text(t("Açılan ekranda AKLIMDA'yı aç; pil ayarında \"Kısıtlama yok\" seç."), style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { open(i) }) { Text(t("Aç")) }
                }
            }
            Text(t("Son uygulamalar ekranında AKLIMDA'yı aşağı çekip kilitlemen (🔒) de kapanmasını önler."), style = MaterialTheme.typography.labelSmall)
            Button(onClick = {
                com.virtus.remens.notify.Scheduler.testPrayer(ctx)
                android.widget.Toast.makeText(ctx, t("10 saniye içinde test alarmı çalacak. Ekranı kilitleyip deneyebilirsin."), android.widget.Toast.LENGTH_LONG).show()
            }) { Text("🔔 " + t("Test alarmı (10 sn)")) }
        }
    }
}

/** Ana ekrandaki "Namaz" sayfası: büyük, okunaklı, yaşlılar için sade. */
@Composable
fun PrayerScreen(data: AppData, modifier: Modifier = Modifier) {
    val s = data.settings
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = LocalDateTime.now() } }
    val days = remember(now.toLocalDate(), s.hijriAdj, s.prayerOn, data.settings) { (0..1L).mapNotNull { PrayerRepo.day(ctx, LocalDate.now().plusDays(it), s.hijriAdj) } }
    androidx.compose.foundation.lazy.LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text("🕌 " + t("Namaz vakitleri"), Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        if (!s.prayerOn || days.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (!s.prayerOn) t("Namaz vakitleri kapalı") else t("Konum bekleniyor"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(if (!s.prayerOn) t("Aşağıdaki \"Namaz ayarları\" anahtarını aç. Konumuna göre Diyanet vakitleri gelir, vakit girince alarm çalar.")
                            else t("Konum izni ver ya da aşağıda şehrini yaz."), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item { PrayerSettings(data, open0 = true) }
            return@LazyColumn
        }
        val d = days.first()
        val next = com.virtus.remens.prayer.PrayerPlan.nextOf(days, now)
        val nextIdx = next?.takeIf { it.second.toLocalDate() == d.date }?.first
        // Büyük sayaç
        item {
            val colors = if (d.ramadan) listOf(Color(0xFF3B1F6B), Color(0xFF9C36B5)) else listOf(Color(0xFF0B7285), Color(0xFF2F9E44))
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(colors)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("📍 " + (PrayerRepo.loc(ctx)?.place ?: ""), style = MaterialTheme.typography.titleMedium)
                        Text((if (d.ramadan) "🌙 " else "") + hijriText(d), style = MaterialTheme.typography.titleMedium)
                        next?.let { (i, at) ->
                            val left = Duration.between(now, at)
                            val h = left.toHours(); val m = left.toMinutes() % 60
                            val name = when {
                                d.ramadan && i == 4 && s.iftarOn -> t("İftar")
                                d.ramadan && i == 0 && s.imsakOn -> t("İmsak")
                                else -> PrayerNotify.name(PrayerCalc.keys[i]).substringBefore(" (")
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(tf("Sıradaki: {0} · {1}", name, at.toLocalTime().toString()), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(if (h > 0) tf("{0} sa {1} dk kaldı", h, m) else tf("{0} dk kaldı", m), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (!Reliability.allOk(ctx)) item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text("⚠️ " + t("Alarm çalmayabilir. Aşağıda \"Alarm güvenilirliği\" bölümünü aç ve ❌ olanlarda \"Düzelt\"e dokun."),
                    Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
        // Büyük vakit satırları; zil simgesiyle o vaktin hatırlatması açılıp kapanır
        item {
            Text(t("Bugünün vakitleri"), Modifier.padding(start = 20.dp, top = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(t("Zile dokunarak o vaktin alarmını açıp kapatabilirsin."), Modifier.padding(start = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
        PrayerCalc.keys.forEachIndexed { i, k ->
            item(key = k) {
                val passed = now.toLocalTime() >= d.times[i] && i != nextIdx
                val isNext = i == nextIdx
                val on = k in s.prayerKeys
                Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = MaterialTheme.shapes.large,
                    color = if (isNext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (isNext) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                    Row(Modifier.height(76.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(PrayerNotify.name(k).substringBefore(" ("), style = MaterialTheme.typography.headlineSmall,
                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (passed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface)
                            if (isNext) Text(t("Sıradaki vakit"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(d.times[i].toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                            color = if (passed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Surface(onClick = { Actions.settings { it.copy(prayerKeys = if (on) it.prayerKeys - k else it.prayerKeys + k) } },
                            shape = androidx.compose.foundation.shape.CircleShape, modifier = Modifier.size(52.dp),
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) {
                            Box(contentAlignment = Alignment.Center) { Text(if (on) "🔔" else "🔕", style = MaterialTheme.typography.titleLarge) }
                        }
                    }
                }
            }
        }
        if (d.ramadan) item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.SpaceAround) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🌙 " + t("Sahur / İmsak"), style = MaterialTheme.typography.titleMedium)
                        Text(d.imsak.toString(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🍽️ " + t("İftar"), style = MaterialTheme.typography.titleMedium)
                        Text(d.aksam.toString(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        // En çok kullanılan iki ayar, büyük düğmelerle
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Vakitten önce de hatırlat"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to t("Hayır"), 15 to t("15 dk"), 30 to t("30 dk")).forEach { (v, l) ->
                        val sel = s.prayerBefore == v
                        Surface(onClick = { Actions.settings { it.copy(prayerBefore = v) } }, Modifier.weight(1f).height(56.dp), shape = MaterialTheme.shapes.large,
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(l, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                Surface(onClick = { Actions.settings { it.copy(prayerAlarm = !it.prayerAlarm) } }, Modifier.fillMaxWidth().height(64.dp), shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s.prayerAlarm) "🔊" else "🔈", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.width(12.dp))
                        Text(if (s.prayerAlarm) t("Vakit girince alarm çalar") else t("Sadece bildirim gelir (alarm yok)"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Switch(checked = s.prayerAlarm, onCheckedChange = null)
                    }
                }
                OutlinedButton(onClick = {
                    com.virtus.remens.notify.Scheduler.testPrayer(ctx)
                    android.widget.Toast.makeText(ctx, t("10 saniye içinde test alarmı çalacak. Ekranı kilitleyip deneyebilirsin."), android.widget.Toast.LENGTH_LONG).show()
                }, Modifier.fillMaxWidth().height(56.dp)) { Text("🔔 " + t("Alarmı dene (10 sn sonra çalar)"), style = MaterialTheme.typography.titleMedium) }
            }
        }
        item { PrayerSettings(data) }
    }
}

/** Üreticiye özel "otomatik başlatma / arka plan" ayar ekranları. */
object OemAutostart {
    fun brand(): String = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    private val list = listOf(
        "xiaomi" to listOf("com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity"),
        "redmi" to listOf("com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity"),
        "poco" to listOf("com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity"),
        "huawei" to listOf("com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.optimize.process.ProtectActivity"),
        "honor" to listOf("com.hihonor.systemmanager/com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        "oppo" to listOf("com.coloros.safecenter/com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter/com.coloros.safecenter.startupapp.StartupAppListActivity", "com.oppo.safe/com.oppo.safe.permission.startup.StartupAppListActivity"),
        "realme" to listOf("com.coloros.safecenter/com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        "oneplus" to listOf("com.oneplus.security/com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
        "vivo" to listOf("com.vivo.permissionmanager/com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        "asus" to listOf("com.asus.mobilemanager/com.asus.mobilemanager.autostart.AutoStartActivity"),
        "samsung" to listOf("com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity",
            "com.samsung.android.sm/com.samsung.android.sm.battery.ui.BatteryActivity"),
        "tecno" to listOf("com.transsion.phonemaster/com.cyin.himgr.autostart.AutoStartActivity"),
        "infinix" to listOf("com.transsion.phonemaster/com.cyin.himgr.autostart.AutoStartActivity")
    )
    fun intent(ctx: android.content.Context): Intent? {
        val m = Build.MANUFACTURER.lowercase(); val b = Build.BRAND.lowercase()
        val comps = list.firstOrNull { (k, _) -> m.contains(k) || b.contains(k) }?.second ?: return null
        return comps.map { Intent().setComponent(android.content.ComponentName.unflattenFromString(it)) }
            .firstOrNull { it.resolveActivity(ctx.packageManager) != null }
            ?: Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))
    }
}
