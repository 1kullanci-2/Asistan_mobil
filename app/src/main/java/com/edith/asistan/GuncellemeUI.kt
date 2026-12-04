package com.edith.asistan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tema renklerinde ilerleme çubuğu; yüzde çubuğun içinde değil, altında. */
@Composable
fun IlerlemeCubugu(oran: Float, zemin: Color = KremKoyu, dolgu: Color = Vurgu, yaziRengi: Color = SolukKoyu) {
    val o by animateFloatAsState(oran.coerceIn(0f, 1f), label = "indirme")
    val sekil = RoundedCornerShape(50)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(8.dp).clip(sekil).background(zemin)) {
            Box(Modifier.fillMaxWidth(o).fillMaxHeight().clip(sekil).background(dolgu))
        }
        Text("%${(o * 100).toInt()}", color = yaziRengi, fontSize = 12.sp)
    }
}

@Composable
fun SurumNotlari(g: GuncellemeBilgisi, yaziRengi: Color, soluk: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        g.notlar.forEach { n ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(n.surum, color = yaziRengi, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                n.maddeler.forEach { Text("•  $it", color = soluk, fontSize = 13.sp, lineHeight = 18.sp) }
            }
        }
    }
}

/** Yeni sürüm bulunduğunda (her sürüm için bir kez) açılan küçük panel. */
@Composable
fun GuncellemePaneli() {
    val g = Motor.guncelleme
    AnimatedVisibility(
        visible = Motor.guncellemePaneli && g != null,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        if (g == null) return@AnimatedVisibility
        val indiriyor = Motor.guncelOran >= 0f
        Box(
            Modifier.fillMaxSize().background(Color(0x66000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    Motor.guncellemePaneli = false
                },
            contentAlignment = Alignment.Center
        ) {
            val sekil = RoundedCornerShape(26.dp)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp).clip(sekil).background(Krem)
                    .border(1.dp, KremKoyu, sekil)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Yeni sürüm var", color = MetinKoyu, fontFamily = FontFamily.Serif, fontSize = 20.sp)
                Text("Sürüm ${g.surum} hazır.", color = Vurgu, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                if (indiriyor) {
                    IlerlemeCubugu(Motor.guncelOran)
                    Text(Motor.guncelDurum, color = SolukKoyu, fontSize = 12.sp)
                    Text("Paneli kapatabilirsin; indirme arkada sürer ve ilerleme bildirimde görünür.", color = SolukKoyu, fontSize = 12.sp, lineHeight = 17.sp)
                    Dugme("Kapat", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) { Motor.guncellemePaneli = false }
                } else {
                    if (Motor.guncelDurum.isNotBlank()) Text(Motor.guncelDurum, color = SolukKoyu, fontSize = 12.sp)
                    Text("İsterseniz daha sonra Ayarlar → Hakkında bölümünden de güncelleyebilirsiniz.", color = SolukKoyu, fontSize = 12.sp, lineHeight = 17.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Dugme("Daha sonra", DugmeTuru.IKINCIL, Modifier.weight(1f)) { Motor.guncellemePaneli = false }
                        Dugme("Güncelle", DugmeTuru.BIRINCIL, Modifier.weight(1f)) { Motor.guncelleIndir() }
                    }
                }
            }
        }
    }
}

@Composable
private fun HakkindaEtiket(s: String) {
    Text(s, Modifier.padding(horizontal = 22.dp), color = SolukKrem, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp)
}

@Composable
private fun HakkindaLogo(boyut: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(boyut)) {
        val u = size.width / 108f
        drawRoundRect(Color(0xFFF7ECF0), androidx.compose.ui.geometry.Offset(6f * u, 6f * u), androidx.compose.ui.geometry.Size(96f * u, 96f * u),
            androidx.compose.ui.geometry.CornerRadius(24f * u))
        listOf(22f, 46f, 66f, 40f, 16f).forEachIndexed { i, h ->
            drawRoundRect(
                Color(0xFF8C4A63), androidx.compose.ui.geometry.Offset((20f + i * 16f) * u, 54f * u - h * u / 2),
                androidx.compose.ui.geometry.Size(8f * u, h * u), androidx.compose.ui.geometry.CornerRadius(4f * u)
            )
        }
    }
}

