package com.virtus.remens.ui

import com.virtus.remens.data.L.t
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.virtus.remens.data.AppData
import com.virtus.remens.data.Crypto
import com.virtus.remens.data.Repo
import java.time.LocalDate

sealed interface Route {
    data class Log(val date: String) : Route
    data class MedEdit(val id: String?) : Route
    data class Sub(val name: String) : Route
}

/** settings: Ayarlar sayfasını istenen sekmede açar (ilac, namaz, saglik, dongu, bildirim, kisisel, guvenlik, yardim). */
class Nav(val push: (Route) -> Unit, val pop: () -> Unit, val settings: (String) -> Unit = {})

class MainActivity : FragmentActivity() {
    private val locked = mutableStateOf(false)
    private val startTab = mutableIntStateOf(0)
    private val doseReq = mutableStateOf<DoseRequest?>(null)

    private fun readDose(i: Intent?) {
        val med = i?.getStringExtra("dose_med") ?: return
        doseReq.value = DoseRequest(i.getStringExtra("dose_pid") ?: Repo.activeId, med, i.getStringExtra("dose_slot") ?: "")
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        com.virtus.remens.notify.Notifier.cancel(this, com.virtus.remens.notify.Scheduler.offset(doseReq.value!!.pid) + com.virtus.remens.notify.Scheduler.medCode(med))
    }
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked.value = Repo.data.value.settings.pinHash.isNotEmpty()
        startTab.intValue = intent.getIntExtra("tab", 0)
        readDose(intent)
        setContent {
            val data by Repo.data.collectAsStateWithLifecycle()
            val dark = THEMES.firstOrNull { it.id == data.settings.theme }?.dark ?: androidx.compose.foundation.isSystemInDarkTheme()
            androidx.compose.runtime.LaunchedEffect(dark) {
                val tr = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(tr) else androidx.activity.SystemBarStyle.light(tr, tr),
                    navigationBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(tr) else androidx.activity.SystemBarStyle.light(tr, tr)
                )
            }
            RemensTheme(data.settings.theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when {
                        locked.value && data.settings.pinHash.isNotEmpty() -> LockScreen(data) { locked.value = false }
                        !data.settings.onboarded -> Onboarding()
                        else -> {
                            AppRoot(data, startTab.intValue)
                            doseReq.value?.let { DoseAlert(it) { doseReq.value = null } }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startTab.intValue = intent.getIntExtra("tab", startTab.intValue)
        readDose(intent)
    }

    override fun onStop() {
        super.onStop()
        com.virtus.remens.ai.Nano.onBackground()
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(false); setTurnScreenOn(false) }
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        com.virtus.remens.ai.Nano.onForeground()
        com.virtus.remens.notify.StatusService.ensure(this)
        if (Repo.data.value.settings.prayerOn) Thread {
            val l = com.virtus.remens.prayer.PrayerRepo.loc(this)
            if (l == null || System.currentTimeMillis() - l.at > com.virtus.remens.prayer.PrayerRepo.REFRESH_MS || com.virtus.remens.prayer.PrayerRepo.cachedDays(this) < 7) {
                runCatching { com.virtus.remens.prayer.PrayerRepo.refresh(applicationContext) }
                com.virtus.remens.notify.Scheduler.rescheduleAll(applicationContext)
            }
        }.start()
        if (stoppedAt > 0 && Repo.data.value.settings.pinHash.isNotEmpty() && SystemClock.elapsedRealtime() - stoppedAt > 60_000) locked.value = true
    }

    fun lockIfNeeded() {
        if (Repo.data.value.settings.pinHash.isNotEmpty()) locked.value = true
    }

    fun biometric(onOk: () -> Unit) {
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) return
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(t("AKLIMDA"))
                .setSubtitle(t("Kilidi aç"))
                .setNegativeButtonText(t("PIN kullan"))
                .setAllowedAuthenticators(auth)
                .build()
        )
    }
}

@Composable
fun LockScreen(data: AppData, onUnlock: () -> Unit) {
    val act = androidx.compose.ui.platform.LocalContext.current as MainActivity
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (data.settings.biometric) act.biometric(onUnlock) }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.WaterDrop, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(t("AKLIMDA"), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Text("●".repeat(pin.length).padEnd(4, '○'), fontSize = 28.sp, letterSpacing = 8.sp)
        if (err) Text(t("PIN hatalı"), color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓"))
        keys.forEach { row ->
            Row {
                row.forEach { k ->
                    TextButton(onClick = {
                        err = false
                        when (k) {
                            "⌫" -> pin = pin.dropLast(1)
                            "✓" -> {
                                if (Crypto.hashPin(pin, data.settings.pinSalt) == data.settings.pinHash) onUnlock() else { err = true; pin = "" }
                            }
                            else -> if (pin.length < 8) pin += k
                        }
                    }, modifier = Modifier.size(80.dp)) { Text(k, fontSize = 26.sp) }
                }
            }
        }
        if (data.settings.biometric) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = { act.biometric(onUnlock) }) { Text(t("Parmak izi / yüz ile aç")) }
        }
    }
}

