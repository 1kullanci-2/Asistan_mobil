package com.edith.asistan

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** Yapay zekanın ürettiği dosyalar: oluşturma, indirilenlere kaydetme, paylaşma. */
object Uretim {
    private fun temizAd(ad: String): String {
        val a = ad.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|]"), "_").trim().ifBlank { "dosya.txt" }
        return if (a.contains('.')) a else "$a.txt"
    }

    private fun mimeBul(ad: String): String = when (ad.substringAfterLast('.').lowercase()) {
        "pdf" -> "application/pdf"
        "html", "htm" -> "text/html"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "xml" -> "text/xml"
        "md", "txt", "log", "kt", "java", "py", "js", "ts", "css", "c", "cpp", "h", "cs", "go", "rs", "sh", "sql", "yml", "yaml" -> "text/plain"
        else -> "text/plain"
    }

    /** İçeriği uygulama klasörüne gerçek adıyla yazar (pdf ise metinden PDF üretir). */
    fun olustur(c: Context, adHam: String, icerik: String): Ek {
        val ad = temizAd(adHam)
        val klasor = File(File(c.filesDir, "ekler"), UUID.randomUUID().toString().take(8)).also { it.mkdirs() }
        val d = File(klasor, ad)
        if (ad.endsWith(".pdf", true)) pdfYaz(d, icerik) else d.writeText(icerik)
        return Ek(UUID.randomUUID().toString().take(8), d.absolutePath, ad, mimeBul(ad), "uretilen")
    }

    /** Basit biçimli metinden PDF: "# " / "## " başlık, "- " madde, boş satır paragraf arası. */
    private fun pdfYaz(hedef: File, metin: String) {
        val doc = PdfDocument()
        val gen = 595; val yuk = 842; val kenar = 48f
        var sayfa = doc.startPage(PdfDocument.PageInfo.Builder(gen, yuk, 1).create())
        var tuval = sayfa.canvas
        var no = 1
        var y = kenar
        fun yeniSayfa() {
            doc.finishPage(sayfa); no++
            sayfa = doc.startPage(PdfDocument.PageInfo.Builder(gen, yuk, no).create()); tuval = sayfa.canvas; y = kenar
        }
        val govde = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = 0xFF222222.toInt() }
        val baslik1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF111111.toInt() }
        val baslik2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 15f; typeface = Typeface.DEFAULT_BOLD; color = 0xFF111111.toInt() }
        val genislik = gen - 2 * kenar
        for (ham in metin.replace("\r", "").split("\n")) {
            var satir = ham
            var boya = govde
            var girinti = 0f
            when {
                satir.startsWith("## ") -> { satir = satir.removePrefix("## "); boya = baslik2; y += 6f }
                satir.startsWith("# ") -> { satir = satir.removePrefix("# "); boya = baslik1; y += 10f }
                satir.startsWith("- ") || satir.startsWith("* ") -> { satir = "• " + satir.drop(2); girinti = 8f }
            }
            satir = satir.replace("**", "").replace("`", "")
            val adim = boya.textSize * 1.4f
            if (satir.isBlank()) { y += adim * 0.6f; if (y > yuk - kenar) yeniSayfa(); continue }
            var kalan = satir
            while (kalan.isNotEmpty()) {
                val n = boya.breakText(kalan, true, genislik - girinti, null).coerceAtLeast(1)
                var kes = n
                if (n < kalan.length) { val b = kalan.lastIndexOf(' ', n); if (b > 0) kes = b }
                if (y + adim > yuk - kenar) yeniSayfa()
                tuval.drawText(kalan.substring(0, kes).trimEnd(), kenar + girinti, y + boya.textSize, boya)
                y += adim
                kalan = kalan.substring(kes).trimStart()
            }
        }
        doc.finishPage(sayfa)
        hedef.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    /** Dosyayı telefonun İndirilenler klasörüne kaydeder; başarılıysa true. */
    fun indir(c: Context, e: Ek): Boolean = try {
        val kaynak = File(e.yol)
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, e.ad)
                put(MediaStore.Downloads.MIME_TYPE, e.mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val u = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            c.contentResolver.openOutputStream(u)!!.use { o -> kaynak.inputStream().use { it.copyTo(o) } }
        } else {
            val k = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).also { it.mkdirs() }
            kaynak.copyTo(File(k, e.ad), overwrite = true)
        }
        true
    } catch (x: Exception) { false }

    fun paylas(c: Context, e: Ek) {
        val u = FileProvider.getUriForFile(c, c.packageName + ".dosya", File(e.yol))
        val i = Intent(Intent.ACTION_SEND).apply {
            type = e.mime; putExtra(Intent.EXTRA_STREAM, u); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        c.startActivity(Intent.createChooser(i, e.ad).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
