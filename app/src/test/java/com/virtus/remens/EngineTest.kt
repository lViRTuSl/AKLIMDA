package com.virtus.remens

import com.virtus.remens.data.*
import com.virtus.remens.domain.*
import com.virtus.remens.importer.Importer
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EngineTest {
    private val today = LocalDate.of(2026, 12, 3)
    private val starts = listOf("2026-06-10", "2026-07-09", "2026-08-07", "2026-09-05", "2026-10-04", "2026-11-02")

    private fun base(): AppData {
        val periods = starts.map { PeriodRecord(start = it, end = LocalDate.parse(it).plusDays(4).toString()) }
        val logs = HashMap<String, DayLog>()
        starts.forEach { s ->
            val d = LocalDate.parse(s)
            for (i in 0..1) logs[d.plusDays(i.toLong()).toString()] = DayLog(d.plusDays(i.toLong()).toString(), flow = 3, pain = 7, symptoms = setOf("Kramp"))
            logs[d.minusDays(1).toString()] = DayLog(d.minusDays(1).toString(), symptoms = setOf("Baş ağrısı"), moods = setOf("Sinirli"))
        }
        return AppData(settings = Settings(onboarded = true), periods = periods, logs = logs)
    }

    @Test fun prediction() {
        val info = CycleEngine.analyze(base(), today)
        assertEquals(29.0, info.avgCycle, 0.5)
        assertEquals(LocalDate.of(2026, 12, 1), info.nextStart)
        assertEquals(2, info.lateDays)
        assertEquals(5, info.avgPeriod)
    }

    @Test fun alertsAndInsights() {
        val d = base(); val info = CycleEngine.analyze(d, today)
        assertTrue(CycleEngine.alerts(d, info).any { it.key.startsWith("pain-") })
        assertTrue(CycleEngine.insights(d, info).isNotEmpty())
    }

    @Test fun bbtOvulation() {
        val d = base()
        val logs = HashMap(d.logs)
        for (i in 0..30) {
            val day = LocalDate.of(2026, 11, 2).plusDays(i.toLong())
            logs[day.toString()] = (logs[day.toString()] ?: DayLog(day.toString())).copy(bbt = if (i < 15) 36.4 else 36.8)
        }
        val d2 = d.copy(logs = logs)
        val i2 = CycleEngine.analyze(d2, today)
        assertEquals(LocalDate.of(2026, 11, 16), i2.ovulation)
        val i3 = CycleEngine.analyze(d2, today.plusDays(1))
        assertTrue(CycleEngine.alerts(d2, i3).any { it.key.startsWith("bbt18-") })
    }

    @Test fun emptyData() {
        val e = CycleEngine.analyze(AppData(), today)
        assertFalse(e.hasData); assertEquals(Phase.UNKNOWN, e.phase)
    }

    @Test fun upcomingDose() {
        fun at(s: String) = java.time.LocalDateTime.parse(s)
        val a = Medication(name = "A", category = MedCategory.VITAMIN, times = listOf("22:00"))
        val b = Medication(name = "B", category = MedCategory.VITAMIN, times = listOf("22:00"))
        val c = Medication(name = "C", category = MedCategory.VITAMIN, times = listOf("00:30"))
        val d = AppData(meds = listOf(a, b, c))
        val info = CycleEngine.analyze(d, today)
        fun names(x: AppData, s: String) = MedEngine.upcoming(x, info, at(s)).map { it.med.name }
        assertEquals(emptyList<String>(), names(d, "2026-12-03T13:28"))
        assertEquals(emptyList<String>(), names(d, "2026-12-03T20:59"))
        assertEquals(listOf("A", "B"), names(d, "2026-12-03T21:00"))
        assertEquals(listOf("A", "B"), names(d, "2026-12-03T22:30"))
        assertEquals(listOf("C"), names(d, "2026-12-03T23:45"))
        val taken = d.copy(doses = listOf(DoseEvent(medId = a.id, date = "2026-12-03", slot = "22:00", status = DoseStatus.TAKEN)))
        assertEquals(listOf("B"), names(taken, "2026-12-03T21:30"))
    }

    @Test fun schedules() {
        val info = CycleEngine.analyze(base(), today)
        val pill = Medication(name = "Hap", category = MedCategory.CONTRACEPTIVE, type = ScheduleType.PACK, times = listOf("21:00"), startDate = "2026-11-01")
        assertEquals(21, (0 until 28).count { MedEngine.slots(pill, LocalDate.of(2026, 11, 1).plusDays(it.toLong()), info).isNotEmpty() })
        val patch = pill.copy(packEvery = 7)
        assertEquals(listOf(0, 7, 14), (0 until 28).filter { MedEngine.slots(patch, LocalDate.of(2026, 11, 1).plusDays(it.toLong()), info).isNotEmpty() })
        val ab = Medication(name = "Amoksisilin", ingredient = "amoksisilin", type = ScheduleType.INTERVAL, intervalHours = 8, times = listOf("08:00"), startDate = "2026-12-01", courseDays = 7)
        assertEquals(listOf("08:00", "16:00"), MedEngine.slots(ab, today, info))
        assertTrue(MedEngine.slots(ab, LocalDate.of(2026, 12, 8), info).isEmpty())
        val cyc = Medication(name = "Naproksen", type = ScheduleType.CYCLE_DAYS, cycleFrom = 1, cycleTo = 3, times = listOf("09:00"))
        assertTrue(MedEngine.slots(cyc, LocalDate.of(2026, 11, 3), info).isNotEmpty())
        assertTrue(MedEngine.slots(cyc, LocalDate.of(2026, 11, 10), info).isEmpty())
    }

    @Test fun interactions() {
        val d = base().copy(meds = listOf(
            Medication(name = "Doksisiklin", ingredient = "doksisiklin", category = MedCategory.ANTIBIOTIC, times = listOf("09:00"), courseDays = 10, startDate = LocalDate.now().toString()),
            Medication(name = "Demir", ingredient = "demir", category = MedCategory.MINERAL, times = listOf("09:00")),
            Medication(name = "Hap", ingredient = "etinilestradiol", category = MedCategory.CONTRACEPTIVE, times = listOf("21:00")),
            Medication(name = "Rifampisin", ingredient = "rifampisin", category = MedCategory.ANTIBIOTIC, times = listOf("10:00"), courseDays = 5, startDate = LocalDate.now().toString()),
            Medication(name = "İbuprofen", ingredient = "ibuprofen", type = ScheduleType.PRN),
            Medication(name = "Naproksen", ingredient = "naproksen", type = ScheduleType.PRN),
            Medication(name = "Parol", ingredient = "parasetamol", type = ScheduleType.PRN),
            Medication(name = "Minoset", ingredient = "parasetamol", type = ScheduleType.PRN)
        ), settings = Settings(onboarded = true, allergies = listOf("penisilin")))
        val w = MedEngine.warnings(d)
        assertTrue(w.any { it.title.contains("Doksisiklin + Demir") })
        assertTrue(w.any { it.title.contains("Rifampisin") && it.level == 3 })
        assertTrue(w.any { it.title == "Birden fazla NSAİİ" })
        assertTrue(w.any { it.title.contains("parasetamol") })
        assertTrue(MedEngine.warnings(d, Medication(name = "Augmentin", ingredient = "amoksisilin", category = MedCategory.ANTIBIOTIC)).any { it.title.startsWith("Alerji") })
    }

    @Test fun importer() {
        val clue = """{"data":[{"date":"2026-01-05","type":"period"},{"date":"2026-01-06","type":"period"},{"date":"2026-02-03","type":"period"}]}"""
        assertEquals(listOf("2026-01-05", "2026-02-03"), Importer.parse(clue).map { it.start })
        val flo = """{"operationalData":{"periods":[{"period_start_date":"2025-12-01","period_end_date":"2025-12-05"}]}}"""
        assertEquals("2025-12-05", Importer.parse(flo).single().end)
        val csv = "başlangıç,bitiş\n01.03.2026,05.03.2026\n2026-03-30\n2026-03-31"
        assertEquals(listOf("2026-03-01", "2026-03-30"), Importer.parse(csv).map { it.start })
    }

    @Test fun atcRules() {
        L.apply(Settings(lang = "tr"))
        val meds = listOf(
            Medication(name = "Coumadin", ingredient = "varfarin", atc = "B01AA03"),
            Medication(name = "Majezik", ingredient = "flurbiprofen", atc = "M01AE09", type = ScheduleType.PRN),
            Medication(name = "Lustral", ingredient = "sertralin", atc = "N06AB06"),
            Medication(name = "Imigran", ingredient = "sumatriptan", atc = "N02CC01", type = ScheduleType.PRN),
            Medication(name = "Viagra", ingredient = "sildenafil", atc = "G04BE03", type = ScheduleType.PRN),
            Medication(name = "Isordil", ingredient = "izosorbid dinitrat", atc = "C01DA08"),
            Medication(name = "Brufen", ingredient = "ibuprofen", atc = "M01AE01", type = ScheduleType.PRN)
        )
        val w = MedEngine.atcWarnings(meds, Goal.TRACK).map { it.title }
        assertTrue(w.contains("Ciddi kanama riski"))
        assertTrue(w.contains("Serotonin sendromu riski"))
        assertTrue(w.contains("Ciddi tansiyon düşmesi"))
        assertTrue(w.any { it.startsWith("Aynı ilaç sınıfı (M01AE)") })
    }

    @Test fun menScreenings() {
        val today = LocalDate.of(2026, 12, 3)
        val s = Settings(gender = "male", birthYear = 1966, screenings = mapOf("bp" to "2026-06-01"))
        val st = Screenings.status(s, today).associateBy { it.s.id }
        assertFalse(st["bp"]!!.due)
        assertTrue(st["colon"]!!.due && st["psa"]!!.due && st["lipid"]!!.due)
        assertTrue(Screenings.status(s.copy(gender = "female"), today).isEmpty())
        assertNull(Screenings.status(Settings(gender = "male", birthYear = 2000), today).firstOrNull { it.s.id == "psa" })
    }

    @Test fun patternsAndPrediction() {
        L.apply(Settings(lang = "tr"))
        val base = LocalDate.of(2026, 1, 1)
        val starts = listOf(0, 28, 57, 85, 113, 141, 200).map { base.plusDays(it.toLong()) } // son döngü aykırı (59 gün)
        val periods = starts.map { PeriodRecord(start = it.toString(), end = it.plusDays(4).toString()) }
        val logs = HashMap<String, DayLog>()
        for (d in 0..141) { val day = base.plusDays(d.toLong()); logs[day.toString()] = DayLog(day.toString()) }
        starts.drop(1).take(5).forEach { st -> val h = st.minusDays(2).toString(); logs[h] = logs[h]!!.copy(symptoms = setOf("Baş ağrısı")) }
        val d = AppData(settings = Settings(onboarded = true), periods = periods, logs = logs)
        val p = Patterns.find(d)
        assertTrue(p.any { it.item == "Baş ağrısı" && it.offset in -3..-1 })
        assertEquals(listOf(28, 29, 28, 28, 28), CycleEngine.robust(listOf(28, 29, 28, 28, 28, 59)))
        assertTrue(CycleEngine.analyze(d, starts.last().plusDays(3)).avgCycle < 30)
    }

    @Test fun voiceRules() {
        L.apply(Settings(lang = "tr"))
        val d = AppData(meds = listOf(Medication(id = "p", name = "Parol 500 mg", ingredient = "parasetamol", type = ScheduleType.PRN)))
        val r = Voice.rules(d, "Başım ağrıyor, parol içtim, 2 bardak su ve regl oldum")
        assertTrue("Baş ağrısı" in r.symptoms)
        assertEquals(setOf("p"), r.meds)
        assertEquals(400, r.waterMl)
        assertEquals("start", r.period)
        assertNotNull(Pregnancy.size(20))
    }

    @Test fun maleMode() {
        val d = base().copy(settings = Settings(onboarded = true, gender = "male", cycleOn = false, lang = "tr"))
        val info = CycleEngine.analyze(d, today)
        assertTrue(CycleEngine.alerts(d, info).none { it.key.startsWith("pain-") || it.key.startsWith("late-") })
        L.apply(d.settings)
        assertEquals("AKLIMDA", L.brand)
        L.apply(Settings(lang = "tr"))
        assertEquals("AKLIMDA", L.brand)
    }

    @Test fun english() {
        L.apply("en")
        assertEquals("Menstrual phase", Phase.MENSTRUAL.label)
        assertEquals("Period day 3", L.tf("Regl {0}. gün", 3))
        assertEquals("Cramps", L.t("Kramp"))
        L.apply("tr")
        assertEquals("Regl dönemi", Phase.MENSTRUAL.label)
    }
}

