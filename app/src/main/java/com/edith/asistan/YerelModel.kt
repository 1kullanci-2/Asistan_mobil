package com.edith.asistan

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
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

/** Yerel modellerin kataloğu. Boyutlar yaklaşıktır; istenen RAM, rahat çalışması için gereken bellektir. */
class YerelModel(val ad: String, val aciklama: String, val boyutGb: Float, val ramGb: Float, val ozellikler: List<String>)

object YerelKatalog {
    val TUMU = listOf(
        YerelModel("Qwen 2.5 · 0,5 milyar", "Çok küçük ve hızlı; kısa sohbetler ve basit işler için.", 0.5f, 3f, listOf("Sohbet")),
        YerelModel("Gemma 3 · 1 milyar", "Küçük ve dengeli; eski telefonlar için iyi bir başlangıç.", 0.6f, 3f, listOf("Sohbet")),
        YerelModel("Qwen 2.5 · 1,5 milyar", "Daha tutarlı cevaplar; orta seviye telefonlar için.", 1.6f, 4f, listOf("Sohbet")),
        YerelModel("Gemma 3n · E2B", "Fotoğrafı da anlar; güçlü orta seviye telefonlar için.", 3.0f, 6f, listOf("Sohbet", "Fotoğraf")),
        YerelModel("Gemma 3n · E4B", "En yetenekli seçeneklerden; üst seviye telefonlar için.", 4.2f, 8f, listOf("Sohbet", "Fotoğraf")),
        YerelModel("Phi-4 mini · 3,8 milyar", "Akıl yürütmede güçlü; üst seviye telefonlar için.", 2.6f, 8f, listOf("Sohbet"))
    )

    /** 0 = uygun, 1 = yavaş olabilir, 2 = bu telefon için ağır */
    fun uygunluk(m: YerelModel, d: CihazBilgisi): Int = when {
        d.ramGb >= m.ramGb -> 0
        d.ramGb >= m.ramGb * 0.75f -> 1
        else -> 2
    }

    /** Telefona uygun ilk birkaç öneri: uygun olanların en yetenekli (en büyük) olanları; hiç yoksa en küçükler. */
    fun onerilen(d: CihazBilgisi): List<YerelModel> {
        val uygun = TUMU.filter { uygunluk(it, d) == 0 }.sortedByDescending { it.boyutGb }.take(4)
        return if (uygun.isNotEmpty()) uygun else TUMU.sortedBy { it.boyutGb }.take(2)
    }
}

private fun gb(v: Float) = String.format(Locale("tr"), "%.1f GB", v)

@Composable
fun SayfaYerelModel(geri: () -> Unit) {
    val d = remember { CihazBilgisi.oku(Motor.ctx) }
    var hepsi by remember { mutableStateOf(false) }
    SayfaCerceve("Yerel modeller", geri) {
        Bolum("Bu telefon", "Aşağıdaki bilgiler izin gerektirmez, yalnızca modellerin sana uygun olanlarını seçmek için bu telefonda okunur; hiçbir yere gönderilmez.") {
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
        val liste = if (hepsi) YerelKatalog.TUMU else YerelKatalog.onerilen(d)
        Bolum(
            if (hepsi) "Tüm modeller" else "Bu telefona önerilenler",
            "Hiçbir model kilitli değil; uyarılar yalnızca bilgi içindir. Model indirme bir sonraki sürümde eklenecek. Boyutlar yaklaşıktır."
        ) {
            liste.forEach { m ->
                val u = YerelKatalog.uygunluk(m, d)
                val yer = d.bosGb < m.boyutGb * 1.3f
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
                }
            }
            Dugme(if (hepsi) "Yalnızca önerilenleri göster" else "Daha fazla göster", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) { hepsi = !hepsi }
        }
    }
}
