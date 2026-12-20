package com.edith.asistan

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ───────────────────────── Uzantılar (MCP) ─────────────────────────

/** Uzantının sitesinden küçük simgeyi çeker, dosyaya kaydeder; bulunamazsa null (baş harf gösterilir). */
private suspend fun uzantiIkonu(ctx: android.content.Context, url: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
    val host = runCatching { android.net.Uri.parse(url).host }.getOrNull().orEmpty()
    if (host.isBlank()) return@withContext null
    val klasor = File(ctx.filesDir, "uzanti_ikon").apply { mkdirs() }
    val dosya = File(klasor, host.replace(Regex("[^A-Za-z0-9.-]"), "_") + ".img")
    if (dosya.exists() && dosya.length() > 0) return@withContext runCatching { android.graphics.BitmapFactory.decodeFile(dosya.path) }.getOrNull()
    if (dosya.exists()) return@withContext null   // daha önce bulunamadı (boş kayıt)
    val adaylar = listOf(host) + host.split(".").takeLast(2).joinToString(".").let { if (it != host) listOf(it) else emptyList() }
    for (h in adaylar) {
        val bayt = runCatching {
            val c = okhttp3.OkHttpClient.Builder().connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS).callTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()
            c.newCall(okhttp3.Request.Builder().url("https://icons.duckduckgo.com/ip3/$h.ico").build()).execute().use { r ->
                if (r.isSuccessful) r.body?.bytes() else null
            }
        }.getOrNull()
        if (bayt != null && bayt.size > 100) {
            val bmp = runCatching { android.graphics.BitmapFactory.decodeByteArray(bayt, 0, bayt.size) }.getOrNull()
            if (bmp != null) { dosya.writeBytes(bayt); return@withContext bmp }
        }
    }
    dosya.writeBytes(ByteArray(0))
    null
}

@Composable
private fun UzantiSimgesi(b: Baglanti, boyut: androidx.compose.ui.unit.Dp = 38.dp) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val resim by produceState<android.graphics.Bitmap?>(null, b.url, b.resim) {
        value = (if (b.resim.isNotBlank()) withContext(Dispatchers.IO) { runCatching { android.graphics.BitmapFactory.decodeFile(File(ctx.filesDir, b.resim).path) }.getOrNull() } else null)
            ?: uzantiIkonu(ctx, b.url)
    }
    Box(Modifier.size(boyut).clip(RoundedCornerShape(10.dp)).background(KremKoyu), contentAlignment = Alignment.Center) {
        val r = resim
        if (r != null) Image(r.asImageBitmap(), null, Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit)
        else Text(b.ad.take(1).uppercase(), color = Vurgu, fontFamily = FontFamily.Serif, fontSize = 18.sp)
    }
}

/** Adresi anahtar ya da gizli değer göstermeden yazar: ?… sonrası ve kullanıcı bilgisi gizlenir. */
private fun gizliAdres(url: String): String = runCatching {
    val u = android.net.Uri.parse(url)
    val yol = u.path.orEmpty().let { if (it == "/") "" else it }
    (u.scheme?.let { "$it://" } ?: "") + u.host.orEmpty() + yol + (if (!u.query.isNullOrEmpty() || u.userInfo != null) "?…" else "")
}.getOrDefault("••••")

private fun araAdi(ad: String) = ad.replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.uppercase() }

private fun izinYazisi(i: String) = when (i) { "her" -> "Her zaman"; "yok" -> "Kullanma"; else -> "Sor" }

@Composable
private fun YuvarlakDugme(simge: String, renk: androidx.compose.ui.graphics.Color = MetinKrem, tikla: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Yuzey).clickable(onClick = tikla), contentAlignment = Alignment.Center) {
        Simge(simge, renk, Modifier.size(21.dp))
    }
}

