package com.edith.asistan

import android.Manifest
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val IPUCLARI = listOf(
    "“Hey edit” diyerek asistanı uyandırabilirsin; uygulama açıkken dinleme kendiliğinden başlar.",
    "Mikrofon düğmesine dokunursan beklemeden seni dinler; 1–2 saniye susunca mesaj gider.",
    "Soldaki menüden eski sohbetlerine dönebilirsin; cevap hazırlanırken başka sohbete geçebilirsin.",
    "İnternet yokken yazdığın mesaj saklanır, bağlantı gelince kendiliğinden gönderilir.",
    "Cevap hazır olduğunda uygulamada değilsen küçük bir bildirimle haber verilir.",
    "Ayarlar → Uyandırma bölümünden “hey edit” kelimesini sesine alıştırabilirsin.",
    "Varsayılan dijital asistan yaparsan güç tuşuyla da açabilirsin."
)

/**
 * Sihirbaz adımlarının sırası ve kimlikleri. Her adım gösterildiğinde "görüldü" diye işaretlenir; sonraki sürümlerde
 * yalnızca görülmemiş adımlar (ör. o sürümde eklenenler) sırayla gösterilir, görülenler atlanır.
 * Yeni bir adım eklerken TUMU listesine doğru sıraya ekle; ESKILER'e EKLEME.
 */
object KurulumAdimlari {
    val TUMU = listOf("hos", "tanitim", "mik", "rehber", "medya", "hitap", "dosya", "bildirim", "asistan", "pil", "anahtar", "model")
    /** Rehber adımından önce var olan adımlar: eski kurulumu bitirmiş kullanıcılar bunları görmüş sayılır. */
    val ESKILER = setOf("hos", "tanitim", "mik", "bildirim", "asistan", "pil", "anahtar", "model")

    fun gecerli(): List<String> = TUMU.filter { it != "bildirim" || Build.VERSION.SDK_INT >= 33 }
    fun gorulmeyen(a: Ayarlar): List<String> = gecerli().filter { it !in a.kurulumGorulen }
}

