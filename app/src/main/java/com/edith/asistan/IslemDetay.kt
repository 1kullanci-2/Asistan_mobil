package com.edith.asistan

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class Kaynak(val baslik: String, val adres: String)

/** Bir işlemin (web araması, MCP aracı, telefon komutu) ayrıntısı: girdi, dönen sonuç ve varsa kaynak adresleri. */
data class Detay(val ad: String, val girdi: String, val sonuc: String, val kaynaklar: List<Kaynak> = emptyList())

/**
 * İşlem ayrıntıları sohbet dosyasını şişirmesin diye sohbet başına ayrı bir dosyada tutulur
 * (filesDir/detaylar/<sohbet>.json). Mesaj yalnızca kısa bir [Mesaj.detayId] taşır. Cevap sürerken ayrıntılar
 * bellekte durur, cevap bitince dosyaya yazılır. Dosyada en yeni 150 kayıt saklanır.
 */
object IslemDetay {
    private const val TAVAN = 150
    private val bellek = ConcurrentHashMap<String, MutableList<Detay>>()

    private fun dosya(c: Context, sohbet: String) =
        File(File(c.filesDir, "detaylar").also { it.mkdirs() }, "$sohbet.json")

    fun ekle(detayId: String, d: Detay) {
        bellek.getOrPut(detayId) { java.util.Collections.synchronizedList(mutableListOf()) }.add(
            d.copy(girdi = d.girdi.take(800), sonuc = d.sonuc.take(1500))
        )
    }

    @Synchronized
    fun kaydet(c: Context, sohbet: String, detayId: String) {
        val liste = bellek[detayId]?.toList() ?: return
        if (sohbet.isBlank()) return
        val f = dosya(c, sohbet)
        val eski = runCatching { JSONArray(f.readText()) }.getOrDefault(JSONArray())
        val yeni = JSONArray()
        for (i in 0 until eski.length()) {
            val o = eski.getJSONObject(i)
            if (o.optString("id") != detayId) yeni.put(o)
        }
        val l = JSONArray()
        liste.forEach { d ->
            l.put(
                JSONObject().put("a", d.ad).put("g", d.girdi).put("s", d.sonuc)
                    .put("k", JSONArray(d.kaynaklar.map { JSONObject().put("b", it.baslik).put("u", it.adres) }))
            )
        }
        yeni.put(JSONObject().put("id", detayId).put("l", l))
        val son = JSONArray()
        for (i in maxOf(0, yeni.length() - TAVAN) until yeni.length()) son.put(yeni.getJSONObject(i))
        val gecici = File(f.parentFile, "${f.name}.tmp")
        gecici.writeText(son.toString())
        gecici.renameTo(f)
        bellek.remove(detayId)
    }

    fun al(c: Context, sohbet: String, detayId: String): List<Detay> {
        bellek[detayId]?.let { return it.toList() }
        if (sohbet.isBlank() || detayId.isBlank()) return emptyList()
        try {
            val a = JSONArray(dosya(c, sohbet).readText())
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                if (o.optString("id") != detayId) continue
                val l = o.getJSONArray("l")
                val sonuc = ArrayList<Detay>()
                for (n in 0 until l.length()) {
                    val j = l.getJSONObject(n)
                    val k = j.optJSONArray("k") ?: JSONArray()
                    val kay = ArrayList<Kaynak>()
                    for (m in 0 until k.length()) kay.add(Kaynak(k.getJSONObject(m).optString("b"), k.getJSONObject(m).optString("u")))
                    sonuc.add(Detay(j.optString("a"), j.optString("g"), j.optString("s"), kay))
                }
                return sonuc
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return emptyList()
    }

    fun sil(c: Context, sohbet: String) {
        runCatching { dosya(c, sohbet).delete() }
    }
}