@Composable
fun AppRoot(data: AppData, initialTab: Int) {
    var tab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 5)) }
    var setTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("ilac") }
    val stack = remember { mutableStateListOf<Route>() }
    val nav = remember { Nav(push = { stack.add(it) }, pop = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) },
        settings = { id -> setTab = id; stack.clear(); tab = 4 }) }
    BackHandler(enabled = stack.isNotEmpty()) { nav.pop() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var updateInfo by remember { mutableStateOf<com.virtus.remens.data.Updater.Info?>(null) }
    androidx.compose.runtime.LaunchedEffect(Repo.activeId) {
        val s = Repo.data.value.settings
        // Önerilen ayarları bir kez otomatik aç (kritik hatırlatmalar ve otomatik güncelleme)
        if (!s.recV2) com.virtus.remens.domain.Actions.settings {
            it.copy(recV2 = true, autoUpdate = true, reminders = it.reminders + listOf(com.virtus.remens.data.RType.MEDS, com.virtus.remens.data.RType.STOCK,
                com.virtus.remens.data.RType.APPOINTMENT, com.virtus.remens.data.RType.RED_FLAG).associateWith { true })
        }
        if (s.healthConnect && System.currentTimeMillis() - s.lastHealthSync > 6 * 3_600_000L && com.virtus.remens.health.HealthSync.available(ctx)) {
            runCatching { com.virtus.remens.health.HealthSync.sync(ctx) }
        }
        // GitHub'dan otomatik güncelleme kontrolü (günde en fazla bir kez)
        if (s.autoUpdate && System.currentTimeMillis() - s.lastUpdateCheck > 20 * 3_600_000L) {
            val info = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.virtus.remens.data.Updater.check() }.getOrNull() }
            com.virtus.remens.domain.Actions.settings { it.copy(lastUpdateCheck = System.currentTimeMillis()) }
            if (info != null) updateInfo = info
        }
    }
    updateInfo?.let { info ->
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var st by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { updateInfo = null },
            title = { Text(com.virtus.remens.data.L.tf("Yeni sürüm: {0}", info.versionName)) },
            text = { Text((if (com.virtus.remens.data.L.en) info.notesEn.ifBlank { info.notes } else info.notes) + (if (st.isNotEmpty()) "\n\n$st" else "")) },
            confirmButton = { TextButton(onClick = { startUpdate(ctx, scope, info) { st = it } }) { Text(com.virtus.remens.data.L.t("Güncelle")) } },
            dismissButton = { TextButton(onClick = { updateInfo = null }) { Text(com.virtus.remens.data.L.t("Sonra")) } }
        )
    }
    when (val top = stack.lastOrNull()) {
        is Route.Log -> LogScreen(data, LocalDate.parse(top.date), nav)
        is Route.MedEdit -> MedEditScreen(data, top.id, nav)
        is Route.Sub -> SubScreen(data, top.name, nav)
        null -> Scaffold(
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    val items = listOf(
                        Triple(0, t("Bugün"), Icons.Default.WaterDrop), Triple(1, t("Takvim"), Icons.Default.CalendarMonth),
                        Triple(2, t("İlaçlar"), Icons.Default.Medication), Triple(5, t("Namaz"), Icons.Default.Mosque),
                        Triple(3, t("Analiz"), Icons.Default.BarChart), Triple(4, t("Ayarlar"), Icons.Default.Settings)
                    )
                    // Telefonun yazısı büyütülünce menü adları kesilmesin
                    val navSize = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.unit.Dp(14f * minOf(fontScale, 1.1f)).toSp() }
                    items.forEach { (i, label, icon) ->
                        // Döngü takibi kapalıyken Takvim sekmesi gizlenir
                        if (i == 1 && !data.settings.cycleOn) return@forEach
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, label) },
                            label = { Text(label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium, fontSize = navSize) })
                    }
                }
            },
            floatingActionButton = {
                when (tab) {
                    0, 1 -> FloatingActionButton(onClick = { nav.push(Route.Log(LocalDate.now().toString())) }) { Icon(Icons.Default.Add, t("Kayıt ekle")) }
                    else -> {}
                }
            }
        ) { pad ->
            val m = Modifier.padding(pad)
            if (tab == 1 && !data.settings.cycleOn) tab = 0
            when (tab) {
                0 -> TodayScreen(data, nav, m)
                1 -> CalendarScreen(data, nav, m)
                2 -> MedsScreen(data, nav, m)
                3 -> AnalysisScreen(data, m)
                5 -> PrayerScreen(data, nav, m)
                else -> SettingsScreen(data, nav, m, setTab) { setTab = it }
            }
        }
    }
}

@Suppress("unused")
private val spacer = Modifier.width(0.dp)
