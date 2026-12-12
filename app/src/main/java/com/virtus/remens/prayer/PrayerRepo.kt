package com.virtus.remens.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Konum + Diyanet vakit tablosu (cihaz düzeyinde, profilden bağımsız).
 * Kaynak sırası: Diyanet aylık tablosu (önbellek) → çevrimdışı Diyanet hesabı.
 */
object PrayerRepo {
    private const val P = "prayer"
    private const val API = "https://ezanvakti.emushaf.net"
    const val REFRESH_MS = 6 * 3600_000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    data class Loc(val lat: Double, val lon: Double, val place: String, val district: String, val at: Long, val manual: Boolean)

    fun loc(ctx: Context): Loc? {
        val p = prefs(ctx)
        if (!p.contains("lat")) return null
        return Loc(p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble(), p.getString("place", "") ?: "",
            p.getString("district", "") ?: "", p.getLong("at", 0), p.getBoolean("manual", false))
    }

    // ---------- Vakit okuma ----------

    @Volatile private var mem: Map<String, String>? = null

    private fun cache(ctx: Context): Map<String, String> = mem ?: run {
        val raw = prefs(ctx).getString("cache", "") ?: ""
        raw.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }.also { mem = it }
    }

    /** Günün vakitleri; konum yoksa null. */
    fun day(ctx: Context, date: LocalDate, hijriAdj: Int = 0): PrayerDay? {
        cache(ctx)[date.toString()]?.let { v ->
            runCatching {
                val (t, h) = v.split('|')
                val times = t.split(',').map { LocalTime.parse(it) }
                val hh = h.split('.').map { it.toInt() }
                return PrayerDay(date, times, hh[0], hh[1], hh[2], "Diyanet")
            }
        }
        val l = loc(ctx) ?: return null
        val c = PrayerCalc.compute(date, l.lat, l.lon)
        val h = PrayerCalc.hijri(date, hijriAdj)
        return c.copy(hijriDay = h[0], hijriMonth = h[1], hijriYear = h[2])
    }

    fun cachedDays(ctx: Context): Int = cache(ctx).keys.count { runCatching { !LocalDate.parse(it).isBefore(LocalDate.now()) }.getOrDefault(false) }

    // ---------- Konum ----------

    fun hasPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun currentLocation(ctx: Context): Location? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000L) return last
        if (Build.VERSION.SDK_INT >= 30) {
            val prov = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return last
            var got: Location? = null
            val latch = CountDownLatch(1)
            runCatching { lm.getCurrentLocation(prov, null, ctx.mainExecutor) { got = it; latch.countDown() } }.onFailure { latch.countDown() }
            latch.await(20, TimeUnit.SECONDS)
            return got ?: last
        }
        return last
    }

    // ---------- Diyanet tablosu ----------

    private fun get(path: String): JsonArray? = runCatching {
        val c = URL(API + path).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        if (c.responseCode !in 200..299) return null
        Json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }) as JsonArray
    }.getOrNull()

    fun norm(s: String?): String {
        if (s.isNullOrBlank()) return ""
        val up = s.uppercase(Locale.forLanguageTag("tr")).replace("İ", "I").replace("ı", "I")
        return Normalizer.normalize(up, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            .replace(Regex("\\b(ILI|ILCESI|PROVINCE|MERKEZ|MERKEZI)\\b"), "").replace(Regex("[^A-Z0-9]"), "")
    }

    private fun JsonObject.s(k: String) = this[k]?.jsonPrimitive?.content ?: ""

    private fun pick(arr: JsonArray, nameKeys: List<String>, wanted: List<String?>): JsonObject? {
        val objs = arr.mapNotNull { it as? JsonObject }
        for (w in wanted.map { norm(it) }.filter { it.isNotEmpty() }) {
            objs.firstOrNull { o -> nameKeys.any { norm(o.s(it)) == w } }?.let { return it }
        }
        for (w in wanted.map { norm(it) }.filter { it.length >= 4 }) {
            objs.firstOrNull { o -> nameKeys.any { k -> norm(o.s(k)).let { it.startsWith(w) || w.startsWith(it) && it.length >= 4 } } }?.let { return it }
        }
        return null
    }

    /** Konumdan Diyanet ilçe kimliği ve okunabilir yer adı. */
    @Suppress("DEPRECATION")
    private fun resolve(ctx: Context, lat: Double, lon: Double): Pair<String, String>? {
        val a = runCatching { Geocoder(ctx, Locale.forLanguageTag("tr-TR")).getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull() ?: return null
        val code = a.countryCode ?: return null
        val countries = get("/ulkeler") ?: return null
        val country = if (code == "TR") countries.mapNotNull { it as? JsonObject }.firstOrNull { it.s("UlkeID") == "2" }
        else pick(countries, listOf("UlkeAdiEn", "UlkeAdi"), listOf(Locale("", code).getDisplayCountry(Locale.ENGLISH), a.countryName)) ?: return null
        val cities = get("/sehirler/${country!!.s("UlkeID")}") ?: return null
        val city = pick(cities, listOf("SehirAdi", "SehirAdiEn"), listOf(a.adminArea, a.subAdminArea, a.locality)) ?: return null
        val dists = get("/ilceler/${city.s("SehirID")}") ?: return null
        val dist = pick(dists, listOf("IlceAdi", "IlceAdiEn"), listOf(a.subAdminArea, a.locality, a.subLocality, a.adminArea))
            ?: pick(dists, listOf("IlceAdi", "IlceAdiEn"), listOf(city.s("SehirAdi"))) ?: dists.firstOrNull() as? JsonObject ?: return null
        val place = listOfNotNull(a.subAdminArea ?: a.locality, a.adminArea).distinct().joinToString(", ").ifBlank { dist.s("IlceAdi") }
        return dist.s("IlceID") to place
    }

    private fun fetchTable(ctx: Context, district: String): Boolean {
        val arr = get("/vakitler/$district") ?: return false
        val today = LocalDate.now()
        val same = prefs(ctx).getString("tableFor", "") == district
        val map = (if (same) cache(ctx) else emptyMap()).filterKeys { runCatching { !LocalDate.parse(it).isBefore(today.minusDays(1)) }.getOrDefault(false) }.toMutableMap()
        arr.mapNotNull { it as? JsonObject }.forEach { o ->
            val dmy = o.s("MiladiTarihKisa").split('.')
            if (dmy.size != 3) return@forEach
            val date = runCatching { LocalDate.of(dmy[2].toInt(), dmy[1].toInt(), dmy[0].toInt()) }.getOrNull() ?: return@forEach
            val t = listOf("Imsak", "Gunes", "Ogle", "Ikindi", "Aksam", "Yatsi").map { o.s(it) }
            if (t.any { !Regex("\\d{2}:\\d{2}").matches(it) }) return@forEach
            map[date.toString()] = t.joinToString(",") + "|" + o.s("HicriTarihKisa")
        }
        if (map.isEmpty()) return false
        prefs(ctx).edit().putString("cache", map.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=${it.value}" }).putString("tableFor", district).apply()
        mem = map
        return true
    }

    private fun save(ctx: Context, lat: Double, lon: Double, place: String, district: String, manual: Boolean) {
        prefs(ctx).edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putString("place", place)
            .putString("district", district).putLong("at", System.currentTimeMillis()).putBoolean("manual", manual).apply()
    }

    /** Ağ ve konum kullanır; arka plan iş parçacığında çağır. Sonuç: kısa durum metni. */
    @Synchronized
    fun refresh(ctx: Context, force: Boolean = false): String {
        val old = loc(ctx)
        if (!force && old != null && System.currentTimeMillis() - old.at < REFRESH_MS - 60_000 && cachedDays(ctx) >= 7) return "ok"
        val l = if (old?.manual == true) null else currentLocation(ctx)
        val lat = l?.latitude ?: old?.lat ?: return "no-location"
        val lon = l?.longitude ?: old?.lon ?: return "no-location"
        val moved = old == null || distanceKm(old.lat, old.lon, lat, lon) > 3.0
        var district = old?.district ?: ""
        var place = old?.place ?: ""
        if (moved || district.isBlank() || force) resolve(ctx, lat, lon)?.let { (d, p) -> district = d; place = p }
        if (place.isBlank()) place = "%.3f, %.3f".format(lat, lon)
        save(ctx, lat, lon, place, district, old?.manual == true)
        val tableFor = prefs(ctx).getString("tableFor", "")
        if (district.isNotBlank() && (tableFor != district || cachedDays(ctx) < 10 || force)) fetchTable(ctx, district)
        // Yer değişti ama Diyanet ilçesi bulunamadıysa eski tablo yanlış olur: hesaba geç
        if (moved && district.isBlank()) clearTable(ctx)
        return "ok"
    }

    /** Elle şehir/ilçe girişi (konum izni istemeyenler için). */
    @Suppress("DEPRECATION")
    fun setManual(ctx: Context, query: String): Boolean {
        val a = runCatching { Geocoder(ctx, Locale.forLanguageTag("tr-TR")).getFromLocationName(query, 1)?.firstOrNull() }.getOrNull() ?: return false
        save(ctx, a.latitude, a.longitude, "", "", true)
        clearTable(ctx)
        val r = resolve(ctx, a.latitude, a.longitude)
        save(ctx, a.latitude, a.longitude, r?.second ?: query, r?.first ?: "", true)
        r?.first?.let { fetchTable(ctx, it) }
        return true
    }

    private fun clearTable(ctx: Context) { prefs(ctx).edit().remove("cache").remove("tableFor").apply(); mem = emptyMap() }

    fun useGps(ctx: Context) { prefs(ctx).edit().putBoolean("manual", false).putLong("at", 0).apply() }

    fun distanceKm(a1: Double, o1: Double, a2: Double, o2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(a2 - a1); val dLon = Math.toRadians(o2 - o1)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(a1)) * Math.cos(Math.toRadians(a2)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }
}