class DrugListTest {
    @Test fun xlsxImportAndLookup() {
        val dir = java.nio.file.Files.createTempDirectory("remens").toFile()
        val ctx = object : android.content.ContextWrapper(null) { override fun getFilesDir() = dir }
        val n = javaClass.classLoader!!.getResourceAsStream("titck_ornek.xlsx").use { DrugList.import(ctx, it, "titck_ornek.xlsx") }
        assertEquals(3, n)
        assertEquals("PAROL 500 MG 20 TABLET", DrugList.byBarcode(ctx, "08699536093093")!!.name)
        val c = com.virtus.remens.scan.OnlineLookup.local(ctx, "8699536093093")!!
        assertEquals("parasetamol", c.ingredient); assertEquals("500 MG", c.strength); assertEquals("Tablet", c.form)
        assertEquals("amoksisilin", com.virtus.remens.scan.OnlineLookup.local(ctx, "8681308011060")!!.ingredient)
        assertEquals(1, DrugList.search(ctx, "arveles").size)
        // GS1 karekod içinden GTIN
        assertEquals("8699536093093", com.virtus.remens.scan.Scan.gtin("010869953609309321ABC123\u001D17270131"))
    }

    @Test fun csvImport() {
        val dir = java.nio.file.Files.createTempDirectory("remens").toFile()
        val ctx = object : android.content.ContextWrapper(null) { override fun getFilesDir() = dir }
        val csv = "Barkod;İlaç Adı;Etkin Madde;Firma\n8699000000017;MAJEZIK 100 MG 15 TABLET;FLURBIPROFEN;SANOVEL\n"
        assertEquals(1, DrugList.import(ctx, csv.byteInputStream(), "x.csv"))
        assertEquals("flurbiprofen", com.virtus.remens.scan.OnlineLookup.local(ctx, "8699000000017")!!.ingredient)
    }
}
