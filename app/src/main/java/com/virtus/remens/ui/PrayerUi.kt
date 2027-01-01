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
import com.virtus.remens.prayer.PrayerPlan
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
    Card(Modifier.fillMaxWidth().padding(horizontal = if (LocalBig.current) 12.dp else 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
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

/** Ayarlar > Namaz sekmesi. basic: yalnız ana anahtar ve gerekiyorsa konum (Namaz ekranında, kapalıyken). */
@Composable
fun PrayerSettings(data: AppData, basic: Boolean = false) {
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

    // 1. Ana anahtar ve bugünün vakitleri
    Section("") {
        BigSwitch("🕌 " + t("Namaz vakitlerini hatırlat"), s.prayerOn, if (s.prayerOn) "" else t("Açınca konumuna göre Diyanet vakitleriyle namaz hatırlatması ve alarm kurulur.")) { on ->
            Actions.settings { it.copy(prayerOn = on) }
            if (on) {
                val req = mutableListOf<String>()
                if (!PrayerRepo.hasPermission(ctx)) req += listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                if (Build.VERSION.SDK_INT >= 33 && !Reliability.notifPerm(ctx)) req += Manifest.permission.POST_NOTIFICATIONS
                if (req.isEmpty()) refresh(false) else perm.launch(req.toTypedArray())
            }
        }
        if (s.prayerOn) today?.let { d ->
            Hint(listOfNotNull(loc?.place?.takeIf { it.isNotBlank() }, hijriText(d)).joinToString(" · "))
            TimesRow(d, s)
            Hint(tf("Kaynak: {0}", if (d.source == "Diyanet") t("Diyanet İşleri vakit tablosu") else t("Diyanet yöntemiyle cihazda hesap")))
        } ?: Text(t("Vakitler için konum gerekli."), style = MaterialTheme.typography.titleMedium)
    }
    if (!s.prayerOn) return

    val location = @Composable {
        Section("📍 " + t("Konum")) {
            Text(loc?.let { tf("{0} · güncelleme: {1}", it.place.ifBlank { "—" }, if (it.at > 0) java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it.at)) else "—") } ?: t("Konum yok"), style = MaterialTheme.typography.titleMedium)
            Hint(if (loc?.manual == true) t("Elle girilen şehir kullanılıyor.") else t("Konum 6 saatte bir otomatik güncellenir."))
            BigBtn("📍 " + if (busy) t("Güncelleniyor…") else t("Konumu şimdi güncelle"), enabled = !busy) {
                PrayerRepo.useGps(ctx)
                if (PrayerRepo.hasPermission(ctx)) refresh(true) else perm.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
            }
            TextF(t("veya şehir / ilçe"), city) { city = it }
            if (city.length >= 3) BigBtn(t("Bu şehri kullan"), Btn.MAIN, enabled = !busy) {
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { PrayerRepo.setManual(ctx, city) }
                    withContext(Dispatchers.IO) { Scheduler.rescheduleAll(ctx) }
                    busy = false; tick++; msg = if (ok) "" else t("Şehir bulunamadı.")
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
            if (Build.VERSION.SDK_INT >= 29 && !PrayerRepo.hasBackground(ctx)) {
                if (PrayerRepo.hasPermission(ctx)) BigBtn(t("Arka planda da güncelle")) { bgPerm.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
                Hint(t("Arka plan izni yoksa konum, uygulamayı açtığında güncellenir (\"Her zaman izin ver\" seçeneği)."))
            }
        }
    }
    if (today == null) location()
    if (basic) return

    // 2. Sabah alarmının saati
    Section("🌅 " + t("Sabah alarmı ne zaman çalsın?")) {
        val ref = today?.copy(hijriMonth = 1) // Ramazan'da da iki seçeneğin normal günlerdeki saati görünsün
        fun at(mode: String) = ref?.let { " " + tf("Bugün {0}.", PrayerPlan.fajrAt(s.copy(fajrMode = mode), it)) } ?: ""
        BigChoices(listOf(
            Triple("ezan", t("Ezan saatinde"), tf("Hanefi mezhebine göre: güneş doğmadan {0} dakika önce.", s.fajrLead) + at("ezan")),
            Triple("imsak", t("İmsakta"), t("Sabah namazının vakti girer girmez.") + at("imsak"))
        ), if (s.fajrMode == "ezan") "ezan" else "imsak") { v -> Actions.settings { it.copy(fajrMode = v) } }
        if (s.fajrMode == "ezan") {
            Stepper(t("Güneş doğmadan kaç dakika önce?"), s.fajrLead, PrayerPlan.LEAD_MIN..PrayerPlan.LEAD_MAX, step = 5, suffix = t(" dk")) { v -> Actions.settings { it.copy(fajrLead = v) } }
            Hint(t("Ezan saati ile göre değişebilir; camindeki ezana göre ayarla. Ramazan'da alarm kendiliğinden imsakta çalar."))
        }
    }

    // 3. Hangi vakitler
    Section("🔔 " + t("Hangi vakitlerde hatırlatayım?")) {
        val split = today?.let { PrayerPlan.fajrSplit(s, it) } == true
        PrayerCalc.keys.forEachIndexed { i, k ->
            val time = today?.let { PrayerPlan.times(s, it)[i].toString() } ?: ""
            val note = when { i == 0 && split -> t("ezan saati"); i == 0 -> t("imsak"); i == 1 -> t("sessiz bildirim"); else -> "" }
            BigSwitch(PrayerNotify.name(k).substringBefore(" ("), k in s.prayerKeys, listOf(time, note).filter { it.isNotEmpty() }.joinToString(" · ")) { on ->
                Actions.settings { it.copy(prayerKeys = if (on) it.prayerKeys + k else it.prayerKeys - k) }
            }
        }
    }

    // 4. Nasıl hatırlatsın
    Section("🔊 " + t("Nasıl hatırlatayım?")) {
        SwitchRow(t("Vaktinde hatırlat"), s.prayerOnTime) { v -> Actions.settings { it.copy(prayerOnTime = v) } }
        SwitchRow(t("Alarm sesiyle çal"), s.prayerAlarm, t("Kapalıyken yalnız bildirim gelir")) { v -> Actions.settings { it.copy(prayerAlarm = v) } }
        Text(t("Vakitten önce de hatırlat"), style = MaterialTheme.typography.titleMedium)
        SingleChips(listOf(0 to t("Hayır"), 15 to t("15 dk"), 30 to t("30 dk")), s.prayerBefore) { v -> Actions.settings { it.copy(prayerBefore = v) } }
        if (s.prayerAlarm) {
            Text(t("Alarm süresi"), style = MaterialTheme.typography.titleMedium)
            SingleChips(listOf(1 to t("1 dk"), 3 to t("3 dk"), 5 to t("5 dk"), 10 to t("10 dk")), s.prayerAlarmMin) { v -> Actions.settings { it.copy(prayerAlarmMin = v) } }
            Text(t("Alarm sesi") + ": " + soundName(ctx, s.prayerSound), style = MaterialTheme.typography.titleMedium)
            BigBtn("🎵 " + t("Ses seç")) {
                picker.launch(Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALARM or android.media.RingtoneManager.TYPE_RINGTONE)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, s.prayerSound.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }))
            }
            BigBtn("📁 " + t("Telefondan ezan kaydı seç")) { fileSound.launch(arrayOf("audio/*")) }
            SwitchRow(t("Ses kısıksa yükselt"), s.prayerForceVol, t("Alarm sesi %70'in altındaysa çalarken yükseltilir, sonra eski haline döner")) { v -> Actions.settings { it.copy(prayerForceVol = v) } }
        }
        if (s.gender != "male" && s.cycleOn)
            SwitchRow(t("Regl günlerinde hatırlatma"), !s.prayerSkipPeriod) { v -> Actions.settings { it.copy(prayerSkipPeriod = !v) } }
        TestAlarmButton()
    }

    // 5. Ramazan
    Section("🌙 " + t("Ramazan")) {
        SwitchRow(t("Ramazan hatırlatmaları"), s.ramadanOn, t("Yalnızca Ramazan ayında çalışır")) { v -> Actions.settings { it.copy(ramadanOn = v) } }
        if (s.ramadanOn) {
            SwitchRow(t("Sahur"), s.sahurOn) { v -> Actions.settings { it.copy(sahurOn = v) } }
            if (s.sahurOn) {
                Text(t("İmsaktan ne kadar önce?"), style = MaterialTheme.typography.titleMedium)
                SingleChips(listOf(30 to t("30 dk"), 45 to t("45 dk"), 60 to t("1 sa"), 90 to t("1,5 sa")), s.sahurLead) { v -> Actions.settings { it.copy(sahurLead = v) } }
            }
            SwitchRow(t("İmsak (oruç başlangıcı)"), s.imsakOn) { v -> Actions.settings { it.copy(imsakOn = v) } }
            SwitchRow(t("İftar"), s.iftarOn) { v -> Actions.settings { it.copy(iftarOn = v) } }
        }
    }
    if (today != null) location()
    ExpandSection("⚙️ " + t("Gelişmiş")) {
        Text(t("Hicri takvim düzeltmesi (yalnızca Diyanet tablosu yokken)"), style = MaterialTheme.typography.titleMedium)
        SingleChips(listOf(-1 to "−1", 0 to "0", 1 to "+1"), s.hijriAdj) { v -> Actions.settings { it.copy(hijriAdj = v) } }
    }
}

