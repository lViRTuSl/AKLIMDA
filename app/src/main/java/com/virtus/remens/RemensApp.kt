package com.virtus.remens

import android.app.Application
import com.virtus.remens.data.Repo
import com.virtus.remens.notify.Notifier
import com.virtus.remens.notify.Scheduler

class RemensApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // ":kilit" süreci ekran kilidi açılmadan çalışır; şifreli veriye dokunmaz (LockedAlarm)
        if (runCatching { java.io.File("/proc/self/cmdline").readText().trim('\u0000', ' ').endsWith(":kilit") }.getOrDefault(false)) return
        Repo.init(this)
        Notifier.createChannels(this)
        com.virtus.remens.notify.StatusService.ensure(this)
        Thread {
            Scheduler.rescheduleAll(this)
            com.virtus.remens.data.DrugList.updateIfStale(this)
            // Eski kayıtlı ilaçlara ATC kodu ekle (bir kez)
            val missing = Repo.data.value.meds.filter { it.atc.isBlank() }
            if (missing.isNotEmpty() && com.virtus.remens.data.DrugList.count(this) > 0) {
                val filled = missing.associate { it.id to com.virtus.remens.data.DrugList.findAtc(this, it.name, it.ingredient, it.barcode) }.filterValues { it.isNotBlank() }
                if (filled.isNotEmpty()) Repo.update { d -> d.copy(meds = d.meds.map { m -> filled[m.id]?.let { a -> m.copy(atc = a) } ?: m }) }
            }
        }.start()
    }
}
