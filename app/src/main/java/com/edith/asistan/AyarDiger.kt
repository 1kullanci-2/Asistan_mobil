package com.edith.asistan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// ───────────────────────── Uyandırma ─────────────────────────

@Composable
fun UyandirmaGovde() {
    val a = Motor.ayarlar
    var cumleBasi by remember { mutableStateOf(a.cumleBasi) }
    var sesleKes by remember { mutableStateOf(a.sesleKes) }
    var hoparlor by remember { mutableStateOf(a.hoparlorModu) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HataKutusu()
        Bolum(
            "Uyandırma kelimeleri",
            "Kelime İngilizce dinlenir. Telaffuzun sistemce farklı duyuluyorsa “Öğren” ile telefona tanıt."
        ) {
            Uyandirma.WAKE.forEach { w ->
                val adet = Motor.ogrenSurum.let { a.ogrenilen(w).size }
                AltKutu {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("“$w”", Modifier.weight(1f), color = MetinKoyu, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Etiket(if (adet == 0) "öğrenilen yok" else "$adet varyasyon", if (adet == 0) "gri" else "ok")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dugme("Öğren", DugmeTuru.BIRINCIL, Modifier.weight(1f)) { Motor.ogrenBaslat(w) }
                        Dugme("Sıfırla", DugmeTuru.TEHLIKE, Modifier.weight(1f)) { Motor.ogrenSifirla(w) }
                    }
                }
            }
        }
        Bolum("Algılama") {
            Anahtarli("Sadece cümle başında", "Kelime cümlenin ortasında geçerse uyanmaz.", cumleBasi) {
                cumleBasi = it; a.cumleBasi = it
            }
            Anahtarli("Sesle kes", "Edith konuşurken uyandırma kelimesi söylenirse sus ve dinle.", sesleKes) {
                sesleKes = it; a.sesleKes = it
            }
            Anahtarli(
                "Hoparlör modu", "Edith'in kendi sesindeki uyandırma kelimesinin kendini tetiklemesini engeller.", hoparlor
            ) { hoparlor = it; a.hoparlorModu = it }
            Dugme("Varsayılana döndür", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                a.cumleBasi = true; a.sesleKes = true; a.hoparlorModu = true
                cumleBasi = true; sesleKes = true; hoparlor = true
            }
        }
    }
}

// ───────────────────────── Mikrofon ─────────────────────────

@Composable
fun MikrofonGovde() {
    val a = Motor.ayarlar
    var soru by remember { mutableStateOf(a.soruSorunca) }
    var her by remember { mutableStateOf(a.herCevapta) }
    var titresim by remember { mutableStateOf(a.titresim) }
    var takip by remember { mutableStateOf(a.takipZamanAsimi) }
    var sessizlik by remember { mutableStateOf(a.sessizlikSuresi) }
    var kapi by remember { mutableStateOf(a.sessizlikKapisi) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Bolum("Mikrofon testi", "Konuş ve iki dilin ne duyduğunu gör. Test bitince mikrofon kendiliğinden kapanır.") {
            Dugme(if (Motor.testAktif) "Testi durdur" else "Testi başlat", DugmeTuru.BIRINCIL) { Motor.testDegistir() }
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(KremKoyu)) {
                Box(
                    Modifier.fillMaxWidth(Motor.seviye.coerceIn(0f, 1f)).fillMaxHeight().background(Vurgu)
                )
            }
            AltKutu {
                Text("İngilizce", color = SolukKoyu, fontSize = 12.sp)
                Text(Motor.testEnMetni, color = MetinKoyu, fontSize = 14.sp)
                Text("Türkçe", color = SolukKoyu, fontSize = 12.sp)
                Text(Motor.testTrMetni, color = MetinKoyu, fontSize = 14.sp)
            }
        }
        Bolum("Konuşma akışı") {
            Anahtarli("Soru sorunca mikrofonu aç", "Edith soru sorarsa cevabını beklemek için dinlemeye geçer.", soru) {
                soru = it; a.soruSorunca = it
            }
            Anahtarli("Her cevaptan sonra mikrofonu aç", "Uyandırma kelimesi söylemeden sohbet etmeni sağlar.", her) {
                her = it; a.herCevapta = it
            }
            Anahtarli("Titreşim", "Dinlemeye başlarken kısa titreşim.", titresim) { titresim = it; a.titresim = it }
            Anahtarli(
                "Sessizlikte pil tasarrufu",
                "Ortam sessizken ses tanıma durur, konuşma başlayınca kendiliğinden devreye girer. “Hey edit” zor algılanırsa kapat.",
                kapi
            ) { kapi = it; a.sessizlikKapisi = it }
            Dugme("Varsayılana döndür", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                a.soruSorunca = true; a.herCevapta = false; a.titresim = false; a.sessizlikKapisi = true
                soru = true; her = false; titresim = false; kapi = true
            }
        }
        Bolum("Süreler") {
            Satir("Takip zaman aşımı", "Cevaptan sonra konuşmanı bekleme süresi.") {
                Adim(takip, 3f..20f, 1f, " sn") { takip = it; a.takipZamanAsimi = it }
            }
            Satir("Sessizlik süresi", "Bu kadar sessizlikten sonra cümle bitmiş sayılır.") {
                Adim(sessizlik, 0.5f..3f, 0.1f, " sn") { sessizlik = it; a.sessizlikSuresi = it }
            }
            Dugme("Varsayılana döndür", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                a.takipZamanAsimi = 8f; a.sessizlikSuresi = 1.2f
                takip = 8f; sessizlik = 1.2f
            }
        }
        Bolum("Ses tanıma modelleri", "Türkçe ve İngilizce modeller telefonda çalışır; yalnızca ilk kurulumda internet gerekir.") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (Motor.modellerHazir) Etiket("hazır ✓", "ok") else Etiket("indirilmedi", "hata")
                Motor.indirme?.let { Text(it, color = SolukKoyu, fontSize = 12.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!Motor.modellerHazir) Dugme("İndir", DugmeTuru.BIRINCIL) { Motor.modelleriIndir() }
                Dugme("Yeniden indir") { Motor.modelleriYenidenIndir() }
            }
        }
    }
}

