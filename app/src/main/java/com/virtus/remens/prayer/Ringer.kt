package com.virtus.remens.prayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Alarm sesi: alarm ses akışından çalar, kısıksa yükseltir, titreştirir. Hiçbir ses dosyası açılamazsa telefonun kendi tonuyla çalar. */
class Ringer(private val ctx: Context) {
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var oldVol = -1
    private var wake: PowerManager.WakeLock? = null
    private val h = Handler(Looper.getMainLooper())

    private fun vibrator() = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)

    fun start(sound: String, force: Boolean, minutes: Int) {
        wake = ctx.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "remens:prayer")?.apply { acquire((minutes + 1) * 60_000L) }
        play(sound, force)
        @Suppress("DEPRECATION")
        runCatching { vibrator()?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600, 800, 600, 1200, 1500), 0), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()) }
    }

    private fun play(sound: String, force: Boolean) {
        val am = ctx.getSystemService(AudioManager::class.java)
        if (force && am != null) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val min = (max * 0.7).toInt().coerceAtLeast(1)
            if (cur < min) { oldVol = cur; runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, min, 0) } }
        }
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val uris = listOfNotNull(sound.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), runCatching { RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM) }.getOrNull())
        for (u in uris) {
            val mp = MediaPlayer()
            val ok = runCatching { mp.setAudioAttributes(attrs); mp.setDataSource(ctx, u); mp.isLooping = true; mp.prepare(); mp.start() }.isSuccess
            if (ok) { player = mp; mp.setOnErrorListener { _, _, _ -> if (player === mp) { player = null; runCatching { mp.release() }; beep() }; true }; return }
            runCatching { mp.release() }
        }
        beep()
    }

    private fun beep() {
        val t = tone ?: runCatching { ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME) }.getOrNull()?.also { tone = it } ?: return
        runCatching { t.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500) }
        h.postDelayed({ beep() }, 2500)
    }

    fun stop() {
        h.removeCallbacksAndMessages(null)
        runCatching { player?.stop(); player?.release() }; player = null
        runCatching { tone?.release() }; tone = null
        if (oldVol >= 0) runCatching { ctx.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0) }; oldVol = -1
        runCatching { vibrator()?.cancel() }
        runCatching { if (wake?.isHeld == true) wake?.release() }; wake = null
    }
}
