package com.edith.asistan

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Telefonda saklanan bir sohbet. [ozet], ilk [ozetKapsam] mesajın (notlar hariç) özetidir. */
class SohbetKaydi(
    val id: String,
    var baslik: String,
    var guncelleme: Long,
    var ozet: String = "",
    var ozetKapsam: Int = 0,
    val mesajlar: MutableList<Mesaj> = mutableListOf(),
    var model: String = ""      // "servis|model"; boşsa varsayılan seçim
)

data class SohbetBaslik(val id: String, val baslik: String, val guncelleme: Long)

/** Sohbetleri uygulamaya özel alanda JSON dosyaları olarak saklar (her sohbet ayrı dosya). */
object Depo {
    private fun klasor(c: Context) = File(c.filesDir, "sohbetler").also { it.mkdirs() }

    fun json(k: SohbetKaydi): String {
        val m = JSONArray()
        k.mesajlar.forEach {
            m.put(
                JSONObject().put("k", it.kullanici).put("m", it.metin).put("a", JSONArray(it.araclar)).put("n", it.not).put("d", it.detayId)
                    .put("s", it.sarki?.let { x -> JSONObject().put("b", x.baslik).put("a", x.sanatci).put("k", x.kapak).put("d", x.durum) } ?: JSONObject.NULL)
                    .put("wt", it.waTur).put("wm", it.waMetin)
                    .put("e", JSONArray(it.ekler.map { x -> JSONObject().put("i", x.id).put("y", x.yol).put("a", x.ad).put("m", x.mime).put("t", x.tur) }))
                    .put("q", JSONArray(it.sira.map { x -> JSONObject().put("i", x.id).put("b", x.baslik).put("a", x.sanatci).put("k", x.kapak) }))
                    .put("c", JSONArray(it.kisiler.map { x -> JSONObject().put("a", x.ad).put("n", x.numara).put("e", x.etiket).put("f", x.foto).put("i", x.kisiId) }))
            )
        }
        return JSONObject().put("id", k.id).put("baslik", k.baslik).put("guncelleme", k.guncelleme)
            .put("model", k.model).put("ozet", k.ozet).put("kapsam", k.ozetKapsam).put("mesajlar", m).toString()
    }

    @Synchronized
    fun yaz(c: Context, id: String, icerik: String) {
        val gecici = File(klasor(c), "$id.tmp")
        gecici.writeText(icerik)
        gecici.renameTo(File(klasor(c), "$id.json"))
    }

    @Synchronized
    fun sil(c: Context, id: String) {
        File(klasor(c), "$id.json").delete()
        IslemDetay.sil(c, id)
    }

    @Synchronized
    fun yukle(c: Context): List<SohbetKaydi> =
        klasor(c).listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                val dizi = o.optJSONArray("mesajlar") ?: JSONArray()
                val liste = (0 until dizi.length()).map {
                    val j = dizi.getJSONObject(it)
                    val a = j.optJSONArray("a") ?: JSONArray()
                    val cd = j.optJSONArray("c") ?: JSONArray()
                    val qd = j.optJSONArray("q") ?: JSONArray()
                    val ed = j.optJSONArray("e") ?: JSONArray()
                    Mesaj(
                        j.getBoolean("k"), j.getString("m"), (0 until a.length()).map { i -> a.getString(i) }, j.optBoolean("n"),
                        j.optString("d"),
                        (0 until cd.length()).map { i -> cd.getJSONObject(i).let { x -> Kisi(x.optString("a"), x.optString("n"), x.optString("e"), x.optString("f"), x.optLong("i")) } },
                        j.optJSONObject("s")?.let { x -> Sarki(x.optString("b"), x.optString("a"), x.optString("k"), x.optString("d")) },
                        (0 until qd.length()).map { i -> qd.getJSONObject(i).let { x -> SiraSarki(x.optLong("i"), x.optString("b"), x.optString("a"), x.optString("k")) } },
                        (0 until ed.length()).map { i -> ed.getJSONObject(i).let { x -> Ek(x.optString("i"), x.optString("y"), x.optString("a"), x.optString("m"), x.optString("t")) } },
                        j.optString("wt"), j.optString("wm")
                    )
                }.toMutableList()
                SohbetKaydi(
                    o.getString("id"), o.optString("baslik", "Sohbet"), o.optLong("guncelleme"),
                    o.optString("ozet"), o.optInt("kapsam"), liste, o.optString("model")
                )
            }.getOrNull()
        }
}

/** Modele gidecek geçmişi hazırlar: eski kısım özet, yakın kısım olduğu gibi (kısaltılmış). */
object Baglam {
    private const val YAKIN = 8
    private const val TAVAN = 14

    private fun kisalt(s: String, n: Int) = if (s.length <= n) s else s.take(n) + "…"

    private fun mekanik(l: List<Mesaj>) = l.joinToString("\n") {
        (if (it.kullanici) "K: " else "A: ") + kisalt(it.metin.replace('\n', ' '), 140)
    }

    /** @return özet metni ve modele verilecek mesajlar (hep kullanıcı mesajıyla başlar). */
    fun hazirla(k: SohbetKaydi, tum: List<Mesaj>): Pair<String, List<Mesaj>> {
        val kapsam = k.ozetKapsam.coerceIn(0, tum.size)
        var yakin = tum.drop(kapsam)
        var ozet = k.ozet
        if (yakin.size > TAVAN) {   // özet henüz yetişmedi: fazlayı ağ kullanmadan sıkıştır
            val fazla = yakin.dropLast(YAKIN)
            yakin = yakin.takeLast(YAKIN)
            ozet = (ozet + "\n" + mekanik(fazla)).trim().takeLast(3500)
        }
        yakin = yakin.map { it.copy(metin = kisalt(it.metin, if (it.kullanici) 500 else 700), araclar = emptyList()) }
        while (yakin.isNotEmpty() && !yakin.first().kullanici) yakin = yakin.drop(1)
        return ozet to yakin
    }
}
