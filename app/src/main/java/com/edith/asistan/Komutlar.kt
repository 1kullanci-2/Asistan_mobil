package com.edith.asistan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.text.Normalizer
import java.util.Locale

/** Sohbette küçük kartla gösterilen rehber kişisi. */
data class Kisi(val ad: String, val numara: String, val etiket: String = "", val foto: String = "", val kisiId: Long = 0)

class KomutSonucu(
    val cevap: String,
    val islemAd: String,
    val girdi: String,
    val sonuc: String,
    val kisiler: List<Kisi> = emptyList()
)

/**
 * İnternet ve yapay zeka gerektirmeyen telefon komutları: fener, rehberden arama, müzik denetimi.
 * Cümle önce burada denenir; komut değilse null döner ve mesaj yapay zekaya gider.
 */
object Komutlar {
    fun sade(s: String): String {
        val t = s.lowercase(Locale("tr")).replace("ı", "i").replace("’", "").replace("'", "")
        val d = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return d.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    fun dene(c: Context, metin: String, bekleyen: List<Kisi>, otomatikArama: Boolean): KomutSonucu? {
        val tok = sade(metin).split(" ").filter { it.isNotEmpty() }
        if (tok.isEmpty() || tok.size > 9) return null
        if (bekleyen.isNotEmpty()) secim(c, tok, bekleyen)?.let { return it }
        return fener(c, tok, metin) ?: muzik(c, tok, metin) ?: ara(c, tok, metin, otomatikArama)
    }

    // ── Fener
    private val feneriAc = setOf("ac", "acsana", "acar", "acabilir", "acin", "yak", "yaksana", "yakar", "yakabilir", "calistir")
    private val feneriKapat = setOf("kapat", "kapatsana", "kapatir", "kapatabilir", "sondur", "sondursana", "sondurur", "sondurebilir")

    private fun fener(c: Context, tok: List<String>, ham: String): KomutSonucu? {
        if (tok.none { it.startsWith("fener") } && !(tok.contains("el") && tok.any { it.startsWith("feneri") })) return null
        val ac = tok.any { it in feneriAc }
        val kapat = tok.any { it in feneriKapat }
        if (ac == kapat) return null
        return try {
            val cm = c.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                val k = cm.getCameraCharacteristics(it)
                k.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    k.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return KomutSonucu("Bu telefonda fener bulunamadı.", "tel_fener", ham, "Fener yok")
            cm.setTorchMode(id, ac)
            if (ac) KomutSonucu("Fener açıldı.", "tel_fener_ac", ham, "Fener açıldı")
            else KomutSonucu("Fener kapatıldı.", "tel_fener_kapat", ham, "Fener kapatıldı")
        } catch (e: Exception) {
            KomutSonucu("Fener şu an açılamadı; kamera başka bir uygulama tarafından kullanılıyor olabilir.", "tel_fener", ham, e.message ?: "Hata")
        }
    }

    // ── Müzik
    private fun muzik(c: Context, tok: List<String>, ham: String): KomutSonucu? {
        if (tok.none { it.startsWith("muzik") || it.startsWith("sarki") || it.startsWith("parca") }) return null
        val (tus, yazi) = when {
            tok.any { it.startsWith("sonraki") || it == "gec" || it.startsWith("atla") || it.startsWith("gecir") } ->
                KeyEvent.KEYCODE_MEDIA_NEXT to "Sonraki şarkıya geçildi."
            tok.any { it.startsWith("onceki") || it == "geri" } -> KeyEvent.KEYCODE_MEDIA_PREVIOUS to "Önceki şarkıya dönüldü."
            tok.any { it.startsWith("durdur") || it.startsWith("duraklat") || it == "dur" || it.startsWith("sustur") || it.startsWith("kapat") } ->
                KeyEvent.KEYCODE_MEDIA_PAUSE to "Müzik duraklatıldı."
            tok.any { it.startsWith("devam") || it.startsWith("oynat") || it.startsWith("baslat") || it.startsWith("cal") || it == "ac" } ->
                KeyEvent.KEYCODE_MEDIA_PLAY to "Müzik başlatıldı."
            else -> return null
        }
        val am = c.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, tus))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, tus))
        return KomutSonucu(yazi, "tel_muzik", ham, yazi)
    }

    // ── Arama
    private val aramaFiilleri = setOf("ara", "arasana", "arar", "arayabilir", "arayin", "arayim", "aramak")
    private val dolgu = setOf(
        "lutfen", "bir", "hemen", "simdi", "bana", "telefonla", "telefon", "ile", "edit", "edith", "hey", "rehberden",
        "rehberdeki", "kisisini", "kisiyi", "kisi", "misin", "musun", "bakalim", "icin", "istiyorum", "numarasini", "numarayi"
    )
    private val internet = setOf("internette", "internet", "web", "webde", "google", "googleda", "youtube", "haritada", "haritalarda", "netten")

    private fun ara(c: Context, tok: List<String>, ham: String, otomatik: Boolean): KomutSonucu? {
        if (tok.none { it in aramaFiilleri }) return null
        if (tok.any { it in internet }) return null
        val ad = tok.filter { it !in aramaFiilleri && it !in dolgu }
        if (ad.isEmpty() || ad.size > 4) return null
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return KomutSonucu(
                "Kişileri arayabilmem için rehber izni gerekiyor. Ayarlar → Özellikler ve izinler bölümünden verebilirsin.",
                "tel_kisi_ara", ham, "Rehber izni yok"
            )
        }
        val bulunan = eslestir(c, ad)
        if (bulunan.isEmpty()) {
            if (tok.size > 4) return null
            return KomutSonucu("Rehberde “${ad.joinToString(" ")}” adında biri bulunamadı.", "tel_kisi_ara", ham, "Eşleşme yok")
        }
        // Tek kişi ve tek numara: kesin eşleşme
        val tekKisi = bulunan.map { it.kisiId }.distinct().size == 1
        val numaralar = bulunan.map { son10(it.numara) }.distinct()
        if (otomatik && tekKisi && numaralar.size == 1) return aramayiBaslat(c, bulunan.first(), ham)
        val kartlar = bulunan.distinctBy { it.kisiId to son10(it.numara) }.take(6)
        val cevap = if (kartlar.size == 1) "Bulduğum kişi bu; aramak için “Ara”ya dokun."
        else "Birkaç eşleşme buldum. Hangisini arayayım? Ara’ya dokun ya da “1”, “ikinci” gibi söyle."
        return KomutSonucu(cevap, "tel_kisi_ara", ham, "${kartlar.size} eşleşme: " + kartlar.joinToString { it.ad }, kartlar)
    }

    private fun son10(n: String) = n.filter { it.isDigit() }.takeLast(10)

    fun aramayiBaslat(c: Context, k: Kisi, ham: String): KomutSonucu {
        val dogrudan = numarayiAra(c, k.numara)
        val yazi = if (dogrudan) "${k.ad} aranıyor." else "${k.ad} için arama ekranı açıldı."
        return KomutSonucu(yazi, "tel_ara", ham, "${k.ad} · ${k.numara}")
    }

    /** Arama izni varsa doğrudan arar; yoksa numarayı çevirici ekranında hazır açar. Doğrudan arandıysa true. */
    fun numarayiAra(c: Context, numara: String): Boolean {
        val izinli = ContextCompat.checkSelfPermission(c, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val i = Intent(if (izinli) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", numara, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        return izinli
    }

    private fun eslestir(c: Context, sorgu: List<String>): List<Kisi> {
        class Aday(val kisi: Kisi, val tam: Boolean)
        val adaylar = mutableListOf<Aday>()
        val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val kolonlar = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )
        c.contentResolver.query(p, kolonlar, null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                val ad = cur.getString(1) ?: continue
                val numara = cur.getString(2) ?: continue
                val ct = sade(ad).split(" ").filter { it.isNotEmpty() }
                val kalan = ct.toMutableList()
                var hepsi = true
                var tam = true
                for (q in sorgu) {
                    // kesin: aynı kelime ya da yalın hal eki almış (ahmeti ~ ahmet); kısmi: kişinin adı q ile başlıyor
                    val e = kalan.firstOrNull { it == q || (q.startsWith(it) && it.length >= 3 && q.length - it.length <= 3) }
                    if (e != null) { kalan.remove(e); continue }
                    val k = kalan.firstOrNull { it.startsWith(q) && q.length >= 2 }
                    if (k != null) { kalan.remove(k); tam = false; continue }
                    hepsi = false; break
                }
                if (!hepsi) continue
                if (kalan.isNotEmpty()) tam = false
                val etiket = when (cur.getInt(3)) {
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Cep"
                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Ev"
                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "İş"
                    else -> ""
                }
                adaylar.add(Aday(Kisi(ad, numara, etiket, cur.getString(4) ?: "", cur.getLong(0)), tam))
            }
        }
        // Tam ad eşleşmesi varsa yalnızca onlar; yoksa tüm adaylar
        val tamlar = adaylar.filter { it.tam }
        return (if (tamlar.isNotEmpty()) tamlar else adaylar).map { it.kisi }
    }

    // ── Kartlardan sesle/yazıyla seçim: "1", "ikinci", "birincisini ara"
    private val sirali = mapOf(
        "1" to 1, "bir" to 1, "birinci" to 1, "ilk" to 1, "2" to 2, "iki" to 2, "ikinci" to 2,
        "3" to 3, "uc" to 3, "ucuncu" to 3, "4" to 4, "dort" to 4, "dorduncu" to 4,
        "5" to 5, "bes" to 5, "besinci" to 5, "6" to 6, "alti" to 6, "altinci" to 6
    )
    private val secimDolgu = setOf("ara", "arasin", "olan", "olani", "numara", "numarali", "nolu", "lutfen", "u", "i", "si", "sini", "ni", "yi")

    private fun secim(c: Context, tok: List<String>, bekleyen: List<Kisi>): KomutSonucu? {
        if (tok.size > 3) return null
        var n = 0
        for (t in tok) {
            val s = sirali[t] ?: sirali.entries.firstOrNull { (k, _) -> k.length >= 3 && t.startsWith(k) }?.value
            if (s != null && n == 0) { n = s; continue }
            if (t !in secimDolgu) return null
        }
        val k = bekleyen.getOrNull(n - 1) ?: return null
        return aramayiBaslat(c, k, tok.joinToString(" "))
    }
}
