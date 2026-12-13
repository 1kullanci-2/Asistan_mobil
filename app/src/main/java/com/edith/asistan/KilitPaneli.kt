package com.edith.asistan

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat

/**
 * Telefon kilitliyken paneli gösteren şeffaf ekran. Yüzen pencereler kilit ekranında görünmediği için
 * panel burada tam ekran bir uygulama gibi, kilit ekranının üstünde açılır; arkada kilit ekranı görünmeye devam eder.
 */
class KilitPaneli : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        aktif = this
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setContent { EdithTema { DinlemePaneli(tamEkran = true) { Motor.panelKapat(); Panel.gizle() } } }
    }

    override fun onDestroy() {
        if (aktif === this) aktif = null
        super.onDestroy()
    }

    companion object {
        @Volatile var aktif: KilitPaneli? = null

        /** Paneli kilit ekranının üstünde açar; açılamazsa false. */
        fun ac(c: Context): Boolean {
            if (aktif != null) return true
            return runCatching {
                c.startActivity(
                    Intent(c, KilitPaneli::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                )
                true
            }.getOrDefault(false)
        }
    }
}
