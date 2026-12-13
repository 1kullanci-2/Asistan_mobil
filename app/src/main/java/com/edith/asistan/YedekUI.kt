package com.edith.asistan

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun boyutYazi(b: Long): String = if (b >= 1L shl 30) "%.1f GB".format(b / 1073741824.0) else "${b / 1048576} MB"

/** Profil ve görünüm sayfasındaki "Yedekle / Geri yükle" bölümü. */
@Composable
fun YedekBolumu() {
    val c = LocalContext.current
    var yedekDiyalog by remember { mutableStateOf(false) }
    var geriAgac by remember { mutableStateOf<Uri?>(null) }
    var geriIcerik by remember { mutableStateOf<Yedek.Icerik?>(null) }
    var yedekAgac by remember { mutableStateOf<Uri?>(null) }
    var sifre by remember { mutableStateOf("") }
    var sifre2 by remember { mutableStateOf("") }
    var veri by remember { mutableStateOf(true) }
    var modeller by remember { mutableStateOf(true) }
    var hata by remember { mutableStateOf<String?>(null) }
    val (modelSayi, modelBayt) = remember(yedekDiyalog) { Yedek.modelBoyutu(c) }

    val yedekSecici = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { c.contentResolver.takePersistableUriPermission(u, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Yedek.yedekle(c, u, sifre, veri, modeller && modelSayi > 0)
            yedekDiyalog = false; sifre = ""; sifre2 = ""
        }
    }
    val geriSecici = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            val i = Yedek.incele(c, u)
            if (!i.yedekVar && i.modelSayisi == 0) Yedek.sonuc = "Bu klasörde yedek bulunamadı."
            else { geriAgac = u; geriIcerik = i; veri = i.yedekVar; modeller = i.modelSayisi > 0; sifre = ""; hata = null }
        }
    }

    BolumEtiketi("YEDEK")
    Bolum("Yedekle ve geri yükle", "Ayarlarını, sohbetlerini ve indirdiğin yerel modelleri seçtiğin klasöre yedekler. Uygulamayı silip yeniden kurunca buradan geri yüklersin.") {
        if (Yedek.calisiyor) {
            Text(Yedek.durum.ifBlank { "Çalışıyor…" }, color = MetinKoyu, fontSize = 13.sp)
            Dugme("Durdur", DugmeTuru.TEHLIKE, Modifier.fillMaxWidth()) { Yedek.durdur() }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dugme("Yedekle", DugmeTuru.BIRINCIL, Modifier.weight(1f)) { hata = null; veri = true; modeller = true; sifre = ""; sifre2 = ""; yedekDiyalog = true }
                Dugme("Geri yükle", DugmeTuru.IKINCIL, Modifier.weight(1f)) { geriSecici.launch(null) }
            }
        }
        Yedek.sonuc?.let { Text(it, color = if (it.contains("başarısız") || it.contains("yok") || it.contains("yanlış") || it.contains("bulunamadı")) Hata else Yesil, fontSize = 13.sp) }
    }

    if (yedekDiyalog) AlertDialog(
        onDismissRequest = { yedekDiyalog = false },
        containerColor = Krem,
        title = { Text("Yedekle", color = MetinKoyu) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Anahtarli("Ayarlar ve sohbetler", "Anahtarlar, uzantılar, sohbetler ve ekler (şifreli).", veri) { veri = it; if (!it && !modeller) modeller = true }
                Anahtarli("Yerel modeller", if (modelSayi == 0) "İndirilmiş model yok." else "$modelSayi model · ${boyutYazi(modelBayt)}", modeller && modelSayi > 0) { if (modelSayi > 0) { modeller = it; if (!it && !veri) veri = true } }
                if (veri) {
                    Alan(sifre, { sifre = it }, "Yedek şifresi", gizli = true)
                    Alan(sifre2, { sifre2 = it }, "Şifre (tekrar)", gizli = true)
                    Text("Şifreyi unutursan yedek hiçbir şekilde açılamaz.", color = SolukKoyu, fontSize = 12.sp)
                }
                hata?.let { Text(it, color = Hata, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Dugme("Klasör seç", DugmeTuru.BIRINCIL) {
                when {
                    veri && sifre.length < 6 -> hata = "Şifre en az 6 karakter olmalı."
                    veri && sifre != sifre2 -> hata = "Şifreler aynı değil."
                    !veri && !(modeller && modelSayi > 0) -> hata = "Yedeklenecek bir şey seçilmedi."
                    else -> { hata = null; yedekSecici.launch(null) }
                }
            }
        },
        dismissButton = { Dugme("Vazgeç") { yedekDiyalog = false } }
    )

    val ga = geriAgac
    val gi = geriIcerik
    if (ga != null && gi != null) AlertDialog(
        onDismissRequest = { geriAgac = null },
        containerColor = Krem,
        title = { Text("Geri yükle", color = MetinKoyu) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Anahtarli("Ayarlar ve sohbetler", if (gi.yedekVar) "Mevcut ayarların ve sohbetlerin yerine geçer." else "Bu klasörde yok.", veri && gi.yedekVar) { if (gi.yedekVar) { veri = it; if (!it && !modeller) modeller = true } }
                Anahtarli("Yerel modeller", if (gi.modelSayisi == 0) "Bu klasörde yok." else "${gi.modelSayisi} model", modeller && gi.modelSayisi > 0) { if (gi.modelSayisi > 0) { modeller = it; if (!it && !veri) veri = true } }
                if (veri && gi.yedekVar) Alan(sifre, { sifre = it }, "Yedek şifresi", gizli = true)
                hata?.let { Text(it, color = Hata, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Dugme("Geri yükle", DugmeTuru.BIRINCIL) {
                val v = veri && gi.yedekVar
                val m = modeller && gi.modelSayisi > 0
                if (!v && !m) hata = "Geri yüklenecek bir şey seçilmedi."
                else if (v && sifre.isBlank()) hata = "Şifreyi gir."
                else {
                    geriAgac = null
                    Yedek.geriYukle(c, ga, sifre, v, m) { Yedek.yenidenBaslat(c) }
                    sifre = ""
                }
            }
        },
        dismissButton = { Dugme("Vazgeç") { geriAgac = null } }
    )
}
