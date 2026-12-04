package com.edith.asistan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.StatFs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** İndirilen yerel model dosyalarının (.litertlm) saklandığı yer. */
object ModelDeposu {
    fun klasor(c: Context) = File(c.filesDir, "yerel_modeller").also { it.mkdirs() }
    fun dosya(c: Context, ad: String) = File(klasor(c), ad)
    fun liste(c: Context): List<File> = klasor(c).listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }?.sortedBy { it.name } ?: emptyList()
}

class Indirme(val ad: String, val url: String, val dosya: String)
class IndirmeDurumu(val indirilen: Long, val toplam: Long, val hata: String = "", val duraklatildi: Boolean = false)

/** Model indirme: tek seferde bir dosya, ön plan servisiyle (bildirimde ilerleme), kaldığı yerden devam eder. */
object ModelIndirici {
    /** Dosya adına göre sürmekte olan ya da hata ile biten indirmeler. */
    val durum = mutableStateMapOf<String, IndirmeDurumu>()
    var aktif by mutableStateOf<String?>(null)

    private val istemci = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    /** Hugging Face "blob" sayfa bağlantısını doğrudan indirme bağlantısına çevirir. */
    fun duzelt(url: String) = url.trim().replace("/blob/", "/resolve/")

    fun baslat(c: Context, i: Indirme) {
        if (aktif != null) return
        aktif = i.dosya
        durum[i.dosya] = IndirmeDurumu(0, 0)
        val it = Intent(c, ModelIndirmeServisi::class.java).putExtra("ad", i.ad).putExtra("url", i.url).putExtra("dosya", i.dosya)
        ContextCompat.startForegroundService(c, it)
    }

    /** Sürmekte olan indirmeyi durdurur; "sil" doğruysa inen kısım da silinir, değilse kaldığı yerden devam edilebilir. */
    @Volatile var silinsin = false
    fun durdur(c: Context, sil: Boolean) {
        silinsin = sil
        c.startService(Intent(c, ModelIndirmeServisi::class.java).setAction("iptal"))
    }

    /** Duraklatılmış indirmeyi siler (servis çalışmıyorken). */
    fun temizle(c: Context, dosya: String) {
        File(ModelDeposu.dosya(c, dosya).path + ".part").delete()
        durum.remove(dosya)
    }