@Composable
fun SayfaBaglanti(geri: () -> Unit) {
    val a = Motor.ayarlar
    var liste by remember { mutableStateOf(a.baglantilar) }
    var secili by remember { mutableStateOf<String?>(null) }
    var form by remember { mutableStateOf<Baglanti?>(null) }   // düzenlenen (null + formAcik=true → yeni)
    var formAcik by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()

    fun kaydet(l: List<Baglanti>) { liste = l; a.baglantilar = l }

    BackHandler(formAcik || secili != null) { if (formAcik) { formAcik = false; form = null } else secili = null }

    val sb = liste.firstOrNull { it.id == secili }
    if (formAcik) {
        UzantiFormu(form, { formAcik = false; form = null }) { b ->
            val varMi = liste.any { it.id == b.id }
            kaydet(if (varMi) liste.map { if (it.id == b.id) b else it } else liste + b)
            Motor.mcpSil(b)
            kapsam.launch { Motor.mcpBaglan(b) }   // eklenince otomatik bağlanır
            formAcik = false; form = null
        }
        return
    }
    if (sb != null) {
        UzantiDetay(sb, { secili = null }, { form = sb; formAcik = true }, ::kaydet, { liste })
        return
    }

    SayfaCerceve("Uzantılar", geri) {
        Text(
            "Uzantılar, yapay zekanın kullanabildiği dış araçlardır (takvim, notlar, müzik gibi). Her aracın için izni sen belirlersin.",
            Modifier.padding(horizontal = 22.dp), color = SolukKrem, fontSize = 13.sp, lineHeight = 18.sp
        )
        // İnce ekleme kartı: yumuşak degrade, vurgu renginde simge ve "+" düğmesi
        val ks = RoundedCornerShape(20.dp)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(ks)
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Krem, Vurgu.copy(alpha = 0.22f).compositeOver(Krem))))
                .border(1.dp, Vurgu.copy(alpha = 0.45f), ks)
                .clickable { form = null; formAcik = true }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Vurgu), contentAlignment = Alignment.Center) {
                Simge("baglanti", OnVurgu, Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Uzantı ekle", color = MetinKoyu, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Yeni bir araç adresi bağla", color = SolukKoyu, fontSize = 12.sp)
            }
            Box(Modifier.size(34.dp).clip(CircleShape).background(Visne), contentAlignment = Alignment.Center) { Simge("arti", MetinKrem, Modifier.size(18.dp)) }
        }
        if (liste.isEmpty()) Text("Henüz uzantı yok.", Modifier.padding(horizontal = 22.dp), color = SolukKrem, fontSize = 13.sp)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            liste.forEach { b ->
                val d = Motor.mcpDurum[b.id]
                val sayi = Motor.mcpAraclarListesi(b).size
                val bagli = d?.startsWith("Bağlı") == true
                Row(
                    Modifier.fillMaxWidth().clip(ks).background(Krem).border(1.dp, KremKoyu, ks)
                        .clickable { secili = b.id }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UzantiSimgesi(b)
                    Text(b.ad, Modifier.weight(1f), color = MetinKoyu, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val (zemin, renk) = if (!b.acik) KremKoyu to SolukKoyu else if (bagli) Vurgu.copy(alpha = 0.18f) to Vurgu else Hata.copy(alpha = 0.16f) to Hata
                    Text(
                        if (!b.acik) "kapalı" else if (bagli) "$sayi" else "!",
                        Modifier.clip(RoundedCornerShape(50)).background(zemin).padding(horizontal = 11.dp, vertical = 4.dp),
                        color = renk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun UzantiDetay(b0: Baglanti, geri: () -> Unit, duzenle: () -> Unit, kaydet: (List<Baglanti>) -> Unit, liste: () -> List<Baglanti>) {
    val kapsam = rememberCoroutineScope()
    val b = liste().firstOrNull { it.id == b0.id } ?: b0
    val durum = Motor.mcpDurum[b.id]
    val baglaniyor = durum == "Bağlanıyor…"
    var silSor by remember { mutableStateOf(false) }
    var izinAraci by remember { mutableStateOf<McpArac?>(null) }
    val donus by rememberInfiniteTransition(label = "yenile").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "d")
    LaunchedEffect(b.id) { if (b.acik && Motor.mcpDurum[b.id] == null) Motor.mcpBaglan(b) }

    SayfaCerceve(b.ad, geri, sag = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            YuvarlakDugme("cop", tikla = { silSor = true })
            YuvarlakDugme("kalem", tikla = duzenle)
            Box(Modifier.size(42.dp).clip(CircleShape).background(Yuzey).clickable { if (!baglaniyor) kapsam.launch { Motor.mcpBaglan(b) } }, contentAlignment = Alignment.Center) {
                Simge("yenile", MetinKrem, Modifier.size(22.dp).rotate(if (baglaniyor) donus else 0f))
            }
        }
    }) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(Krem)
                .border(1.dp, KremKoyu, RoundedCornerShape(18.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                UzantiSimgesi(b, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text("Uzantı adresi", color = SolukKoyu, fontSize = 12.sp)
                    Text(gizliAdres(b.url), color = MetinKoyu, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            val bagli = durum?.startsWith("Bağlı") == true
            Etiket(durum ?: if (b.acik) "bağlanmadı" else "kapalı", if (bagli) "ok" else if (durum != null && !baglaniyor) "hata" else "gri")
            Anahtarli("Uzantı etkin", "Kapalıyken bu uzantının araçları yapay zekaya hiç gösterilmez.", b.acik) { v ->
                kaydet(liste().map { if (it.id == b.id) it.copy(acik = v) else it })
                if (v) kapsam.launch { Motor.mcpBaglan(b) }
            }
        }
        val araclar = Motor.mcpAraclarListesi(b)
        Text("Araçlar", Modifier.padding(horizontal = 22.dp), color = SolukKrem, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp)
        if (araclar.isEmpty()) Text(
            if (baglaniyor) "Bağlanıyor…" else "Araç listesi yok. Sağ üstteki yenile düğmesine dokun.",
            Modifier.padding(horizontal = 22.dp), color = SolukKrem, fontSize = 13.sp
        )
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            araclar.forEach { ar ->
                val izin = b.izin(ar.ad)
                val ks = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().clip(ks).background(Krem).border(1.dp, KremKoyu, ks)
                        .clickable { izinAraci = ar }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(araAdi(ar.ad), color = MetinKoyu, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ar.aciklama.isNotBlank()) Text(ar.aciklama.lines().first().take(70), color = SolukKoyu, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        izinYazisi(izin),
                        color = when (izin) { "her" -> Vurgu; "yok" -> SolukKoyu; else -> MetinKoyu },
                        fontSize = 13.sp, fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    izinAraci?.let { ar ->
        AlertDialog(
            onDismissRequest = { izinAraci = null },
            containerColor = Krem,
            title = { Text(araAdi(ar.ad), color = MetinKoyu) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ar.aciklama.isNotBlank()) Text(ar.aciklama.take(200), color = SolukKoyu, fontSize = 12.sp, lineHeight = 16.sp)
                    listOfNotNull(if (silmeAraci(ar.ad)) null else "her" to "Her zaman izin ver", "sor" to "Sor", "yok" to "Kullanma").forEach { (kod, yazi) ->
                        val sec = b.izin(ar.ad) == kod
                        val sekil = RoundedCornerShape(50)
                        Box(
                            Modifier.fillMaxWidth().height(42.dp).clip(sekil).background(if (sec) Visne else KremKoyu)
                                .clickable { kaydet(liste().map { if (it.id == b.id) it.izinVer(ar.ad, kod) else it }); izinAraci = null },
                            contentAlignment = Alignment.Center
                        ) { Text(yazi, color = if (sec) MetinKrem else MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            },
            confirmButton = {}
        )
    }
    if (silSor) AlertDialog(
        onDismissRequest = { silSor = false },
        containerColor = Krem,
        title = { Text("Uzantı silinsin mi?", color = MetinKoyu) },
        text = { Text("“${b.ad}” ve bu uzantının izinleri silinir.", color = MetinKoyu) },
        confirmButton = { Dugme("Sil", DugmeTuru.TEHLIKE) { Motor.mcpSil(b); kaydet(liste().filter { it.id != b.id }); silSor = false; geri() } },
        dismissButton = { Dugme("Vazgeç") { silSor = false } }
    )
}

/** Seçilen resmi (en çok ~2048 px) açar ve fotoğrafın yönünü düzeltir; resim olarak açılamazsa null. */
private fun resmiAc(c: android.content.Context, kaynak: android.net.Uri): android.graphics.Bitmap? = runCatching {
    val sinir = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(kaynak)?.use { android.graphics.BitmapFactory.decodeStream(it, null, sinir) }
    if (sinir.outWidth <= 0 || sinir.outHeight <= 0) return null
    var ornek = 1
    while (maxOf(sinir.outWidth, sinir.outHeight) / ornek > 2048) ornek *= 2
    val bmp = c.contentResolver.openInputStream(kaynak)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = ornek })
    } ?: return null
    val yon = c.contentResolver.openInputStream(kaynak)?.use {
        android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
    } ?: android.media.ExifInterface.ORIENTATION_NORMAL
    val m = android.graphics.Matrix()
    when (yon) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        else -> return bmp
    }
    android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}.getOrNull()

/** Kırpılmış kare resmi 256 px'e küçültüp yeni bir PNG olarak yazar (yalnızca piksel verisi kalır); yolu (filesDir'e göre) döndürür. */
private fun resmiKaydet(c: android.content.Context, bmp: android.graphics.Bitmap, id: String): String? = runCatching {
    val k = android.graphics.Bitmap.createScaledBitmap(bmp, 256, 256, true)
    val yol = "uzanti_resim/$id.png"
    val f = File(c.filesDir, yol).also { it.parentFile?.mkdirs() }
    f.outputStream().use { k.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    yol
}.getOrNull()

/** Kare kırpma paneli: resmi parmakla kaydır, iki parmakla yakınlaştır; çerçevenin içi kaydedilir. */
@Composable
private fun ResimKirpma(bmp: android.graphics.Bitmap, tamam: (android.graphics.Bitmap) -> Unit, vazgec: () -> Unit) {
    BackHandler { vazgec() }
    val img = remember(bmp) { bmp.asImageBitmap() }
    var z by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).statusBarsPadding().navigationBarsPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val yogun = with(androidx.compose.ui.platform.LocalDensity.current) { 50.dp.toPx() }
            val cy = h / 2f - yogun
            val kare = minOf(w, h) * 0.86f
            val s0 = kare / minOf(bmp.width, bmp.height)
            fun kisit() {
                val sc = s0 * z
                val mx = ((bmp.width * sc - kare) / 2f).coerceAtLeast(0f)
                val my = ((bmp.height * sc - kare) / 2f).coerceAtLeast(0f)
                ox = ox.coerceIn(-mx, mx); oy = oy.coerceIn(-my, my)
            }
            Canvas(Modifier.fillMaxSize().pointerInput(kare) {
                detectTransformGestures { _, pan, zoom, _ -> z = (z * zoom).coerceIn(1f, 6f); ox += pan.x; oy += pan.y; kisit() }
            }) {
                val sc = s0 * z
                val dw = bmp.width * sc
                val dh = bmp.height * sc
                drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset((w / 2f + ox - dw / 2f).toInt(), (cy + oy - dh / 2f).toInt()), dstSize = androidx.compose.ui.unit.IntSize(dw.toInt(), dh.toInt()))
                val l = w / 2f - kare / 2f
                val t = cy - kare / 2f
                val ort = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f)
                drawRect(ort, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(w, t))
                drawRect(ort, androidx.compose.ui.geometry.Offset(0f, t + kare), androidx.compose.ui.geometry.Size(w, h - t - kare))
                drawRect(ort, androidx.compose.ui.geometry.Offset(0f, t), androidx.compose.ui.geometry.Size(l, kare))
                drawRect(ort, androidx.compose.ui.geometry.Offset(l + kare, t), androidx.compose.ui.geometry.Size(w - l - kare, kare))
                val cizgi = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f)
                for (n in 1..2) {
                    drawLine(cizgi, androidx.compose.ui.geometry.Offset(l + kare * n / 3f, t), androidx.compose.ui.geometry.Offset(l + kare * n / 3f, t + kare), 1.dp.toPx())
                    drawLine(cizgi, androidx.compose.ui.geometry.Offset(l, t + kare * n / 3f), androidx.compose.ui.geometry.Offset(l + kare, t + kare * n / 3f), 1.dp.toPx())
                }
                drawRect(androidx.compose.ui.graphics.Color.White, androidx.compose.ui.geometry.Offset(l, t), androidx.compose.ui.geometry.Size(kare, kare), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Kaydırarak yerleştir, iki parmakla yakınlaştır", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Dugme("Vazgeç", DugmeTuru.IKINCIL, Modifier.weight(1f), vazgec)
                    Dugme("Tamam", DugmeTuru.BIRINCIL, Modifier.weight(1f)) {
                        val sc = s0 * z
                        val sol = (bmp.width / 2f + (-kare / 2f - ox) / sc).toInt().coerceIn(0, bmp.width - 1)
                        val ust = (bmp.height / 2f + (-kare / 2f - oy) / sc).toInt().coerceIn(0, bmp.height - 1)
                        val boy = (kare / sc).toInt().coerceAtLeast(1).coerceAtMost(minOf(bmp.width - sol, bmp.height - ust))
                        tamam(android.graphics.Bitmap.createBitmap(bmp, sol, ust, boy, boy))
                    }
                }
            }
        }
    }
}

