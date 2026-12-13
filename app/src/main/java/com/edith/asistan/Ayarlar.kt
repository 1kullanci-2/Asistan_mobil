package com.edith.asistan

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Baglanti(
    val id: String = UUID.randomUUID().toString().take(8),
    val ad: String,
    val url: String,
    val baslik: String = "",
    val acik: Boolean = true,
    val kapaliAraclar: List<String> = emptyList(),
    /** Araç başına izin: "her" (her zaman izin ver), "sor" (her seferinde sor), "yok" (kullanma). Yazılmamışsa "sor". */
    val izinler: Map<String, String> = emptyMap(),
    /** Özel resim dosyası (filesDir'e göre yol); boşsa sitenin simgesi ya da baş harf. */
    val resim: String = ""
) {
    fun izin(arac: String): String {
        val i = izinler[arac] ?: if (arac in kapaliAraclar) "yok" else "sor"
        return if (i == "her" && silmeAraci(arac)) "sor" else i   // silme araçları "her zaman" olamaz
    }
    fun izinVer(arac: String, deger: String) = copy(izinler = izinler + (arac to deger), kapaliAraclar = kapaliAraclar - arac)
}

/** Adında "sil" geçen (silme işlemi yapan) araçlar için "Her zaman izin ver" seçilemez. */
fun silmeAraci(ad: String) = "sil" in ad.lowercase().split("_", "-", " ")

/** Ayarlar yalnızca bu telefonda saklanır (uygulamaya özel alan), repoya gitmez. Varsayılanlar PC sürümüyle aynıdır. */
class Ayarlar(ctx: Context) {
    private val sp = ctx.getSharedPreferences("edith", Context.MODE_PRIVATE)

    private fun oku(k: String, v: String = "") = sp.getString(k, v) ?: v
    private fun yaz(k: String, v: String) = sp.edit().putString(k, v.trim()).apply()
    private fun bool(k: String, v: Boolean) = sp.getBoolean(k, v)
    private fun bool(k: String, v: Boolean, y: Boolean) = sp.edit().putBoolean(k, y).apply()
    private fun sayi(k: String, v: Float) = sp.getFloat(k, v)

    /** Hugging Face erişim anahtarı (lisans onayı gereken modeller için). */
    var hfToken: String
        get() = oku("hf_token")
        set(v) = yaz("hf_token", v)
    // ── Yapay zeka
    var apiKey: String
        get() = oku("api_key")
        set(v) = yaz("api_key", v)
    // ── Yapay zekâ servisleri: her serviste kullanıcının seçtiği (en fazla 2) model; sohbetten sohbete seçilir
    fun servisAnahtar(servis: String): String =
        if (servis == "gemini") apiKey else oku("api_$servis")

    fun servisAnahtar(servis: String, deger: String) {
        if (servis == "gemini") apiKey = deger else yaz("api_$servis", deger)
    }

