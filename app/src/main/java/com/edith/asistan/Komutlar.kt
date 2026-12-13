package com.edith.asistan

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.SystemClock
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/** Sohbette küçük kartla gösterilen rehber kişisi. */
data class Kisi(val ad: String, val numara: String, val etiket: String = "", val foto: String = "", val kisiId: Long = 0)

/** Sohbette küçük kartla gösterilen şarkı: kapak (yerel dosya yolu), ad, sanatçı ve durum ("Çalıyor" / "Duraklatıldı"). */
data class Sarki(val baslik: String, val sanatci: String, val kapak: String = "", val durum: String = "")

/** Müzik uygulamasının çalma sırasındaki bir şarkı (kartta "çal" düğmesiyle atlanabilir). */
data class SiraSarki(val id: Long, val baslik: String, val sanatci: String, val kapak: String = "")

class KomutSonucu(
    val cevap: String,
    val islemAd: String,
    val girdi: String,
    val sonuc: String,
    val kisiler: List<Kisi> = emptyList(),
    /** Yapay zekaya (araç sonucu olarak) giden metin; boşsa [cevap] kullanılır. */
    val modele: String = "",
    /** Bekleme gerektiren işlemler (müzik) için: sonucu sonradan üretir. */
    val sonradan: (suspend () -> KomutSonucu)? = null,
    val sarki: Sarki? = null,
    val sira: List<SiraSarki> = emptyList(),
    /** WhatsApp kartları için: işlem türü (mesaj/sesli/goruntulu) ve mesaj metni; doluysa kart düğmesi WhatsApp'a gider. */
    val waTur: String = "",
    val waMetin: String = ""
)

/**
 * Telefon komutları: fener, rehberden arama, müzik denetimi.
 * İnternet yokken ya da "yapay zekaya gönder" kapalıyken cümle önce burada kurallarla yorumlanır; komut değilse null döner.
 * Yapay zeka açıkken aynı işler [arac] üzerinden, modelin çağırdığı araçlarla yapılır (konuşma tanıma hatalarını model toparlar).
 */
