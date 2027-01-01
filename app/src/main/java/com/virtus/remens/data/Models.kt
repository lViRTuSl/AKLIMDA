package com.virtus.remens.data

import kotlinx.serialization.Serializable
import com.virtus.remens.data.L.t
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

enum class Goal(private val raw: String) {
    TRACK("Döngümü takip ediyorum"),
    TTC("Gebelik istiyorum"),
    PREGNANT("Gebeyim"),
    POSTPARTUM("Doğum sonrası / emziriyorum"),
    CONTRACEPTION("Doğum kontrol yöntemi kullanıyorum"),
    PERIMENOPAUSE("Perimenopoz / menopoz"),
    TEEN("Ergen (sade mod)");
    val label: String get() = t(raw)
}

enum class Module(private val raw: String) {
    WATER("Su takibi"),
    EXERCISE("Egzersiz"),
    SLEEP("Uyku"),
    WEIGHT("Kilo ve vücut"),
    VITALS("Tansiyon, nabız, ateş, şeker"),
    MIND("Ruh sağlığı ve stres"),
    SKIN("Cilt ve saç"),
    LABS("Tahliller"),
    APPOINTMENTS("Doktor ve randevular");
    val label: String get() = t(raw)
}

enum class RType(private val raw: String, val defaultOn: Boolean) {
    PERIOD_SOON("Regl yaklaşıyor", true),
    PERIOD_START_ASK("Regl başladı mı? sorusu", true),
    PERIOD_LATE("Regl gecikti", true),
    PERIOD_END_ASK("Regl bitti mi? sorusu", true),
    PMS("PMS dönemi uyarısı", true),
    SYMPTOM_FORECAST("Semptom tahmini", true),
    FERTILE("Verimli pencere / ovulasyon", false),
    DAILY_LOG("Günlük kayıt hatırlatması", true),
    BBT("Bazal ateş ölçümü", false),
    TAMPON("Ped / tampon değişimi", true),
    PREG_TEST("Gebelik testi önerisi", true),
    SCREENING("Meme muayenesi ve jinekolog kontrolü", true),
    RED_FLAG("Kırmızı uyarılar (anormal durumlar)", true),
    SUMMARY("Haftalık özet", true),
    MEDS("İlaç ve takviye hatırlatmaları", true),
    STOCK("Stok ve son kullanma tarihi", true),
    WATER("Su içme", true),
    MOVE("Hareket et", false),
    SLEEP("Yatış saati", false),
    APPOINTMENT("Randevular", true),
    AUTO_BACKUP("Otomatik yedek", true);
    val label: String get() = t(raw)
}

enum class MedCategory(private val raw: String) {
    PAIN("Ağrı kesici / ateş düşürücü"),
    SPASM("Kramp / spazm"),
    ANTIBIOTIC("Antibiyotik"),
    ANTIFUNGAL("Mantar ilacı"),
    CONTRACEPTIVE("Doğum kontrol"),
    HORMONAL("Hormonal / kadın sağlığı"),
    VITAMIN("Vitamin"),
    MINERAL("Mineral"),
    PREGNANCY("Gebelik / emzirme"),
    SUPPLEMENT("Gıda takviyesi / ek besin"),
    ALLERGY("Alerji"),
    STOMACH("Mide / sindirim"),
    CHRONIC("Kronik hastalık"),
    PSYCH("Psikiyatri / nöroloji"),
    OTHER("Diğer");
    val label: String get() = t(raw)
}

enum class ScheduleType(private val raw: String) {
    DAILY("Her gün, belirli saatler"),
    INTERVAL("Her N saatte bir"),
    WEEKLY("Haftanın belirli günleri"),
    CYCLE_DAYS("Döngünün belirli günleri"),
    PACK("Paket (aktif + ara gün)"),
    EVERY_N_DAYS("N günde bir"),
    PRN("Gerektiğinde");
    val label: String get() = t(raw)
}

enum class FoodRule(private val raw: String) {
    ANY("Fark etmez"), EMPTY("Aç karnına"), FULL("Tok karnına"), WITH("Yemekle birlikte");
    val label: String get() = t(raw)
}