/** Tam ekran: uzantı ekleme ya da düzenleme. Anahtar yazılırsa "Authorization: Bearer …" olarak gönderilir. */
@Composable
private fun UzantiFormu(mevcut: Baglanti?, kapat: () -> Unit, kaydet: (Baglanti) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val kimlik = remember { mevcut?.id ?: java.util.UUID.randomUUID().toString().take(8) }
    var ad by remember { mutableStateOf(mevcut?.ad ?: "") }
    var url by remember { mutableStateOf(mevcut?.url ?: "") }
    var anahtar by remember { mutableStateOf(mevcut?.baslik?.removePrefix("Authorization: Bearer ") ?: "") }
    var resim by remember { mutableStateOf(mevcut?.resim ?: "") }
    var resimSurum by remember { mutableStateOf(0) }
    // Anahtar ilk girişte açık görünür; sonraki düzenlemelerde gizli gelir, göz simgesiyle açılır
    val ilkGiris = mevcut == null || mevcut.baslik.isBlank()
    var gorunur by remember { mutableStateOf(ilkGiris) }
    var adHata by remember { mutableStateOf(false) }
    var urlHata by remember { mutableStateOf(false) }
    var sonuc by remember { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()
    var kirpilacak by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var resimHata by remember { mutableStateOf<String?>(null) }
    val secici = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u ->
        if (u != null) {
            val b = resmiAc(ctx, u)
            if (b == null) resimHata = "Bu dosya resim olarak açılamadı." else { resimHata = null; kirpilacak = b }
        }
    }
    fun baslikYap(): String {
        val t = anahtar.trim()
        return if (t.isBlank()) "" else if (t.contains(":")) t else "Authorization: Bearer $t"
    }
    kirpilacak?.let { b ->
        ResimKirpma(b, { k ->
            val yol = resmiKaydet(ctx, k, kimlik)
            if (yol == null) resimHata = "Resim kaydedilemedi." else { resim = yol; resimSurum++; resimHata = null }
            kirpilacak = null
        }, { kirpilacak = null })
        return
    }
    SayfaCerceve(if (mevcut == null) "Uzantı ekle" else "Uzantıyı düzenle", kapat) {
        Bolum("Uzantı bilgileri", "Uzantının adresi genellikle https://…/mcp biçimindedir.") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.runtime.key(resim, resimSurum) { UzantiSimgesi(Baglanti(id = kimlik, ad = ad.ifBlank { "?" }, url = url, resim = resim), 56.dp) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Dugme("Resim seç", DugmeTuru.IKINCIL) { secici.launch("image/*") }
                    if (resim.isNotBlank()) Dugme("Resmi kaldır", DugmeTuru.IKINCIL) { File(ctx.filesDir, resim).delete(); resim = ""; resimSurum++ }
                }
            }
            resimHata?.let { Text(it, color = Hata, fontSize = 12.sp) }
            Text("Ad", color = SolukKoyu, fontSize = 12.sp)
            Alan(ad, { ad = it; adHata = false }, "Kartta görünecek ad")
            if (adHata) Text("Uzantı adı gerekli.", color = Hata, fontSize = 12.sp)
            Text("Adres", color = SolukKoyu, fontSize = 12.sp)
            Alan(url, { url = it; urlHata = false }, "https://…/mcp")
            if (urlHata) Text("Uzantı adresi gerekli.", color = Hata, fontSize = 12.sp)
            Text("Anahtar / token (varsa)", color = SolukKoyu, fontSize = 12.sp)
            androidx.compose.material3.OutlinedTextField(
                value = anahtar, onValueChange = { anahtar = it }, modifier = Modifier.fillMaxWidth(), singleLine = false,
                visualTransformation = if (gorunur) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                placeholder = { Text("Boş bırakılabilir", color = SolukKoyu) },
                shape = RoundedCornerShape(14.dp),
                trailingIcon = if (!ilkGiris) ({
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { gorunur = !gorunur }, contentAlignment = Alignment.Center) {
                        Simge(if (gorunur) "goz_kapali" else "goz", SolukKoyu, Modifier.size(22.dp))
                    }
                }) else null,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Vurgu, unfocusedBorderColor = KremKoyu,
                    focusedContainerColor = KremAcik, unfocusedContainerColor = KremAcik, cursorColor = Vurgu,
                    focusedTextColor = MetinKoyu, unfocusedTextColor = MetinKoyu
                )
            )
            sonuc?.let { Text(it, color = if (it.startsWith("Bağlandı")) Yesil else Hata, fontSize = 12.sp) }
            Dugme("Bağlantıyı dene", DugmeTuru.IKINCIL, Modifier.fillMaxWidth()) {
                if (url.isBlank()) { urlHata = true; return@Dugme }
                sonuc = "Deneniyor…"
                kapsam.launch {
                    sonuc = try { "Bağlandı · ${Motor.mcpDene(url.trim(), baslikYap())} araç" } catch (e: Exception) { UygulamaLog.kullaniciMesaji(e) }
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dugme("Vazgeç", DugmeTuru.IKINCIL, Modifier.weight(1f), kapat)
            Dugme(if (mevcut == null) "Ekle" else "Kaydet", DugmeTuru.BIRINCIL, Modifier.weight(1f)) {
                adHata = ad.isBlank()
                urlHata = url.isBlank()
                if (!adHata && !urlHata) {
                    val u = url.trim()
                    val a2 = ad.trim()
                    kaydet(mevcut?.copy(ad = a2, url = u, baslik = baslikYap(), resim = resim) ?: Baglanti(id = kimlik, ad = a2, url = u, baslik = baslikYap(), resim = resim))
                }
            }
        }
    }
}