@Composable
fun TestAlarmButton() {
    val ctx = LocalContext.current
    BigBtn("🔔 " + t("Alarmı dene (10 sn sonra çalar)")) {
        Scheduler.testPrayer(ctx)
        android.widget.Toast.makeText(ctx, t("10 saniye içinde test alarmı çalacak. Ekranı kilitleyip deneyebilirsin."), android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun TimesRow(d: PrayerDay, s: com.virtus.remens.data.Settings, next: Int? = null, light: Boolean = false) {
    val times = PrayerPlan.times(s, d)
    // Büyük yazı boyutunda altı saat yan yana sığmaz: iki sıraya böl
    val perRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 3 else 6
    PrayerCalc.keys.indices.chunked(perRow).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        row.forEach { i ->
            val k = PrayerCalc.keys[i]
            val sel = i == next
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) Color.White.copy(alpha = if (light) 0.28f else 0f) else Color.Transparent).padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PrayerNotify.name(k).substringBefore(" ("), style = MaterialTheme.typography.labelSmall, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                Text(times[i].toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    } }
    if (PrayerPlan.fajrSplit(s, d)) Text(tf("Sabah: ezan saati {0} · İmsak {1}", times[0], d.imsak), style = MaterialTheme.typography.bodySmall)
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
    val next = PrayerPlan.nextOf(s, days, now)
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
                    val dn = days.firstOrNull { it.date == at.toLocalDate() } ?: d
                    val split = PrayerPlan.fajrSplit(s, dn)
                    val label = when {
                        i == 0 && split -> t("Sabah ezanına")
                        d.ramadan && i == 4 && s.iftarOn -> t("İftara")
                        dn.ramadan && i == 0 && s.imsakOn -> t("İmsaka")
                        else -> tf("{0} vaktine", PrayerNotify.name(PrayerCalc.keys[i]).substringBefore(" ("))
                    }
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    Text(if (h > 0) tf("{0} sa {1} dk", h, m) else tf("{0} dk", m), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                }
                TimesRow(d, s, next?.takeIf { it.second.toLocalDate() == d.date }?.first, light = true)
                if (!Reliability.allOk(ctx)) Text("⚠️ " + t("Alarm çalmayabilir: Ayarlar > Bildirim bölümünden düzelt."), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun soundName(ctx: android.content.Context, uri: String): String =
    if (uri.isBlank()) t("Varsayılan alarm sesi")
    else runCatching { android.media.RingtoneManager.getRingtone(ctx, android.net.Uri.parse(uri))?.getTitle(ctx) }.getOrNull()
        ?: runCatching { ctx.contentResolver.query(android.net.Uri.parse(uri), arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()
        ?: t("Seçili ses")

/** Alarmın kesin çalması için gereken izin/ayar kontrolleri (Ayarlar > Bildirim). */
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
fun ReliabilityBox() {
    val ctx = LocalContext.current
    var r by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) r++ }
        lifecycle.lifecycle.addObserver(o); onDispose { lifecycle.lifecycle.removeObserver(o) }
    }
    val notifReq = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { r++ }
    fun open(i: Intent) { runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
        runCatching { ctx.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
    val pkg = android.net.Uri.parse("package:" + ctx.packageName)
    key(r) {
        val ok = Reliability.allOk(ctx)
        Section((if (ok) "✅ " else "⚠️ ") + t("Alarm ve bildirim izinleri")) {
            Text(if (ok) t("Hatırlatmalar sorunsuz çalışacak") else t("Hatırlatmaların çalması için ❌ olanlarda \"Düzelt\"e dokun."), style = MaterialTheme.typography.titleMedium)
            @Composable fun row(good: Boolean, label: String, fix: () -> Unit) {
                Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (good) "✅" else "❌", Modifier.width(36.dp), style = MaterialTheme.typography.titleMedium)
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (!good) Button(onClick = fix, Modifier.heightIn(min = 52.dp).padding(start = 8.dp), shape = RoundedCornerShape(16.dp)) { Text(t("Düzelt"), style = MaterialTheme.typography.titleMedium) }
                }
            }
            row(Reliability.notifPerm(ctx), t("Bildirim izni")) {
                if (Build.VERSION.SDK_INT >= 33) notifReq.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            row(Reliability.notifOn(ctx), t("Bildirimler açık")) {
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
            SwitchRow(t("Bildirim alanında sürekli kal"), keep, t("Uygulamanın arka planda kapatılmasını önler")) { on ->
                Actions.settings { it.copy(keepAlive = on) }
                if (on) com.virtus.remens.notify.StatusService.ensure(ctx) else com.virtus.remens.notify.StatusService.stop(ctx)
                r++
            }
            OemAutostart.intent(ctx)?.let { i ->
                BigBtn("⚙️ " + tf("{0}: Otomatik başlatma", OemAutostart.brand())) { open(i) }
                Hint(t("Açılan ekranda AKLIMDA'yı aç; pil ayarında \"Kısıtlama yok\" seç."))
            }
            TestAlarmButton()
            Hint(t("Son uygulamalar ekranında AKLIMDA'yı aşağı çekip kilitlemen (🔒) de kapanmasını önler."))
        }
    }
}

/** Ana ekrandaki "Namaz" sayfası: büyük, okunaklı, yaşlılar için sade. */
@Composable
fun PrayerScreen(data: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val s = data.settings
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = LocalDateTime.now() } }
    val days = remember(now.toLocalDate(), s.hijriAdj, s.prayerOn, data.settings, PrayerRepo.loc(ctx)?.at) { (0..1L).mapNotNull { PrayerRepo.day(ctx, LocalDate.now().plusDays(it), s.hijriAdj) } }
    androidx.compose.foundation.lazy.LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text("🕌 " + t("Namaz vakitleri"), Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        if (!s.prayerOn || days.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (!s.prayerOn) t("Namaz vakitleri kapalı") else t("Konum bekleniyor"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(if (!s.prayerOn) t("Aşağıdaki anahtarı aç. Konumuna göre Diyanet vakitleri gelir, vakit girince alarm çalar.")
                            else t("Konum izni ver ya da aşağıda şehrini yaz."), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            item { CompositionLocalProvider(LocalBig provides true) { Column { PrayerSettings(data, basic = true) } } }
            return@LazyColumn
        }
        val d = days.first()
        val next = PrayerPlan.nextOf(s, days, now)
        val split = PrayerPlan.fajrSplit(s, d)
        val times = PrayerPlan.times(s, d)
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
                            val dn = days.firstOrNull { it.date == at.toLocalDate() } ?: d
                            val name = when {
                                d.ramadan && i == 4 && s.iftarOn -> t("İftar")
                                dn.ramadan && i == 0 && s.imsakOn -> t("İmsak")
                                else -> PrayerNotify.label(i, PrayerPlan.fajrSplit(s, dn))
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
            ReliabilityWarning(nav)
        }
        // Büyük vakit satırları; zil simgesiyle o vaktin hatırlatması açılıp kapanır
        item {
            Text(t("Bugünün vakitleri"), Modifier.padding(start = 20.dp, top = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(t("Zile dokunarak o vaktin alarmını açıp kapatabilirsin."), Modifier.padding(start = 20.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
        PrayerCalc.keys.forEachIndexed { i, k ->
            item(key = k) {
                val passed = now.toLocalTime() >= times[i] && i != nextIdx
                val isNext = i == nextIdx
                val on = k in s.prayerKeys
                Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = MaterialTheme.shapes.large,
                    color = if (isNext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (isNext) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                    Row(Modifier.heightIn(min = 76.dp).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(PrayerNotify.name(k).substringBefore(" ("), style = MaterialTheme.typography.headlineSmall,
                                fontWeight = if (isNext) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (passed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface)
                            if (i == 0 && split) Text(tf("Ezan saati · İmsak {0}", d.imsak), style = MaterialTheme.typography.bodyMedium)
                            if (isNext) Text(t("Sıradaki vakit"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(times[i].toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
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
        item {
            CompositionLocalProvider(LocalBig provides true) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigBtn("⚙️ " + t("Namaz ayarları"), Btn.MAIN) { nav.settings("namaz") }
                    TestAlarmButton()
                }
            }
        }
    }
}

/** İzin eksikse: dokununca Ayarlar > Bildirim açılır. */
@Composable
fun ReliabilityWarning(nav: Nav) {
    Card(onClick = { nav.settings("bildirim") }, Modifier.fillMaxWidth().padding(horizontal = if (LocalBig.current) 12.dp else 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
        Text("⚠️ " + t("Hatırlatmalar çalmayabilir. Düzeltmek için buraya dokun."), Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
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
