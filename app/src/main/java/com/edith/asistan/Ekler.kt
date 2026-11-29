package com.edith.asistan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Mesaja eklenen dosya. [yol] uygulamanın kendi klasöründeki kopyadır; tür: "resim", "ses" ya da "dosya". */
data class Ek(val id: String, val yol: String, val ad: String, val mime: String, val tur: String) {
    val uzanti: String get() = ad.substringAfterLast('.', "").uppercase().take(5)
}

object Ekler {
    private const val EN_FAZLA_BAYT = 15L * 1024 * 1024
    private val metinUzantilari = setOf(
        "txt", "md", "csv", "json", "xml", "html", "htm", "css", "js", "ts", "kt", "java", "py", "c", "cpp", "h", "cs", "go", "rs",
        "sh", "yml", "yaml", "toml", "ini", "log", "sql", "gradle", "php", "rb", "swift", "tsv", "srt"
    )

    private fun klasor(c: Context) = File(c.filesDir, "ekler").also { it.mkdirs() }

    fun yeniDosya(c: Context, ad: String) = File(klasor(c), "${UUID.randomUUID().toString().take(8)}_$ad")

    private fun turBul(mime: String, ad: String): String = when {
        mime.startsWith("image/") -> "resim"
        mime.startsWith("audio/") -> "ses"
        ad.substringAfterLast('.', "").lowercase() in setOf("mp3", "wav", "m4a", "ogg", "aac", "flac", "opus") -> "ses"
        else -> "dosya"
    }

    private fun ad(c: Context, u: Uri): String =
        runCatching {
            c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "dosya"

    /** Seçilen içeriği uygulama klasörüne kopyalar; resimler 1600 px'e küçültülüp JPEG olur. */
    suspend fun kopyala(c: Context, u: Uri): Ek? = withContext(Dispatchers.IO) {
        try {
            val mime = c.contentResolver.getType(u).orEmpty()
            val adi = ad(c, u)
            val tur = turBul(mime, adi)
            if (tur == "resim") {
                val sinir = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, sinir) }
                var ornek = 1
                while (maxOf(sinir.outWidth, sinir.outHeight) / ornek > 3200) ornek *= 2
                val b = c.contentResolver.openInputStream(u)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ornek })
                } ?: return@withContext null
                val oran = 1600f / maxOf(b.width, b.height)
                val k = if (oran < 1f) Bitmap.createScaledBitmap(b, (b.width * oran).toInt().coerceAtLeast(1), (b.height * oran).toInt().coerceAtLeast(1), true) else b
                val d = yeniDosya(c, adi.substringBeforeLast('.') + ".jpg")
                d.outputStream().use { k.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                Ek(UUID.randomUUID().toString().take(8), d.absolutePath, d.name.substringAfter('_'), "image/jpeg", "resim")
            } else {
                val d = yeniDosya(c, adi)
                c.contentResolver.openInputStream(u)?.use { g -> d.outputStream().use { g.copyTo(it) } } ?: return@withContext null
                Ek(UUID.randomUUID().toString().take(8), d.absolutePath, adi, mime.ifBlank { "application/octet-stream" }, tur)
            }
        } catch (e: Exception) { null }
    }

    /** Kamera çıktısı gibi hazır bir resim dosyasından ek üretir. */
    fun resimEk(d: File) = Ek(UUID.randomUUID().toString().take(8), d.absolutePath, "foto.jpg", "image/jpeg", "resim")

    fun metinMi(e: Ek) = e.mime.startsWith("text/") || e.uzanti.lowercase() in metinUzantilari

    private fun b64(d: File) = Base64.encodeToString(d.readBytes(), Base64.NO_WRAP)

    /** Gemini "parts" dizisi: metin + resim/ses/pdf (satır içi veri) + metin dosyalarının içeriği. */
    fun geminiParcalar(mesaj: String, ekler: List<Ek>): JSONArray {
        val p = JSONArray()
        val ek = StringBuilder(mesaj)
        ekler.forEach { e ->
            val d = File(e.yol)
            if (!d.exists()) { ek.append("\n[Ek dosya bulunamadı: ${e.ad}]"); return@forEach }
            when {
                metinMi(e) -> ek.append("\n\n[Dosya: ${e.ad}]\n").append(d.readText().take(100_000))
                (e.tur == "resim" || e.tur == "ses" || e.mime == "application/pdf") && d.length() <= EN_FAZLA_BAYT ->
                    p.put(JSONObject().put("inline_data", JSONObject().put("mime_type", e.mime).put("data", b64(d))))
                else -> ek.append("\n[Ek dosya: ${e.ad} (${e.mime}) — içeriği okunamadı]")
            }
        }
        // metin parçası başa: model önce isteği görsün
        val son = JSONArray().put(JSONObject().put("text", ek.toString().ifBlank { "Bu ekleri incele." }))
        for (i in 0 until p.length()) son.put(p.get(i))
        return son
    }

    /** OpenAI uyumlu servisler için "content": yalnızca metinse düz string, resim varsa parça dizisi. */
    fun acikIcerik(mesaj: String, ekler: List<Ek>): Any {
        if (ekler.isEmpty()) return mesaj
        val metin = StringBuilder(mesaj)
        val resimler = JSONArray()
        ekler.forEach { e ->
            val d = File(e.yol)
            when {
                !d.exists() -> metin.append("\n[Ek dosya bulunamadı: ${e.ad}]")
                metinMi(e) -> metin.append("\n\n[Dosya: ${e.ad}]\n").append(d.readText().take(100_000))
                e.tur == "resim" && d.length() <= EN_FAZLA_BAYT ->
                    resimler.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:${e.mime};base64,${b64(d)}")))
                else -> metin.append("\n[Ek dosya: ${e.ad} (${e.mime}) — bu servis içeriği okuyamıyor]")
            }
        }
        if (resimler.length() == 0) return metin.toString().ifBlank { "Bu ekleri incele." }
        val a = JSONArray().put(JSONObject().put("type", "text").put("text", metin.toString().ifBlank { "Bu resimlere bak." }))
        for (i in 0 until resimler.length()) a.put(resimler.get(i))
        return a
    }
}
