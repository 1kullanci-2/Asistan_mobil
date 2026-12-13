package com.edith.asistan

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class SifreHatasi : Exception("Şifre yanlış ya da yedek dosyası bozuk.")

/**
 * Yedekle / geri yükle. Seçilen klasörde "Asistan-Yedek" oluşur: şifreli yedek dosyası (ayarlar, sohbetler, ekler,
 * uzantı resimleri) ve "modeller" klasörü (yerel modeller olduğu gibi kopyalanır). Şifre PBKDF2 ile anahtara çevrilir,
 * veri 1 MB'lık parçalar halinde AES-GCM ile şifrelenir.
 */
object Yedek {
    private const val SIHIR = "ASYD1"
    const val DOSYA = "yedek.asistanyedek"
    private const val KLASOR = "Asistan-Yedek"
    private const val PARCA = 1 shl 20
    private val VERI_KLASORLERI = listOf("sohbetler", "detaylar", "ekler", "uzanti_resim")

    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var calisiyor by mutableStateOf(false)
    var durum by mutableStateOf("")
    var sonuc by mutableStateOf<String?>(null)
    @Volatile private var iptal = false
    private var is_: kotlinx.coroutines.Job? = null

    fun durdur() { iptal = true }

    /** Seçilen klasörde neler var: (yedek dosyası var mı, modeller klasörü var mı, modeller toplam bayt). */
    data class Icerik(val yedekVar: Boolean, val modelSayisi: Int)

    fun incele(c: Context, agac: Uri): Icerik {
        val kok = DocumentFile.fromTreeUri(c, agac) ?: return Icerik(false, 0)
        val d = yedekKlasoru(kok)
        val y = d.findFile(DOSYA) != null || d.listFiles().any { it.name?.endsWith(".asistanyedek") == true }
        val m = d.findFile("modeller")?.listFiles()?.count { it.isFile } ?: 0
        return Icerik(y, m)
    }

    private fun yedekKlasoru(kok: DocumentFile): DocumentFile =
        if (kok.name == KLASOR) kok else (kok.findFile(KLASOR) ?: kok)

    fun modelBoyutu(c: Context): Pair<Int, Long> {
        val l = ModelDeposu.klasor(c).listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
        return l.size to l.sumOf { it.length() }
    }

    private fun anahtar(sifre: String, tuz: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val b = f.generateSecret(PBEKeySpec(sifre.toCharArray(), tuz, 120_000, 256)).encoded
        return SecretKeySpec(b, "AES")
    }

