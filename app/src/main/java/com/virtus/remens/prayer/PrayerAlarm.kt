package com.virtus.remens.prayer

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.virtus.remens.R
import com.virtus.remens.data.L.t
import com.virtus.remens.notify.Notifier

/**
 * Namaz alarmı: bildirim kanalından bağımsız olarak sesi kendisi çalar (alarm ses akışı),
 * ses kısıksa yükseltir, titreştirir, kilit ekranında tam ekran açar. Süre dolunca veya Sustur'da durur.
 */
class PrayerAlarmService : Service() {
    companion object {
        const val STOP = "com.virtus.remens.PRAYER_STOP"
        const val NID = 7700
        @Volatile var running = false

        fun start(ctx: Context, title: String, text: String, sound: String, minutes: Int, forceVolume: Boolean): Boolean = runCatching {
            val i = Intent(ctx, PrayerAlarmService::class.java).putExtra("title", title).putExtra("text", text)
                .putExtra("sound", sound).putExtra("min", minutes).putExtra("force", forceVolume)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
            true
        }.getOrDefault(false)

        fun stop(ctx: Context) { runCatching { ctx.startService(Intent(ctx, PrayerAlarmService::class.java).setAction(STOP)) } }
    }

    private var player: MediaPlayer? = null
    private var oldVol = -1
    private var wake: PowerManager.WakeLock? = null
    private val h = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopAll(); return START_NOT_STICKY }
        val title = intent?.getStringExtra("title") ?: t("Namaz vakti")
        val text = intent?.getStringExtra("text") ?: ""
        val n = notification(title, text)
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NID, n)
        running = true
        wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "remens:prayer")?.apply { acquire(6 * 60_000L) }
        play(intent?.getStringExtra("sound") ?: "", intent?.getBooleanExtra("force", true) ?: true)
        vibrate()
        runCatching { startActivity(Intent(this, PrayerAlarmActivity::class.java).putExtra("title", title).putExtra("text", text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        val min = (intent?.getIntExtra("min", 3) ?: 3).coerceIn(1, 10)
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ stopAll() }, min * 60_000L)
        return START_NOT_STICKY
    }

    private fun notification(title: String, text: String): Notification {
        val full = PendingIntent.getActivity(this, NID, Intent(this, PrayerAlarmActivity::class.java).putExtra("title", title).putExtra("text", text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, NID + 1, Intent(this, PrayerAlarmService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, Notifier.CH_PRAYER_RING)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
            .setFullScreenIntent(full, true).setContentIntent(full)
            .addAction(0, "🔕 " + t("Sustur"), stop).setDeleteIntent(stop)
            .build()
    }

    private fun play(sound: String, force: Boolean) {
        val am = getSystemService(AudioManager::class.java)
        if (force && am != null) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val min = (max * 0.7).toInt().coerceAtLeast(1)
            if (cur < min) { oldVol = cur; runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, min, 0) } }
        }
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val uris = listOfNotNull(sound.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM))
        for (u in uris) {
            val mp = runCatching { MediaPlayer().apply { setAudioAttributes(attrs); setDataSource(this@PrayerAlarmService, u); isLooping = true; prepare(); start() } }.getOrNull()
            if (mp != null) { player = mp; return }
        }
    }

    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        runCatching { v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600, 800, 600, 1200, 1500), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()) }
    }

    private fun stopAll() {
        h.removeCallbacksAndMessages(null)
        runCatching { player?.stop(); player?.release() }; player = null
        if (oldVol >= 0) runCatching { getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0) }; oldVol = -1
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        runCatching { v?.cancel() }
        runCatching { if (wake?.isHeld == true) wake?.release() }
        running = false
        PrayerAlarmActivity.close?.invoke()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { if (running) stopAll(); super.onDestroy() }
}

/** Kilit ekranının üstünde açılan tam ekran alarm. */
class PrayerAlarmActivity : ComponentActivity() {
    companion object { @Volatile var close: (() -> Unit)? = null }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        close = { runOnUiThread { finish() } }
        val title = intent.getStringExtra("title") ?: ""
        val text = intent.getStringExtra("text") ?: ""
        setContent { Screen(title, text) }
    }

    override fun onDestroy() { if (close != null && isFinishing) close = null; super.onDestroy() }

    @Composable
    private fun Screen(title: String, text: String) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B3D4F), Color(0xFF0B7285), Color(0xFF2F9E44)))).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("🕌", fontSize = 96.sp)
            Spacer(Modifier.height(16.dp))
            Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(text, color = Color.White.copy(alpha = 0.9f), fontSize = 20.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(48.dp))
            Button(onClick = { PrayerAlarmService.stop(this@PrayerAlarmActivity); finish() }, Modifier.fillMaxWidth().height(72.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0B7285))) {
                Text("🔕 " + t("Sustur"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