// ───────────────────────── Bağlantılar (MCP) ─────────────────────────

@Composable
fun SayfaBaglanti(geri: () -> Unit) {
    val a = Motor.ayarlar
    var liste by remember { mutableStateOf(a.baglantilar) }
    var duzenle by remember { mutableStateOf<Baglanti?>(null) }
    var yeni by remember { mutableStateOf(false) }
    var silOnay by remember { mutableStateOf(a.mcpSilmeOnayi) }
    var acilan by remember { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()

    fun kaydet(l: List<Baglanti>) { liste = l; a.baglantilar = l }

    SayfaCerceve("Bağlantılar", geri) {
        Bolum("MCP sunucuları", "Edith'in kullanabileceği dış araçlar. Adres genellikle https://…/mcp biçimindedir.") {
            if (liste.isEmpty()) Text("Henüz bağlantı yok.", color = SolukKoyu, fontSize = 13.sp)
            Dugme("Bağlantı ekle", DugmeTuru.BIRINCIL) { yeni = true }
        }
        liste.forEach { b ->
            Bolum(b.ad, b.url) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val d = Motor.mcpDurum[b.id]
                    Etiket(d ?: if (b.acik) "bağlanmadı" else "kapalı", if (d?.startsWith("Bağlı") == true) "ok" else if (d != null && d != "Bağlanıyor…") "hata" else "gri")
                }
                Anahtarli("Açık", null, b.acik) { v -> kaydet(liste.map { if (it.id == b.id) it.copy(acik = v) else it }) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dugme("Bağlan", DugmeTuru.IKINCIL, Modifier.weight(1f)) { kapsam.launch { Motor.mcpBaglan(b) } }
                    Dugme("Araçlar", DugmeTuru.IKINCIL, Modifier.weight(1f)) { acilan = if (acilan == b.id) null else b.id }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dugme("Düzenle", DugmeTuru.IKINCIL, Modifier.weight(1f)) { duzenle = b }
                    Dugme("Sil", DugmeTuru.TEHLIKE, Modifier.weight(1f)) { Motor.mcpSil(b); kaydet(liste.filter { it.id != b.id }) }
                }
                if (acilan == b.id) {
                    val araclar = Motor.mcpAraclarListesi(b)
                    if (araclar.isEmpty()) Text("Araç listesini görmek için önce “Bağlan”a bas.", color = SolukKoyu, fontSize = 12.sp)
                    araclar.forEach { ar ->
                        Anahtarli(ar.ad, ar.aciklama.take(90).ifBlank { null }, ar.ad !in b.kapaliAraclar) { v ->
                            kaydet(liste.map {
                                if (it.id == b.id) it.copy(
                                    kapaliAraclar = if (v) it.kapaliAraclar - ar.ad else it.kapaliAraclar + ar.ad
                                ) else it
                            })
                        }
                    }
                }
            }
        }
        Bolum("Güvenlik") {
            Anahtarli("Silme işlemlerinde onay iste", "Adında “sil” geçen araçlar çalışmadan önce sorulur.", silOnay) {
                silOnay = it; a.mcpSilmeOnayi = it
            }
        }
    }

    if (yeni || duzenle != null) {
        BaglantiDiyalogu(duzenle, kapat = { yeni = false; duzenle = null }) { b ->
            val varMi = liste.any { it.id == b.id }
            kaydet(if (varMi) liste.map { if (it.id == b.id) b else it } else liste + b)
            Motor.mcpSil(b)
            yeni = false
            duzenle = null
        }
    }
}