@Composable
fun SayfaHakkinda(geri: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { Motor.guncellemeKontrol(false) }
    val g = Motor.guncelleme
    SayfaCerceve("Hakkında", geri) {
        val baglam = androidx.compose.ui.platform.LocalContext.current
        var gh by remember { androidx.compose.runtime.mutableStateOf(GitHubBilgi.oku(baglam)) }
        var cevrimdisi by remember { androidx.compose.runtime.mutableStateOf(false) }
        var avatar by remember { androidx.compose.runtime.mutableStateOf<android.graphics.Bitmap?>(null) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            avatar = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { GitHubBilgi.avatar(baglam) }
            try {
                gh = GitHubBilgi.yenile(baglam); cevrimdisi = false
                avatar = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { GitHubBilgi.avatar(baglam) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { cevrimdisi = true }
        }
        fun ac(url: String) = runCatching {
            baglam.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        // Üst: logo, ad, yüklü sürüm
        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HakkindaLogo(84.dp)
            Text("E.D.I.T.H.", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
            Text("Sürüm ${BuildConfig.VERSION_NAME}", color = SolukKrem, fontSize = 14.sp)
        }

        // Güncelleme
        HakkindaEtiket("GÜNCELLEME")
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).kart().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val indiriyor = Motor.guncelOran >= 0f
            when {
                Motor.guncelKontrolEdiliyor && g == null -> Text("Güncelleme kontrol ediliyor…", color = SolukKoyu, fontSize = 14.sp)
                Motor.guncelKontrolHata != null -> Text(Motor.guncelKontrolHata!!, color = Hata, fontSize = 14.sp)
                g != null && g.yeni -> Text("Yeni sürüm var: ${g.surum}", color = MetinKoyu, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                g != null -> Text("Uygulama güncel.", color = SolukKoyu, fontSize = 14.sp)
            }
            if (indiriyor) {
                IlerlemeCubugu(Motor.guncelOran)
                Text(Motor.guncelDurum, color = SolukKoyu, fontSize = 12.sp)
            } else {
                if (Motor.guncelDurum.isNotBlank()) Text(Motor.guncelDurum, color = SolukKoyu, fontSize = 12.sp)
                if (g != null && g.yeni) Dugme("Güncelle", DugmeTuru.BIRINCIL, Modifier.fillMaxWidth()) { Motor.guncelleIndir() }
                Dugme(
                    if (Motor.guncelKontrolEdiliyor) "Kontrol ediliyor…" else "Güncellemeyi kontrol et",
                    if (g != null && g.yeni) DugmeTuru.IKINCIL else DugmeTuru.BIRINCIL,
                    Modifier.fillMaxWidth()
                ) { Motor.guncellemeKontrol(false) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(KremKoyu))
            var bildirim by remember { androidx.compose.runtime.mutableStateOf(Guncelleme.bildirimAcik(baglam)) }
            Anahtarli("Güncelleme bildirimlerini al", "Uygulama kapalıyken de yeni sürümde haber verir.", bildirim) {
                bildirim = it
                Guncelleme.bildirimAyarla(baglam, it)
                if (it) GuncellemeIsi.planla(baglam) else GuncellemeIsi.iptal(baglam)
            }
        }

        // Geliştirici: profil ve proje tek, bitişik kart
        HakkindaEtiket("GELİŞTİRİCİ")
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).kart().padding(vertical = 18.dp)) {
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(KremKoyu), contentAlignment = Alignment.Center) {
                    val b = avatar
                    if (b != null) androidx.compose.foundation.Image(
                        b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    ) else Text(gh.kullanici.take(1).uppercase(), color = Vurgu, fontFamily = FontFamily.Serif, fontSize = 26.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("@" + gh.kullanici, color = MetinKoyu, fontFamily = FontFamily.Serif, fontSize = 22.sp)
                    if (cevrimdisi) Text("Çevrimdışı · son alınan bilgiler", color = SolukKoyu, fontSize = 12.sp)
                }
            }
            Box(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Dugme("GitHub profilini aç", DugmeTuru.BIRINCIL, Modifier.fillMaxWidth()) { ac(gh.profilUrl) }
            }
            Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(KremKoyu))
            Row(
                Modifier.fillMaxWidth().clickable { ac(gh.depoUrl) }.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Kaynak kodu ve sürümler", color = MetinKoyu, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(gh.depoUrl.removePrefix("https://"), color = SolukKoyu, fontSize = 13.sp)
                }
                Text("›", color = SolukKoyu, fontSize = 26.sp)
            }
        }

        if (g != null && g.notlar.isNotEmpty()) {
            HakkindaEtiket("DEĞİŞİKLİKLER")
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).kart().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                g.notlar.forEach { n ->
                    AltKutu {
                        Text(n.surum + if (n.surum == BuildConfig.VERSION_NAME) "  ·  yüklü" else "", color = Vurgu, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        n.maddeler.forEach { Text("•  $it", color = MetinKoyu, fontSize = 13.sp, lineHeight = 18.sp) }
                    }
                }
            }
        }
    }
}

