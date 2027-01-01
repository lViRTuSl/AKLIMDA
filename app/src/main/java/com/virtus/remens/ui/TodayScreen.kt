package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.virtus.remens.data.AppData
import com.virtus.remens.data.DoseStatus
import com.virtus.remens.data.Goal
import com.virtus.remens.data.Medication
import com.virtus.remens.data.Module
import com.virtus.remens.data.RType
import com.virtus.remens.domain.Actions
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import com.virtus.remens.domain.Phase
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun TodayScreen(data: AppData, nav: Nav, modifier: Modifier) {
    val info = remember(data) { CycleEngine.analyze(data) }
    val today = info.today
    val s = data.settings
    val log = data.logs[today.toString()]
    val alerts = remember(data) { CycleEngine.alerts(data, info).filter { it.level >= 2 }.take(3) }
    val medWarn = remember(data) { MedEngine.warnings(data).filter { it.level >= 3 }.take(2) }
    val forecast = remember(data) { CycleEngine.forecast(data, info, today.plusDays(1)) }
    val plan = remember(data) { MedEngine.plan(data, info, today) }
    val prn = remember(data) { MedEngine.prnToday(data, today) }
    var prnAsk by remember { mutableStateOf<Pair<Medication, String>?>(null) }

    LazyColumn(modifier.fillMaxWidth()) {
        item {
            Column(Modifier.padding(16.dp)) {
                Text(if (s.name.isNotBlank()) "Merhaba ${s.name}" else t("Merhaba"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(today.long(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (data.logs.size < 3) item {
            Section(t("Yeni misin?"), accent = Pal.follicular) {
                Text(t("AKLIMDA'yı birkaç dakikada öğrenmek için kısa kullanma kılavuzuna göz at."), style = MaterialTheme.typography.bodySmall)
                FilledTonalButton(onClick = { nav.push(Route.Sub("guide")) }) { Text(t("Kullanma kılavuzu")) }
            }
        }
        item {
            if (!s.cycleOn) {
                // Döngü takibi kapalı (ör. erkek modu): sağlık özeti kartı
                val hero = LocalHeroColors.current
                val taken = plan.count { it.event?.status == DoseStatus.TAKEN }
                androidx.compose.material3.Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = MaterialTheme.shapes.extraLarge,
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent)) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides androidx.compose.ui.graphics.Color.White) {
                        Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(hero)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(t("Bugünkü sağlık özetin"), style = MaterialTheme.typography.titleLarge)
                            Text("💊 " + if (plan.isEmpty()) t("Planlı ilaç yok") else tf("İlaç: {0} / {1} alındı", taken, plan.size), style = MaterialTheme.typography.titleMedium)
                            if (s.has(Module.WATER)) Text("💧 " + tf("{0} / {1} ml", log?.waterMl ?: 0, s.waterGoal), style = MaterialTheme.typography.titleMedium)
                            if ((log?.steps ?: 0) > 0 || (log?.exerciseMin ?: 0) > 0) Text("🏃 " + tf("{0} dk egzersiz", log?.exerciseMin ?: 0) + if ((log?.steps ?: 0) > 0) " · " + tf("{0} adım", log?.steps) else "", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            } else if (s.goal == Goal.PREGNANT) {
                val w = CycleEngine.pregnancyWeek(data)
                Section(t("Gebelik"), accent = Pal.luteal) {
                    if (w == null) Text(t("Son adet tarihini Ayarlar > Döngü bölümünden gir."))
                    else {
                        Text(tf("{0}. hafta {1}. gün", w.first, w.second), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        CycleEngine.dueDate(data)?.let { Text(tf("Tahmini doğum tarihi: {0}", it.long())) }
                        LinearProgressIndicator(progress = { (w.first / 40f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Text(pregnancyTip(w.first), style = MaterialTheme.typography.bodySmall)
                    }
                }
                PregnancyExtras(data)
            } else {
                val hero = LocalHeroColors.current
                androidx.compose.material3.Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
                ) {
                Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(hero)).padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                    CycleRing(info, info.avgPeriod, track = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f), marker = androidx.compose.ui.graphics.Color.White) {
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides androidx.compose.ui.graphics.Color.White) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val (big, smallText) = when {
                                !info.hasData -> "—" to t("Son regl tarihini gir")
                                info.inPeriod -> tf("{0}. gün", info.periodDay) to t("Regl")
                                info.lateDays > 0 -> tf("{0} gün", info.lateDays) to "gecikme"
                                info.daysUntil == 0 -> t("Bugün") to t("regl bekleniyor")
                                else -> tf("{0} gün", info.daysUntil) to t("sonra regl")
                            }
                            Text(big, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(smallText)
                            if (info.hasData) Text(tf("Döngü {0}. gün", info.cycleDay), style = MaterialTheme.typography.labelMedium)
                            if (info.hasData) Text(info.phase.label, style = MaterialTheme.typography.labelSmall)
                        }
                        }
                    }
                }
                }
                if (info.hasData) Text(
                    tf("%80 olasılıkla {0} – {1} · Güven %{2}", info.nextStart.minusDays(info.rangeDays.toLong()).short(), info.nextStart.plusDays(info.rangeDays.toLong()).short(), info.confidence),
                    Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.cycleOn && s.goal != Goal.PREGNANT) {
                    if (info.inPeriod) FilledTonalButton(onClick = { Actions.endPeriod(today) }) { Text(t("Regl bitti")) }
                    else Button(onClick = { Actions.startPeriod(today) }) { Text(t("Regl başladı")) }
                }
                if (s.cycleOn && info.inPeriod && s.on(RType.TAMPON)) FilledTonalButton(onClick = { Actions.tamponNow() }) { Text(t("Ped/tampon taktım")) }
                FilledTonalButton(onClick = { nav.push(Route.Log(today.toString())) }) { Text(if (log == null) t("Bugünü kaydet") else t("Kaydı düzenle")) }
                VoiceButton()
                AssistChip(onClick = { nav.push(Route.Sub("assistant")) }, label = { Text(t("Asistana sor")) })
                AssistChip(onClick = { nav.push(Route.Sub("guide")) }, label = { Text("? " + t("Yardım")) })
            }
        }
        if (s.cycleOn && s.goal == Goal.PERIMENOPAUSE) item { MenopauseCard(data) { nav.push(Route.Log(today.toString())) } }
        item { PrayerCard(data) }
        item { PharmacyCard(data) }
        if (s.cycleOn && s.goal != Goal.PREGNANT) item { PatternsCard(data) }
        val dueScreens = com.virtus.remens.domain.Screenings.status(s).filter { it.due }
        if (dueScreens.isNotEmpty()) item {
            Section("🩺 " + t("Sağlık taraması zamanı"), accent = Pal.warn) {
                Text(dueScreens.joinToString { it.s.title })
                TextButton(onClick = { nav.push(Route.Sub("screening")) }) { Text(t("Taramaları gör")) }
            }
        }
        alerts.forEach { a -> item { AlertCard(a.level, a.title, a.text) } }
        medWarn.forEach { w -> item { AlertCard(w.level, w.title, w.text) } }
        if (s.cycleOn && info.hasData && s.goal != Goal.PREGNANT) item {
            val ph = info.phase
            Section(ph.label, accent = phaseColor(ph)) {
                Text(ph.tip, style = MaterialTheme.typography.bodyMedium)
                com.virtus.remens.edu.Edu.forPhase(ph)?.let { a ->
                    TextButton(onClick = { nav.push(Route.Sub("edu")) }) { Text("📖 " + a.title) }
                }
                if (s.goal == Goal.TTC || s.on(RType.FERTILE)) {
                    Text(tf("Verimli pencere: {0} – {1} · Ovulasyon: {2} ({3})", info.fertileStart.short(), info.fertileEnd.short(), info.ovulation.short(), com.virtus.remens.data.L.t(info.ovulationSource)),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (s.cycleOn && forecast.isNotEmpty()) item {
            Section(t("Yarın için tahmin")) {
                Text(forecast.joinToString(" · ") { "${com.virtus.remens.data.L.t(it.first)} %${it.second}" })
                Text(t("Geçmiş döngülerindeki kayıtlarına göre hesaplandı."), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (plan.isNotEmpty() || prn.isNotEmpty()) item {
            Section(t("Bugünün ilaç ve takviyeleri")) {
                val now = LocalDateTime.now()
                plan.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val st = p.event?.status
                        IconButton(onClick = { Actions.setDose(p.med.id, today, p.slot, if (st == DoseStatus.TAKEN) null else DoseStatus.TAKEN) }) {
                            Icon(
                                when (st) { DoseStatus.TAKEN -> Icons.Default.CheckCircle; DoseStatus.SKIPPED -> Icons.Default.RemoveCircleOutline; null -> Icons.Default.RadioButtonUnchecked },
                                t("Durum"), tint = if (st == DoseStatus.TAKEN) Pal.ok else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${p.slot} · ${p.med.name}", fontWeight = FontWeight.Medium)
                            val late = st == null && p.time != null && LocalDateTime.of(today, p.time).plusMinutes(30).isBefore(now)
                            Text(p.med.doseText + (if (late) t(" · gecikti") else ""), style = MaterialTheme.typography.bodySmall,
                                color = if (late) Pal.warn else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (st == null) TextButton(onClick = { Actions.setDose(p.med.id, today, p.slot, DoseStatus.SKIPPED) }) { Text(t("Atla")) }
                    }
                }
                prn.forEach { (m, count) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.name, fontWeight = FontWeight.Medium)
                            Text(tf("Gerektiğinde · bugün {0} doz", count), style = MaterialTheme.typography.bodySmall)
                        }
                        AssistChip(onClick = {
                            val w = MedEngine.prnCheck(data, m, LocalDateTime.now())
                            if (w == null) Actions.takePrn(m.id) else prnAsk = m to w
                        }, label = { Text(t("Aldım")) })
                    }
                }
            }
        }
        if (s.has(Module.WATER)) item {
            val w = log?.waterMl ?: 0
            Section(t("Su"), accent = Pal.water) {
                Text(tf("{0} / {1} ml", w, s.waterGoal), style = MaterialTheme.typography.titleLarge)
                LinearProgressIndicator(progress = { (w / s.waterGoal.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Pal.water)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { Actions.addWater(s.waterStep) }) { Text(tf("+{0} ml", s.waterStep)) }
                    FilledTonalButton(onClick = { Actions.addWater(500) }) { Text(t("+500 ml")) }
                    TextButton(onClick = { Actions.addWater(-s.waterStep) }) { Text(t("Geri al")) }
                }
                if (info.inPeriod) Text(t("Regl döneminde su ihtiyacın artabilir."), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (s.has(Module.EXERCISE) || s.healthConnect) item {
            val ex = log?.exerciseMin ?: 0
            Section(t("Egzersiz")) {
                Text(tf("Bugün {0} dk {1}", ex, log?.exerciseType ?: "").trim())
                if ((log?.steps ?: 0) > 0) Text(tf("{0} adım", log?.steps))
                Text(exerciseTip(info.phase), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { Actions.addExercise(15, "") }) { Text(t("+15 dk")) }
                    FilledTonalButton(onClick = { Actions.addExercise(30, "") }) { Text(t("+30 dk")) }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }

    prnAsk?.let { (m, w) ->
        AlertDialog(
            onDismissRequest = { prnAsk = null },
            title = { Text("Dikkat: ${m.name}") },
            text = { Text(tf("{0}\n\nYine de kaydetmek istiyor musun?", w)) },
            confirmButton = { TextButton(onClick = { Actions.takePrn(m.id); prnAsk = null }) { Text(t("Kaydet")) } },
            dismissButton = { TextButton(onClick = { prnAsk = null }) { Text(t("Vazgeç")) } }
        )
    }
}

fun phaseColor(p: Phase) = when (p) {
    Phase.MENSTRUAL -> Pal.period
    Phase.FOLLICULAR -> Pal.follicular
    Phase.OVULATION -> Pal.ovulation
    Phase.LUTEAL -> Pal.luteal
    Phase.UNKNOWN -> Pal.follicular
}

fun exerciseTip(p: Phase) = when (p) {
    Phase.MENSTRUAL -> t("Öneri: hafif yürüyüş, yoga, esneme.")
    Phase.FOLLICULAR -> t("Öneri: kuvvet ve yüksek yoğunluklu antrenman için iyi dönem.")
    Phase.OVULATION -> t("Öneri: enerjin yüksek; dayanıklılık ve grup sporları.")
    Phase.LUTEAL -> t("Öneri: orta yoğunluk, pilates, yüzme.")
    Phase.UNKNOWN -> t("Haftada en az 150 dk orta yoğunlukta hareket önerilir.")
}

fun pregnancyTip(week: Int) = when {
    week < 13 -> t("1. trimester: folik asit kullanımı, bulantı için sık ve az öğün. İlk muayene ve ultrason randevularını takip et.")
    week < 28 -> t("2. trimester: 24-28. haftalar arasında şeker yükleme testi sık yapılır. Bebek hareketlerini hissetmeye başlarsın.")
    week < 37 -> t("3. trimester: bebek hareketlerini günlük takip et; azalma fark edersen hekimine başvur.")
    else -> t("Doğuma hazırlık: düzenli kasılma, su gelmesi veya kanamada hastaneye başvur.")
}
