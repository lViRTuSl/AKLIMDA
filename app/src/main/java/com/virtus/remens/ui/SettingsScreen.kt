package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SysSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.virtus.remens.data.AppData
import com.virtus.remens.data.Appointment
import com.virtus.remens.data.Crypto
import com.virtus.remens.data.Goal
import com.virtus.remens.data.LabResult
import com.virtus.remens.data.Module
import com.virtus.remens.data.RType
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.Actions
import com.virtus.remens.report.PdfReport
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Composable
fun SettingsScreen(data: AppData, nav: Nav, modifier: Modifier) {
    val ctx = LocalContext.current
    val s = data.settings
    var pinDialog by remember { mutableStateOf(false) }
    var qrOpen by remember { mutableStateOf(false) }
    if (qrOpen) QrDialog { qrOpen = false }
    var wipeDialog by remember { mutableStateOf(false) }
    var pwMode by remember { mutableStateOf<String?>(null) } // "export" | "import"
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try {
                val bytes = Repo.exportBackup(password)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                Toast.makeText(ctx, t("Şifreli yedek kaydedildi"), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(ctx, tf("Yedek alınamadı: {0}", e.message), Toast.LENGTH_LONG).show() }
        }
        password = ""
    }
    val autoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) { }
            val pw = password
            Actions.settings { it.copy(autoBackupUri = uri.toString(), autoBackupPw = pw) }
            Thread { Repo.autoBackup(ctx) }.start()
            Toast.makeText(ctx, t("Otomatik yedek kuruldu"), Toast.LENGTH_SHORT).show()
        }
        password = ""
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { pendingImport = uri; pwMode = "import" }
    }

    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(t("Ben"), Modifier.padding(16.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        ModeSelector(data)
        // Hızlı erişim: büyük kutucuklar
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple("💬", t("Asistan"), "assistant"), Triple("📚", t("Bilgi"), "edu"), Triple("📖", t("Kılavuz"), "guide")).forEach { (ic, l, r) ->
                Surface(onClick = { nav.push(Route.Sub(r)) }, Modifier.weight(1f).height(84.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(ic, style = MaterialTheme.typography.headlineSmall)
                        Text(l, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // Telefon ayarları: eksik varsa tek yerden düzelt
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            colors = CardDefaults.cardColors(containerColor = if (Reliability.allOk(ctx)) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(12.dp)) {
                Text(if (Reliability.allOk(ctx)) "✅ " + t("Hatırlatmalar sorunsuz çalışacak") else "⚠️ " + t("Hatırlatmaların çalması için bazı izinler eksik. Aşağıyı açıp \"Düzelt\"e dokun."),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(4.dp))
                ReliabilityBox(0) {}
            }
        }
        Text(t("Ayarlar"), Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        ExpandSection("👤 " + t("Profil ve döngü")) {
            Section(t("Profil ve mod")) {
                TextF(t("Ad"), s.name) { v -> Actions.settings { it.copy(name = v) } }
                Text(t("Kullanıcı"))
                SingleChips(listOf("female" to "💗 " + t("Kadın"), "male" to "💙 " + t("Erkek")), s.gender) { g ->
                    Actions.settings { it.copy(gender = g, cycleOn = g == "female") }
                    setLauncher(ctx, g == "male", s.disguised)
                }
                SwitchRow(t("Regl / döngü takibi"), s.cycleOn, t("Kapalıyken regl, döngü ve doğurganlık özellikleri gizlenir")) { on -> Actions.settings { it.copy(cycleOn = on) } }
                if (s.cycleOn) {
                Text(t("Mod"))
                SingleChips(Goal.entries.map { it to it.label }, s.goal) { g -> Actions.settings { it.copy(goal = g) } }
                if (s.goal == Goal.PREGNANT) DateButton(t("Son adet tarihi"), s.pregnancyStart.toDate(), max = LocalDate.now()) { d -> Actions.settings { it.copy(pregnancyStart = d.toString()) } }
                Stepper(t("Varsayılan döngü"), s.avgCycle, 18..60, suffix = t(" gün")) { v -> Actions.settings { it.copy(avgCycle = v) } }
                Stepper(t("Varsayılan regl süresi"), s.avgPeriod, 2..10, suffix = t(" gün")) { v -> Actions.settings { it.copy(avgPeriod = v) } }
                Stepper(t("Luteal faz"), s.luteal, 9..17, suffix = t(" gün")) { v -> Actions.settings { it.copy(luteal = v) } }
                }
                DateButton(if (s.gender == "male") t("Son genel sağlık kontrolü") else t("Son jinekolog kontrolü"), s.lastGyneco.toDate(), max = LocalDate.now()) { d -> Actions.settings { it.copy(lastGyneco = d.toString()) } }
                var allergyText by remember(s.allergies) { mutableStateOf(s.allergies.joinToString(", ")) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextF(t("Alerjiler (virgülle)"), allergyText, Modifier.weight(1f)) { allergyText = it }
                    TextButton(onClick = { Actions.settings { it.copy(allergies = allergyText.split(',').map { x -> x.trim() }.filter { x -> x.isNotEmpty() }) } }) { Text(t("Kaydet")) }
                }
            }
            ProfilesSection(nav)
        }
        ExpandSection("🔔 " + t("Hatırlatmalar")) {
            Section("💊 " + t("Sıradaki ilaç dozu")) {
                SwitchRow(t("Bildirim alanında göster"), s.doseCard, t("Doza 1 saat kala sessizce yazar")) { on -> Actions.settings { it.copy(doseCard = on) } }
                Text(t("Sesli bildirim"), Modifier.padding(top = 8.dp))
                val sound = if (!s.on(RType.MEDS)) "off" else if (s.doseBefore) "before" else "at"
                SingleChips(listOf("at" to t("Doz saatinde"), "before" to t("1 saat önce"), "off" to t("Kapalı")), sound) { v ->
                    Actions.settings { it.copy(doseBefore = if (v == "off") it.doseBefore else v == "before", reminders = it.reminders + (RType.MEDS to (v != "off"))) }
                }
                Text(when (sound) {
                    "at" -> t("İlaç saatinde sesli bildirim gelir.")
                    "before" -> t("Ses ilaç saatinden 1 saat önce çalar; ilaç saatinde sessiz bildirim gelir.")
                    else -> t("İlaç için hiç sesli bildirim gelmez.")
                }, style = MaterialTheme.typography.bodySmall, color = if (sound == "off") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                if (sound != "off") {
                    Stepper(t("İlaç erteleme"), s.snoozeMin, 5..60, step = 5, suffix = t(" dk")) { v -> Actions.settings { it.copy(snoozeMin = v) } }
                    if (sound == "at") SwitchRow(t("Alarm gibi tam ekran ilaç hatırlatması"), s.medAlarm, t("Ekran kilitliyken de fotoğraflı hatırlatma açılır; Aldım/Ertele/Atla tek dokunuş")) { on -> Actions.settings { it.copy(medAlarm = on) } }
                }
            }
            Section(t("Hatırlatmalar")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeButton(t("Uyanış"), s.wake) { v -> Actions.settings { it.copy(wake = v) } }
                    TimeButton(t("Yatış"), s.sleep) { v -> Actions.settings { it.copy(sleep = v) } }
                }
                TimeButton(t("Günlük kayıt saati"), s.dailyLogTime) { v -> Actions.settings { it.copy(dailyLogTime = v) } }
                Stepper(t("Regl yaklaşıyor (kaç gün önce)"), s.periodSoonDays, 1..7, suffix = t(" gün")) { v -> Actions.settings { it.copy(periodSoonDays = v) } }
                Stepper(t("Ped/tampon hatırlatma"), s.tamponHours, 2..8, suffix = t(" sa")) { v -> Actions.settings { it.copy(tamponHours = v) } }
                if (s.has(Module.WATER)) {
                    Stepper(t("Su hedefi"), s.waterGoal, 1000..4000, step = 250, suffix = t(" ml")) { v -> Actions.settings { it.copy(waterGoal = v) } }
                    Stepper(t("Bardak"), s.waterStep, 100..750, step = 50, suffix = t(" ml")) { v -> Actions.settings { it.copy(waterStep = v) } }
                    Stepper(t("Su hatırlatma aralığı"), s.waterEveryH, 1..4, suffix = t(" sa")) { v -> Actions.settings { it.copy(waterEveryH = v) } }
                }
                if (s.has(Module.EXERCISE)) Stepper(t("Hareket hatırlatma aralığı"), s.moveEveryH, 1..4, suffix = t(" sa")) { v -> Actions.settings { it.copy(moveEveryH = v) } }
                val cycleTypes = setOf(RType.PERIOD_SOON, RType.PERIOD_START_ASK, RType.PERIOD_LATE, RType.PERIOD_END_ASK, RType.PMS, RType.SYMPTOM_FORECAST, RType.FERTILE, RType.BBT, RType.TAMPON, RType.PREG_TEST)
                RType.entries.filter { it != RType.MEDS && (s.cycleOn || it !in cycleTypes) }.forEach { t ->
                    SwitchRow(t.label, s.on(t)) { on -> Actions.settings { it.copy(reminders = it.reminders + (t to on)) } }
                }
            }
            Section(t("Bildirim izinleri")) {
                val notifOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
                Kv(t("Bildirimler"), if (notifOn) t("Açık") else t("Kapalı"))
                if (!notifOn) FilledTonalButton(onClick = {
                    ctx.startActivity(Intent(SysSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SysSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                }) { Text(t("Bildirimleri aç")) }
                if (Build.VERSION.SDK_INT >= 31) {
                    val am = ctx.getSystemService(AlarmManager::class.java)!!
                    val exact = am.canScheduleExactAlarms()
                    Kv(t("Tam zamanlı alarm"), if (exact) t("İzinli") else t("Kapalı (ilaç hatırlatmaları gecikebilir)"))
                    if (!exact) FilledTonalButton(onClick = {
                        ctx.startActivity(Intent(SysSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                    }) { Text(t("Alarm iznini ver")) }
                }
                Text(t("Bazı üreticiler (Xiaomi, Huawei, Samsung) pil tasarrufu için hatırlatmaları durdurabilir. AKLIMDA'yı pil optimizasyonundan çıkarman önerilir."), style = MaterialTheme.typography.bodySmall)
            }
        }
        ExpandSection("🩺 " + t("Sağlık kayıtları")) {
            Section(t("Sağlık kayıtları")) {
                listOf("emergency" to t("Acil durum kartı"), "appointments" to t("Doktor ve randevular"), "labs" to t("Tahliller"), "periods" to t("Regl kayıtlarını düzenle"), "import" to t("Başka uygulamadan içe aktar"))
                    .let { l -> if (s.gender == "male") listOf("screening" to t("Sağlık taramaları")) + l.filter { it.first != "periods" || s.cycleOn } else l }
                    .forEach { (k, label) -> Text(label, Modifier.fillMaxWidth().clickable { nav.push(Route.Sub(k)) }.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.primary) }
            }
            HealthConnectSection(data)
            PartnerSection(data)
            Section(t("Modüller")) {
                Module.entries.forEach { m -> SwitchRow(m.label, s.has(m)) { on -> Actions.settings { it.copy(modules = if (on) it.modules + m else it.modules - m) } } }
            }
        }
        ExpandSection("🎨 " + t("Görünüm ve dil")) {
            Section(t("Görünüm")) {
                Text(t("Tema"), style = MaterialTheme.typography.labelLarge)
                ThemePicker(s.theme) { id -> Actions.settings { it.copy(theme = id) } }
            }
            LanguageSection(data)
        }
        ExpandSection("🤖 " + t("Asistan ve yapay zekâ")) { AssistantSettings(data) }
        ExpandSection("💊 " + t("İlaç listesi (TİTCK)")) { DrugListSection() }
        ExpandSection("🔒 " + t("Gizlilik ve güvenlik")) {
            Section(t("Gizlilik ve güvenlik")) {
                SwitchRow(t("PIN kilidi"), s.pinHash.isNotEmpty(), t("Uygulama 1 dk arka planda kalınca kilitlenir")) { on ->
                    if (on) pinDialog = true else Actions.settings { it.copy(pinHash = "", pinSalt = "", biometric = false) }
                }
                if (s.pinHash.isNotEmpty()) SwitchRow(t("Parmak izi / yüz tanıma"), s.biometric) { on -> Actions.settings { it.copy(biometric = on) } }
                SwitchRow(t("Kilit ekranında gizli bildirim"), s.discreet, t("Kilit ekranında yalnızca \"Bir hatırlatman var\" görünür")) { on -> Actions.settings { it.copy(discreet = on) } }
                SwitchRow(t("Kamuflaj simgesi"), s.disguised, t("Ana ekranda \"Notlarım\" adıyla görünür")) { on ->
                    setDisguise(ctx, on); Actions.settings { it.copy(disguised = on) }
                }
                OutlinedButton(onClick = { wipeDialog = true }) { Text(t("Panik silme: tüm verileri sil"), color = MaterialTheme.colorScheme.error) }
            }
        }
        ExpandSection("💾 " + t("Yedek ve doktor raporu")) {
            Section(t("Yedek ve rapor")) {
                Text(t("Yedek dosyası belirlediğin parola ile AES-256 şifrelenir. Parolayı unutursan yedek açılamaz."), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { pwMode = "export" }) { Text(t("Yedek al")) }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text(t("Yedekten yükle")) }
                }
                Text(t("Otomatik haftalık yedek"), fontWeight = FontWeight.Medium)
                Text(t("Bir dosya seç (Google Drive, telefon veya SD kart). AKLIMDA her hafta o dosyanın üzerine şifreli yedek yazar."), style = MaterialTheme.typography.bodySmall)
                if (s.autoBackupUri.isNotBlank()) {
                    Kv(t("Son otomatik yedek"), if (s.lastAutoBackup > 0) java.time.Instant.ofEpochMilli(s.lastAutoBackup).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() else "-")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            Thread { val ok = Repo.autoBackup(ctx); (ctx as? android.app.Activity)?.runOnUiThread { Toast.makeText(ctx, if (ok) t("Yedeklendi") else t("Yedeklenemedi"), Toast.LENGTH_SHORT).show() } }.start()
                        }) { Text(t("Şimdi yedekle")) }
                        TextButton(onClick = { Actions.settings { it.copy(autoBackupUri = "", autoBackupPw = "") } }) { Text(t("Kapat")) }
                    }
                } else OutlinedButton(onClick = { pwMode = "auto" }) { Text(t("Otomatik yedeği kur")) }
                Text(t("Doktor raporu (PDF)"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 6, 12).forEach { mo ->
                        FilledTonalButton(onClick = {
                            try { PdfReport.share(ctx, PdfReport.create(ctx, Repo.data.value, mo)) }
                            catch (e: Exception) { Toast.makeText(ctx, t("Rapor oluşturulamadı"), Toast.LENGTH_SHORT).show() }
                        }) { Text(tf("Son {0} ay", mo)) }
                    }
                    OutlinedButton(onClick = { qrOpen = true }) { Text("▦ " + t("QR ile doktora göster")) }
                }
            }
        }
        ExpandSection("ℹ️ " + t("Güncelleme ve hakkında")) {
            UpdateSection(data)
            Section(t("Hakkında")) {
                Text(t("AKLIMDA 4.3 · ViRTuS"), fontWeight = FontWeight.Medium)
                Text(DISCLAIMER, style = MaterialTheme.typography.bodySmall)
                Text(t("KVKK: Sağlık verilerin özel nitelikli kişisel veridir. AKLIMDA verileri yalnızca cihazında, şifreli olarak saklar; sunucuya göndermez, reklam veya analiz SDK'sı içermez. Verilerini istediğin an yedekleyebilir veya kalıcı olarak silebilirsin."),
                    style = MaterialTheme.typography.bodySmall)
                Text(t("Acil durumda 112'yi ara."), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(90.dp))
    }

    if (pinDialog) {
        var pin by remember { mutableStateOf("") }
        var pin2 by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pinDialog = false }, title = { Text(t("PIN belirle")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(t("PIN (4-8 hane)"), pin, decimal = false) { pin = it.take(8) }
                    NumField(t("PIN tekrar"), pin2, decimal = false) { pin2 = it.take(8) }
                }
            },
            confirmButton = {
                TextButton(enabled = pin.length >= 4 && pin == pin2, onClick = {
                    val salt = Crypto.newSalt()
                    val h = Crypto.hashPin(pin, salt)
                    Actions.settings { it.copy(pinHash = h, pinSalt = salt) }
                    pinDialog = false
                }) { Text(t("Kaydet")) }
            },
            dismissButton = { TextButton(onClick = { pinDialog = false }) { Text(t("Vazgeç")) } }
        )
    }
    if (wipeDialog) AlertDialog(
        onDismissRequest = { wipeDialog = false }, title = { Text(t("Tüm veriler silinsin mi?")) },
        text = { Text(t("Regl, ilaç, sağlık kayıtları ve ayarların kalıcı olarak silinir. Bu işlem geri alınamaz.")) },
        confirmButton = { TextButton(onClick = { setLauncher(ctx, false, false); Repo.wipe(); wipeDialog = false }) { Text(t("Sil"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { wipeDialog = false }) { Text(t("Vazgeç")) } }
    )
    pwMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { pwMode = null; password = "" },
            title = { Text(if (mode == "import") t("Yedek parolasını gir") else t("Yedek parolası")) },
            text = { TextF(t("Parola (en az 6 karakter)"), password) { password = it } },
            confirmButton = {
                TextButton(enabled = password.length >= 6, onClick = {
                    if (mode == "export") {
                        pwMode = null
                        exportLauncher.launch("AKLIMDA_yedek_${LocalDate.now()}.remens")
                    } else if (mode == "auto") {
                        pwMode = null
                        autoLauncher.launch("AKLIMDA_otomatik_yedek.remens")
                    } else {
                        val uri = pendingImport
                        try {
                            val bytes = uri?.let { u -> ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } } ?: throw IllegalStateException(t("Dosya okunamadı"))
                            Repo.importBackup(bytes, password)
                            Toast.makeText(ctx, t("Yedek yüklendi"), Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(ctx, t("Yüklenemedi: parola hatalı veya dosya geçersiz"), Toast.LENGTH_LONG).show()
                        }
                        pwMode = null; password = ""; pendingImport = null
                    }
                }) { Text(t("Tamam")) }
            },
            dismissButton = { TextButton(onClick = { pwMode = null; password = "" }) { Text(t("Vazgeç")) } }
        )
    }
}

fun setDisguise(ctx: Context, on: Boolean) = setLauncher(ctx, Repo.data.value.settings.gender == "male", on)

/** Ana ekran simgesi ve adı: kadın → pembe, erkek → mavi zil simgesi, kamuflaj → Notlarım. */
fun setLauncher(ctx: Context, male: Boolean, disguised: Boolean) {
    val pm = ctx.packageManager
    fun set(name: String, on: Boolean) = pm.setComponentEnabledSetting(ComponentName(ctx, "com.virtus.remens.$name"),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    // Önce yenisini aç, sonra eskileri kapat (simgesiz kalmasın)
    val target = when { disguised -> "LauncherDisguise"; male -> "LauncherMale"; else -> "LauncherDefault" }
    set(target, true)
    listOf("LauncherDefault", "LauncherMale", "LauncherDisguise").filter { it != target }.forEach { set(it, false) }
}

/** Alt sayfalar: acil kart, randevular, tahliller, regl kayıtları. */
@Composable
fun SubScreen(data: AppData, name: String, nav: Nav) {
    val title = when (name) {
        "emergency" -> t("Acil durum kartı"); "appointments" -> t("Doktor ve randevular"); "labs" -> t("Tahliller")
        "assistant" -> t("Asistan"); "edu" -> t("Bilgi kütüphanesi"); "guide" -> t("Kullanma kılavuzu"); "screening" -> t("Sağlık taramaları"); "import" -> t("İçe aktar"); else -> t("Regl kayıtları")
    }
    Scaffold(topBar = { BackBar(title, nav.pop) }) { pad ->
        if (name == "assistant") Column(Modifier.padding(pad)) { AssistantScreen(data) }
        else Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            when (name) {
                "edu" -> EduScreen()
                "guide" -> GuideScreen()
                "screening" -> ScreeningScreen(data)
                "import" -> ImportScreen(data)
                "emergency" -> EmergencyEditor(data)
                "appointments" -> AppointmentsEditor(data)
                "labs" -> LabsEditor(data)
                else -> PeriodsEditor(data)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun EmergencyEditor(data: AppData) {
    val e = data.emergency
    fun up(f: (com.virtus.remens.data.Emergency) -> com.virtus.remens.data.Emergency) = Repo.update { it.copy(emergency = f(it.emergency)) }
    Section(t("Acil durumda gösterilecek bilgiler")) {
        Text(t("Kan grubu"))
        SingleChips(listOf("", t("0 Rh+"), t("0 Rh-"), t("A Rh+"), t("A Rh-"), t("B Rh+"), t("B Rh-"), t("AB Rh+"), t("AB Rh-")).map { it to it.ifEmpty { t("Bilinmiyor") } }, e.bloodType) { v -> up { it.copy(bloodType = v) } }
        TextF(t("Kronik hastalıklar / önemli durumlar"), e.conditions, singleLine = false) { v -> up { it.copy(conditions = v) } }
        TextF(t("Acil kişi adı"), e.contactName) { v -> up { it.copy(contactName = v) } }
        TextF(t("Acil kişi telefonu"), e.contactPhone) { v -> up { it.copy(contactPhone = v) } }
        TextF(t("Doktorum"), e.doctor) { v -> up { it.copy(doctor = v) } }
    }
    Section(t("Kart önizlemesi"), accent = Pal.red) {
        Kv(t("Kan grubu"), e.bloodType.ifBlank { "-" })
        Kv(t("Alerjiler"), data.settings.allergies.joinToString().ifBlank { "-" })
        Kv(t("Durumlar"), e.conditions.ifBlank { "-" })
        Kv(t("Kullandığı ilaçlar"), data.meds.filter { it.active }.joinToString { it.name }.ifBlank { "-" })
        Kv(t("Acil kişi"), "${e.contactName} ${e.contactPhone}".trim().ifBlank { "-" })
        Text(t("İpucu: Telefonunun kendi \"Acil durum bilgileri\" ayarına da bu bilgileri ekle; kilit ekranından erişilebilir."), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AppointmentsEditor(data: AppData) {
    var title by remember { mutableStateOf("") }
    var doctor by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().plusDays(1)) }
    var time by remember { mutableStateOf("10:00") }
    Section(t("Yeni randevu")) {
        TextF(t("Başlık (ör. Jinekolog kontrolü)"), title) { title = it }
        TextF(t("Doktor / hastane"), doctor) { doctor = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateButton(t("Tarih"), date) { date = it }
            TimeButton(t("Saat"), time) { time = it }
        }
        Button(enabled = title.isNotBlank(), onClick = {
            val t = LocalDateTime.of(date, LocalTime.parse(time)).toString()
            Repo.update { it.copy(appointments = it.appointments + Appointment(title = title.trim(), doctor = doctor.trim(), time = t)) }
            title = ""; doctor = ""
        }) { Text(t("Ekle")) }
        Text(t("Randevudan 1 gün önce 20:00'de ve 2 saat önce hatırlatılır."), style = MaterialTheme.typography.bodySmall)
    }
    val list = data.appointments.sortedBy { it.time }
    if (list.isNotEmpty()) Section(t("Randevular")) {
        list.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.title, fontWeight = FontWeight.Medium)
                    Text("${a.time.replace('T', ' ')} ${a.doctor}".trim(), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { Repo.update { d -> d.copy(appointments = d.appointments.filterNot { it.id == a.id }) } }) { Text(t("Sil")) }
            }
        }
    }
}

@Composable
private fun LabsEditor(data: AppData) {
    val presets = listOf(t("Hemoglobin") to "g/dL", t("Ferritin") to "ng/mL", t("D vitamini") to "ng/mL", t("B12") to "pg/mL", t("TSH") to "mIU/L",
        t("Açlık kan şekeri") to "mg/dL", t("HbA1c") to "%", t("AMH") to "ng/mL", t("Prolaktin") to "ng/mL", t("Demir") to t("µg/dL"))
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var low by remember { mutableStateOf("") }
    var high by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    Section(t("Yeni sonuç")) {
        SingleChips(presets.map { it.first to it.first }, name) { n -> name = n; unit = presets.first { it.first == n }.second }
        TextF(t("Tahlil adı"), name) { name = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(t("Değer"), value, Modifier.weight(1f)) { value = it }
            TextF(t("Birim"), unit, Modifier.weight(1f)) { unit = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(t("Referans alt"), low, Modifier.weight(1f)) { low = it }
            NumField(t("Referans üst"), high, Modifier.weight(1f)) { high = it }
        }
        Text(t("Referans aralığını kendi tahlil raporundan gir (laboratuvara göre değişir)."), style = MaterialTheme.typography.bodySmall)
        DateButton(t("Tarih"), date, max = LocalDate.now()) { date = it }
        Button(enabled = name.isNotBlank() && value.toDoubleOrNull() != null, onClick = {
            Repo.update { it.copy(labs = it.labs + LabResult(date = date.toString(), name = name.trim(), value = value.toDouble(), unit = unit.trim(),
                low = low.toDoubleOrNull(), high = high.toDoubleOrNull())) }
            value = ""
        }) { Text(t("Ekle")) }
    }
    data.labs.groupBy { it.name }.forEach { (n, rs) ->
        Section(n) {
            rs.sortedByDescending { it.date }.forEach { r ->
                val out = (r.low != null && r.value < r.low) || (r.high != null && r.value > r.high)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.date}: ${r.value} ${r.unit}", Modifier.weight(1f), color = if (out) Pal.warn else MaterialTheme.colorScheme.onSurface)
                    TextButton(onClick = { Repo.update { d -> d.copy(labs = d.labs.filterNot { it.id == r.id }) } }) { Text(t("Sil")) }
                }
            }
            if (rs.size >= 2) LineChart(rs.sortedBy { it.date }.map { it.value.toFloat() }, Pal.follicular, height = 100.dp)
        }
    }
}

@Composable
private fun PeriodsEditor(data: AppData) {
    var start by remember { mutableStateOf<LocalDate?>(null) }
    var end by remember { mutableStateOf<LocalDate?>(null) }
    Section(t("Geçmiş regl ekle")) {
        Text(t("Eski kayıtlarını eklemek tahminleri hemen iyileştirir."), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateButton(t("Başlangıç"), start, max = LocalDate.now()) { start = it }
            DateButton(t("Bitiş"), end, max = LocalDate.now()) { end = it }
        }
        Button(enabled = start != null && (end == null || !end!!.isBefore(start!!)), onClick = {
            val st = start!!
            Repo.update { it.copy(periods = it.periods + com.virtus.remens.data.PeriodRecord(start = st.toString(), end = end?.toString())) }
            start = null; end = null
        }) { Text(t("Ekle")) }
    }
    Section(t("Kayıtlar")) {
        data.periods.sortedByDescending { it.start }.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${p.start} → ${p.end ?: "devam/otomatik"}", Modifier.weight(1f))
                TextButton(onClick = { Actions.deletePeriod(p.id) }) { Text(t("Sil")) }
            }
        }
    }
}