@Composable
private fun BaglantiDiyalogu(mevcut: Baglanti?, kapat: () -> Unit, kaydet: (Baglanti) -> Unit) {
    var ad by remember { mutableStateOf(mevcut?.ad ?: "") }
    var url by remember { mutableStateOf(mevcut?.url ?: "") }
    var baslik by remember { mutableStateOf(mevcut?.baslik ?: "") }
    var sonuc by remember { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = kapat,
        containerColor = Krem,
        title = { Text(if (mevcut == null) "Bağlantı ekle" else "Bağlantıyı düzenle", color = MetinKoyu) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Alan(ad, { ad = it }, "Ad")
                Alan(url, { url = it }, "https://…/mcp")
                Alan(baslik, { baslik = it }, "Başlık (ör. Authorization: Bearer …)")
                sonuc?.let { Text(it, color = if (it.startsWith("Bağlandı")) Yesil else Hata, fontSize = 12.sp) }
                Dugme("Bağlan") {
                    sonuc = "Deneniyor…"
                    kapsam.launch {
                        sonuc = try {
                            "Bağlandı · ${Motor.mcpDene(url.trim(), baslik.trim())} araç"
                        } catch (e: Exception) {
                            UygulamaLog.kullaniciMesaji(e)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Dugme("Kaydet", DugmeTuru.BIRINCIL) {
                if (url.isNotBlank()) {
                    val b = mevcut?.copy(ad = ad.ifBlank { url }.trim(), url = url.trim(), baslik = baslik.trim())
                        ?: Baglanti(ad = ad.ifBlank { url }.trim(), url = url.trim(), baslik = baslik.trim())
                    kaydet(b)
                }
            }
        },
        dismissButton = { Dugme("Vazgeç", tikla = kapat) }
    )
}

// ───────────────────────── İzinler ─────────────────────────

@Composable
private fun BolumEtiketi(yazi: String) {
    Text(yazi, Modifier.padding(horizontal = 22.dp), color = SolukKrem, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp)
}

@Composable
fun SayfaPanel(geri: () -> Unit) {
    val a = Motor.ayarlar
    var panel by remember { mutableStateOf(a.panelGoster) }
    var giris by remember { mutableStateOf(a.panelGiris) }
    var tasarim by remember { mutableStateOf(a.panelTasarim) }
    var surekli by remember { mutableStateOf(a.surekliDinleme) }
    var telKomut by remember { mutableStateOf(a.telefonKomutlari) }
    var otoArama by remember { mutableStateOf(a.otomatikArama) }
    var kFener by remember { mutableStateOf(a.komutFener) }
    var kAra by remember { mutableStateOf(a.komutAra) }
    var kBaslat by remember { mutableStateOf(a.komutBaslat) }
    var kDurdur by remember { mutableStateOf(a.komutDurdur) }
    var kSonraki by remember { mutableStateOf(a.komutSonraki) }
    var kOnceki by remember { mutableStateOf(a.komutOnceki) }
    var kYZ by remember { mutableStateOf(a.komutYZ) }
    var kSira by remember { mutableStateOf(a.komutSira) }
    var kWa by remember { mutableStateOf(a.komutWhatsapp) }
    var kWaAra by remember { mutableStateOf(a.komutWhatsappArama) }
    val izinIste = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { Motor.izinYenile() }
    SayfaCerceve("Özellikler ve izinler", geri) {
        BolumEtiketi("ÖZELLİKLER")
        Bolum(
            "Telefon komutları",
            "Fener, rehberden arama ve müzik denetimi. Örnekler: “feneri yak”, “ışığı söndür”, “Ali’yi ara”, “sonraki”, “durdur”. " +
                "Aşağıdan her komutu ayrı ayrı açıp kapatabilirsin."
        ) {
            Anahtarli("Telefon komutlarını kullan", null, telKomut) { telKomut = it; a.telefonKomutlari = it }
            if (telKomut) {
                Anahtarli("Fener (aç / kapat)", null, kFener) { kFener = it; a.komutFener = it }
                Anahtarli("Kişi arama", null, kAra) { kAra = it; a.komutAra = it }
                Anahtarli("Müziği başlat / devam ettir", null, kBaslat) { kBaslat = it; a.komutBaslat = it }
                Anahtarli("Müziği durdur", null, kDurdur) { kDurdur = it; a.komutDurdur = it }
                Anahtarli("Sonraki şarkı", null, kSonraki) { kSonraki = it; a.komutSonraki = it }
                Anahtarli("Önceki şarkı", null, kOnceki) { kOnceki = it; a.komutOnceki = it }
                Anahtarli("Sıradaki şarkıları listele", null, kSira) { kSira = it; a.komutSira = it }
                Anahtarli("WhatsApp mesajı hazırla", "Yalnızca yapay zeka açıkken; mesajı hazır açar, Gönder'e sen basarsın", kWa) { kWa = it; a.komutWhatsapp = it }
                Anahtarli("WhatsApp'tan sesli / görüntülü ara", "Yalnızca yapay zeka açıkken; kişiyi WhatsApp üzerinden arar", kWaAra) { kWaAra = it; a.komutWhatsappArama = it }
                Anahtarli(
                    "Kesin eşleşmede otomatik ara",
                    "Rehberde söylenen isimle tek bir kişi ve tek numara kesin eşleşirse arama hemen başlar. Kapalıysa ya da eşleşme belirsizse kartlar gösterilir, sen seçersin.",
                    otoArama
                ) { otoArama = it; a.otomatikArama = it }
                Anahtarli(
                    "İnternet varken komutları yapay zekaya gönder",
                    if (kYZ) "Açıkken komutlar yapay zekaya gider; dil sürçmesi ya da yanlış duyulan sözcükler tahmin edilerek toparlanır, doğruluk artar. İnternet yokken komutlar yine telefonda çalışır."
                    else "Kapalıyken komutlar yapay zekaya gönderilmez, her zaman telefonda anında çalışır; ancak doğruluk daha düşük olur (yanlış duyulan sözcükler tam anlaşılamayabilir).",
                    kYZ
                ) { kYZ = it; a.komutYZ = it }
            }
            Dugme("Varsayılana döndür", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                a.telefonKomutlari = true; telKomut = true; a.otomatikArama = false; otoArama = false
                a.komutFener = true; kFener = true; a.komutAra = true; kAra = true
                a.komutBaslat = true; kBaslat = true; a.komutDurdur = true; kDurdur = true
                a.komutSonraki = true; kSonraki = true; a.komutOnceki = true; kOnceki = true
                a.komutSira = true; kSira = true
                a.komutWhatsapp = true; kWa = true; a.komutWhatsappArama = true; kWaAra = true
                a.komutYZ = true; kYZ = true
            }
        }
        Bolum(
            "Sesli Uyandırma",
            "Açıksa uygulama kapalıyken de “hey edit” dinlenir; bildirimde mikrofon göstergesi görünür ve pil daha çok harcanır. " +
                "Kapalıysa yalnızca uygulama açıkken ve güç tuşuyla (varsayılan asistan) dinlenir."
        ) {
            Anahtarli("Arka planda dinle", null, surekli) { surekli = it; Motor.surekliAyarla(it) }
        }
        Bolum("Varsayılan Asistan paneli", "Uyandırma kelimesi söylendiğinde ya da asistan çağrıldığında, uygulama açık değilse diğer uygulamaların üstünde küçük bir panel açılır.") {
            Anahtarli("Paneli göster", null, panel) { panel = it; a.panelGoster = it }
            Text("Panel tasarımı", color = MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("edition" to "[AEK] Edition", "klasik" to "Klasik").forEach { (kod, ad) ->
                    val secili = tasarim == kod
                    androidx.compose.material3.Surface(
                        onClick = { tasarim = kod; a.panelTasarim = kod },
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = KremAcik,
                        border = androidx.compose.foundation.BorderStroke(if (secili) 2.dp else 1.dp, if (secili) Vurgu else KremKoyu)
                    ) {
                        Text(ad, Modifier.padding(vertical = 14.dp).fillMaxWidth(), color = MetinKoyu, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = if (secili) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Text(if (tasarim == "edition") "Arka planı olmayan, ekranın üstünde dönen halkalı küre." else "Altta krem renkli kapsül panel.", color = SolukKoyu, fontSize = 12.sp, lineHeight = 17.sp)
            Text("Varsayılan giriş", color = MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("sesli" to "Sesli", "metin" to "Metin").forEach { (kod, ad) ->
                    val secili = giris == kod
                    androidx.compose.material3.Surface(
                        onClick = { giris = kod; a.panelGiris = kod },
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = KremAcik,
                        border = androidx.compose.foundation.BorderStroke(if (secili) 2.dp else 1.dp, if (secili) Vurgu else KremKoyu)
                    ) {
                        Text(ad, Modifier.padding(vertical = 14.dp).fillMaxWidth(), color = MetinKoyu, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = if (secili) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Text(if (giris == "sesli") "Panel açılınca dinleme başlar; yanındaki düğmeyle yazıya geçebilirsin." else "Panel açılınca yazı kutusu açılır; yanındaki düğmeyle sesli dinlemeye geçebilirsin.", color = SolukKoyu, fontSize = 12.sp, lineHeight = 17.sp)
            Dugme("Paneli şimdi dene", DugmeTuru.BIRINCIL) { Panel.dene() }
            Dugme("Varsayılana döndür", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                a.panelGoster = true; panel = true; a.panelGiris = "sesli"; giris = "sesli"; a.panelTasarim = "edition"; tasarim = "edition"
            }
        }
        BolumEtiketi("İZİNLER")
        Bolum(
            "Varsayılan dijital asistan",
            "Telefonda asistan olarak seçilirse güç tuşuna ya da ana ekran hareketine uzun basınca panel sistem tarafından açılır."
        ) {
            Etiket(if (Motor.asistanSecili) "E.D.I.T.H. seçili ✓" else "Seçili değil", if (Motor.asistanSecili) "ok" else "gri")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dugme("Asistan ayarını aç", DugmeTuru.BIRINCIL, Modifier.weight(1f)) { Motor.ayarAc("asistan") }
                Dugme("Varsayılan uygulamalar", DugmeTuru.IKINCIL, Modifier.weight(1f)) { Motor.ayarAc("varsayilan") }
            }
            Text(
                "Huawei/EMUI: Ayarlar → Uygulamalar → Varsayılan uygulamalar → Dijital asistan uygulaması.",
                color = SolukKoyu, fontSize = 12.sp, lineHeight = 16.sp
            )
        }
        Bolum(
            "Diğer uygulamaların üzerinde göster",
            "Varsayılan asistan olarak çalışmazsa yedek yol. Uygulama bu izni kendiliğinden istemez; yalnızca buradan açılır."
        ) {
            Etiket(if (Motor.izinOverlay) "izin verildi ✓" else "izin verilmedi", if (Motor.izinOverlay) "ok" else "gri")
            Dugme(if (Motor.izinOverlay) "İzni yönet" else "İzni aç") { Motor.ayarAc("overlay") }
        }
        Bolum("Diğer izinler") {
            Satir("Mikrofon", "Dinleme için gerekli.") {
                Etiket(if (Motor.izinMikrofon) "verildi ✓" else "yok", if (Motor.izinMikrofon) "ok" else "hata")
            }
            Satir("Rehber", "Kişi adıyla aramak için.") {
                Etiket(if (Motor.izinRehber) "verildi ✓" else "yok", if (Motor.izinRehber) "ok" else "gri")
            }
            Satir("Medya erişimi", "Müzik komutlarında şarkı adını söylemek için. Bildirim içeriği okunmaz.") {
                Etiket(if (Motor.izinMedya) "verildi ✓" else "yok", if (Motor.izinMedya) "ok" else "gri")
            }
            if (!Motor.izinMedya) {
                Dugme("Medya erişimini aç", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                    runCatching {
                        Motor.ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            Satir("Telefon (arama)", "Aramayı doğrudan başlatmak için; yoksa numara arama ekranında hazır açılır.") {
                Etiket(if (Motor.izinArama) "verildi ✓" else "yok", if (Motor.izinArama) "ok" else "gri")
            }
            if (!Motor.izinRehber || !Motor.izinArama) {
                Dugme("Rehber ve arama izni ver", DugmeTuru.BIRINCIL, Modifier.fillMaxWidth()) {
                    izinIste.launch(arrayOf(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE))
                }
            }
            Satir("Bildirim", "Mikrofon açıkken kalıcı bildirim için.") {
                Etiket(if (Motor.izinBildirim) "verildi ✓" else "yok", if (Motor.izinBildirim) "ok" else "hata")
            }
            Satir("Pil kısıtlaması yok", "Arka planda dinlemenin kesilmemesi için önerilir.") {
                Etiket(if (Motor.pilMuaf) "muaf ✓" else "kısıtlı", if (Motor.pilMuaf) "ok" else "gri")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dugme("Pil ayarı", DugmeTuru.IKINCIL, Modifier.weight(1f)) { Motor.ayarAc("pil") }
                Dugme("Uygulama izinleri", DugmeTuru.IKINCIL, Modifier.weight(1f)) { Motor.ayarAc("uygulama") }
            }
            Text(
                "Huawei'de ayrıca Pil → Uygulama başlatma → E.D.I.T.H. → “Elle yönet” içinde üç seçeneği de açman gerekebilir.",
                color = SolukKoyu, fontSize = 12.sp, lineHeight = 16.sp
            )
        }
        Bolum("Kurulum sihirbazı", "İlk açılıştaki adım adım kurulumu yeniden başlatır; izinleri ve anahtarı gözden geçirebilirsin.") {
            Dugme("Sihirbazı başlat", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) { Motor.ayarAcik = false; Motor.kurulumSadeceYeni = false; Motor.kurulumGoster = true }
        }
    }
}


/** Profil (hitap) ve görünüm (renk teması). */
@Composable
fun SayfaProfil(geri: () -> Unit) {
    val a = Motor.ayarlar
    var hitap by remember { mutableStateOf(a.hitap) }
    SayfaCerceve("Profil ve görünüm", geri) {
        BolumEtiketi("PROFİL")
        Bolum(
            "Sana nasıl seslenilsin?",
            "Yazdığın isim ya da unvan yapay zekâya bildirilir; cevaplarda her cümlede değil, doğal yerlerde kullanılır. Boş bırakırsan özel bir hitap kullanılmaz."
        ) {
            Alan(hitap, { hitap = it; a.hitap = it }, "Örn. Efendim")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Efendim", "Patron", "Hocam").forEach { o ->
                    Dugme(o, DugmeTuru.IKINCIL, Modifier.weight(1f)) { hitap = o; a.hitap = o }
                }
            }
        }
        BolumEtiketi("GÖRÜNÜM")
        Bolum("Aydınlık / karanlık", "Karanlık kipte zemin koyulaşır, yazılar açılır; renk teman korunur. “Sistem” telefonun ayarını izler.") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("aydinlik" to "Aydınlık", "karanlik" to "Karanlık", "sistem" to "Sistem").forEach { (kod, ad) ->
                    val secili = Palet.kip == kod
                    androidx.compose.material3.Surface(
                        onClick = { Palet.kip = kod; a.gorunum = kod },
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = KremAcik,
                        border = androidx.compose.foundation.BorderStroke(if (secili) 2.dp else 1.dp, if (secili) Vurgu else KremKoyu)
                    ) {
                        Text(ad, Modifier.padding(vertical = 14.dp).fillMaxWidth(), color = MetinKoyu, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = if (secili) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        Bolum("Uygulama teması", "Renkler anında değişir.") {
            Palet.TUMU.chunked(3).forEach { satir ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    satir.forEach { p ->
                        val secili = Palet.taban.kod == p.kod
                        androidx.compose.material3.Surface(
                            onClick = { Palet.taban = p; a.tema = p.kod },
                            modifier = Modifier.weight(1f),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = KremAcik,
                            border = androidx.compose.foundation.BorderStroke(if (secili) 2.dp else 1.dp, if (secili) Vurgu else KremKoyu)
                        ) {
                            Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (Palet.koyuMu()) p.koyu.visne else p.visne), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (Palet.koyuMu()) p.koyu.krem else p.krem))
                                }
                                Text(p.ad, color = MetinKoyu, fontSize = 13.sp, fontWeight = if (secili) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                    repeat(3 - satir.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Uyandırma ve mikrofon ayarları tek sayfada. */
@Composable
fun SayfaUyanMik(geri: () -> Unit) {
    SayfaCerceve("Uyandırma ve mikrofon", geri) {
        BolumEtiketi("UYANDIRMA")
        UyandirmaGovde()
        BolumEtiketi("MİKROFON")
        MikrofonGovde()
    }
}
