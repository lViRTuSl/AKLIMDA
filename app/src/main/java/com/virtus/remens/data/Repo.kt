package com.virtus.remens.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.virtus.remens.notify.Scheduler
import com.virtus.remens.wear.WearSync
import com.virtus.remens.widget.RemensWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/**
 * Tek veri kaynağı. Her profilin verisi cihazda ayrı, şifreli dosyada tutulur.
 * "main" profili eski sürümle uyumlu olarak remens.dat dosyasını kullanır.
 */
object Repo {
    private lateinit var ctx: Context
    val appContext: Context get() = ctx
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data
    private val _profiles = MutableStateFlow(ProfileIndex())
    val profiles: StateFlow<ProfileIndex> = _profiles
    val activeId: String get() = _profiles.value.active
    private val cache = HashMap<String, AppData>()
    private val io = Executors.newSingleThreadExecutor()

    private fun fileOf(id: String) = File(ctx.filesDir, if (id == "main") "remens.dat" else "remens_$id.dat")
    private val indexFile get() = File(ctx.filesDir, "profiles.dat")

    fun init(c: Context) {
        ctx = c.applicationContext
        _profiles.value = try {
            if (indexFile.exists()) json.decodeFromString(ProfileIndex.serializer(), Crypto.decrypt(indexFile.readBytes()).decodeToString())
            else ProfileIndex()
        } catch (e: Exception) { ProfileIndex() }
        if (_profiles.value.list.none { it.id == activeId }) _profiles.value = _profiles.value.copy(active = "main")
        _data.value = load(activeId)
        L.apply(_data.value.settings)
    }

    private fun load(id: String): AppData {
        val f = fileOf(id)
        if (!f.exists()) return AppData()
        return try {
            json.decodeFromString(AppData.serializer(), Crypto.decrypt(f.readBytes()).decodeToString())
        } catch (e: Exception) {
            Log.e("AKLIMDA", "Veri okunamadı", e)
            f.renameTo(File(ctx.filesDir, "${f.name}.bad.${System.currentTimeMillis()}"))
            AppData()
        }
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    private fun save(id: String, d: AppData) {
        try { writeAtomic(fileOf(id), Crypto.encrypt(json.encodeToString(AppData.serializer(), d).toByteArray())) }
        catch (e: Exception) { Log.e("AKLIMDA", "Kaydedilemedi", e) }
    }

    private fun saveIndex() {
        try { writeAtomic(indexFile, Crypto.encrypt(json.encodeToString(ProfileIndex.serializer(), _profiles.value).toByteArray())) }
        catch (e: Exception) { Log.e("AKLIMDA", "Profil listesi kaydedilemedi", e) }
    }

    /** Aktif olmayan profilin verisi (alarm/bildirim için). */
    fun dataOf(id: String): AppData =
        if (id == activeId) _data.value else synchronized(cache) { cache.getOrPut(id) { load(id) } }

    fun nameOf(id: String): String = _profiles.value.list.firstOrNull { it.id == id }?.name ?: ""

    fun update(f: (AppData) -> AppData) = updateOf(activeId, f)

    fun updateOf(id: String, f: (AppData) -> AppData) {
        val snap: AppData
        if (id == activeId) {
            _data.update(f); snap = _data.value
            L.apply(snap.settings)
        } else synchronized(cache) {
            snap = f(dataOf(id)); cache[id] = snap
        }
        afterChange(id, snap)
    }

    private fun afterChange(id: String, snap: AppData) {
        io.execute {
            save(id, snap)
            Scheduler.rescheduleAll(ctx)
            RemensWidget.updateAll(ctx); com.virtus.remens.notify.StatusService.ensure(ctx)
            WearSync.push(ctx)
        }
    }

    // ---- Profiller ----
    fun addProfile(name: String): String {
        val id = newId().take(8)
        _profiles.update { it.copy(list = it.list + ProfileMeta(id, name.ifBlank { "Profil" })) }
        io.execute { saveIndex() }
        return id
    }

    fun renameProfile(id: String, name: String) {
        _profiles.update { p -> p.copy(list = p.list.map { if (it.id == id) it.copy(name = name) else it }) }
        io.execute { saveIndex() }
    }

    fun switchTo(id: String) {
        if (id == activeId || _profiles.value.list.none { it.id == id }) return
        val old = activeId
        synchronized(cache) {
            cache[old] = _data.value
            _profiles.update { it.copy(active = id) }
            _data.value = cache.remove(id) ?: load(id)
        }
        L.apply(_data.value.settings)
        io.execute { saveIndex(); RemensWidget.updateAll(ctx); com.virtus.remens.notify.StatusService.ensure(ctx); WearSync.push(ctx) }
    }

    fun deleteProfile(id: String) {
        if (id == "main") return
        if (id == activeId) switchTo("main")
        dataOf(id).meds.forEach { MedPhoto.delete(ctx, it.id) }
        _profiles.update { p -> p.copy(list = p.list.filterNot { it.id == id }) }
        synchronized(cache) { cache.remove(id) }
        io.execute { fileOf(id).delete(); saveIndex(); Scheduler.rescheduleAll(ctx) }
    }

    // ---- Yedek ----
    /** Yedek paketi: veriler + ilaç kutusu fotoğrafları (Base64 JPEG). */
    private fun bundle(d: AppData): ByteArray {
        val photos = kotlinx.serialization.json.buildJsonObject {
            d.meds.forEach { m ->
                MedPhoto.rawBytes(ctx, m.id)?.let { put(m.id, kotlinx.serialization.json.JsonPrimitive(android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP))) }
            }
        }
        val root = kotlinx.serialization.json.buildJsonObject {
            put("bundle", kotlinx.serialization.json.JsonPrimitive(2))
            put("data", json.encodeToJsonElement(AppData.serializer(), d))
            put("photos", photos)
        }
        return root.toString().toByteArray()
    }

