package com.virtus.remens.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.virtus.remens.data.DoseStatus
import com.virtus.remens.data.Goal
import com.virtus.remens.data.L.t
import com.virtus.remens.data.L.tf
import com.virtus.remens.data.Module
import com.virtus.remens.data.Repo
import com.virtus.remens.domain.Actions
import com.virtus.remens.domain.CycleEngine
import com.virtus.remens.domain.MedEngine
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class WearDose(val medId: String, val slot: String, val name: String, val taken: Boolean)

@Serializable
data class WearSummary(
    val title: String,
    val subtitle: String,
    val doses: List<WearDose>,
    val water: Int,
    val waterGoal: Int,
    val waterStep: Int,
    val waterOn: Boolean,
    val updated: Long
)

/** Saat uygulamasına (Wear OS) özet gönderir ve saatten gelen eylemleri işler. */
object WearSync {
    /** Wear OS desteği şimdilik durduruldu. */
    const val ENABLED = false
    const val PATH_SUMMARY = "/remens/summary"
    const val PATH_TAKE = "/remens/take"
    const val PATH_WATER = "/remens/water"
    const val PATH_REFRESH = "/remens/refresh"

    fun summary(): WearSummary {
        val d = Repo.data.value
        val s = d.settings
        val info = CycleEngine.analyze(d)
        val title = when {
            !s.onboarded -> "AKLIMDA"
            s.goal == Goal.PREGNANT -> CycleEngine.pregnancyWeek(d)?.let { tf("{0}. hafta", it.first) } ?: t("Gebelik")
            !info.hasData -> t("Veri yok")
            info.inPeriod -> tf("Regl {0}. gün", info.periodDay)
            info.lateDays > 0 -> tf("{0} gün gecikme", info.lateDays)
            else -> tf("Regle {0} gün", info.daysUntil)
        }
        val sub = if (info.hasData && s.goal != Goal.PREGNANT) "${info.phase.label} · " + tf("{0}. gün", info.cycleDay) else ""
        val today = LocalDate.now()
        val doses = MedEngine.plan(d, info, today).map { WearDose(it.med.id, it.slot, "${it.slot} ${it.med.name}", it.event?.status == DoseStatus.TAKEN) }
        val log = d.logs[today.toString()]
        return WearSummary(title, sub, doses, log?.waterMl ?: 0, s.waterGoal, s.waterStep, s.has(Module.WATER), System.currentTimeMillis())
    }

    fun push(ctx: Context) {
        try {
            if (!ENABLED || !Repo.data.value.settings.wearSync) return
            val json = Repo.json.encodeToString(WearSummary.serializer(), summary())
            val req = PutDataMapRequest.create(PATH_SUMMARY).apply {
                dataMap.putString("json", json)
                dataMap.putLong("t", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(ctx).putDataItem(req)
        } catch (e: Throwable) {
            Log.w("AKLIMDA", "Wear senkron yok: ${e.message}")
        }
    }
}

class WearListener : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        val body = String(e.data)
        when (e.path) {
            WearSync.PATH_TAKE -> {
                val parts = body.split('|')
                if (parts.size == 2) Actions.setDose(parts[0], LocalDate.now(), parts[1], DoseStatus.TAKEN)
            }
            WearSync.PATH_WATER -> Actions.addWater(Repo.data.value.settings.waterStep)
            WearSync.PATH_REFRESH -> WearSync.push(applicationContext)
        }
    }
}