enum class DoseStatus { TAKEN, SKIPPED }

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    val name: String = "",
    val birthYear: Int = 0,
    val goal: Goal = Goal.TRACK,
    val avgCycle: Int = 28,
    val avgPeriod: Int = 5,
    val luteal: Int = 14,
    val wake: String = "08:00",
    val sleep: String = "23:00",
    val modules: Set<Module> = emptySet(),
    val reminders: Map<RType, Boolean> = emptyMap(),
    val dailyLogTime: String = "21:30",
    val periodSoonDays: Int = 2,
    val waterGoal: Int = 2000,
    val waterStep: Int = 250,
    val waterEveryH: Int = 2,
    val moveEveryH: Int = 2,
    val tamponHours: Int = 6,
    val snoozeMin: Int = 10,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometric: Boolean = false,
    val discreet: Boolean = true,
    val disguised: Boolean = false,
    val allergies: List<String> = emptyList(),
    val pregnancyStart: String = "",
    val lastGyneco: String = "",
    val alertedKeys: Set<String> = emptySet(),
    val lang: String = "system",
    val healthConnect: Boolean = false,
    val lastHealthSync: Long = 0,
    val aiEnabled: Boolean = false,
    val nanoOn: Boolean = true,
    val pregDone: Set<String> = emptySet(),
    val medAlarm: Boolean = false,
    /** Sıradaki dozu 1 saat kala bildirim alanında sessizce göster. */
    val doseCard: Boolean = true,
    /** Sesli ilaç bildirimi doz saatinde değil 1 saat önce çalsın (tamamen kapatma: RType.MEDS = false). */
    val doseBefore: Boolean = false,
    val prayerOn: Boolean = false,
    val prayerKeys: Set<String> = setOf("imsak", "ogle", "ikindi", "aksam", "yatsi"),
    val prayerOnTime: Boolean = true,
    val prayerBefore: Int = 0,
    val prayerAlarm: Boolean = true,
    val prayerSkipPeriod: Boolean = true,
    val ramadanOn: Boolean = true,
    val sahurOn: Boolean = true,
    val sahurLead: Int = 45,
    val imsakOn: Boolean = true,
    val iftarOn: Boolean = true,
    val hijriAdj: Int = 0,
    val prayerSound: String = "",
    val prayerForceVol: Boolean = true,
    val prayerAlarmMin: Int = 3,
    /** Sabah alarmı: "ezan" = güneşten fajrLead dk önce (Hanefi uygulaması), "imsak" = vakit girer girmez. */
    val fajrMode: String = "ezan",
    val fajrLead: Int = 60,
    val recV2: Boolean = false,
    val keepAlive: Boolean = true,
    val aiKey: String = "",
    val aiModel: String = "gemini-2.5-flash",
    val autoBackupUri: String = "",
    val autoBackupPw: String = "",
    val lastAutoBackup: Long = 0,
    val partnerFields: Set<String> = setOf("period", "phase"),
    val wearSync: Boolean = false,
    val theme: String = "rose",
    val autoUpdate: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val gender: String = "female",
    val cycleOn: Boolean = true,
    /** Tarama kimliği → son yapılma tarihi (yyyy-MM-dd) */
    val screenings: Map<String, String> = emptyMap()
) {
    fun on(t: RType): Boolean = reminders[t] ?: t.defaultOn
    fun has(m: Module): Boolean = m in modules
}

@Serializable
data class PeriodRecord(val id: String = newId(), val start: String, val end: String? = null)

@Serializable
data class DayLog(
    val date: String,
    val flow: Int = 0,
    val pain: Int = 0,
    val painAreas: Set<String> = emptySet(),
    val symptoms: Set<String> = emptySet(),
    val moods: Set<String> = emptySet(),
    val mucus: Int = 0,
    val bbt: Double? = null,
    val lh: Int = 0,
    val pregTest: Int = 0,
    val sex: Int = 0,
    val pads: Int = 0,
    val waterMl: Int = 0,
    val exerciseMin: Int = 0,
    val exerciseType: String = "",
    val sleepH: Double? = null,
    val weight: Double? = null,
    val waist: Double? = null,
    val sys: Int? = null,
    val dia: Int? = null,
    val pulse: Int? = null,
    val glucose: Int? = null,
    val temp: Double? = null,
    val stress: Int = 0,
    val energy: Int = 0,
    val alcohol: Boolean = false,
    val caffeine: Int = 0,
    val skin: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val note: String = "",
    val tamponAt: Long = 0,
    val steps: Int = 0,
    val heartRate: Int? = null,
    val hotFlashes: Int = 0,
    val nightSweat: Int = 0,
    val sleepQ: Int = 0
)

@Serializable
data class Medication(
    val id: String = newId(),
    val name: String = "",
    val ingredient: String = "",
    val category: MedCategory = MedCategory.OTHER,
    val form: String = "Tablet",
    val strength: String = "",
    val doseText: String = "1 tablet",
    val perDose: Int = 1,
    val type: ScheduleType = ScheduleType.DAILY,
    val times: List<String> = listOf("09:00"),
    val intervalHours: Int = 8,
    val weekdays: Set<Int> = emptySet(),
    val cycleFrom: Int = 1,
    val cycleTo: Int = 3,
    val packActive: Int = 21,
    val packBreak: Int = 7,
    val packEvery: Int = 1,
    val everyNDays: Int = 7,
    val startDate: String = "",
    val courseDays: Int = 0,
    val food: FoodRule = FoodRule.ANY,
    val maxPerDay: Int = 0,
    val minHoursBetween: Int = 0,
    val stock: Int = -1,
    val expiry: String = "",
    val active: Boolean = true,
    val remind: Boolean = true,
    val notes: String = "",
    val barcode: String = "",
    val atc: String = "",
    val rxUntil: String = ""
)

@Serializable
data class DoseEvent(
    val id: String = newId(),
    val medId: String,
    val date: String,
    val slot: String,
    val status: DoseStatus,
    val at: Long = System.currentTimeMillis()
)

@Serializable
data class Appointment(
    val id: String = newId(),
    val title: String,
    val doctor: String = "",
    val time: String,
    val note: String = ""
)

@Serializable
data class LabResult(
    val id: String = newId(),
    val date: String,
    val name: String,
    val value: Double,
    val unit: String = "",
    val low: Double? = null,
    val high: Double? = null
)

@Serializable
data class Emergency(
    val bloodType: String = "",
    val conditions: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val doctor: String = ""
)

@Serializable
data class AppData(
    val version: Int = 1,
    val settings: Settings = Settings(),
    val periods: List<PeriodRecord> = emptyList(),
    val logs: Map<String, DayLog> = emptyMap(),
    val meds: List<Medication> = emptyList(),
    val doses: List<DoseEvent> = emptyList(),
    val appointments: List<Appointment> = emptyList(),
    val labs: List<LabResult> = emptyList(),
    val emergency: Emergency = Emergency()
)

@Serializable
data class ProfileMeta(val id: String, val name: String)

@Serializable
data class ProfileIndex(val active: String = "main", val list: List<ProfileMeta> = listOf(ProfileMeta("main", "Ben")))
