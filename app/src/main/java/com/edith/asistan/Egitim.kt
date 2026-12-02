package com.edith.asistan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tam ekran uyandırma cümlesi eğitimi: sırayla söylenir, duyulan yazı gösterilir, Devam/Geç ile ilerlenir. */
@Composable
fun EgitimEkrani() {
    BackHandler { Motor.egitimKapat() }
    val kelime = Motor.ogrenKelime ?: "hey edit"
    val toplam = Motor.OGREN_HEDEF
    val bitti = Motor.egitimOzet != null
    Column(
        Modifier.fillMaxSize().background(Visne).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Uyandırma cümlesini öğret", Modifier.weight(1f), color = SolukKrem, fontSize = 14.sp)
            Box(Modifier.size(40.dp).clip(CircleShape).background(Yuzey).clickable { Motor.egitimKapat() }, contentAlignment = Alignment.Center) {
                Simge("kapat", MetinKrem, Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(28.dp))
        // İlerleme noktaları
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(toplam) { i ->
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (i < Motor.egitimAdim || bitti) Krem else if (i == Motor.egitimAdim) Vurgu else Yuzey))
            }
        }
        Spacer(Modifier.height(28.dp))
        if (!bitti) {
            Text("“${kelime.replaceFirstChar { it.uppercase() }}” de", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 34.sp, textAlign = TextAlign.Center)
            Text("${Motor.egitimAdim + 1} / $toplam", color = SolukKrem, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.weight(1f))
            Text(
                if (Motor.egitimMetin.isBlank()) "Dinliyorum…" else "“${Motor.egitimMetin}”",
                color = if (Motor.egitimKesin) KremAcik else SolukKrem, fontSize = 24.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.weight(1f))
            Dalga(Modifier.fillMaxWidth().height(44.dp), zorla = true)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EgitimDugme("Geç", false, true, Modifier.weight(1f)) { Motor.egitimGec() }
                EgitimDugme("Devam", true, Motor.egitimKesin, Modifier.weight(1f)) { Motor.egitimDevam() }
            }
        } else {
            Spacer(Modifier.weight(1f))
            Simge("bilgi", Krem, Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text("Eğitim bitti", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
            Text(Motor.egitimOzet ?: "", color = SolukKrem, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp, start = 12.dp, end = 12.dp))
            Spacer(Modifier.weight(1f))
            EgitimDugme("Bitir", true, true, Modifier.fillMaxWidth()) { Motor.egitimKapat() }
        }
    }
}

@Composable
private fun EgitimDugme(yazi: String, vurgulu: Boolean, etkin: Boolean, mod: Modifier, tikla: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = tikla, enabled = etkin, modifier = mod.height(52.dp), shape = CircleShape,
        color = if (vurgulu) Krem else Yuzey, contentColor = if (vurgulu) MetinKoyu else MetinKrem
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(yazi, color = (if (vurgulu) MetinKoyu else MetinKrem).copy(alpha = if (etkin) 1f else 0.4f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
