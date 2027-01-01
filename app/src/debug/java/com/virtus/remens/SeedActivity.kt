package com.virtus.remens
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.virtus.remens.data.*
import com.virtus.remens.ui.MainActivity
class SeedActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val male = intent.getStringExtra("g") == "male"
        getSharedPreferences("prayer", 0).edit().putFloat("lat", 41.0027f).putFloat("lon", 39.7168f).putString("place", "Ortahisar, Trabzon")
            .putString("district", "x").putLong("at", System.currentTimeMillis()).putBoolean("manual", true).commit()
        Repo.update { AppData(settings = Settings(onboarded = true, recV2 = true, name = if (male) "Ahmet" else "Ayşe", gender = if (male) "male" else "female", cycleOn = !male,
            theme = intent.getStringExtra("t") ?: if (male) "ocean" else "rose", lang = intent.getStringExtra("l") ?: "tr", prayerOn = true, autoUpdate = false)) }
        startActivity(Intent(this, MainActivity::class.java).putExtra("tab", intent.getIntExtra("tab", 4)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
}
