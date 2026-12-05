package com.edith.asistan

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

/** Telefonun, izin gerektirmeyen ve hassas olmayan donanım bilgileri. */
class CihazBilgisi(
    val model: String, val android: String, val ramGb: Float, val bosGb: Float,
    val cekirdek: Int, val mimari: String, val islemci: String
) {
    companion object {
        fun oku(c: Context): CihazBilgisi {
            val bellek = ActivityManager.MemoryInfo().also { (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
            val bos = runCatching { StatFs(c.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
            val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.takeIf { it.isNotBlank() && it != "unknown" }.orEmpty() else ""
            return CihazBilgisi(
                "${Build.MANUFACTURER} ${Build.MODEL}".trim(), "Android ${Build.VERSION.RELEASE}",
                bellek.totalMem / 1_073_741_824f, bos / 1_073_741_824f,
                Runtime.getRuntime().availableProcessors(), Build.SUPPORTED_ABIS.firstOrNull().orEmpty(), soc
            )
        }
    }
}

/** Yerel modellerin kataloğu (LiteRT-LM .litertlm dosyaları). Boyutlar yaklaşıktır; istenen RAM rahat çalışma için bir tahmindir. */
class YerelModel(
    val ad: String, val aciklama: String, val boyutGb: Float, val ramGb: Float, val ozellikler: List<String>,
    val repo: String, val dosya: String, val kisitli: Boolean
) {
    val url get() = "https://huggingface.co/$repo/resolve/main/$dosya"
}

object YerelKatalog {
    val TUMU = listOf(
        YerelModel("Qwen 3.5 · 0,8 milyar", "Çok küçük ve hızlı; kısa sohbetler ve basit işler için.", 0.96f, 3f, listOf("Sohbet"),
            "litert-community/Qwen3.5-0.8B", "Qwen3.5-0.8B_int8.litertlm", false),
        YerelModel("Qwen 3.5 · 0,8 milyar · Fotoğraf", "Küçük model; fotoğrafı da anlar.", 1.3f, 4f, listOf("Sohbet", "Fotoğraf"),
            "litert-community/Qwen3.5-0.8B", "Qwen3.5-0.8B-VL_int8.litertlm", false),
        YerelModel("Qwen 3.5 · 2 milyar", "Daha tutarlı cevaplar; orta seviye telefonlar için.", 1.97f, 5f, listOf("Sohbet"),
            "litert-community/Qwen3.5-2B", "Qwen3.5-2B_int8.litertlm", false),
        YerelModel("Qwen 3.5 · 2 milyar · Fotoğraf", "Orta seviye model; fotoğrafı da anlar.", 3.15f, 6f, listOf("Sohbet", "Fotoğraf"),
            "litert-community/Qwen3.5-2B", "Qwen3.5-2B-VL_int8.litertlm", false),
        YerelModel("Gemma 3 · 1 milyar", "Küçük ve hızlı; eski telefonlar için iyi bir başlangıç.", 0.53f, 3f, listOf("Sohbet"),
            "litert-community/Gemma3-1B-IT", "gemma3-1b-it-int4.litertlm", true),
        YerelModel("Gemma 4 · E2B", "Daha tutarlı cevaplar; güçlü orta seviye telefonlar için.", 2.6f, 6f, listOf("Sohbet", "Fotoğraf"),
            "litert-community/gemma-4-E2B-it-litert-lm", "gemma-4-E2B-it.litertlm", false),
        YerelModel("Gemma 4 · E4B", "En yetenekli seçenek; üst seviye telefonlar için.", 3.65f, 8f, listOf("Sohbet", "Fotoğraf"),
            "litert-community/gemma-4-E4B-it-litert-lm", "gemma-4-E4B-it.litertlm", false)
    )

    /** 0 = uygun, 1 = yavaş olabilir, 2 = bu telefon için ağır */
    fun uygunluk(m: YerelModel, d: CihazBilgisi): Int = when {
        d.ramGb >= m.ramGb -> 0
        d.ramGb >= m.ramGb * 0.75f -> 1
        else -> 2
    }

    /** Telefona uygun ilk birkaç öneri: uygun olanların en yetenekli (en büyük) olanları; hiç yoksa en küçükler. */
    fun onerilen(d: CihazBilgisi): List<YerelModel> {
        val uygun = TUMU.filter { uygunluk(it, d) == 0 }.sortedByDescending { it.boyutGb }.take(5)
        return if (uygun.isNotEmpty()) uygun else TUMU.sortedBy { it.boyutGb }.take(2)
    }
}

private fun gb(v: Float) = String.format(Locale("tr"), "%.1f GB", v)

private fun mb(b: Long) = if (b >= 1_000_000_000L) String.format(Locale("tr"), "%.2f GB", b / 1e9) else "${b / 1_000_000} MB"

@Composable
fun SayfaYerelModel(geri: () -> Unit) {
    val ctx = Motor.ctx
    val a = Motor.ayarlar
    val d = remember { CihazBilgisi.oku(ctx) }
    var hepsi by remember { mutableStateOf(false) }
    var yenile by remember { mutableStateOf(0) }
    var token by remember { mutableStateOf(a.hfToken) }
    var adres by remember { mutableStateOf("") }
    var ileti by remember { mutableStateOf<String?>(null) }
    var aktarirken by remember { mutableStateOf(false) }
    val kapsam = androidx.compose.runtime.rememberCoroutineScope()
    val etkin = ModelIndirici.aktif
    // İndirme bitince dosya listesi yenilensin
    androidx.compose.runtime.LaunchedEffect(etkin) { yenile++ }
    val indirilenler = remember(yenile, etkin, aktarirken) { ModelDeposu.liste(ctx) }

    val dosyaSec = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) kapsam.launch(kotlinx.coroutines.Dispatchers.IO) {
            aktarirken = true
            ileti = null
            val ad = runCatching {
                ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: "model.litertlm"
            if (!ad.endsWith(".litertlm")) ileti = "Yalnızca .litertlm uzantılı model dosyaları desteklenir."
            else runCatching {
                val hedef = ModelDeposu.dosya(ctx, ad)
                ctx.contentResolver.openInputStream(uri)?.use { g -> java.io.FileOutputStream(hedef).use { c -> g.copyTo(c) } }
                ileti = "$ad içe aktarıldı."
            }.onFailure { ileti = "İçe aktarılamadı: ${it.message}" }
            aktarirken = false
        }
    }

    var anahtarPaneli by remember { mutableStateOf(false) }
    if (anahtarPaneli) androidx.compose.ui.window.Dialog(onDismissRequest = { anahtarPaneli = false }) {
        Column(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(Krem).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Hugging Face erişim anahtarı", color = MetinKoyu, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(
                "Yalnızca lisans onayı isteyen modeller (ör. Gemma 3) için gerekir. Anahtar hesabına bağlıdır, her model için ayrı almazsın; ama lisansı her modelde ayrıca kabul etmen gerekir. Anahtar yalnızca bu telefonda saklanır.",
                color = SolukKoyu, fontSize = 13.sp, lineHeight = 18.sp
            )
            Text("1. Hugging Face'e giriş yap, “Anahtar al” ile açılan sayfada Create new token de, türü Read (okuma) olsun.\n2. Çıkan hf_ ile başlayan anahtarı kopyala (yalnızca bir kez gösterilir) ve aşağı yapıştır.", color = SolukKoyu, fontSize = 13.sp, lineHeight = 18.sp)
            Alan(token, { token = it; a.hfToken = it.trim() }, "hf_…", gizli = true)
            Text(
                "Anahtar al",
                Modifier.clickable { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://huggingface.co/settings/tokens")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }.padding(vertical = 6.dp),
                color = Vurgu, fontSize = 14.sp, fontWeight = FontWeight.Medium
            )
            Dugme("Tamam", DugmeTuru.BIRINCIL, Modifier.fillMaxWidth()) { anahtarPaneli = false }
        }
    }
    SayfaCerceve("Yerel modeller", geri, sag = {
        Box(Modifier.padding(end = 6.dp).size(44.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (token.isNotBlank()) Vurgu else YuzeyAcik).clickable { anahtarPaneli = true }, contentAlignment = androidx.compose.ui.Alignment.Center) {
            Simge("anahtar", if (token.isNotBlank()) OnVurgu else MetinKrem, Modifier.size(22.dp))
        }
    }) {
        Bolum("Bu telefon", "Aşağıdaki bilgiler izin gerektirmez, yalnızca sana uygun modelleri seçmek için bu telefonda okunur; hiçbir yere gönderilmez.") {
            listOfNotNull(
                "Cihaz" to d.model, "Sistem" to d.android, "Bellek (RAM)" to gb(d.ramGb), "Boş depolama" to gb(d.bosGb),
                "İşlemci" to (if (d.islemci.isNotBlank()) d.islemci + " · " else "") + "${d.cekirdek} çekirdek · ${d.mimari}"
            ).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, color = SolukKoyu, fontSize = 14.sp)
                    Text(v, color = MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Bolum("Başka kaynak", "Hugging Face'teki bir .litertlm dosyasının bağlantısını yapıştırarak indir ya da telefondaki bir dosyayı içe aktar.") {
            Alan(adres, { adres = it }, "https://huggingface.co/…/model.litertlm")
            Dugme("Bağlantıdan indir", DugmeTuru.BIRINCIL, Modifier.fillMaxWidth()) {
                val u = ModelIndirici.duzelt(adres)
                val ad = u.substringBefore("?").substringAfterLast("/")
                when {
                    !u.startsWith("https://") -> ileti = "Geçerli bir https bağlantısı yapıştır."
                    !ad.endsWith(".litertlm") -> ileti = "Bağlantı bir .litertlm dosyasına gitmeli."
                    etkin != null -> ileti = "Önce sürmekte olan indirme bitmeli."
                    else -> { ileti = null; adres = ""; ModelIndirici.baslat(ctx, Indirme(ad, u, ad)) }
                }
            }
            Dugme(if (aktarirken) "İçe aktarılıyor…" else "Dosyadan içe aktar", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                if (!aktarirken) dosyaSec.launch(arrayOf("*/*"))
            }
            ileti?.let { Text(it, color = SolukKoyu, fontSize = 13.sp, lineHeight = 18.sp) }
        }
        val liste = if (hepsi) YerelKatalog.TUMU else YerelKatalog.onerilen(d)
        Bolum(
            if (hepsi) "Tüm modeller" else "Bu telefona önerilenler",
            "Hiçbir model kilitli değil; uyarılar yalnızca bilgi içindir. Boyutlar yaklaşıktır. Modelleri çalıştırma bir sonraki sürümde eklenecek."
        ) {
            liste.forEach { m ->
                val u = YerelKatalog.uygunluk(m, d)
                val yer = d.bosGb < m.boyutGb * 1.3f
                val var_ = ModelDeposu.dosya(ctx, m.dosya).exists()
                val durum = ModelIndirici.durum[m.dosya]
                val suruyor = etkin == m.dosya
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(m.ad, color = MetinKoyu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(m.aciklama, color = SolukKoyu, fontSize = 13.sp, lineHeight = 18.sp)
                    Text(
                        "≈ ${gb(m.boyutGb)} · ${m.ozellikler.joinToString(", ")} · en az ${m.ramGb.toInt()} GB RAM önerilir",
                        color = SolukKoyu, fontSize = 12.sp
                    )
                    val etiket = when (u) { 0 -> "Bu telefonda rahat çalışır"; 1 -> "Bu telefonda yavaş olabilir"; else -> "Bu telefon için ağır" } +
                        if (yer) " · boş yer az olabilir" else ""
                    Text(etiket, color = if (u == 0 && !yer) Yesil else if (u == 2) Hata else Vurgu, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    if (m.kisitli && !var_) {
                        Text("Bu model için Hugging Face'te lisansı kabul etmen ve sağ üstteki anahtar düğmesinden erişim anahtarı eklemen gerekir.", color = SolukKoyu, fontSize = 12.sp, lineHeight = 17.sp)
                        Text("Lisansı kabul et", Modifier.clickable { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://huggingface.co/${m.repo}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }.padding(vertical = 6.dp), color = Vurgu, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    when {
                        var_ -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("✓ İndirildi", color = Yesil, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Dugme("Sil", DugmeTuru.TEHLIKE) { YerelMotor.birak(); ModelDeposu.dosya(ctx, m.dosya).delete(); yenile++ }
                        }
                        suruyor || (durum != null && durum.duraklatildi) -> {
                            val dur = durum != null && durum.duraklatildi
                            val oran = if (durum != null && durum.toplam > 0) durum.indirilen.toFloat() / durum.toplam else 0f
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { oran },
                                        modifier = Modifier.weight(1f).height(12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)),
                                        color = Vurgu, trackColor = KremKoyu, gapSize = 0.dp, drawStopIndicator = {}
                                    )
                                    Yuvarlak(Modifier.size(30.dp), Vurgu, {
                                        if (dur) { ileti = null; ModelIndirici.baslat(ctx, Indirme(m.ad, m.url, m.dosya)) } else ModelIndirici.durdur(ctx, false)
                                    }) { Simge(if (dur) "ucgen" else "kare", OnVurgu, Modifier.size(15.dp)) }
                                    Yuvarlak(Modifier.size(30.dp), KremKoyu, {
                                        if (dur) ModelIndirici.temizle(ctx, m.dosya) else ModelIndirici.durdur(ctx, true)
                                    }) { Simge("carpi", MetinKoyu, Modifier.size(15.dp)) }
                                }
                                Text(
                                    (if (durum != null && durum.toplam > 0) "%${(oran * 100).toInt()} · ${mb(durum.indirilen)} / ${mb(durum.toplam)}" else "Başlıyor…") + (if (dur) " · duraklatıldı" else ""),
                                    color = SolukKoyu, fontSize = 12.sp
                                )
                            }
                        }
                        else -> {
                            if (durum != null && durum.hata.isNotBlank()) Text(durum.hata, color = Hata, fontSize = 12.sp, lineHeight = 17.sp)
                            Dugme(if (durum != null && durum.hata.isNotBlank()) "Yeniden dene" else "İndir", DugmeTuru.BIRINCIL, Modifier.fillMaxWidth()) {
                                if (etkin != null) ileti = "Önce sürmekte olan indirme bitmeli."
                                else if (m.kisitli && a.hfToken.isBlank()) ileti = "Önce sağ üstteki anahtar simgesinden Hugging Face anahtarını ekle."
                                else { ileti = null; ModelIndirici.baslat(ctx, Indirme(m.ad, m.url, m.dosya)) }
                            }
                        }
                    }
                }
            }
            Dugme(if (hepsi) "Yalnızca önerilenleri göster" else "Daha fazla göster", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) { hepsi = !hepsi }
            ileti?.let { Text(it, color = Hata, fontSize = 13.sp, lineHeight = 18.sp) }
            if (!Motor.izinBildirim && Build.VERSION.SDK_INT >= 33) Text("İndirme ilerlemesini bildirimde görmek için bildirim iznini ver (Ayarlar → Özellikler ve izinler).", color = SolukKoyu, fontSize = 12.sp, lineHeight = 17.sp)
        }
        if (indirilenler.isNotEmpty()) Bolum("İndirilen modeller", "Bu telefonda kayıtlı model dosyaları.") {
            indirilenler.forEach { f ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, color = MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(mb(f.length()), color = SolukKoyu, fontSize = 12.sp)
                    }
                    Dugme("Sil", DugmeTuru.TEHLIKE) { YerelMotor.birak(); f.delete(); yenile++ }
                }
            }
        }
    }
}
