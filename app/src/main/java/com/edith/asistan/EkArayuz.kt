package com.edith.asistan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Resim ekinin küçük hâlini (hızlı görüntü için) okur. */
@Composable
fun ekResmi(e: Ek, en: Int = 600): Bitmap? {
    val b by produceState<Bitmap?>(null, e.yol) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val sinir = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(e.yol, sinir)
                var o = 1
                while (maxOf(sinir.outWidth, sinir.outHeight) / (o * 2) >= en) o *= 2
                BitmapFactory.decodeFile(e.yol, BitmapFactory.Options().apply { inSampleSize = o })
            }.getOrNull()
        }
    }
    return b
}

/** "+" düğmesinin açtığı alttan panel: kamera, fotoğraflar, dosyalar. */
@Composable
fun EkPaneli() {
    val ctx = LocalContext.current
    val kapsam = rememberCoroutineScope()
    fun ekle(uriler: List<android.net.Uri>) {
        Motor.ekPaneli = false
        kapsam.launch { uriler.forEach { u -> Ekler.kopyala(ctx, u)?.let { Motor.ekler.add(it) } } }
    }
    val foto = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { ekle(it) }
    val dosya = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { ekle(it) }
    var kameraDosyasi by remember { mutableStateOf<File?>(null) }
    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { tamam ->
        val d = kameraDosyasi
        if (tamam && d != null && d.length() > 0) Motor.ekler.add(Ekler.resimEk(d))
        Motor.ekPaneli = false
    }
    BackHandler(Motor.ekPaneli) { Motor.ekPaneli = false }
    AnimatedVisibility(visible = Motor.ekPaneli, enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.ekPaneli = false },
            contentAlignment = Alignment.BottomCenter
        ) {
            val sekil = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            AnimatedVisibility(
                visible = Motor.ekPaneli,
                enter = slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(120))
            ) {
                Row(
                    Modifier.fillMaxWidth().clip(sekil).background(Krem).border(1.dp, KremKoyu, sekil)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                        .navigationBarsPadding().padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EkSecenek("kamera", "Kamera", Modifier.weight(1f)) {
                        val d = Ekler.yeniDosya(ctx, "foto.jpg")
                        kameraDosyasi = d
                        runCatching { kamera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".dosya", d)) }
                    }
                    EkSecenek("foto", "Fotoğraflar", Modifier.weight(1f)) {
                        foto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    EkSecenek("dosya", "Dosyalar", Modifier.weight(1f)) { dosya.launch(arrayOf("*/*")) }
                }
            }
        }
    }
}

