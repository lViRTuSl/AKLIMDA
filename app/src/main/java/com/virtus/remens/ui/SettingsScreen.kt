package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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

/** Döngüyle ilgili hatırlatmalar: yalnız Döngü sekmesinde görünür. */
private val cycleTypes = listOf(RType.PERIOD_SOON, RType.PERIOD_START_ASK, RType.PERIOD_LATE, RType.PERIOD_END_ASK, RType.PMS, RType.SYMPTOM_FORECAST, RType.FERTILE, RType.BBT, RType.TAMPON, RType.PREG_TEST)

/** Hatırlatma anahtarı; label boşsa türün kendi adı yazılır. */
@Composable
private fun Remind(s: com.virtus.remens.data.Settings, type: RType, label: String = type.label, sub: String = "") =
    SwitchRow(label, s.on(type), sub) { on -> Actions.settings { it.copy(reminders = it.reminders + (type to on)) } }

/** Takip (modül) anahtarı. */
@Composable
private fun Track(s: com.virtus.remens.data.Settings, m: Module, label: String = m.label) =
    SwitchRow(label, s.has(m)) { on -> Actions.settings { it.copy(modules = if (on) it.modules + m else it.modules - m) } }

/** Tüm ayar ve hatırlatmalar tek sayfada: üstte hep görünen büyük sekmeler, altında yalnız o konunun ayarları. */
@Composable
fun SettingsScreen(data: AppData, nav: Nav, modifier: Modifier, tab: String, onTab: (String) -> Unit) {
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

    // İzin durumu telefon ayarlarından dönünce yeniden okunur
    var resumed by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    val ok = remember(resumed, data.settings, tab) { Reliability.allOk(ctx) }
    val top = listOfNotNull(
        SetTab("ilac", "💊", t("İlaç")), SetTab("namaz", "🕌", t("Namaz")), SetTab("saglik", "🩺", t("Sağlık")),
        if (s.cycleOn) SetTab("dongu", "🌸", t("Döngü")) else null
    )
    val bottom = listOf(SetTab("bildirim", "🔔", t("Bildirim"), alert = !ok), SetTab("kisisel", "👤", t("Kişisel")), SetTab("guvenlik", "🔒", t("Güvenlik")), SetTab("yardim", "📖", t("Yardım")))
    val cur = tab.takeIf { id -> (top + bottom).any { it.id == id } } ?: "ilac"

    androidx.compose.runtime.CompositionLocalProvider(LocalBig provides true) {
        Column(modifier.fillMaxSize()) {
            Text(t("Ayarlar"), Modifier.padding(start = 20.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.headlineSmall)
            SettingsTabs(top, bottom, cur, onTab)
            androidx.compose.runtime.key(cur) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (!ok && cur != "bildirim") ReliabilityWarning(nav)
                    when (cur) {
                        "ilac" -> MedTab(data)
                        "namaz" -> PrayerSettings(data)
                        "saglik" -> HealthTab(data, nav) { qrOpen = true }
                        "dongu" -> CycleTab(data, nav)
                        "bildirim" -> NotifyTab(data)
                        "kisisel" -> PersonalTab(data, nav)
                        "guvenlik" -> SecurityTab(data, onPin = { pinDialog = true }, onWipe = { wipeDialog = true }, onPw = { pwMode = it }, onImport = { importLauncher.launch(arrayOf("*/*")) })
                        else -> HelpTab(data, nav)
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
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

@Composable
private fun MedTab(data: AppData) {
    val s = data.settings
    Section("💊 " + t("İlaç saati gelince")) {
        val sound = if (!s.on(RType.MEDS)) "off" else if (s.doseBefore) "before" else "at"
        BigChoices(listOf(
            Triple("at", t("İlaç saatinde ses çalsın"), ""),
            Triple("before", t("1 saat önce ses çalsın"), t("İlaç saatinde sessiz bildirim gelir.")),
            Triple("off", t("Ses çalmasın"), t("İlaç için hiç sesli bildirim gelmez."))
        ), sound) { v ->
            Actions.settings { it.copy(doseBefore = if (v == "off") it.doseBefore else v == "before", reminders = it.reminders + (RType.MEDS to (v != "off"))) }
        }
        if (sound == "at") SwitchRow(t("Tam ekran hatırlat"), s.medAlarm, t("Ekran kilitliyken de ilacın fotoğrafıyla açılır")) { on -> Actions.settings { it.copy(medAlarm = on) } }
        if (sound != "off") Stepper(t("\"Ertele\" deyince kaç dakika sonra?"), s.snoozeMin, 5..60, step = 5, suffix = t(" dk")) { v -> Actions.settings { it.copy(snoozeMin = v) } }
        SwitchRow(t("Bildirim alanında göster"), s.doseCard, t("Doza 1 saat kala sessizce yazar")) { on -> Actions.settings { it.copy(doseCard = on) } }
        Remind(s, RType.STOCK, t("İlacım bitmeden haber ver"), t("Son kullanma tarihini de hatırlatır"))
    }
    Section("🚫 " + t("Alerjilerim")) {
        var text by remember(s.allergies) { mutableStateOf(s.allergies.joinToString(", ")) }
        TextF(t("Alerjiler (virgülle)"), text) { text = it }
        val list = text.split(',').map { x -> x.trim() }.filter { x -> x.isNotEmpty() }
        if (list != s.allergies) BigBtn(t("Kaydet"), Btn.MAIN) { Actions.settings { it.copy(allergies = list) } }
        Hint(t("Alerjin olan bir ilacı eklersen uyarılırsın."))
    }
    ExpandSection("⚙️ " + t("Gelişmiş")) { DrugListSection() }
}

@Composable
private fun HealthTab(data: AppData, nav: Nav, onQr: () -> Unit) {
    val s = data.settings
    val ctx = LocalContext.current
    Section("📁 " + t("Kayıtlarım")) {
        BigBtn("🆘 " + t("Acil durum kartı")) { nav.push(Route.Sub("emergency")) }
        BigBtn("📅 " + t("Doktor ve randevular")) { nav.push(Route.Sub("appointments")) }
        BigBtn("🧪 " + t("Tahliller")) { nav.push(Route.Sub("labs")) }
        if (s.gender == "male") BigBtn("🩺 " + t("Sağlık taramaları")) { nav.push(Route.Sub("screening")) }
    }
    Section("💧 " + t("Su")) {
        Track(s, Module.WATER)
        if (s.has(Module.WATER)) {
            Remind(s, RType.WATER, t("Su içmeyi hatırlat"))
            if (s.on(RType.WATER)) Stepper(t("Kaç saatte bir hatırlatayım?"), s.waterEveryH, 1..4, suffix = t(" sa")) { v -> Actions.settings { it.copy(waterEveryH = v) } }
            Stepper(t("Günlük su hedefi"), s.waterGoal, 1000..4000, step = 250, suffix = t(" ml")) { v -> Actions.settings { it.copy(waterGoal = v) } }
            Stepper(t("Bardağım kaç ml?"), s.waterStep, 100..750, step = 50, suffix = t(" ml")) { v -> Actions.settings { it.copy(waterStep = v) } }
        }
    }
    Section("🚶 " + t("Hareket ve uyku")) {
        Track(s, Module.EXERCISE, t("Egzersiz takibi"))
        if (s.has(Module.EXERCISE)) {
            Remind(s, RType.MOVE, t("Hareket etmeyi hatırlat"))
            if (s.on(RType.MOVE)) Stepper(t("Kaç saatte bir hatırlatayım?"), s.moveEveryH, 1..4, suffix = t(" sa")) { v -> Actions.settings { it.copy(moveEveryH = v) } }
        }
        Track(s, Module.SLEEP, t("Uyku takibi"))
        if (s.has(Module.SLEEP)) Remind(s, RType.SLEEP, t("Yatış saatini hatırlat"))
    }
    Section("👩‍⚕️ " + t("Doktor ve kontroller")) {
        Remind(s, RType.APPOINTMENT, t("Randevularımı hatırlat"))
        Remind(s, RType.SCREENING, if (s.gender == "male") t("Sağlık taramalarını hatırlat") else RType.SCREENING.label)
        DateButton(if (s.gender == "male") t("Son genel sağlık kontrolü") else t("Son jinekolog kontrolü"), s.lastGyneco.toDate(), max = LocalDate.now()) { d -> Actions.settings { it.copy(lastGyneco = d.toString()) } }
        Remind(s, RType.RED_FLAG, t("Önemli sağlık uyarıları"), t("Kayıtlarında normal olmayan bir durum görülürse"))
    }
    Section("📝 " + t("Günlük kayıt")) {
        // Randevu, tahlil ve ruh sağlığı modüllerinin uygulamada etkisi yok; anahtarları gösterilmez, kayıtlı değerleri durur
        Hint(t("Açtıkların günlük kayıt ekranında çıkar."))
        listOf(Module.VITALS, Module.WEIGHT, Module.SKIN).forEach { Track(s, it) }
        Remind(s, RType.DAILY_LOG, t("Her gün kayıt tutmayı hatırlat"))
        if (s.on(RType.DAILY_LOG)) TimeButton(t("Günlük kayıt saati"), s.dailyLogTime) { v -> Actions.settings { it.copy(dailyLogTime = v) } }
        Remind(s, RType.SUMMARY, sub = t("Her pazar akşamı"))
    }
    Section("📄 " + t("Doktor raporu (PDF)")) {
        listOf(3, 6, 12).forEach { mo ->
            BigBtn(tf("Son {0} ay", mo)) {
                try { PdfReport.share(ctx, PdfReport.create(ctx, Repo.data.value, mo)) }
                catch (e: Exception) { Toast.makeText(ctx, t("Rapor oluşturulamadı"), Toast.LENGTH_SHORT).show() }
            }
        }
        BigBtn("▦ " + t("QR ile doktora göster"), onClick = onQr)
    }
    ExpandSection("⚙️ " + t("Gelişmiş")) {
        HealthConnectSection(data)
        PartnerSection(data)
    }
}

/** Yalnız döngü takibi açıkken görünür (Kişisel sekmesinden açılıp kapanır). */
@Composable
private fun CycleTab(data: AppData, nav: Nav) {
    val s = data.settings
    Section("🌸 " + t("Hangi dönemdesin?")) {
        val icons = mapOf(Goal.TRACK to "🌸", Goal.TTC to "💞", Goal.PREGNANT to "🤰", Goal.POSTPARTUM to "🍼", Goal.CONTRACEPTION to "💊", Goal.PERIMENOPAUSE to "🌙", Goal.TEEN to "🎀")
        BigChoices(Goal.entries.map { Triple(it, (icons[it] ?: "") + " " + it.label, "") }, s.goal) { g -> Actions.settings { it.copy(goal = g) } }
        if (s.goal == Goal.PREGNANT) DateButton(t("Son adet tarihi"), s.pregnancyStart.toDate(), max = LocalDate.now()) { d -> Actions.settings { it.copy(pregnancyStart = d.toString()) } }
    }
    Section("🩸 " + t("Regl kayıtlarım")) {
        BigBtn("✏️ " + t("Regl kayıtlarını düzenle")) { nav.push(Route.Sub("periods")) }
        BigBtn("📥 " + t("Başka uygulamadan içe aktar")) { nav.push(Route.Sub("import")) }
    }
    Section("🔔 " + t("Döngü hatırlatmaları")) {
        cycleTypes.forEach { type ->
            Remind(s, type)
            if (type == RType.PERIOD_SOON && s.on(type)) Stepper(t("Regl yaklaşıyor (kaç gün önce)"), s.periodSoonDays, 1..7, suffix = t(" gün")) { v -> Actions.settings { it.copy(periodSoonDays = v) } }
            if (type == RType.TAMPON && s.on(type)) Stepper(t("Ped/tampon hatırlatma"), s.tamponHours, 2..8, suffix = t(" sa")) { v -> Actions.settings { it.copy(tamponHours = v) } }
        }
    }
    ExpandSection("⚙️ " + t("Gelişmiş")) {
        Stepper(t("Varsayılan döngü"), s.avgCycle, 18..60, suffix = t(" gün")) { v -> Actions.settings { it.copy(avgCycle = v) } }
        Stepper(t("Varsayılan regl süresi"), s.avgPeriod, 2..10, suffix = t(" gün")) { v -> Actions.settings { it.copy(avgPeriod = v) } }
        Stepper(t("Luteal faz"), s.luteal, 9..17, suffix = t(" gün")) { v -> Actions.settings { it.copy(luteal = v) } }
    }
}

@Composable
private fun NotifyTab(data: AppData) {
    val s = data.settings
    ReliabilityBox()
    Section("🕒 " + t("Günlük düzenin")) {
        TimeButton(t("Uyanış"), s.wake) { v -> Actions.settings { it.copy(wake = v) } }
        TimeButton(t("Yatış"), s.sleep) { v -> Actions.settings { it.copy(sleep = v) } }
        Hint(t("Hatırlatmalar bu saatlere göre otomatik kurulur; uyku saatinde rahatsız edilmezsin."))
    }
}

@Composable
private fun PersonalTab(data: AppData, nav: Nav) {
    val s = data.settings
    val ctx = LocalContext.current
    Section("👤 " + t("Ben kimim?")) {
        TextF(t("Ad"), s.name) { v -> Actions.settings { it.copy(name = v) } }
        BigSegments(listOf("female" to "💗 " + t("Kadın"), "male" to "💙 " + t("Erkek")), s.gender) { g ->
            if (g != s.gender) {
                Actions.settings { it.copy(gender = g, cycleOn = g == "female") }
                setLauncher(ctx, g == "male", s.disguised)
            }
        }
        // Erkek kullanıcı döngü ayarı görmez; açıksa kapatabilsin diye gösterilir
        if (s.gender != "male" || s.cycleOn) CycleSwitch(s)
    }
    Section("🎨 " + t("Renk")) { ThemePicker(s.theme) { id -> Actions.settings { it.copy(theme = id) } } }
    LanguageSection(data)
    ProfilesSection(nav)
    if (s.gender == "male" && !s.cycleOn) ExpandSection("⚙️ " + t("Gelişmiş")) { CycleSwitch(s) }
}

@Composable
private fun CycleSwitch(s: com.virtus.remens.data.Settings) =
    SwitchRow(t("Regl / döngü takibi"), s.cycleOn, t("Kapalıyken regl ve döngüyle ilgili her şey gizlenir")) { on -> Actions.settings { it.copy(cycleOn = on) } }

@Composable
private fun SecurityTab(data: AppData, onPin: () -> Unit, onWipe: () -> Unit, onPw: (String) -> Unit, onImport: () -> Unit) {
    val s = data.settings
    val ctx = LocalContext.current
    Section("🔒 " + t("Uygulama kilidi")) {
        SwitchRow(t("PIN kilidi"), s.pinHash.isNotEmpty(), t("Uygulama 1 dk arka planda kalınca kilitlenir")) { on ->
            if (on) onPin() else Actions.settings { it.copy(pinHash = "", pinSalt = "", biometric = false) }
        }
        if (s.pinHash.isNotEmpty()) SwitchRow(t("Parmak izi / yüz tanıma"), s.biometric) { on -> Actions.settings { it.copy(biometric = on) } }
        SwitchRow(t("Kilit ekranında gizli bildirim"), s.discreet, t("Kilit ekranında yalnızca \"Bir hatırlatman var\" görünür")) { on -> Actions.settings { it.copy(discreet = on) } }
    }
    Section("💾 " + t("Yedek")) {
        Hint(t("Yedek dosyası belirlediğin parola ile AES-256 şifrelenir. Parolayı unutursan yedek açılamaz."))
        BigBtn("💾 " + t("Yedek al"), Btn.MAIN) { onPw("export") }
        BigBtn("📂 " + t("Yedekten yükle"), onClick = onImport)
    }
    Section("🔁 " + t("Otomatik haftalık yedek")) {
        Hint(t("Bir dosya seç (Google Drive, telefon veya SD kart). AKLIMDA her hafta o dosyanın üzerine şifreli yedek yazar."))
        if (s.autoBackupUri.isNotBlank()) {
            Kv(t("Son otomatik yedek"), if (s.lastAutoBackup > 0) java.time.Instant.ofEpochMilli(s.lastAutoBackup).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() else "-")
            Remind(s, RType.AUTO_BACKUP, t("Her hafta yedek al"))
            BigBtn(t("Şimdi yedekle")) {
                Thread { val done = Repo.autoBackup(ctx); (ctx as? android.app.Activity)?.runOnUiThread { Toast.makeText(ctx, if (done) t("Yedeklendi") else t("Yedeklenemedi"), Toast.LENGTH_SHORT).show() } }.start()
            }
            BigBtn(t("Otomatik yedeği kaldır")) { Actions.settings { it.copy(autoBackupUri = "", autoBackupPw = "") } }
        } else BigBtn(t("Otomatik yedeği kur")) { onPw("auto") }
    }
    ExpandSection("⚙️ " + t("Gelişmiş")) {
        SwitchRow(t("Kamuflaj simgesi"), s.disguised, t("Ana ekranda \"Notlarım\" adıyla görünür")) { on ->
            setDisguise(ctx, on); Actions.settings { it.copy(disguised = on) }
        }
        BigBtn(t("Panik silme: tüm verileri sil"), Btn.DANGER, onClick = onWipe)
    }
}

@Composable
private fun HelpTab(data: AppData, nav: Nav) {
    Section("📖 " + t("Yardım")) {
        BigBtn("📖 " + t("Kullanma kılavuzu"), Btn.MAIN) { nav.push(Route.Sub("guide")) }
        BigBtn("💬 " + t("Asistana sor")) { nav.push(Route.Sub("assistant")) }
        BigBtn("📚 " + t("Bilgi kütüphanesi")) { nav.push(Route.Sub("edu")) }
    }
    UpdateSection(data)
    Section("ℹ️ " + t("Hakkında")) {
        Text("AKLIMDA ${com.virtus.remens.BuildConfig.VERSION_NAME} · ViRTuS", style = MaterialTheme.typography.titleMedium)
        Hint(DISCLAIMER)
        Hint(t("KVKK: Sağlık verilerin özel nitelikli kişisel veridir. AKLIMDA verileri yalnızca cihazında, şifreli olarak saklar; sunucuya göndermez, reklam veya analiz SDK'sı içermez. Verilerini istediğin an yedekleyebilir veya kalıcı olarak silebilirsin."))
        Text(t("Acil durumda 112'yi ara."), style = MaterialTheme.typography.titleMedium)
    }
    ExpandSection("⚙️ " + t("Gelişmiş")) { AssistantSettings(data) }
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