object Komutlar {
    fun sade(s: String): String {
        val t = s.lowercase(Locale("tr")).replace("ı", "i").replace("’", "").replace("'", "")
        val d = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return d.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    fun dene(c: Context, metin: String, a: Ayarlar): KomutSonucu? {
        val tok = sade(metin).split(" ").filter { it.isNotEmpty() }
        if (tok.isEmpty() || tok.size > 9) return null
        if (a.komutFener) fener(c, tok, metin)?.let { return it }
        muzikKomutu(tok, a)?.let { islem -> return KomutSonucu("", "tel_muzik_$islem", metin, "", sonradan = { muzik(c, islem, metin) }) }
        val kilitli = runCatching { c.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)
        if (a.komutAra && !kilitli) ara(c, tok, metin, a.otomatikArama)?.let { return it }
        return null
    }

    // ── Fener
    private val feneriAc = setOf("ac", "acsana", "acar", "acabilir", "acin", "yak", "yaksana", "yakar", "yakabilir", "yakin", "calistir", "aydinlat")
    private val feneriKapat = setOf("kapat", "kapatsana", "kapatir", "kapatabilir", "kapa", "sondur", "sondursana", "sondurur", "sondurebilir", "sondurun")

    private fun fener(c: Context, tok: List<String>, ham: String): KomutSonucu? {
        val konu = tok.any { it.startsWith("fener") || it.startsWith("isik") || it.startsWith("isig") }
        if (!konu) return null
        val ac = tok.any { it in feneriAc }
        val kapat = tok.any { it in feneriKapat }
        if (ac == kapat) return null
        return feneriAyarla(c, ac, ham)
    }

    fun feneriAyarla(c: Context, ac: Boolean, ham: String): KomutSonucu = try {
        val cm = c.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull {
            val k = cm.getCameraCharacteristics(it)
            k.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                k.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
        if (id == null) KomutSonucu("Bu telefonda fener bulunamadı.", "tel_fener", ham, "Fener yok")
        else {
            cm.setTorchMode(id, ac)
            if (ac) KomutSonucu("Fener açıldı.", "tel_fener_ac", ham, "Fener açıldı")
            else KomutSonucu("Fener kapatıldı.", "tel_fener_kapat", ham, "Fener kapatıldı")
        }
    } catch (e: Exception) {
        KomutSonucu("Fener şu an açılamadı; kamera başka bir uygulama tarafından kullanılıyor olabilir.", "tel_fener", ham, e.message ?: "Hata")
    }

    // ── Müzik
    private val muzikSerbest = setOf(
        "sonraki", "sonrakine", "onceki", "oncekine", "gec", "don", "atla", "durdur", "duraklat", "baslat", "devam", "et", "ettir",
        "cal", "oynat", "lutfen", "bir", "simdi", "sarki", "sarkiyi", "muzik", "muzigi", "parca", "parcayi", "ya"
    )

    /** "baslat" | "durdur" | "sonraki" | "onceki" | null */
    private fun muzikKomutu(tok: List<String>, a: Ayarlar): String? {
        val konu = tok.any { it.startsWith("muzik") || it.startsWith("sarki") || it.startsWith("parca") }
        val tekil = tok.size <= 3 && tok.all { it in muzikSerbest }
        val liste = tok.any { it.startsWith("siradakiler") || it.startsWith("siradakileri") || it.startsWith("kuyruk") } ||
            (tok.any { it.startsWith("sira") } && tok.any { it.startsWith("listele") || it.startsWith("goster") || it == "neler" || it == "hangi" })
        if (liste) return if (a.komutSira) "sira" else null
        if (!konu && !tekil) return null
        val islem = when {
            tok.any { it.startsWith("sonraki") || it.startsWith("atla") || it == "ileri" || (konu && it.startsWith("gec")) || (it == "gec" && tekil) } -> "sonraki"
            tok.any { it.startsWith("onceki") || (konu && it == "geri") || (it == "don" && tekil) } -> "onceki"
            tok.any { it.startsWith("durdur") || it.startsWith("duraklat") || it.startsWith("sustur") || (konu && (it == "dur" || it == "kapat")) } -> "durdur"
            tok.any { it.startsWith("baslat") || it.startsWith("devam") || it.startsWith("oynat") || it == "cal" || (konu && it == "ac") } -> "baslat"
            else -> return null
        }
        val acik = when (islem) { "sira" -> a.komutSira; "sonraki" -> a.komutSonraki; "onceki" -> a.komutOnceki; "durdur" -> a.komutDurdur; else -> a.komutBaslat }
        return if (acik) islem else null
    }

    fun medyaErisimi(c: Context): Boolean =
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

    private fun oturumlar(c: Context): List<MediaController> = try {
        c.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(c, MedyaDinleyici::class.java))
    } catch (e: SecurityException) {
        emptyList()
    }

    private fun baslik(m: MediaController): String {
        val md = m.metadata ?: return ""
        val t = md.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val s = md.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        return if (t.isBlank()) "" else if (s.isBlank()) t else "$t – $s"
    }

    private fun konum(m: MediaController): Long {
        val s = m.playbackState ?: return 0L
        if (s.state != PlaybackState.STATE_PLAYING) return s.position
        return s.position + ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong()
    }

    private suspend fun baslikDegisti(m: MediaController, eski: String, sure: Long = 1600): String {
        var gecen = 0L
        while (gecen < sure) {
            delay(200); gecen += 200
            val y = baslik(m)
            if (y.isNotBlank() && y != eski) return y
        }
        return baslik(m)
    }

    private fun kapakDosyasi(c: Context, t: String, s: String) =
        java.io.File(java.io.File(c.filesDir, "kapaklar").also { it.mkdirs() }, "${(t + "|" + s).hashCode().toUInt().toString(16)}.jpg")

    /** Kapak resmini bitmap ya da adresten alır, küçültüp yerelde saklar; yoksa boş döner. */
    private suspend fun kapakKaydet(c: Context, t: String, s: String, bitmap: android.graphics.Bitmap?, adresler: List<String>): String =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val dosya = kapakDosyasi(c, t, s)
                var b = bitmap
                if (b == null) for (a in adresler.filter { it.isNotBlank() }) {
                    b = runCatching {
                        val u = Uri.parse(a)
                        if (u.scheme == "http" || u.scheme == "https") {
                            val ist = okhttp3.OkHttpClient.Builder().callTimeout(4, java.util.concurrent.TimeUnit.SECONDS).build()
                            ist.newCall(okhttp3.Request.Builder().url(a).build()).execute().use { r ->
                                r.body?.bytes()?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
                            }
                        } else c.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                    if (b != null) break
                }
                if (b == null) return@runCatching ""
                val oran = 240f / maxOf(b.width, b.height)
                val k = if (oran < 1f) android.graphics.Bitmap.createScaledBitmap(b, (b.width * oran).toInt().coerceAtLeast(1), (b.height * oran).toInt().coerceAtLeast(1), true) else b
                dosya.outputStream().use { k.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
                // önbellek şişmesin: en eski kapakları sil
                dosya.parentFile?.listFiles()?.sortedBy { it.lastModified() }?.dropLast(120)?.forEach { it.delete() }
                dosya.absolutePath
            }.getOrDefault("")
        }

    /** Çalan şarkının kartı: ad, sanatçı ve kapak. Kapak sonradan gelebildiği için birkaç kez denenir; daha önce kaydedilmişse hemen kullanılır. */
    private suspend fun sarkiOku(c: Context, m: MediaController, durum: String): Sarki? {
        var md = m.metadata ?: return null
        val t = md.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        if (t.isBlank()) return null
        val s = md.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().ifBlank { md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty() }
        var kapak = kapakDosyasi(c, t, s).let { if (it.exists() && it.length() > 0) it.absolutePath else "" }
        var deneme = 0
        while (kapak.isEmpty() && deneme < 6) {
            val b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val adresler = listOf(
                md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI).orEmpty(), md.getString(MediaMetadata.METADATA_KEY_ART_URI).orEmpty(),
                md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI).orEmpty()
            )
            kapak = kapakKaydet(c, t, s, b, adresler)
            if (kapak.isNotEmpty()) break
            deneme++
            delay(300)
            m.metadata?.let { yeni -> if (yeni.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty() == t) md = yeni }
        }
        return Sarki(t, s, kapak, durum)
    }

    private suspend fun siraListele(c: Context, m: MediaController?, ham: String): KomutSonucu {
        val ad = "tel_muzik_sira"
        if (m == null) return KomutSonucu(
            "Çalan bir müzik bulamadım. Şarkı sırasını görebilmem için müzik çalıyor olmalı ve medya erişimi verilmiş olmalı.", ad, ham, "Çalan müzik yok"
        )
        val kuyruk = m.queue
        if (kuyruk.isNullOrEmpty()) return KomutSonucu(
            "Bu müzik uygulaması çalma sırasını paylaşmıyor, bu yüzden sıradaki şarkıları listeleyemiyorum.", ad, ham, "Sıra paylaşılmıyor",
            modele = "Müzik uygulaması çalma sırasını paylaşmıyor; kullanıcıya bunu söyle."
        )
        val aktif = m.playbackState?.activeQueueItemId ?: -1L
        val idx = kuyruk.indexOfFirst { it.queueId == aktif }
        val sonrakiler = (if (idx >= 0) kuyruk.drop(idx + 1) else kuyruk).take(8)
        if (sonrakiler.isEmpty()) return KomutSonucu("Sırada başka şarkı yok.", ad, ham, "Sıra boş")
        val liste = sonrakiler.map { q ->
            val d = q.description
            val t = d.title?.toString().orEmpty()
            val s = d.subtitle?.toString().orEmpty()
            SiraSarki(q.queueId, t, s, kapakKaydet(c, t, s, d.iconBitmap, listOf(d.iconUri?.toString().orEmpty())))
        }
        val adlar = liste.joinToString(", ") { it.baslik }
        return KomutSonucu(
            "Sırada ${liste.size} şarkı var. Çalmak istediğine dokun.", ad, ham, adlar, sira = liste,
            modele = "Sıradaki şarkılar kartlarla gösterildi: $adlar. Listeyi tekrar yazma; kullanıcı karttaki düğmeyle seçebilir."
        )
    }

    /** Sıradaki bir şarkıya doğrudan atlar. */
    suspend fun siraCal(c: Context, id: Long, ham: String): KomutSonucu {
        val liste = oturumlar(c)
        val m = liste.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: liste.firstOrNull()
            ?: return KomutSonucu("Çalan müzik bulunamadı.", "tel_muzik_sira", ham, "Çalan müzik yok")
        val once = baslik(m)
        m.transportControls.skipToQueueItem(id)
        val s = baslikDegisti(m, once)
        val yazi = if (s.isBlank()) "Seçtiğin şarkıya geçildi." else "Şuna geçildi: $s"
        return KomutSonucu(yazi, "tel_muzik_sira", ham, yazi, sarki = sarkiOku(c, m, "Çalıyor"))
    }

    /** Müziği denetler; medya erişimi varsa şarkı adını da söyler. */
    suspend fun muzik(c: Context, islem: String, ham: String): KomutSonucu {
        val ad = "tel_muzik_$islem"
        val liste = oturumlar(c)
        val m = liste.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: liste.firstOrNull()
        if (islem == "sira") return siraListele(c, m, ham)
        if (m == null) {
            val tus = when (islem) {
                "sonraki" -> KeyEvent.KEYCODE_MEDIA_NEXT
                "onceki" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                "durdur" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                else -> KeyEvent.KEYCODE_MEDIA_PLAY
            }
            val am = c.getSystemService(AudioManager::class.java)
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, tus))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, tus))
            val yazi = when (islem) {
                "sonraki" -> "Sonraki şarkıya geçme komutu gönderildi."
                "onceki" -> "Önceki şarkı komutu gönderildi."
                "durdur" -> "Müzik duraklatıldı."
                else -> "Müzik başlatıldı."
            }
            val ek = if (!medyaErisimi(c)) " Şarkı adını da görebilmem için Ayarlar → Özellikler ve izinler bölümünden medya erişimini ver." else ""
            return KomutSonucu(yazi + ek, ad, ham, yazi)
        }
        val tc = m.transportControls
        val once = baslik(m)
        val yazi = when (islem) {
            "durdur" -> {
                tc.pause(); delay(250)
                if (once.isBlank()) "Müzik duraklatıldı." else "Duraklatıldı: $once"
            }
            "baslat" -> {
                tc.play(); delay(600)
                val s = baslik(m).ifBlank { once }
                if (s.isBlank()) "Müzik başlatıldı." else "Devam ediyor: $s"
            }
            "sonraki" -> {
                tc.skipToNext()
                val s = baslikDegisti(m, once)
                if (s.isBlank()) "Sonraki şarkıya geçildi." else "Sonraki şarkı: $s"
            }
            else -> {
                // Çoğu çalar, 3 saniyeden fazla ilerlemiş şarkıda "önceki"de şarkıyı başa sarar; gerçekten öncekine geçmek için iki kez basılır
                val ilerlemis = konum(m) > 3000
                tc.skipToPrevious()
                if (ilerlemis) { delay(450); tc.skipToPrevious() }
                var s = baslikDegisti(m, once)
                if (!ilerlemis && s == once && once.isNotBlank()) { tc.skipToPrevious(); s = baslikDegisti(m, once) }
                if (s.isBlank()) "Önceki şarkıya dönüldü." else "Önceki şarkı: $s"
            }
        }
        return KomutSonucu(yazi, ad, ham, yazi, sarki = sarkiOku(c, m, if (islem == "durdur") "Duraklatıldı" else "Çalıyor"))
    }

    // ── Arama
    private val aramaFiili = Regex("^ara(sana|r|yabilir|yabil|bil|yin|yim|yalim|mak|sin|t|tir|bilir|sam|n)?$")
    private val dolgu = setOf(
        "lutfen", "bir", "hemen", "simdi", "bana", "telefonla", "telefon", "ile", "edit", "edith", "hey", "rehberden",
        "rehberdeki", "kisisini", "kisiyi", "kisi", "misin", "musun", "bakalim", "icin", "istiyorum", "numarasini", "numarayi", "ya"
    )
    private val internet = setOf("internette", "internet", "web", "webde", "google", "googleda", "youtube", "haritada", "haritalarda", "netten")

    private fun adTokenleri(tok: List<String>): List<String> = tok.filter { !aramaFiili.matches(it) && it !in dolgu }

    private fun ara(c: Context, tok: List<String>, ham: String, otomatik: Boolean): KomutSonucu? {
        if (tok.none { aramaFiili.matches(it) }) return null
        if (tok.any { it in internet }) return null
        val ad = adTokenleri(tok)
        if (ad.isEmpty() || ad.size > 4) return null
        val s = kisiAra(c, ad, ham, otomatik)
        // Hiç eşleşme yoksa ve cümle uzunsa komut sayma: yapay zekaya gitsin
        if (s.sonuc == "Eşleşme yok" && tok.size > 4) return null
        return s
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

    // ── Rehber ve bulanık eşleştirme
    private class RKisi(val id: Long, val ad: String, val tok: List<String>, val numaralar: List<Kisi>)
    private class Skor(val r: RKisi, val puan: Double, val kesin: Boolean, val tam: Boolean)

    private fun rehberOku(c: Context): List<RKisi> {
        val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val kolonlar = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )
        val harita = LinkedHashMap<Long, MutableList<Kisi>>()
        c.contentResolver.query(p, kolonlar, null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                val ad = cur.getString(1) ?: continue
                val numara = cur.getString(2) ?: continue
                val etiket = when (cur.getInt(3)) {
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Cep"
                    ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Ev"
                    ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "İş"
                    else -> ""
                }
                val id = cur.getLong(0)
                val l = harita.getOrPut(id) { mutableListOf() }
                if (l.none { son10(it.numara) == son10(numara) }) l.add(Kisi(ad, numara, etiket, cur.getString(4) ?: "", id))
            }
        }
        return harita.map { (id, l) -> RKisi(id, l.first().ad, sade(l.first().ad).split(" ").filter { it.isNotEmpty() }, l) }
    }

    /** Konuşma tanıma karışıklıklarını yumuşatır: d/t, b/p, g/k, z/s, v/f aynı sayılır; h düşer. */
    private fun fon(s: String): String {
        val sb = StringBuilder()
        for (ch in s) {
            val x = when (ch) { 'd' -> 't'; 'b' -> 'p'; 'g' -> 'k'; 'z' -> 's'; 'v' -> 'f'; 'h' -> continue; else -> ch }
            if (sb.isEmpty() || sb.last() != x) sb.append(x)
        }
        return sb.toString()
    }

    private fun lev(a: String, b: String): Int {
        var onceki = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val su = IntArray(b.length + 1)
            su[0] = i
            for (j in 1..b.length) {
                su[j] = minOf(onceki[j] + 1, su[j - 1] + 1, onceki[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            onceki = su
        }
        return onceki[b.length]
    }

    /** 0..1 benzerlik; sorgu sözcüğünün sonundaki ek (en çok 3 harf) hafif ceza ile yok sayılır ("esadlı" ~ "esat"). */
    private fun benzerlik(q: String, t: String): Double {
        val b = fon(t)
        var en = 0.0
        for (kes in 0..3) {
            if (q.length - kes < 2) break
            val x = fon(q.dropLast(kes))
            if (x.isEmpty()) break
            en = maxOf(en, 1.0 - lev(x, b).toDouble() / maxOf(x.length, b.length) - 0.03 * kes)
        }
        return en
    }

    private val unvanlar = listOf("abi", "abla", "amca", "dayi", "teyze", "hala", "kardes", "usta", "hoca", "bey", "hanim", "efendi")
    private fun unvanMi(q: String) = unvanlar.any { q.startsWith(it) }

    private val benimlikler = listOf(
        "annem", "babam", "ablam", "abim", "agabeyim", "kardesim", "dayim", "teyzem", "halam", "amcam", "kizim", "oglum", "esim", "karim", "kocam"
    )
    private val benimEkleri = setOf("i", "u", "e", "a", "ye", "ya", "de", "da", "den", "dan", "yi", "yu")

    /** "annemi", "anneme", "babamı" gibi söylenişten "annem" biçimini çıkarır; benzeri yoksa null. */
    private fun benimlik(tok: List<String>): String? {
        for (t in tok) for (b in benimlikler) {
            if (t == b || (t.startsWith(b) && t.length - b.length <= 3 && t.drop(b.length) in benimEkleri)) return b
        }
        return null
    }

    /** Rehberde yalnızca "Annem" (ya da "Annem 2") adıyla kayıtlı kişiyi bulur; "Fatih'in annesi" gibi başkasının yakını sayılmaz. */
    private fun benimBul(c: Context, tok: List<String>): RKisi? {
        val b = benimlik(tok) ?: return null
        val l = rehberOku(c).filter { it.tok.firstOrNull() == b && it.tok.drop(1).all { x -> x.all(Char::isDigit) } }
        return l.singleOrNull()
    }

    private fun skorla(sorgu: List<String>, r: RKisi): Skor? {
        val kalan = r.tok.toMutableList()
        var toplam = 0.0
        var kesin = true
        var eslesen = 0
        var kacan = 0
        for (q in sorgu) {
            var enIyi: String? = null
            var puan = 0.0
            var k = false
            for (t in kalan) {
                val kk = t == q || (q.startsWith(t) && t.length >= 3 && q.length - t.length <= 3)
                val p = if (kk) 1.0 else if (q.length >= 3 && t.startsWith(q)) 0.86 else benzerlik(q, t)
                if (p > puan) { puan = p; enIyi = t; k = kk }
            }
            if (enIyi == null || puan < 0.72) {
                // "Ali abimi ara": unvan sözcüğü rehberde yoksa yok sayılır; çok sözcüklü aramada tutmayan sözcük puanı düşürür ama elemez
                if (sorgu.size > 1 && unvanMi(q)) continue
                if (sorgu.size > 1) { kacan++; kesin = false; continue }
                return null
            }
            kalan.remove(enIyi)
            toplam += puan
            eslesen++
            if (!k) kesin = false
        }
        if (eslesen == 0) return null
        val tam = kalan.isEmpty() && kacan == 0
        return Skor(r, toplam / eslesen - (if (kalan.isEmpty()) 0.0 else 0.08) - 0.15 * kacan, kesin, tam)
    }

    fun kisiAra(c: Context, ad: List<String>, ham: String, otomatik: Boolean): KomutSonucu {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            val y = "Kişileri arayabilmem için rehber izni gerekiyor. Ayarlar → Özellikler ve izinler bölümünden verebilirsin."
            return KomutSonucu(y, "tel_kisi_ara", ham, "Rehber izni yok", modele = "Rehber izni yok; kullanıcıya izin vermesi gerektiğini söyle.")
        }
        val sorgu = ad.joinToString(" ")
        val benim = benimBul(c, ad)
        val adaylar = if (benim != null) listOf(Skor(benim, 1.0, true, true)) else rehberOku(c).mapNotNull { skorla(ad, it) }.sortedByDescending { it.puan }
        if (adaylar.isEmpty()) {
            return KomutSonucu("Rehberde “$sorgu” adına benzeyen kimse bulunamadı.", "tel_kisi_ara", ham, "Eşleşme yok",
                modele = "Rehberde “$sorgu” adına benzeyen kimse yok.")
        }
        val tamlar = adaylar.filter { it.kesin && it.tam }
        val kesinler = adaylar.filter { it.kesin }
        val secilen: Skor? = when {
            tamlar.size == 1 -> tamlar[0]
            tamlar.isEmpty() && kesinler.size == 1 -> kesinler[0]
            else -> null
        }
        if (otomatik && secilen != null && secilen.r.numaralar.size == 1) {
            val s = aramayiBaslat(c, secilen.r.numaralar[0], ham)
            return KomutSonucu(s.cevap, s.islemAd, s.girdi, s.sonuc, modele = "Arama başlatıldı: ${secilen.r.ad}.")
        }
        val kartlar = (if (secilen != null) secilen.r.numaralar else adaylar.flatMap { it.r.numaralar }).take(6)
        val adlar = kartlar.map { it.ad }.distinct().joinToString(", ")
        val cevap = when {
            kartlar.size == 1 && secilen != null -> "${kartlar[0].ad} bulundu. Aramamı ister misin?"
            kartlar.size == 1 -> "“$sorgu” adında kimse yok; en yakın eşleşme ${kartlar[0].ad}. Aramamı ister misin? (Evet / Hayır)"
            else -> "Birkaç eşleşme buldum. Hangisini arayayım? Simgeye dokun ya da “1”, “ikinci” gibi söyle."
        }
        return KomutSonucu(cevap, "tel_kisi_ara", ham, "${kartlar.size} eşleşme: $adlar", kartlar,
            modele = "Kartlar kullanıcıya gösterildi (${kartlar.size} eşleşme: $adlar). Kendin arama yapma; kullanıcıya kısaca " +
                (if (kartlar.size == 1) "bu kişiyi aramamı ister misin diye sor." else "hangisini aratmak istediğini sor."))
    }

    // ── Kartlardan seçim: "1", "ikinci", "evet", "hayır", ya da kişinin adı
    private val sirali = mapOf(
        "1" to 1, "bir" to 1, "birinci" to 1, "ilk" to 1, "2" to 2, "iki" to 2, "ikinci" to 2,
        "3" to 3, "uc" to 3, "ucuncu" to 3, "4" to 4, "dort" to 4, "dorduncu" to 4,
        "5" to 5, "bes" to 5, "besinci" to 5, "6" to 6, "alti" to 6, "altinci" to 6
    )
    private val secimDolgu = setOf("ara", "arasin", "olan", "olani", "numara", "numarali", "nolu", "lutfen", "u", "i", "si", "sini", "ni", "yi", "bunu", "onu")
    private val hayir = setOf("hayir", "vazgec", "iptal", "yok", "aramasin", "bosver", "istemiyorum", "yanlis", "degil", "hayir")
    private val evet = setOf("evet", "ara", "tamam", "olur", "aransin", "arayabilirsin", "he", "hee", "aynen", "evet ara", "lutfen", "arasin", "dogru", "ok")

    fun secimYaniti(c: Context, ham: String, bekleyen: List<Kisi>, eylem: (Kisi) -> KomutSonucu = { aramayiBaslat(c, it, ham) }): KomutSonucu? {
        val tok = sade(ham).split(" ").filter { it.isNotEmpty() }
        if (tok.isEmpty() || tok.size > 6) return null
        if (tok.size <= 3 && tok.any { it in hayir }) return KomutSonucu("Tamam, aramıyorum.", "tel_kisi_ara", ham, "Vazgeçildi")
        if (bekleyen.size == 1 && tok.size <= 3 && tok.all { it in evet }) return eylem(bekleyen[0])
        if (tok.size <= 3) {
            var n = 0
            var ok = true
            for (t in tok) {
                val s = sirali[t] ?: sirali.entries.firstOrNull { (k, _) -> k.length >= 3 && t.startsWith(k) }?.value
                if (s != null && n == 0) { n = s; continue }
                if (t !in secimDolgu) { ok = false; break }
            }
            if (ok && n > 0) bekleyen.getOrNull(n - 1)?.let { return eylem(it) }
        }
        // Sesle tam isim söylendi: bekleyen kartlardan yalnızca biri çok iyi eşleşiyorsa onu ara
        val ad = adTokenleri(tok).filter { it !in secimDolgu }
        if (ad.isNotEmpty()) {
            val puanlar = bekleyen.distinctBy { it.kisiId }.mapNotNull { k ->
                skorla(ad, RKisi(k.kisiId, k.ad, sade(k.ad).split(" ").filter { it.isNotEmpty() }, listOf(k)))?.let { k to it.puan }
            }.sortedByDescending { it.second }
            val en = puanlar.firstOrNull()
            if (en != null && en.second >= 0.9 && (puanlar.size == 1 || en.second - puanlar[1].second >= 0.08)) {
                val numaralar = bekleyen.filter { it.kisiId == en.first.kisiId }
                if (numaralar.size == 1) return eylem(numaralar[0])
            }
        }
        return null
    }

    // ── WhatsApp: mesaj hazırlama ve rehber kaydı üzerinden arama (yalnızca yapay zeka aracı)
    private fun whatsappNumara(n: String): String {
        var d = n.filter { it.isDigit() }
        if (d.startsWith("00")) d = d.drop(2)
        else if (d.startsWith("0")) d = "90" + d.drop(1)
        else if (d.length == 10) d = "90$d"
        return d
    }

    private fun whatsappAc(c: Context, uri: Uri): Boolean {
        for (paket in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                c.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(paket).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (e: Exception) { /* sıradaki paketi dene */ }
        }
        return false
    }

    private fun whatsappAramaKaydi(c: Context, kisiId: Long, goruntulu: Boolean): Uri? {
        val tur = if (goruntulu) "vnd.android.cursor.item/vnd.com.whatsapp.video.call" else "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
        return try {
            c.contentResolver.query(
                ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID),
                "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?", arrayOf(kisiId.toString(), tur), null
            )?.use { if (it.moveToFirst()) Uri.parse("content://com.android.contacts/data/${it.getLong(0)}") else null }
        } catch (e: Exception) { null }
    }

    /** Seçilmiş kişi için WhatsApp işlemini yapar (kart düğmesi, seçim yanıtı ve doğrudan eşleşme bunu kullanır). */
    fun whatsappKisi(c: Context, kisi: Kisi, tur: String, metin: String, ham: String): KomutSonucu {
        val ad = "tel_whatsapp"
        val numara = whatsappNumara(kisi.numara)
        return when (tur) {
            "sesli", "goruntulu" -> {
                val kayit = whatsappAramaKaydi(c, kisi.kisiId, tur == "goruntulu")
                val tamam = kayit != null && whatsappAc(c, kayit)
                val tip = if (tur == "goruntulu") "görüntülü" else "sesli"
                if (tamam) KomutSonucu("${kisi.ad} WhatsApp'tan $tip aranıyor.", ad, ham, "${kisi.ad} · $tip arama")
                else {
                    whatsappAc(c, Uri.parse("https://wa.me/$numara"))
                    val y = "${kisi.ad} için WhatsApp arama kaydı bulunamadı; sohbeti açtım, arama simgesine dokunabilirsin."
                    KomutSonucu(y, ad, ham, "${kisi.ad} · sohbet açıldı", modele = y)
                }
            }
            else -> {
                if (metin.isBlank()) return KomutSonucu("Ne yazmamı istediğini anlayamadım.", ad, ham, "Mesaj yok")
                val tamam = whatsappAc(c, Uri.parse("https://wa.me/$numara?text=${Uri.encode(metin)}"))
                if (tamam) KomutSonucu("${kisi.ad} için WhatsApp mesajı hazırlandı; göndermek için Gönder'e dokunman yeterli.", ad, ham, "${kisi.ad}: $metin",
                    modele = "WhatsApp açıldı ve ${kisi.ad} için mesaj hazırlandı; kullanıcı Gönder'e basacak. Mesajı tekrar yazma.")
                else KomutSonucu("WhatsApp açılamadı. Yüklü olduğundan emin ol.", ad, ham, "WhatsApp yok", modele = "WhatsApp açılamadı.")
            }
        }
    }

    fun whatsapp(c: Context, tur: String, isim: String, metin: String, ham: String): KomutSonucu {
        val ad = "tel_whatsapp"
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return KomutSonucu("WhatsApp için rehber izni gerekiyor. Ayarlar → Özellikler ve izinler bölümünden verebilirsin.", ad, ham, "Rehber izni yok",
                modele = "Rehber izni yok; kullanıcıya izin vermesi gerektiğini söyle.")
        }
        val tok = adTokenleri(sade(isim).split(" ").filter { it.isNotEmpty() })
        if (tok.isEmpty()) return KomutSonucu("Kime yazacağımı ya da kimi arayacağımı anlayamadım.", ad, ham, "İsim yok")
        val benim = benimBul(c, tok)
        val adaylar = if (benim != null) listOf(Skor(benim, 1.0, true, true)) else rehberOku(c).mapNotNull { skorla(tok, it) }.sortedByDescending { it.puan }
        if (adaylar.isEmpty()) {
            val y = "Rehberde “${tok.joinToString(" ")}” adına benzeyen kimse bulunamadı."
            return KomutSonucu(y, ad, ham, "Eşleşme yok", modele = y)
        }
        val kesinler = adaylar.filter { it.kesin }
        val secilen: Skor? = adaylar.filter { it.kesin && it.tam }.let { if (it.size == 1) it[0] else null } ?: if (kesinler.size == 1) kesinler[0] else null
        if (secilen != null && secilen.r.numaralar.size == 1) return whatsappKisi(c, secilen.r.numaralar[0], tur, metin, ham)
        val kartlar = (if (secilen != null) secilen.r.numaralar else adaylar.flatMap { it.r.numaralar }).take(6)
        val adlar = kartlar.map { it.ad }.distinct().joinToString(", ")
        val islem = when (tur) { "sesli" -> "WhatsApp'tan aramak"; "goruntulu" -> "WhatsApp'tan görüntülü aramak"; else -> "WhatsApp mesajı göndermek" }
        val cevap = if (kartlar.size == 1) "${kartlar[0].ad} bulundu. $islem için kartta düğmeye dokun."
        else "Birkaç eşleşme buldum. $islem istediğin kişiyi seç: simgeye dokun ya da “1”, “ikinci” gibi söyle."
        return KomutSonucu(cevap, ad, ham, "${kartlar.size} eşleşme: $adlar", kartlar,
            modele = "Kartlar kullanıcıya gösterildi (${kartlar.size} eşleşme: $adlar). WhatsApp işlemini kendin yapma; kullanıcıya kısaca hangisini seçeceğini sor.",
            waTur = tur, waMetin = metin)
    }

    // ── Yapay zeka araçları (yapay zeka açıkken)
    fun aracBildirimleri(a: Ayarlar): List<GeminiArac> {
        if (!a.telefonKomutlari || !a.komutYZ) return emptyList()
        val liste = mutableListOf<GeminiArac>()
        if (a.komutFener) liste.add(
            GeminiArac(
                "telefon_fener",
                "Telefonun el fenerini (flaş ışığını) açar ya da kapatır. Kullanıcı feneri/ışığı yakmak, açmak, söndürmek ya da kapatmak isterse MUTLAKA bu aracı çağır.",
                JSONObject().put("type", "object").put("properties", JSONObject().put("durum", JSONObject().put("type", "string").put("enum", org.json.JSONArray(listOf("ac", "kapat"))).put("description", "ac veya kapat")))
                    .put("required", org.json.JSONArray().put("durum"))
            )
        )
        val muzikler = listOfNotNull(
            if (a.komutBaslat) "baslat" else null, if (a.komutDurdur) "durdur" else null,
            if (a.komutSonraki) "sonraki" else null, if (a.komutOnceki) "onceki" else null, if (a.komutSira) "sira" else null
        )
        if (muzikler.isNotEmpty()) liste.add(
            GeminiArac(
                "telefon_muzik",
                "Telefonda çalan müziği denetler: başlat/devam ettir, durdur, sonraki şarkı, önceki şarkı, sira (sıradaki şarkıları kartlarla listeler). Kullanıcı bunlardan birini isterse MUTLAKA bu aracı çağır; hangi şarkıya geçildiği sonuçta yazar. Kullanıcı 'bundan sonraki 3. şarkıya git' derse 'sonraki'yi o kadar kez çağır.",
                JSONObject().put("type", "object").put("properties", JSONObject().put("islem", JSONObject().put("type", "string").put("enum", org.json.JSONArray(muzikler)).put("description", "baslat, durdur, sonraki, onceki veya sira")))
                    .put("required", org.json.JSONArray().put("islem"))
            )
        )
        if (a.komutAra) liste.add(
            GeminiArac(
                "telefon_kisi_ara",
                "Rehberdeki bir kişiyi telefonla arar. Kullanıcı birini aramak isterse MUTLAKA bu aracı çağır. İsmi kullanıcının söylediği gibi yaz: 'annemi' dediyse 'annem' yaz, eki atıp 'anne' yapma. Kullanıcının sesi yazıya çevrildiği için isim yanlış yazılmış olabilir (ör. Esat yerine Esadlı); sen en olası ismi yaz, eşleştirmeyi araç yapar. Tek bir kesin eşleşme varsa arar, belirsizse kullanıcıya kartlar gösterir.",
                JSONObject().put("type", "object").put("properties", JSONObject().put("isim", JSONObject().put("type", "string").put("description", "Aranacak kişinin adı")))
                    .put("required", org.json.JSONArray().put("isim"))
            )
        )
        if (a.komutWhatsapp || a.komutWhatsappArama) liste.add(
            GeminiArac(
                "telefon_whatsapp",
                "WhatsApp için: mesaj hazırlama ya da kişiyi WhatsApp'tan arama. İsmi kullanıcının söylediği gibi yaz: 'annemi' dediyse 'annem' yaz, eki atıp 'anne' yapma. ${if (a.komutWhatsapp) "Kullanıcı birine WhatsApp'tan mesaj yazmak/göndermek isterse tur='mesaj' ve metin ver; mesaj WhatsApp'ta hazır açılır, kullanıcı Gönder'e basar. " else ""}${if (a.komutWhatsappArama) "WhatsApp'tan sesli ya da görüntülü aramak isterse tur='sesli' veya 'goruntulu' kullan. " else ""} Kullanıcı bunlardan birini isterse MUTLAKA bu aracı çağır; isim yanlış yazılmış olabilir, en olası ismi yaz.",
                JSONObject().put("type", "object").put("properties", JSONObject()
                    .put("tur", JSONObject().put("type", "string").put("enum", org.json.JSONArray(listOfNotNull(if (a.komutWhatsapp) "mesaj" else null, if (a.komutWhatsappArama) "sesli" else null, if (a.komutWhatsappArama) "goruntulu" else null))))
                    .put("isim", JSONObject().put("type", "string").put("description", "Rehberdeki kişinin adı"))
                    .put("metin", JSONObject().put("type", "string").put("description", "Yalnızca mesaj için: gönderilecek metin")))
                    .put("required", org.json.JSONArray().put("tur").put("isim"))
            )
        )
        return liste
    }

    suspend fun arac(c: Context, ad: String, args: JSONObject, a: Ayarlar, ham: String): KomutSonucu = when (ad) {
        "telefon_fener" -> feneriAyarla(c, args.optString("durum") == "ac", ham)
        "telefon_muzik" -> muzik(c, args.optString("islem").ifBlank { "baslat" }, ham)
        "telefon_whatsapp" -> whatsapp(c, args.optString("tur").ifBlank { "mesaj" }, args.optString("isim"), args.optString("metin"), ham)
        else -> {
            val tok = sade(args.optString("isim")).split(" ").filter { it.isNotEmpty() }
            val ad2 = adTokenleri(tok)
            if (ad2.isEmpty()) KomutSonucu("Kimi arayacağımı anlayamadım.", "tel_kisi_ara", ham, "İsim yok")
            else kisiAra(c, ad2, ham, a.otomatikArama)
        }
    }
}