    /** Hata iletisi ya da (başarıda) null döner. */
    suspend fun indir(c: Context, i: Indirme, token: String, ilerleme: (Long, Long) -> Unit): String? {
        val hedef = ModelDeposu.dosya(c, i.dosya)
        if (hedef.exists()) return null
        val part = File(hedef.path + ".part")
        var url = i.url
        var basla = part.length()
        var adim = 0
        while (adim++ < 8) {
            coroutineContext.ensureActive()
            val rb = Request.Builder().url(url)
            val host = rb.build().url.host
            if (token.isNotBlank() && (host == "huggingface.co" || host.endsWith(".huggingface.co"))) rb.header("Authorization", "Bearer $token")
            if (basla > 0) rb.header("Range", "bytes=$basla-")
            val r = try { istemci.newCall(rb.build()).execute() } catch (e: Exception) { return "Bağlantı kurulamadı: ${e.message ?: "bilinmeyen hata"}" }
            r.use { y ->
                val kod = y.code
                if (kod in listOf(301, 302, 303, 307, 308)) {
                    val yer = y.header("Location") ?: return "Yönlendirme adresi alınamadı."
                    url = y.request.url.resolve(yer)?.toString() ?: return "Yönlendirme adresi geçersiz."
                    return@use
                }
                when {
                    kod == 401 -> return if (token.isBlank()) "Bu model için Hugging Face erişim anahtarı gerekiyor." else "Erişim anahtarı kabul edilmedi."
                    kod == 403 -> return "Erişim reddedildi. Hugging Face'te modelin lisansını kabul ettiğinden emin ol."
                    kod == 404 -> return "Dosya bulunamadı (404)."
                    kod == 416 -> { part.renameTo(hedef); return null }
                    kod != 200 && kod != 206 -> return "Sunucu hatası ($kod)."
                }
                val govde = y.body ?: return "Boş yanıt."
                if (kod == 200 && basla > 0) { part.delete(); basla = 0 }
                val toplam = if (kod == 206) (y.header("Content-Range")?.substringAfter("/")?.toLongOrNull() ?: (basla + govde.contentLength()))
                else govde.contentLength()
                val gerekli = if (toplam > 0) toplam - basla else 0L
                val bos = runCatching { StatFs(ModelDeposu.klasor(c).absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
                if (gerekli > 0 && bos < gerekli + 100_000_000L) return "Yeterli boş yer yok (${gerekli / 1_000_000} MB gerekli)."
                var indirilen = basla
                try {
                    FileOutputStream(part, basla > 0).use { cikis ->
                        val tampon = ByteArray(64 * 1024)
                        val giris = govde.byteStream()
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = giris.read(tampon)
                            if (n < 0) break
                            cikis.write(tampon, 0, n)
                            indirilen += n
                            ilerleme(indirilen, toplam)
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { return "İndirme kesildi: ${e.message ?: "bağlantı hatası"}. Yeniden dokunursan kaldığı yerden devam eder." }
                if (toplam > 0 && part.length() != toplam) return "Dosya eksik indi. Yeniden dokunursan kaldığı yerden devam eder."
                if (!part.renameTo(hedef)) return "Dosya kaydedilemedi."
                return null
            }
        }
        return "Çok fazla yönlendirme."
    }
}

class ModelIndirmeServisi : Service() {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var is_: Job? = null

    override fun onBind(i: Intent?): IBinder? = null

    private fun bildirim(baslik: String, metin: String, yuzde: Int?, iptalDugmesi: Boolean, bitti: Boolean = false): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(KANAL, "Model indirme", NotificationManager.IMPORTANCE_LOW))
        val ac = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(this, KANAL)
            .setContentTitle(baslik).setContentText(metin).setSmallIcon(R.drawable.ic_bildirim)
            .setContentIntent(ac).setOnlyAlertOnce(true).setOngoing(!bitti).setAutoCancel(bitti)
        if (yuzde != null) b.setProgress(100, yuzde, false)
        if (iptalDugmesi) {
            val p = PendingIntent.getService(this, 1, Intent(this, ModelIndirmeServisi::class.java).setAction("iptal"), PendingIntent.FLAG_IMMUTABLE)
            b.addAction(Notification.Action.Builder(null, "İptal", p).build())
        }
        return b.build()
    }

    private fun on(n: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(BILDIRIM, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(BILDIRIM, n)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "iptal") {
            is_?.cancel()
            return START_NOT_STICKY
        }
        val ad = intent?.getStringExtra("ad").orEmpty()
        val url = intent?.getStringExtra("url").orEmpty()
        val dosya = intent?.getStringExtra("dosya").orEmpty()
        if (url.isBlank() || dosya.isBlank()) { stopSelf(); return START_NOT_STICKY }
        on(bildirim(ad, "İndirme başlıyor…", 0, true))
        val nm = getSystemService(NotificationManager::class.java)
        val token = Motor.ayarlar.hfToken
        is_ = kapsam.launch {
            var son = 0L
            val hata = try {
                ModelIndirici.indir(applicationContext, Indirme(ad, url, dosya), token) { ind, top ->
                    ModelIndirici.durum[dosya] = IndirmeDurumu(ind, top)
                    val t = System.currentTimeMillis()
                    if (t - son > 700) {
                        son = t
                        val y = if (top > 0) (ind * 100 / top).toInt() else null
                        nm.notify(BILDIRIM, bildirim(ad, if (top > 0) "%${y} · ${ind / 1_000_000} / ${top / 1_000_000} MB" else "${ind / 1_000_000} MB", y, true))
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { "\u0000durdu" }
            val son_ = ModelIndirici.durum[dosya]
            when {
                hata == null -> ModelIndirici.durum.remove(dosya)
                hata == "\u0000durdu" && ModelIndirici.silinsin -> ModelIndirici.temizle(applicationContext, dosya)
                hata == "\u0000durdu" -> ModelIndirici.durum[dosya] = IndirmeDurumu(son_?.indirilen ?: 0, son_?.toplam ?: 0, "", duraklatildi = true)
                else -> ModelIndirici.durum[dosya] = IndirmeDurumu(0, 0, hata)
            }
            ModelIndirici.silinsin = false
            ModelIndirici.aktif = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            if (hata != "\u0000durdu") nm.notify(BILDIRIM + 1, bildirim(ad, if (hata == null) "İndirme tamamlandı" else hata, null, false, bitti = true))
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        kapsam.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val KANAL = "edith_model"
        private const val BILDIRIM = 7
    }
}