    /** Servisin seçili modelleri; ilki "en hızlı"/öncelikli sayılır. */
    fun servisModelleri(servis: String): List<String> {
        val varsayilan = when (servis) {
            "gemini" -> "gemini-flash-lite-latest,gemini-flash-latest"
            "groq" -> "openai/gpt-oss-120b"
            "cerebras" -> "zai-glm-4.7"
            "mistral" -> "mistral-small-latest"
            else -> ""
        }
        return oku("modeller_$servis", varsayilan).split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun servisModelleri(servis: String, liste: List<String>) =
        yaz("modeller_$servis", liste.filter { it.isNotBlank() }.distinct().joinToString(","))

    /** Yeni sohbetlerin başlangıç seçimi: Gemini'nin en hızlısı (anahtar yoksa anahtarı olan ilk servis). */
    var varsayilanServis: String
        get() = oku("varsayilan_servis")
        set(v) = yaz("varsayilan_servis", v)
    var varsayilanModel: String
        get() = oku("varsayilan_model")
        set(v) = yaz("varsayilan_model", v)

    /** Servisin seçili modellerini varsayılana (ilk kurulumdaki haline) döndürür. */
    fun servisSifirla(servis: String) {
        sp.edit().remove("modeller_$servis").apply()
        if (varsayilanServis == servis) { varsayilanServis = ""; varsayilanModel = "" }
    }

    fun varsayilanSecim(): String {
        val vs = varsayilanServis
        if (vs.isNotBlank() && servisAnahtar(vs).isNotBlank() && varsayilanModel in servisModelleri(vs)) return "$vs|$varsayilanModel"
        val servis = YAPAY_ZEKA_SERVISLER.firstOrNull { servisAnahtar(it).isNotBlank() } ?: "gemini"
        val model = servisModelleri(servis).firstOrNull() ?: ""
        return "$servis|$model"
    }

    // ── Ses
    var siraylaDene: Boolean
        get() = bool("sirayla_dene", true)
        set(v) = bool("sirayla_dene", true, v)
    var sadeceSesliKomutta: Boolean
        get() = bool("sadece_sesli", false)
        set(v) = bool("sadece_sesli", false, v)
    var motorSirasi: List<String>
        get() {
            val kayitli = oku("motor_sirasi", "gemini,elevenlabs").split(",").filter { it in MOTORLAR }
            return kayitli + MOTORLAR.filter { it !in kayitli }
        }
        set(v) = yaz("motor_sirasi", v.joinToString(","))
    fun motorAktif(m: String) = bool("motor_aktif_$m", true)
    fun motorAktif(m: String, v: Boolean) = bool("motor_aktif_$m", true, v)

    var geminiSes: String
        get() = oku("gemini_ses", "Kore")
        set(v) = yaz("gemini_ses", v)
    var elevenKey: String
        get() = oku("eleven_key")
        set(v) = yaz("eleven_key", v)
    var elevenSes: String
        get() = oku("eleven_ses")
        set(v) = yaz("eleven_ses", v)
    var elevenSesAdi: String
        get() = oku("eleven_ses_adi")
        set(v) = yaz("eleven_ses_adi", v)
    var elevenModel: String
        get() = oku("eleven_model", "eleven_flash_v2_5").ifBlank { "eleven_flash_v2_5" }
        set(v) = yaz("eleven_model", v)
    var elevenKararlilik: Float
        get() = sayi("eleven_kararlilik", 0.5f)
        set(v) = sp.edit().putFloat("eleven_kararlilik", v).apply()
    var elevenBenzerlik: Float
        get() = sayi("eleven_benzerlik", 0.75f)
        set(v) = sp.edit().putFloat("eleven_benzerlik", v).apply()

    // ── Uyandırma
    var cumleBasi: Boolean
        get() = bool("cumle_basi", true)
        set(v) = bool("cumle_basi", true, v)
    var sesleKes: Boolean
        get() = bool("sesle_kes", true)
        set(v) = bool("sesle_kes", true, v)
    var hoparlorModu: Boolean
        get() = bool("hoparlor_modu", true)
        set(v) = bool("hoparlor_modu", true, v)

    fun ogrenilen(kelime: String): List<String> = runCatching {
        val a = JSONObject(oku("ogrenilen", "{}")).optJSONArray(kelime) ?: JSONArray()
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    fun ogrenilen(kelime: String, liste: List<String>) {
        val o = runCatching { JSONObject(oku("ogrenilen", "{}")) }.getOrDefault(JSONObject())
        o.put(kelime, JSONArray(liste))
        sp.edit().putString("ogrenilen", o.toString()).apply()
    }

    // ── Mikrofon
    var soruSorunca: Boolean
        get() = bool("soru_sorunca_mik", true)
        set(v) = bool("soru_sorunca_mik", true, v)
    var herCevapta: Boolean
        get() = bool("her_cevapta_mik", false)
        set(v) = bool("her_cevapta_mik", false, v)
    var titresim: Boolean
        get() = bool("titresim", false)
        set(v) = bool("titresim", false, v)
    var takipZamanAsimi: Float
        get() = sayi("takip_zaman_asimi", 8f)
        set(v) = sp.edit().putFloat("takip_zaman_asimi", v).apply()
    var sessizlikSuresi: Float
        get() = sayi("sessizlik_suresi", 1.2f)
        set(v) = sp.edit().putFloat("sessizlik_suresi", v).apply()

    // ── Sürekli dinleme (arka planda "hey edit"; bildirim gösterir)
    var surekliDinleme: Boolean
        get() = bool("surekli_dinleme", false)
        set(v) = bool("surekli_dinleme", false, v)

    /** İlk kullanım açıklama panelleri (mikrofon / canlı konuşma) bir kez gösterilir. */
    var ipucuDikte: Boolean
        get() = bool("ipucu_dikte", false)
        set(v) = bool("ipucu_dikte", false, v)
    var ipucuCanli: Boolean
        get() = bool("ipucu_canli", false)
        set(v) = bool("ipucu_canli", false, v)

    /** Kurulum sihirbazında kullanıcının gördüğü adımlar (adım kimlikleri, virgülle). Yeni sürümlerde yalnızca görülmeyenler gösterilir. */
    var kurulumGorulen: Set<String>
        get() = (sp.getString("kurulum_gorulen", "") ?: "").split(",").filter { it.isNotBlank() }.toSet()
        set(v) = sp.edit().putString("kurulum_gorulen", v.joinToString(",")).apply()
    var kurulumGocu: Boolean
        get() = bool("kurulum_gocu", false)
        set(v) = bool("kurulum_gocu", false, v)

    var telefonKomutlari: Boolean
        get() = bool("telefon_komutlari", true)
        set(v) = bool("telefon_komutlari", true, v)
    var komutFener: Boolean
        get() = bool("komut_fener", true)
        set(v) = bool("komut_fener", true, v)
    var komutAra: Boolean
        get() = bool("komut_ara", true)
        set(v) = bool("komut_ara", true, v)
    var komutBaslat: Boolean
        get() = bool("komut_baslat", true)
        set(v) = bool("komut_baslat", true, v)
    var komutDurdur: Boolean
        get() = bool("komut_durdur", true)
        set(v) = bool("komut_durdur", true, v)
    var komutSonraki: Boolean
        get() = bool("komut_sonraki", true)
        set(v) = bool("komut_sonraki", true, v)
    var komutOnceki: Boolean
        get() = bool("komut_onceki", true)
        set(v) = bool("komut_onceki", true, v)
    /** Seçili renk teması (Palet.kod). */
    var tema: String
        get() = oku("tema", "gul")
        set(v) { sp.edit().putString("tema", v).apply() }
    fun taslakOku(id: String): String = oku("taslak_$id")
    fun taslakYaz(id: String, v: String) { sp.edit().apply { if (v.isBlank()) remove("taslak_$id") else putString("taslak_$id", v) }.apply() }
    /** Görünüm kipi: "aydinlik", "karanlik" ya da "sistem". */
    var gorunum: String
        get() = oku("gorunum", "aydinlik")
        set(v) { sp.edit().putString("gorunum", v).apply() }
    var komutWhatsapp: Boolean
        get() = bool("komut_whatsapp", true)
        set(v) = bool("komut_whatsapp", true, v)
    var komutWhatsappArama: Boolean
        get() = bool("komut_whatsapp_arama", true)
        set(v) = bool("komut_whatsapp_arama", true, v)
    var komutSira: Boolean
        get() = bool("komut_sira", true)
        set(v) = bool("komut_sira", true, v)
    /** Asistanın kullanıcıya hitap şekli (örn. "Efendim"); boşsa özel bir hitap kullanılmaz. */
    var hitap: String
        get() = oku("hitap")
        set(v) { sp.edit().putString("hitap", v.trim()).apply() }
    /** İnternet varken komutlar da yapay zekaya gider; yanlış duyulan sözcükleri model toparlar. */
    var komutYZ: Boolean
        get() = bool("komut_yz", true)
        set(v) = bool("komut_yz", true, v)
    var otomatikArama: Boolean
        get() = bool("otomatik_arama", false)
        set(v) = bool("otomatik_arama", false, v)

    /** Güncelleme paneli bu sürüm için bir kez gösterilir. */
    var duyurulanSurum: String
        get() = sp.getString("duyurulan_surum", "") ?: ""
        set(v) = sp.edit().putString("duyurulan_surum", v).apply()

    // ── Kurulum ve pil
    var kurulumTamam: Boolean
        get() = bool("kurulum_tamam", false)
        set(v) = bool("kurulum_tamam", false, v)
    /** Sessizlikte Vosk'a ses göndermez (pil tasarrufu); konuşma başlayınca otomatik uyanır. */
    var sessizlikKapisi: Boolean
        get() = bool("sessizlik_kapisi", true)
        set(v) = bool("sessizlik_kapisi", true, v)

    // ── Panel
    var panelGoster: Boolean
        get() = bool("panel_goster", true)
        set(v) = bool("panel_goster", true, v)

    /** Varsayılan Asistan panelinin açılış girişi: "sesli" ya da "metin". */
    var panelGiris: String
        get() = oku("panel_giris", "sesli")
        set(v) { sp.edit().putString("panel_giris", v).apply() }

    /** Panel tasarımı: "edition" (arka plansız küre) ya da "klasik" (krem kapsül). */
    var panelTasarim: String
        get() = oku("panel_tasarim", "edition")
        set(v) { sp.edit().putString("panel_tasarim", v).apply() }

    // ── Bağlantılar (MCP)
    var mcpSilmeOnayi: Boolean
        get() = bool("mcp_silme_onayi", true)
        set(v) = bool("mcp_silme_onayi", true, v)

    var baglantilar: List<Baglanti>
        get() = runCatching {
            if (!sp.contains("mcp2") && sp.contains("mcp")) { // 0.2 sürümünden taşıma
                val e = JSONArray(oku("mcp", "[]"))
                val yeni = (0 until e.length()).map {
                    val o = e.getJSONObject(it)
                    val t = o.optString("anahtar")
                    Baglanti(ad = o.getString("ad"), url = o.getString("url"),
                        baslik = if (t.isBlank()) "" else "Authorization: Bearer $t")
                }
                baglantilar = yeni
            }
            val a = JSONArray(oku("mcp2", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                val k = o.optJSONArray("kapali") ?: JSONArray()
                Baglanti(
                    o.getString("id"), o.getString("ad"), o.getString("url"), o.optString("baslik"),
                    o.optBoolean("acik", true), (0 until k.length()).map { i -> k.getString(i) },
                    (o.optJSONObject("izin") ?: JSONObject()).let { j -> j.keys().asSequence().associateWith { n -> j.getString(n) } },
                    o.optString("resim")
                )
            }
        }.getOrDefault(emptyList())
        set(l) {
            val a = JSONArray()
            l.forEach {
                a.put(
                    JSONObject().put("id", it.id).put("ad", it.ad).put("url", it.url).put("baslik", it.baslik)
                        .put("acik", it.acik).put("kapali", JSONArray(it.kapaliAraclar))
                        .put("izin", JSONObject(it.izinler)).put("resim", it.resim)
                )
            }
            sp.edit().putString("mcp2", a.toString()).apply()
        }

    companion object {
        val YAPAY_ZEKA_SERVISLER = listOf("gemini", "groq", "cerebras", "mistral")
        val YAPAY_ZEKA_AD = mapOf(
            "gemini" to "Google Gemini",
            "groq" to "Groq",
            "cerebras" to "Cerebras",
            "mistral" to "Mistral"
        )
        val MOTORLAR = listOf("gemini", "elevenlabs")
        val MOTOR_AD = mapOf("gemini" to "Gemini TTS", "elevenlabs" to "ElevenLabs")
    }
}
