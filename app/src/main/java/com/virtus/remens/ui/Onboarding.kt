package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.virtus.remens.data.Crypto
import com.virtus.remens.data.FoodRule
import com.virtus.remens.data.Goal
import com.virtus.remens.data.MedCategory
import com.virtus.remens.data.Medication
import com.virtus.remens.data.Module
import com.virtus.remens.data.PeriodRecord
import com.virtus.remens.data.Repo
import com.virtus.remens.data.ScheduleType
import java.time.LocalDate

private enum class Contra(val label: String) { NONE(t("Yok / diğer")), PILL(t("Hap")), RING(t("Vajinal halka")), PATCH("Bant"), INJECTION(t("İğne (3 ayda bir)")), IUD(t("Spiral / implant")) }

@Composable
fun Onboarding() {
    var pos by remember { mutableIntStateOf(0) }
    var male by remember { mutableStateOf<Boolean?>(null) }
    // -1: cinsiyet, 0: hoş geldin, 1: hedef, 2: son regl, 3: doğum kontrol + alerji, 4: modüller, 5: düzen
    var cyc by remember { mutableStateOf(true) }
    val noCycle = male == true || !cyc
    val steps = if (noCycle) listOf(-1, 0, 3, 4, 5) else listOf(-1, 0, 1, 2, 3, 4, 5)
    val step = steps[pos.coerceIn(0, steps.size - 1)]
    var name by remember { mutableStateOf("") }
    var birth by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf(Goal.TRACK) }
    var last by remember { mutableStateOf<LocalDate?>(null) }
    var unknown by remember { mutableStateOf(false) }
    var cycle by remember { mutableIntStateOf(28) }
    var period by remember { mutableIntStateOf(5) }
    var ongoing by remember { mutableStateOf(false) }
    var contra by remember { mutableStateOf(Contra.NONE) }
    var contraStart by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var contraTime by remember { mutableStateOf("21:00") }
    var modules by remember { mutableStateOf(setOf(Module.WATER)) }
    var wake by remember { mutableStateOf("08:00") }
    var sleep by remember { mutableStateOf("23:00") }
    var pin by remember { mutableStateOf("") }
    var allergies by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val total = steps.size

    fun finish() {
        val today = LocalDate.now()
        val meds = mutableListOf<Medication>()
        val cs = (contraStart ?: today).toString()
        when (contra) {
            Contra.PILL -> meds += Medication(name = t("Doğum kontrol hapı"), ingredient = "etinilestradiol", category = MedCategory.CONTRACEPTIVE,
                type = ScheduleType.PACK, times = listOf(contraTime), packActive = 21, packBreak = 7, startDate = cs, doseText = t("1 hap"), food = FoodRule.ANY)
            Contra.RING -> {
                meds += Medication(name = t("Halkayı tak"), ingredient = "etonogestrel", category = MedCategory.CONTRACEPTIVE, form = "Halka",
                    type = ScheduleType.EVERY_N_DAYS, everyNDays = 28, times = listOf(contraTime), startDate = cs, doseText = t("Yeni halka"))
                meds += Medication(name = t("Halkayı çıkar"), ingredient = "", category = MedCategory.CONTRACEPTIVE, form = "Halka",
                    type = ScheduleType.EVERY_N_DAYS, everyNDays = 28, times = listOf(contraTime), startDate = (contraStart ?: today).plusDays(21).toString(), doseText = t("Halkayı çıkar (7 gün ara)"))
            }
            Contra.PATCH -> meds += Medication(name = t("Bandı değiştir"), ingredient = "norelgestromin", category = MedCategory.CONTRACEPTIVE, form = "Bant",
                type = ScheduleType.PACK, packActive = 21, packBreak = 7, packEvery = 7, times = listOf(contraTime), startDate = cs, doseText = t("Yeni bant (3 hafta bant, 1 hafta ara)"))
            Contra.INJECTION -> meds += Medication(name = t("Doğum kontrol iğnesi"), ingredient = "medroksiprogesteron", category = MedCategory.CONTRACEPTIVE, form = "Enjeksiyon",
                type = ScheduleType.EVERY_N_DAYS, everyNDays = 84, times = listOf("10:00"), startDate = cs, doseText = t("İğne randevusu"))
            Contra.IUD -> meds += Medication(name = t("Spiral ip kontrolü"), ingredient = "", category = MedCategory.CONTRACEPTIVE, form = t("Kontrol"),
                type = ScheduleType.CYCLE_DAYS, cycleFrom = 7, cycleTo = 7, times = listOf("20:00"), startDate = cs, doseText = t("Regl sonrası ip kontrolü"))
            Contra.NONE -> {}
        }
        if (goal == Goal.TTC) meds += Medication(name = t("Folik asit"), ingredient = t("folik asit"), category = MedCategory.VITAMIN, times = listOf("09:00"), startDate = today.toString(),
            doseText = t("Hekiminin önerdiği doz"), remind = true, notes = t("Gebelik planlarken önerilir; dozu hekimine sor."))
        val salt = Crypto.newSalt()
        Repo.update { d ->
            d.copy(
                settings = d.settings.copy(
                    gender = if (male == true) "male" else "female", cycleOn = !noCycle,
                    onboarded = true, name = name.trim(), birthYear = birth.toIntOrNull() ?: 0, goal = goal,
                    avgCycle = cycle, avgPeriod = period, modules = modules, wake = wake, sleep = sleep,
                    pinHash = if (pin.length >= 4) Crypto.hashPin(pin, salt) else "", pinSalt = if (pin.length >= 4) salt else "",
                    allergies = allergies.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                    pregnancyStart = if (goal == Goal.PREGNANT) (last?.toString() ?: "") else ""
                ),
                periods = if (!unknown && last != null) listOf(
                    PeriodRecord(start = last.toString(), end = if (ongoing) null else last!!.plusDays((period - 1).toLong()).let { if (it.isAfter(today)) null else it.toString() })
                ) else emptyList(),
                meds = d.meds + meds
            )
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
        LinearProgressIndicator(progress = { (pos + 1) / total.toFloat() }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (step) {
                -1 -> {
                    Text(t("Uygulamayı kim kullanacak?"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(t("Seçimine göre uygulamanın adı, simgesi ve özellikleri ayarlanır. Daha sonra Ayarlar'dan değiştirebilirsin."))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(false to Pair("💗", t("Kadın")), true to Pair("💙", t("Erkek"))).forEach { (isMale, p) ->
                            val col = if (isMale) androidx.compose.ui.graphics.Color(0xFF1E88E5) else androidx.compose.ui.graphics.Color(0xFFD81B60)
                            androidx.compose.material3.Card(
                                Modifier.weight(1f).height(170.dp).clickable {
                                    male = isMale
                                    Repo.update { d -> d.copy(settings = d.settings.copy(gender = if (isMale) "male" else "female", theme = if (isMale) "ocean" else d.settings.theme.let { th -> if (th == "ocean") "rose" else th })) }
                                },
                                shape = MaterialTheme.shapes.extraLarge,
                                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = if (male == isMale) col else col.copy(alpha = 0.12f))
                            ) {
                                Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(p.first, style = MaterialTheme.typography.displaySmall)
                                    Text(p.second, style = MaterialTheme.typography.titleLarge, color = if (male == isMale) androidx.compose.ui.graphics.Color.White else col)
                                    Text(if (isMale) t("İlaç ve sağlık") else t("Döngü, ilaç ve sağlık"), style = MaterialTheme.typography.labelLarge, color = if (male == isMale) androidx.compose.ui.graphics.Color.White else col)
                                }
                            }
                        }
                    }
                    if (male == false) SwitchRow(t("Regl / döngü takibi"), cyc, t("Kapalıyken regl ve döngüyle ilgili her şey gizlenir")) { cyc = it; if (!it) { contra = Contra.NONE; goal = Goal.TRACK } }
                    Text(if (male == true) t("Erkek modunda regl takibi kapalı gelir; ilaç, takviye, su, egzersiz ve sağlık takibi açıktır. İstersen Ayarlar'dan döngü takibini açabilirsin.")
                         else if (!cyc) "" else t("Kadın modunda regl, döngü, gebelik ve menopoz dahil tüm özellikler açıktır."), style = MaterialTheme.typography.bodySmall)
                }
                0 -> {
                    Text(t("AKLIMDA'ya hoş geldin"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(t("Döngü, ilaç, takviye ve sağlık takibin tek yerde. Tüm verin şifrelenerek yalnızca bu cihazda saklanır; hesap gerekmez."))
                    Text(t("Rengini seç"), style = MaterialTheme.typography.titleMedium)
                    ThemePicker(Repo.data.collectAsState().value.settings.theme) { id -> Repo.update { d -> d.copy(settings = d.settings.copy(theme = id)) } }
                    TextF(t("Adın (isteğe bağlı)"), name) { name = it }
                    NumField(t("Doğum yılı (isteğe bağlı)"), birth, decimal = false, modifier = Modifier.fillMaxWidth()) { birth = it.take(4) }
                    Text(DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                1 -> {
                    Text(t("Hedefin ne?"), style = MaterialTheme.typography.headlineSmall)
                    Goal.entries.forEach { g ->
                        if (goal == g) Button(onClick = { goal = g }, Modifier.fillMaxWidth()) { Text(g.label) }
                        else OutlinedButton(onClick = { goal = g }, Modifier.fillMaxWidth()) { Text(g.label) }
                    }
                }
                2 -> {
                    Text(if (goal == Goal.PREGNANT) t("Son adet tarihin (SAT)") else t("Son reglin"), style = MaterialTheme.typography.headlineSmall)
                    DateButton(t("Başlangıç"), last, max = LocalDate.now()) { last = it; unknown = false }
                    SwitchRow(t("Hatırlamıyorum"), unknown) { unknown = it }
                    if (goal != Goal.PREGNANT) {
                        SwitchRow(t("Reglim hâlâ devam ediyor"), ongoing) { ongoing = it }
                        Stepper(t("Ortalama döngü süresi"), cycle, 18..60, suffix = t(" gün")) { cycle = it }
                        Stepper(t("Ortalama regl süresi"), period, 2..10, suffix = t(" gün")) { period = it }
                        Text(t("Bilmiyorsan varsayılanları bırak; AKLIMDA kayıtlarından öğrenir."), style = MaterialTheme.typography.bodySmall)
                    }
                }
                3 -> {
                    if (!noCycle) {
                    Text(t("Doğum kontrol yöntemi"), style = MaterialTheme.typography.headlineSmall)
                    SingleChips(Contra.entries.map { it to it.label }, contra) { contra = it }
                    } else Text(t("Alerjiler"), style = MaterialTheme.typography.headlineSmall)
                    if (!noCycle && contra != Contra.NONE) {
                        DateButton(if (contra == Contra.PILL) t("Paket başlangıcı") else t("Son uygulama"), contraStart) { contraStart = it }
                        TimeButton(t("Hatırlatma saati"), contraTime) { contraTime = it }
                    }
                    TextF(t("Alerjilerin (virgülle, ör. penisilin, aspirin)"), allergies) { allergies = it }
                    Text(t("Diğer ilaç ve takviyelerini sonra İlaçlar sekmesinden ekleyebilirsin."), style = MaterialTheme.typography.bodySmall)
                }
                4 -> {
                    Text(t("Ek takip modülleri"), style = MaterialTheme.typography.headlineSmall)
                    Text(t("İstediğini aç; sonra Ayarlar'dan değiştirebilirsin."))
                    Module.entries.forEach { m ->
                        SwitchRow(m.label, m in modules) { modules = if (it) modules + m else modules - m }
                    }
                }
                5 -> {
                    Text(t("Günlük düzenin"), style = MaterialTheme.typography.headlineSmall)
                    Text(t("Hatırlatmalar bu saatlere göre otomatik kurulur; uyku saatinde rahatsız edilmezsin."))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TimeButton(t("Uyanış"), wake) { wake = it }
                        TimeButton(t("Yatış"), sleep) { sleep = it }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(t("Uygulama kilidi (isteğe bağlı)"), style = MaterialTheme.typography.titleMedium)
                    NumField(t("4-8 haneli PIN"), pin, decimal = false, modifier = Modifier.fillMaxWidth()) { pin = it.take(8) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (pos > 0) TextButton(onClick = { pos-- }) { Text(t("Geri")) } else Spacer(Modifier)
            Row {
                if (step in 2..4) TextButton(onClick = { pos++ }) { Text(t("Atla")) }
                Button(
                    enabled = !(step == 5 && pin.isNotEmpty() && pin.length < 4) && !(step == -1 && male == null),
                    onClick = {
                        if (pos < total - 1) pos++ else {
                            setLauncher(ctx, male == true, false)
                            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            finish()
                        }
                    }
                ) { Text(if (pos < total - 1) t("İleri") else t("Başla")) }
            }
        }
    }
}
