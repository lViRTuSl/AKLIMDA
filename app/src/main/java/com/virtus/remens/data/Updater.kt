package com.virtus.remens.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SysSettings
import androidx.core.content.FileProvider
import com.virtus.remens.BuildConfig
import kotlinx.serialization.Serializable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub'dan otomatik güncelleme: depodaki release/update.json okunur; daha yeni sürüm varsa APK indirilir
 * ve Android kurulum ekranı açılır (Android, kullanıcı onayı olmadan uygulama kurulmasına izin vermez).
 */
object Updater {
    const val BASE = "https://raw.githubusercontent.com/lViRTuSl/AKLIMDA/main/release/"

    @Serializable
    data class Info(val versionCode: Int, val versionName: String, val apk: String = "AKLIMDA.apk", val notes: String = "", val notesEn: String = "")

    private fun get(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 120_000; setRequestProperty("Cache-Control", "no-cache")
    }

    /** Daha yeni sürüm varsa bilgisini döndürür (IO iş parçacığında çağır). */
    fun check(): Info? {
        val txt = get(BASE + "update.json?t=" + System.currentTimeMillis()).inputStream.bufferedReader().use { it.readText() }
        val info = Repo.json.decodeFromString(Info.serializer(), txt)
        return info.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
    }

    fun download(ctx: Context, info: Info, progress: (Int) -> Unit = {}): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val f = File(dir, "AKLIMDA-${info.versionName}.apk")
        val con = get(BASE + info.apk)
        val total = con.contentLength.coerceAtLeast(1)
        con.inputStream.use { inp ->
            f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    progress((done * 100 / total).toInt().coerceIn(0, 100))
                }
            }
        }
        require(f.length() > 500_000) { "APK indirilemedi" }
        return f
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", apk)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