/** İlk yüklemede bir kez görünür: adım adım karşılama; her izin ve ayarın neden gerektiği açıklanır. */
@Composable
fun KurulumEkrani(onIzin: (Array<String>) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val adimlar = remember {
        (if (Motor.kurulumSadeceYeni) KurulumAdimlari.gorulmeyen(Motor.ayarlar) else KurulumAdimlari.gecerli()).ifEmpty { KurulumAdimlari.gecerli() }
    }
    var adim by remember { mutableIntStateOf(0) }
    // Gösterilen her adım görüldü olarak işaretlenir
    LaunchedEffect(adim) { Motor.ayarlar.kurulumGorulen = Motor.ayarlar.kurulumGorulen + adimlar[adim] }
    var ileri by remember { mutableStateOf(true) }
    var anahtar by remember { mutableStateOf(Motor.ayarlar.apiKey) }
    fun git(i: Int) { ileri = i > adim; adim = i.coerceIn(0, adimlar.lastIndex) }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp)) {
        if (Motor.kurulumSadeceYeni) {
            Text("Yeni eklenenler", Modifier.fillMaxWidth().padding(top = 4.dp), color = SolukKrem, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp, textAlign = TextAlign.Center)
        }
        // Üstte adım noktaları
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            adimlar.indices.forEach { i ->
                val w by animateDpAsState(if (i == adim) 26.dp else 8.dp, tween(250), label = "nokta")
                Box(
                    Modifier.padding(horizontal = 4.dp).height(8.dp).width(w).clip(RoundedCornerShape(50))
                        .background(if (i <= adim) Krem else Yuzey)
                )
            }
        }
        // Ses modelleri ilk açılıştan beri arka planda iner; her adımda ince bir çubukla görünür
        if (adimlar[adim] != "model" && !(Motor.kurulumSadeceYeni && Motor.modellerHazir)) {
            val o by animateFloatAsState(if (Motor.modellerHazir) 1f else Motor.kurulumOran.coerceIn(0f, 1f), tween(300), label = "arka")
            Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Yuzey)) {
                    Box(Modifier.fillMaxWidth(o).fillMaxHeight().background(Krem))
                }
                Text(if (Motor.modellerHazir) "Ses modelleri hazır" else "Ses modelleri arka planda iniyor · %${(o * 100).toInt()}",
                    color = SolukKrem, fontSize = 11.sp)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = adim,
                transitionSpec = {
                    val yon = if (ileri) 1 else -1
                    (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 6 * yon }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -it / 6 * yon })
                },
                label = "adim"
            ) { i ->
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (adimlar[i]) {
                        "hos" -> {
                            DusunenIkon(Krem, 64.dp)
                            Text("Hoş geldiniz", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 34.sp)
                            Aciklama("Birkaç kısa adımda E.D.I.T.H.'i hazırlayalım. Her adımda neye ihtiyaç duyduğumuzu ve nedenini söyleyeceğiz; istediğin adımı atlayabilirsin.")
                        }
                        "tanitim" -> {
                            Text("Mesaj kutusu", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Her şey tek çubukta. Düğmelerin ne yaptığına bir göz at; çubuk burada yalnızca örnektir.")
                            DemoKutu()
                            Tanitim("1", "arti", "Ekle (+)", "Kamera, fotoğraflar ya da dosya eklersin; birden fazla fotoğraf seçebilir, göndermeden üzerine çizebilirsin.")
                            Tanitim("2", "model", "Model", "Yazmaya başlayınca “+” düğmesinin yanında belirir; cevabı hangi yapay zekânın vereceğini seçersin. Dinlerken ✕ olur: dinlemeyi iptal eder, söylediklerin silinir, hiçbir şey gönderilmez.")
                            Tanitim("3", "mik", "Mikrofon (yazıya dök)", "Konuşursun, söylediklerin kutuya yazılır. Hiçbir şey kendiliğinden gönderilmez. Kare düğme dinlemeyi durdurur; yazıyı düzenleyebilir ya da mikrofonla devam edebilirsin. Gönder'e basarsan dinleme biter ve mesaj hemen gider.")
                            Tanitim("4", "canli", "Canlı konuşma", "Sohbet eder gibi konuşursun; 1–2 saniye sessiz kalınca mesaj kendiliğinden gönderilir. Kare düğme dinlemeyi durdurup mesajı hemen gönderir. “Hey edit” dediğinde de bu mod başlar.")
                        }
                        "asistan" -> {
                            Simge("panel", Krem, Modifier.size(56.dp))
                            Text("Varsayılan asistan", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Güç tuşuna ya da ana ekran hareketine uzun basınca, başka bir uygulamadayken bile E.D.I.T.H.'in ekranın altında küçük, ince bir paneli açılır. Dinlerken dalgalar hareket eder; cevap gelince panel genişleyip yalnızca o anki cevabı gösterir, üstteki hoparlör simgesiyle sesi kapatabilirsin. Bunun için E.D.I.T.H.'i varsayılan asistan seçmen gerekir.")
                            if (Motor.asistanSecili) Durum("E.D.I.T.H. varsayılan asistan")
                            else KurulumDugme("Asistan ayarını aç", true) { Motor.ayarAc("asistan") }
                            Aciklama("Varsayılan asistan yapmak istemezsen sorun değil. Yine de başka uygulamaların üstünde kullanmak istersen Ayarlar → Özellikler ve izinler bölümünden “Diğer uygulamaların üzerinde göster” iznini verebilirsin. Bu izni kendiliğinden istemiyoruz.")
                        }
                        "rehber" -> {
                            Simge("panel", Krem, Modifier.size(56.dp))
                            Text("Rehber ve arama", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("“Ahmet’i ara” gibi komutlarla kişileri arayabilmem için rehbere erişim gerekir. Rehberin telefonunda kalır, bir yere gönderilmez. Arama izni verirsen arama hemen başlar; vermezsen numara arama ekranında hazır açılır.")
                            if (Motor.izinRehber && Motor.izinArama) Durum("Rehber ve arama izni verildi")
                            else KurulumDugme("Rehber ve arama izni ver", true) {
                                onIzin(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE))
                            }
                            Aciklama("İstemezsen sonradan Ayarlar → Özellikler ve izinler bölümünden değiştirebilirsin; telefon komutlarını orada kapatabilirsin de.")
                        }
                        "medya" -> {
                            Simge("canli", Krem, Modifier.size(56.dp))
                            Text("Müzik denetimi", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("“Sonraki”, “önceki”, “durdur” gibi komutlarda hangi şarkıya geçildiğini söyleyebilmem ve “önceki”de şarkıyı doğru geri alabilmem için medya erişimi gerekir. Bildirimlerin içeriği okunmaz ve saklanmaz; yalnızca çalan şarkının adına bakılır.")
                            if (Motor.izinMedya) Durum("Medya erişimi verildi")
                            else KurulumDugme("Medya erişimini aç", true) {
                                runCatching {
                                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            }
                            Aciklama("İstemezsen sorun değil: müzik komutları yine çalışır, yalnızca şarkı adı söylenmez. Sonradan Ayarlar → Özellikler ve izinler bölümünden verebilirsin.")
                        }
                        "hitap" -> {
                            Simge("kullanici", Krem, Modifier.size(56.dp))
                            Text("Sana nasıl hitap edeyim?", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Sana seslenirken kullanacağım ismi ya da unvanı yaz: “Efendim”, “Patron”, adın… Her cümlede değil, doğal yerlerde kullanırım. Boş bırakırsan özel bir hitap kullanmam.")
                            var hitap by remember { mutableStateOf(Motor.ayarlar.hitap) }
                            Alan(hitap, { hitap = it; Motor.ayarlar.hitap = it }, "Örn. Efendim")
                            Aciklama("Sonradan Ayarlar → Profil ve görünüm bölümünden değiştirebilirsin.")
                        }
                        "dosya" -> {
                            Simge("arti", Krem, Modifier.size(56.dp))
                            Text("Fotoğraf ve dosya paylaşımı", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Yazı kutusunun solundaki “+” düğmesiyle kamera, fotoğraflar ve dosyalar mesaja eklenebilir. Birden fazla fotoğraf seçebilirsin; ses ve metin dosyaları da gönderilir.")
                            Aciklama("Fotoğraflar ve dosyalar sistemin kendi seçicisinden gelir, bu yüzden önceden izin gerekmez. Kamera için izin ilk kullanımda sorulur.")
                        }
                        "pil" -> {
                            Simge("uyan", Krem, Modifier.size(56.dp))
                            Text("Pil kısıtlaması", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("“Hey edit” ile arka planda dinlenmesi için sistemin uygulamayı uyutmaması gerekir; bu yüzden pil kısıtlamasından muaf tutulması önerilir. Yalnızca arka planda dinlemeyi açarsan önemlidir.")
                            if (Motor.pilMuaf) Durum("Pil kısıtlaması yok")
                            else KurulumDugme("Pil ayarını aç", false) { Motor.ayarAc("pil") }
                            Aciklama("İzin vermek istemezsen sonradan Ayarlar → Özellikler ve izinler bölümünden değiştirebilirsin.")
                        }
                        "mik" -> {
                            Simge("mik", Krem, Modifier.size(56.dp))
                            Text("Mikrofon", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Sesli komutları ve “hey edit” çağrısını duyabilmek için mikrofon izni gereklidir. Ses tanıma telefonda çalışır; konuşman kaydedilip bir yere gönderilmez. İzin vermezsen yalnızca yazarak kullanabilirsin; sonradan Ayarlar → Özellikler ve izinler bölümünden verebilirsin.")
                            if (Motor.izinMikrofon) Durum("Mikrofon izni verildi")
                            else KurulumDugme("Mikrofon iznini ver", true) { onIzin(arrayOf(Manifest.permission.RECORD_AUDIO)) }
                        }
                        "bildirim" -> {
                            Simge("uyan", Krem, Modifier.size(56.dp))
                            Text("Bildirimler", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Uygulamadan çıktığında cevabın hazır olduğunu haber verebilmem için bildirim izni gereklidir. Yalnızca cevap geldiğinde bildirim gösterilir; başka bildirim gönderilmez. İstemezsen sonradan Ayarlar → Özellikler ve izinler bölümünden değiştirebilirsin.")
                            if (Motor.izinBildirim) Durum("Bildirim izni verildi")
                            else KurulumDugme("Bildirimlere izin ver", true) { onIzin(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
                        }
                        "anahtar" -> {
                            Simge("ai", Krem, Modifier.size(56.dp))
                            Text("Yapay zeka anahtarı", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
                            Aciklama("Cevap üretebilmem için bir Gemini API anahtarı gereklidir. Anahtar yalnızca bu telefonda saklanır. Groq, Mistral ve Cerebras gibi diğer sağlayıcıları sonradan Ayarlar → Yapay zeka bölümünden ekleyebilirsin.")
                            Alan(anahtar, { anahtar = it; Motor.ayarlar.apiKey = it }, "Gemini API anahtarı", gizli = true)
                            Text(
                                "Anahtarı nereden alırım?",
                                Modifier.clickable {
                                    runCatching {
                                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/apikey")))
                                    }
                                }.padding(8.dp),
                                color = Krem, fontSize = 14.sp, fontWeight = FontWeight.Medium
                            )
                            if (anahtar.isNotBlank()) Durum("Anahtar kaydedildi")
                        }
                        else -> ModelAdimi()
                    }
                }
            }
        }
        // Alt düğmeler
        val son = adim == adimlar.lastIndex
        val hazir = Motor.modellerHazir
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (son && adimlar[adim] != "model") KurulumDugme("Tamam", true) { Motor.kurulumBitti() }
            else if (son) KurulumDugme(if (hazir) "Başla" else "Yüklenirken bekle", true, etkin = hazir) { Motor.kurulumBitti() }
            else KurulumDugme(if (adim == 0 && adimlar[0] == "hos") "Başlayalım" else "Devam", true) { git(adim + 1) }
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (adim > 0) Text("Geri", Modifier.clickable { git(adim - 1) }.padding(10.dp), color = SolukKrem, fontSize = 14.sp) else Spacer(Modifier.width(1.dp))
                if (son && !hazir && adimlar[adim] == "model") Text("Şimdilik atla", Modifier.clickable { Motor.kurulumBitti() }.padding(10.dp), color = SolukKrem, fontSize = 14.sp)
                else if (!son && (adim > 0 || adimlar[0] != "hos")) Text("Atla", Modifier.clickable { git(adim + 1) }.padding(10.dp), color = SolukKrem, fontSize = 14.sp)
            }
        }
    }
}

/** Tanıtım adımındaki örnek çubuk: yalnızca görseldir, dokunulunca bir şey yapmaz. */
@Composable
private fun DemoKutu() {
    @Composable
    fun Daire(simge: String, bg: Color, renk: Color, no: String, ic: Dp = 21.dp) {
        Box(Modifier.size(46.dp)) {
            Box(Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape).background(bg).border(1.dp, YuzeyKenar, CircleShape), contentAlignment = Alignment.Center) {
                Simge(simge, renk, Modifier.size(ic))
            }
            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(Krem), contentAlignment = Alignment.Center) {
                Text(no, color = Vurgu, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    val sekil = RoundedCornerShape(32.dp)
    Row(
        Modifier.fillMaxWidth().cam(sekil).padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Daire("arti", YuzeyAcik, MetinKrem, "1")
        Text("Mesaj yaz…", Modifier.weight(1f).padding(horizontal = 12.dp), color = MetinKoyu.copy(alpha = 0.55f), fontSize = 16.sp)
        Daire("mik", YuzeyAcik, MetinKrem, "3")
        Spacer(Modifier.width(6.dp))
        Daire("canli", Vurgu, KremAcik, "4", 22.dp)
    }
}

@Composable
private fun Tanitim(no: String, simge: String, baslik: String, aciklama: String) {
    Row(Modifier.fillMaxWidth().cam(RoundedCornerShape(20.dp)).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(Krem), contentAlignment = Alignment.Center) {
            Text(no, color = Vurgu, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(baslik, color = MetinKrem, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(aciklama, color = SolukKrem, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun Aciklama(t: String) =
    Text(t, color = SolukKrem, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp)

@Composable
private fun Durum(t: String) =
    Text("✓  $t", color = YesilAcik, fontSize = 15.sp, fontWeight = FontWeight.Medium)

/** Son adım: ses modelleri tek ilerleme çubuğuyla iner; bu sırada ipuçları döner. */
@Composable
private fun ModelAdimi() {
    var ipucu by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(6000)
            ipucu = (ipucu + 1) % IPUCLARI.size
        }
    }
    val oran by animateFloatAsState(Motor.kurulumOran.coerceIn(0f, 1f), tween(300), label = "oran")
    val hazir = Motor.modellerHazir
    Simge("ses", Krem, Modifier.size(56.dp))
    Text("Ses modelleri", color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 30.sp)
    Aciklama("Sizi internetsiz, telefonda anlayabilmem için iki küçük ses modeli (Türkçe ve İngilizce, toplam yaklaşık 75 MB) indirilmesi gereklidir. Bu yalnızca bir kez olur.")
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(Yuzey)) {
            Box(Modifier.fillMaxWidth(if (hazir) 1f else oran).fillMaxHeight().clip(RoundedCornerShape(50)).background(Krem))
        }
        val durum = when {
            hazir -> "Hazır"
            Motor.hata != null && Motor.indirme == null -> "Bir sorun oluştu"
            else -> Motor.indirme ?: "Başlıyor…"
        }
        Text("$durum  ·  %${if (hazir) 100 else (oran * 100).toInt()}", color = MetinKrem, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
    if (!hazir && Motor.hata != null && Motor.indirme == null) {
        Text(Motor.hata.orEmpty(), color = HataAcik, fontSize = 13.sp, textAlign = TextAlign.Center)
        KurulumDugme("Tekrar dene", true) { Motor.hata = null; Motor.acilistaYukle() }
    }
    Box(Modifier.fillMaxWidth().cam(RoundedCornerShape(22.dp)).padding(18.dp).height(64.dp), contentAlignment = Alignment.CenterStart) {
        AnimatedContent(
            targetState = ipucu,
            transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(300)) },
            label = "ipucu"
        ) { i -> Text(IPUCLARI[i], color = MetinKrem, fontSize = 15.sp, lineHeight = 21.sp) }
    }
}

@Composable
private fun KurulumDugme(yazi: String, birincil: Boolean, etkin: Boolean = true, tikla: () -> Unit) {
    val sekil = RoundedCornerShape(50)
    Box(
        Modifier.fillMaxWidth().height(50.dp).alpha(if (etkin) 1f else 0.5f).clip(sekil)
            .background(if (birincil) Krem else Yuzey)
            .clickable(enabled = etkin, onClick = tikla),
        contentAlignment = Alignment.Center
    ) {
        Text(yazi, color = if (birincil) MetinKoyu else MetinKrem, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}
