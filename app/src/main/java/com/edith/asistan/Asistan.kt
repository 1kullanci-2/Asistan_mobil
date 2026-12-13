package com.edith.asistan

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView

/** Telefonun "Varsayılan dijital asistan" listesinde E.D.I.T.H.'in görünmesini sağlar. */
class EdithAsistanServisi : VoiceInteractionService() {
    override fun onCreate() {
        super.onCreate()
        Motor.init(applicationContext)
    }

    override fun onReady() {
        super.onReady()
        instance = this
        Motor.izinYenile()
    }

    override fun onShutdown() {
        instance = null
        super.onShutdown()
    }

    companion object {
        @Volatile var instance: EdithAsistanServisi? = null
    }
}

class EdithOturumServisi : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = EdithOturum(this)
}

/** Asistan çağrıldığında (uzun basma, kenar kaydırma ya da uyandırma kelimesi) açılan şeffaf pencere. */
class EdithOturum(baglam: Context) : VoiceInteractionSession(baglam) {
    private val sahip = GorunumSahibi()

    override fun onCreate() {
        setTheme(R.style.Theme_EdithOturum)
        super.onCreate()
        kilitUstu()
    }

    /** Pencere kilit ekranının üstünde görünsün (altında kalmasın). */
    @Suppress("DEPRECATION")
    private fun kilitUstu() {
        runCatching {
            window?.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window?.window?.let { androidx.core.view.WindowCompat.setDecorFitsSystemWindows(it, false) }   // klavye boşluğunu panel kendisi yönetir
            window?.window?.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    override fun onCreateContentView(): View {
        val kok = Kok(context, sahip)
        val cv = ComposeView(context).apply {
            setContent { EdithTema { DinlemePaneli(tamEkran = true) { Motor.panelKapat(); Panel.gizle() } } }
        }
        kok.addView(cv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return kok
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        Motor.panelCevap = false
        Motor.panelYazi = false          // her açılış doğrudan dinleme modunda başlar
        kilitUstu()
        aktif = this
        Motor.init(context.applicationContext)
        if (Panel.kendimAcildi) {
            Panel.kendimAcildi = false      // uyandırma kelimesi zaten dinlemeyi başlattı
            Motor.panelGorunur = true
        } else {
            Motor.asistanAcildi()           // kullanıcı sistem kısayoluyla çağırdı
        }
        Panel.girisSec()
        // Kilitliyken oturum penceresi görünmeyebilir: şeffaf kilit-üstü ekrana geçilir
        if (Motor.kilitliMi() && KilitPaneli.ac(context)) {
            kilitGecis = true
            Motor.panelGorunur = true
            android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { hide() } }
        }
    }

    private var kilitGecis = false

    override fun onHide() {
        super.onHide()
        if (kilitGecis) { kilitGecis = false; if (aktif === this) aktif = null; return }
        if (aktif === this) aktif = null
        Motor.panelGorunur = false
        if (!Motor.ayarlar.surekliDinleme && !Motor.onde) Motor.mikrofonKapat()
    }

    override fun onDestroy() {
        sahip.bitir()
        super.onDestroy()
    }

    companion object {
        @Volatile var aktif: EdithOturum? = null
    }
}

/** Sistemin asistan olarak kaydetmek için zorunlu tuttuğu (kullanılmayan) tanıma servisi. */
class EdithTanimaServisi : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        runCatching { listener?.error(SpeechRecognizer.ERROR_CLIENT) }
    }

    override fun onCancel(listener: Callback?) {}
    override fun onStopListening(listener: Callback?) {}
}