@Composable
private fun EkSecenek(simge: String, ad: String, mod: Modifier, tikla: () -> Unit) {
    Surface(onClick = tikla, modifier = mod, shape = RoundedCornerShape(20.dp), color = KremAcik, border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)) {
        Column(Modifier.padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Vurgu), contentAlignment = Alignment.Center) { Simge(simge, KremAcik, Modifier.size(24.dp)) }
            Text(ad, color = MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** Dosya kartı: kare, simge + kısaltılmış ad + uzantı (önizleme yok). */
@Composable
fun DosyaKarti(e: Ek, boy: Int = 76, tikla: (() -> Unit)? = null) {
    Surface(
        onClick = { tikla?.invoke() }, enabled = tikla != null, modifier = Modifier.size(boy.dp),
        shape = RoundedCornerShape(16.dp), color = Color.White, border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)
    ) {
        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Simge(if (e.tur == "ses") "nota" else "dosya", Vurgu, Modifier.size(26.dp))
            Text(e.ad.substringBeforeLast('.'), color = MetinKoyu, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (e.uzanti.isNotBlank()) Text(e.uzanti, color = SolukKoyu, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Yazı kutusunun üstünde: eklenmiş ama gönderilmemiş dosyalar, ✕ ile kaldırılır. */
@Composable
fun EkSeridi() {
    if (Motor.ekler.isEmpty()) return
    LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Motor.ekler.toList(), key = { it.id }) { e ->
            Box(Modifier.size(64.dp)) {
                if (e.tur == "resim") {
                    val b = ekResmi(e, 200)
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(KremKoyu)) {
                        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                } else DosyaKarti(e, 64)
                Box(
                    Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(MetinKoyu.copy(alpha = 0.8f))
                        .clickable { Motor.ekler.remove(e) },
                    contentAlignment = Alignment.Center
                ) { Simge("kapat", KremAcik, Modifier.size(11.dp)) }
            }
        }
    }
}

/** Sohbetteki kullanıcı mesajının ekleri: çok resim eğik kolaj, tek resim, dosyalar kare kart. */
@Composable
fun EkGosterimi(ekler: List<Ek>) {
    if (ekler.isEmpty()) return
    val resimler = ekler.filter { it.tur == "resim" }
    val digerleri = ekler.filter { it.tur != "resim" }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (resimler.size == 1) {
            val b = ekResmi(resimler[0])
            Box(Modifier.size(200.dp).clip(RoundedCornerShape(18.dp)).background(KremKoyu).clickable { Motor.ekGoruntule = resimler to 0 }) {
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        } else if (resimler.size > 1) {
            val gorunen = resimler.take(4)
            Box(Modifier.size(width = 220.dp, height = 190.dp).clickable { Motor.ekGoruntule = resimler to 0 }) {
                gorunen.forEachIndexed { i, e ->
                    val b = ekResmi(e, 400)
                    val aci = listOf(-7f, 5f, -3f, 8f)[i]
                    val kayma = listOf(0, 18, 36, 52)[i]
                    Box(
                        Modifier.align(Alignment.CenterStart).offset(x = kayma.dp).size(130.dp, 160.dp)
                            .graphicsLayer { rotationZ = aci }
                            .clip(RoundedCornerShape(14.dp)).background(Color.White).padding(3.dp).clip(RoundedCornerShape(11.dp)).background(KremKoyu)
                    ) { if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                if (resimler.size > 4) Text(
                    "+${resimler.size - 4}", Modifier.align(Alignment.BottomEnd).clip(CircleShape).background(MetinKoyu.copy(alpha = 0.75f)).padding(horizontal = 9.dp, vertical = 4.dp),
                    color = KremAcik, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (digerleri.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { digerleri.forEach { DosyaKarti(it) } }
        }
    }
}

/** Tam ekran resim görüntüleyici: sırayla gezilir, çift parmakla yakınlaşılır. */
@Composable
fun EkGoruntuleyici() {
    val g = Motor.ekGoruntule ?: return
    BackHandler { Motor.ekGoruntule = null }
    val durum = rememberPagerState(g.second) { g.first.size }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f))) {
        HorizontalPager(durum, Modifier.fillMaxSize()) { s ->
            var olcek by remember { mutableStateOf(1f) }
            val b = ekResmi(g.first[s], 1800)
            Box(
                // Yalnızca iki parmakla yakınlaştırma yakalanır; tek parmak kaydırması sayfa geçişine kalır
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val olay = awaitPointerEvent()
                            if (olay.changes.count { it.pressed } > 1) {
                                olcek = (olcek * olay.calculateZoom()).coerceIn(1f, 4f)
                                olay.changes.forEach { it.consume() }
                            }
                        } while (olay.changes.any { it.pressed })
                        if (olcek < 1.05f) olcek = 1f
                    }
                },
                contentAlignment = Alignment.Center
            ) {
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { scaleX = olcek; scaleY = olcek }, contentScale = ContentScale.Fit)
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${durum.currentPage + 1} / ${g.first.size}", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { Motor.ekGoruntule = null }, contentAlignment = Alignment.Center) {
                Simge("kapat", Color.White, Modifier.size(18.dp))
            }
        }
    }
}

/** Yazı kutusunun solundaki "+" düğmesi. */
@Composable
fun ArtiDugmesi(modifier: Modifier = Modifier) {
    Yuvarlak(modifier.size(42.dp), YuzeyAcik, { Motor.ekPaneli = true }, YuzeyKenar) { Simge("arti", MetinKoyu, Modifier.size(22.dp)) }
}