    fun exportBackup(password: String): ByteArray = Crypto.encryptWithPassword(bundle(_data.value), password)

    /** Eski (yalnız veri) ve yeni (veri + fotoğraf) yedekleri okur. */
    fun importBackup(bytes: ByteArray, password: String) {
        val text = Crypto.decryptWithPassword(bytes, password).decodeToString()
        val el = json.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject
        val d: AppData
        if (el.containsKey("bundle")) {
            d = json.decodeFromJsonElement(AppData.serializer(), el["data"]!!)
            (el["photos"] as? kotlinx.serialization.json.JsonObject)?.forEach { (id, v) ->
                runCatching { MedPhoto.saveRaw(ctx, id, android.util.Base64.decode((v as kotlinx.serialization.json.JsonPrimitive).content, android.util.Base64.NO_WRAP)) }
            }
        } else d = json.decodeFromJsonElement(AppData.serializer(), el)
        update { d }
    }

    /** Seçilmiş dosyaya (kalıcı izinli SAF adresi) şifreli yedek yazar. */
    fun autoBackup(c: Context, id: String = activeId): Boolean {
        val d = dataOf(id)
        val s = d.settings
        if (s.autoBackupUri.isBlank() || s.autoBackupPw.length < 6) return false
        return try {
            val bytes = Crypto.encryptWithPassword(bundle(d), s.autoBackupPw)
            c.contentResolver.openOutputStream(Uri.parse(s.autoBackupUri), "wt")?.use { it.write(bytes) } ?: return false
            updateOf(id) { it.copy(settings = it.settings.copy(lastAutoBackup = System.currentTimeMillis())) }
            true
        } catch (e: Exception) {
            Log.e("AKLIMDA", "Otomatik yedek başarısız", e); false
        }
    }

    /** Panik silme: tüm profilleri, verileri ve alarmları siler. */
    fun wipe() {
        Scheduler.cancelAll(ctx)
        synchronized(cache) { cache.clear() }
        _profiles.value = ProfileIndex()
        _data.value = AppData()
        io.execute {
            ctx.filesDir.listFiles()?.forEach { it.deleteRecursively() }
            ctx.cacheDir.deleteRecursively()
            RemensWidget.updateAll(ctx); com.virtus.remens.notify.StatusService.ensure(ctx)
            WearSync.push(ctx)
        }
    }
}