    private fun iv(taban: ByteArray, n: Int): ByteArray = taban.copyOf(8) + byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())

    private class ParcaYazici(private val cikis: OutputStream, private val k: SecretKeySpec, private val taban: ByteArray) : OutputStream() {
        private val tampon = ByteArray(PARCA)
        private var dolu = 0
        private var sayac = 0
        override fun write(b: Int) { if (dolu == PARCA) yaz(); tampon[dolu++] = b.toByte() }
        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off; var kalan = len
            while (kalan > 0) {
                if (dolu == PARCA) yaz()
                val n = minOf(kalan, PARCA - dolu)
                System.arraycopy(b, o, tampon, dolu, n); dolu += n; o += n; kalan -= n
            }
        }
        private fun yaz() {
            if (dolu == 0) return
            val s = Cipher.getInstance("AES/GCM/NoPadding")
            s.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv(taban, sayac++)))
            val ct = s.doFinal(tampon, 0, dolu)
            cikis.write(byteArrayOf((ct.size ushr 24).toByte(), (ct.size ushr 16).toByte(), (ct.size ushr 8).toByte(), ct.size.toByte()))
            cikis.write(ct)
            dolu = 0
        }
        override fun close() { yaz(); cikis.write(ByteArray(4)); cikis.flush(); cikis.close() }
    }

    private class ParcaOkuyucu(private val girdi: InputStream, private val k: SecretKeySpec, private val taban: ByteArray) : InputStream() {
        private var tampon = ByteArray(0)
        private var konum = 0
        private var sayac = 0
        private var bitti = false
        private fun tam(n: Int): ByteArray {
            val b = ByteArray(n); var o = 0
            while (o < n) { val r = girdi.read(b, o, n - o); if (r < 0) throw SifreHatasi(); o += r }
            return b
        }
        private fun doldur(): Boolean {
            if (bitti) return false
            val l = tam(4)
            val n = ((l[0].toInt() and 255) shl 24) or ((l[1].toInt() and 255) shl 16) or ((l[2].toInt() and 255) shl 8) or (l[3].toInt() and 255)
            if (n == 0) { bitti = true; return false }
            if (n < 16 || n > PARCA + 64) throw SifreHatasi()
            val ct = tam(n)
            val s = Cipher.getInstance("AES/GCM/NoPadding")
            s.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv(taban, sayac++)))
            tampon = try { s.doFinal(ct) } catch (e: Exception) { throw SifreHatasi() }
            konum = 0
            return true
        }
        override fun read(): Int { if (konum >= tampon.size && !doldur()) return -1; return tampon[konum++].toInt() and 255 }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (konum >= tampon.size && !doldur()) return -1
            val n = minOf(len, tampon.size - konum)
            System.arraycopy(tampon, konum, b, off, n); konum += n
            return n
        }
        override fun close() = girdi.close()
    }

    // ───────────── Yedekle ─────────────

    fun yedekle(c: Context, agac: Uri, sifre: String, veri: Boolean, modeller: Boolean) {
        if (calisiyor) return
        calisiyor = true; iptal = false; sonuc = null; durum = "Hazırlanıyor…"
        is_ = kapsam.launch {
            val olusanlar = mutableListOf<DocumentFile>()
            try {
                val kok = DocumentFile.fromTreeUri(c, agac) ?: throw IllegalStateException("Klasör açılamadı.")
                val hedef = kok.findFile(KLASOR) ?: kok.createDirectory(KLASOR) ?: throw IllegalStateException("Klasör oluşturulamadı.")
                if (veri) {
                    durum = "Ayarlar ve sohbetler şifreleniyor…"
                    hedef.findFile(DOSYA)?.delete()
                    val dosya = hedef.createFile("application/octet-stream", DOSYA) ?: throw IllegalStateException("Dosya oluşturulamadı.")
                    olusanlar.add(dosya)
                    val tuz = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    val taban = ByteArray(8).also { SecureRandom().nextBytes(it) }
                    val k = anahtar(sifre, tuz)
                    val cikis = c.contentResolver.openOutputStream(dosya.uri, "wt") ?: throw IllegalStateException("Dosya yazılamadı.")
                    cikis.write(SIHIR.toByteArray()); cikis.write(tuz); cikis.write(taban)
                    ZipOutputStream(ParcaYazici(cikis, k, taban)).use { z ->
                        z.putNextEntry(ZipEntry("dogrula")); z.write("asistan".toByteArray()); z.closeEntry()
                        z.putNextEntry(ZipEntry("prefs.json")); z.write(tercihler(c).toByteArray()); z.closeEntry()
                        for (kl in VERI_KLASORLERI) {
                            val d = File(c.filesDir, kl)
                            if (!d.exists()) continue
                            d.walkTopDown().filter { it.isFile }.forEach { f ->
                                if (iptal) throw java.util.concurrent.CancellationException()
                                z.putNextEntry(ZipEntry(kl + "/" + f.relativeTo(d).path.replace('\\', '/')))
                                f.inputStream().use { it.copyTo(z) }
                                z.closeEntry()
                            }
                        }
                    }
                }
                if (modeller) {
                    val md = hedef.findFile("modeller") ?: hedef.createDirectory("modeller") ?: throw IllegalStateException("Modeller klasörü oluşturulamadı.")
                    val liste = ModelDeposu.klasor(c).listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
                    liste.forEachIndexed { i, f ->
                        if (iptal) throw java.util.concurrent.CancellationException()
                        val var_ = md.findFile(f.name)
                        if (var_ != null && var_.length() == f.length()) return@forEachIndexed
                        var_?.delete()
                        val hf = md.createFile("application/octet-stream", f.name) ?: throw IllegalStateException("${f.name} oluşturulamadı.")
                        olusanlar.add(hf)
                        kopyala(c, f, hf.uri, "Model ${i + 1}/${liste.size} kopyalanıyor")
                        olusanlar.remove(hf)
                    }
                }
                sonuc = "Yedek hazır: ${hedef.name ?: KLASOR} klasörü."
            } catch (e: java.util.concurrent.CancellationException) {
                olusanlar.forEach { runCatching { it.delete() } }
                sonuc = "Yedekleme durduruldu; yarım dosyalar silindi."
            } catch (e: Exception) {
                olusanlar.forEach { runCatching { it.delete() } }
                UygulamaLog.kaydet(c, "Yedekleme", e)
                sonuc = "Yedekleme başarısız: " + (e.message ?: e.javaClass.simpleName)
            } finally {
                calisiyor = false; durum = ""
            }
        }
    }

    private fun kopyala(c: Context, f: File, hedef: Uri, etiket: String) {
        val toplam = f.length().coerceAtLeast(1)
        f.inputStream().use { gi ->
            (c.contentResolver.openOutputStream(hedef, "wt") ?: throw IllegalStateException("Yazılamadı.")).use { co ->
                val b = ByteArray(256 * 1024); var top = 0L; var son = 0L
                while (true) {
                    if (iptal) throw java.util.concurrent.CancellationException()
                    val r = gi.read(b); if (r < 0) break
                    co.write(b, 0, r); top += r
                    if (top - son > 8 * 1024 * 1024) { son = top; durum = "$etiket · %${(top * 100 / toplam)}" }
                }
            }
        }
    }

    private fun tercihler(c: Context): String {
        val sp = c.getSharedPreferences("edith", Context.MODE_PRIVATE)
        val o = JSONObject()
        for ((k, v) in sp.all) {
            val j = JSONObject()
            when (v) {
                is String -> j.put("t", "s").put("v", v)
                is Boolean -> j.put("t", "b").put("v", v)
                is Int -> j.put("t", "i").put("v", v)
                is Long -> j.put("t", "l").put("v", v)
                is Float -> j.put("t", "f").put("v", v.toDouble())
                is Set<*> -> j.put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> continue
            }
            o.put(k, j)
        }
        return o.toString()
    }

    // ───────────── Geri yükle ─────────────

    fun geriYukle(c: Context, agac: Uri, sifre: String, veri: Boolean, modeller: Boolean, bitti: () -> Unit) {
        if (calisiyor) return
        calisiyor = true; iptal = false; sonuc = null; durum = "Hazırlanıyor…"
        is_ = kapsam.launch {
            var basari = false
            try {
                val kok = DocumentFile.fromTreeUri(c, agac) ?: throw IllegalStateException("Klasör açılamadı.")
                val kl = yedekKlasoru(kok)
                if (modeller) {
                    val md = kl.findFile("modeller")
                    val liste = md?.listFiles()?.filter { it.isFile }.orEmpty()
                    liste.forEachIndexed { i, df ->
                        if (iptal) throw java.util.concurrent.CancellationException()
                        val ad = df.name ?: return@forEachIndexed
                        val hedef = ModelDeposu.dosya(c, ad)
                        if (hedef.exists() && hedef.length() == df.length()) return@forEachIndexed
                        val gecici = File(hedef.path + ".yedek")
                        try {
                            val toplam = df.length().coerceAtLeast(1)
                            (c.contentResolver.openInputStream(df.uri) ?: throw IllegalStateException("$ad okunamadı.")).use { gi ->
                                gecici.outputStream().use { co ->
                                    val b = ByteArray(256 * 1024); var top = 0L; var son = 0L
                                    while (true) {
                                        if (iptal) throw java.util.concurrent.CancellationException()
                                        val r = gi.read(b); if (r < 0) break
                                        co.write(b, 0, r); top += r
                                        if (top - son > 8 * 1024 * 1024) { son = top; durum = "Model ${i + 1}/${liste.size} geri yükleniyor · %${top * 100 / toplam}" }
                                    }
                                }
                            }
                            gecici.renameTo(hedef)
                        } finally { if (gecici.exists()) gecici.delete() }
                    }
                }
                if (veri) {
                    durum = "Ayarlar ve sohbetler çözülüyor…"
                    val df = kl.findFile(DOSYA) ?: kl.listFiles().firstOrNull { it.name?.endsWith(".asistanyedek") == true }
                        ?: throw IllegalStateException("Bu klasörde yedek dosyası yok.")
                    val gi = c.contentResolver.openInputStream(df.uri) ?: throw IllegalStateException("Yedek okunamadı.")
                    gi.use { g ->
                        val baslik = ByteArray(SIHIR.length).also { var o = 0; while (o < it.size) { val r = g.read(it, o, it.size - o); if (r < 0) throw SifreHatasi(); o += r } }
                        if (String(baslik) != SIHIR) throw IllegalStateException("Bu bir yedek dosyası değil.")
                        val tuz = ByteArray(16).also { var o = 0; while (o < 16) { val r = g.read(it, o, 16 - o); if (r < 0) throw SifreHatasi(); o += r } }
                        val taban = ByteArray(8).also { var o = 0; while (o < 8) { val r = g.read(it, o, 8 - o); if (r < 0) throw SifreHatasi(); o += r } }
                        val k = anahtar(sifre, tuz)
                        val z = ZipInputStream(ParcaOkuyucu(g, k, taban))
                        var e = z.nextEntry
                        if (e == null || e.name != "dogrula") throw SifreHatasi()
                        z.readBytes()
                        val temiz = mutableSetOf<String>()
                        var prefs: String? = null
                        val gecici = File(c.cacheDir, "geri_yukle").also { it.deleteRecursively(); it.mkdirs() }
                        e = z.nextEntry
                        while (e != null) {
                            if (iptal) throw java.util.concurrent.CancellationException()
                            if (e.name == "prefs.json") prefs = String(z.readBytes())
                            else {
                                val hedef = File(gecici, e.name)
                                if (!hedef.canonicalPath.startsWith(gecici.canonicalPath + File.separator)) throw SifreHatasi()
                                hedef.parentFile?.mkdirs()
                                hedef.outputStream().use { z.copyTo(it) }
                            }
                            e = z.nextEntry
                        }
                        // Her şey sorunsuz çözüldü: şimdi yerine yaz
                        for (kl2 in VERI_KLASORLERI) {
                            val kaynak = File(gecici, kl2)
                            if (!kaynak.exists()) continue
                            val hedefKl = File(c.filesDir, kl2)
                            hedefKl.deleteRecursively()
                            kaynak.copyRecursively(hedefKl, overwrite = true)
                        }
                        gecici.deleteRecursively()
                        prefs?.let { tercihleriYaz(c, it) }
                    }
                }
                basari = true
                sonuc = "Geri yükleme tamamlandı."
            } catch (e: java.util.concurrent.CancellationException) {
                sonuc = "Geri yükleme durduruldu."
            } catch (e: SifreHatasi) {
                sonuc = e.message
            } catch (e: Exception) {
                UygulamaLog.kaydet(c, "Geri yükleme", e)
                sonuc = "Geri yükleme başarısız: " + (e.message ?: e.javaClass.simpleName)
            } finally {
                calisiyor = false; durum = ""
            }
            if (basari && veri) bitti()
        }
    }

    private fun tercihleriYaz(c: Context, json: String) {
        val o = JSONObject(json)
        val e = c.getSharedPreferences("edith", Context.MODE_PRIVATE).edit().clear()
        for (k in o.keys()) {
            val j = o.getJSONObject(k)
            when (j.getString("t")) {
                "s" -> e.putString(k, j.getString("v"))
                "b" -> e.putBoolean(k, j.getBoolean("v"))
                "i" -> e.putInt(k, j.getInt("v"))
                "l" -> e.putLong(k, j.getLong("v"))
                "f" -> e.putFloat(k, j.getDouble("v").toFloat())
                "set" -> { val a = j.getJSONArray("v"); e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        e.commit()
    }

    /** Geri yüklemeden sonra uygulamayı baştan başlatır (ayarlar ve sohbetler yeniden okunsun). */
    fun yenidenBaslat(c: Context) {
        val i = c.packageManager.getLaunchIntentForPackage(c.packageName)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK) ?: return
        c.startActivity(i)
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