/** Mikrofon ya da canlı konuşma düğmesine ilk kez basıldığında bir kez çıkan açıklama paneli. */
@Composable
fun IpucuPaneli() {
    val tur = Motor.ipucu
    val dikte = tur == "dikte"
    AnimatedVisibility(
        visible = tur != null,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0x66000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.ipucu = null },
            contentAlignment = Alignment.Center
        ) {
            val sekil = RoundedCornerShape(26.dp)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp).clip(sekil).background(Krem)
                    .border(1.dp, KremKoyu, sekil)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Vurgu), contentAlignment = Alignment.Center) {
                        Simge(if (dikte) "mik" else "canli", OnVurgu, Modifier.size(22.dp))
                    }
                    Text(if (dikte) "Mikrofon" else "Canlı konuşma", color = MetinKoyu, fontFamily = FontFamily.Serif, fontSize = 20.sp)
                }
                Text(
                    if (dikte) "Söylediklerin mesaj kutusuna yazılır; sen göndermedikçe hiçbir şey gönderilmez."
                    else "Sohbet eder gibi konuşursun; 1–2 saniye sessiz kalınca mesaj kendiliğinden gönderilir.",
                    color = MetinKoyu, fontSize = 14.sp, lineHeight = 20.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val maddeler = if (dikte) listOf(
                        "Kare: dinlemeyi durdurur; yazıyı düzenleyebilir ya da mikrofonla devam edebilirsin.",
                        "Gönder: dinlemeyi bitirir, mesajı hemen yollar.",
                        "✕: dinlemeyi iptal eder, söylediklerin silinir."
                    ) else listOf(
                        "Kare: dinlemeyi durdurur ve mesajı hemen gönderir.",
                        "✕: dinlemeyi iptal eder; mesaj gönderilmez."
                    )
                    maddeler.forEach { Text("•  $it", color = SolukKoyu, fontSize = 13.sp, lineHeight = 18.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Dugme("Vazgeç", DugmeTuru.IKINCIL, Modifier.weight(1f)) { Motor.ipucu = null; Motor.ipucuSonra = null }
                    Dugme("Başla", DugmeTuru.BIRINCIL, Modifier.weight(1f)) {
                        if (dikte) Motor.ayarlar.ipucuDikte = true else Motor.ayarlar.ipucuCanli = true
                        val e = Motor.ipucuSonra
                        Motor.ipucu = null; Motor.ipucuSonra = null
                        e?.invoke()
                    }
                }
            }
        }
    }
}
