package com.edith.asistan

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

/** Düz krem yüzey: degrade, gölge ya da parıltı yok. */
fun Modifier.kart(sekil: Shape = RoundedCornerShape(22.dp), renk: Color = Krem): Modifier = this
    .clip(sekil)
    .background(renk)
    .border(1.dp, KremKoyu, sekil)

/** Düz kart yüzeyi: dolgu + ince kenar. */
fun Modifier.cam(sekil: Shape = RoundedCornerShape(22.dp), guc: Float = 1f): Modifier = this
    .clip(sekil)
    .background(Yuzey)
    .border(1.dp, YuzeyKenar, sekil)

private fun karsilama(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Günaydın"
    in 12..17 -> "İyi günler"
    in 18..22 -> "İyi akşamlar"
    else -> "İyi geceler"
}

/** Açılış: sistemin gösterdiği simgeli zeminle aynı görünümden başlar; çubuklar sırayla nefes alır, sonra uygulamaya geçilir. */
@Composable
fun AcilisAnimasyonu() {
    var bitti by remember { mutableStateOf(Motor.acilisGoruldu) }
    if (bitti) return
    val dalga = remember { androidx.compose.animation.core.Animatable(0f) }
    val sol = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(Unit) {
        dalga.animateTo(1f, tween(950, easing = androidx.compose.animation.core.LinearEasing))
        sol.animateTo(0f, tween(300))
        Motor.acilisGoruldu = true
        bitti = true
    }
    Box(Modifier.fillMaxSize().alpha(sol.value).background(Visne), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(
            Modifier.size(120.dp).graphicsLayer {
                val k = 1f + (1f - sol.value) * 0.14f
                scaleX = k; scaleY = k
            }
        ) {
            val u = size.width / 108f
            drawRoundRect(Krem, Offset(6f * u, 6f * u), androidx.compose.ui.geometry.Size(96f * u, 96f * u),
                androidx.compose.ui.geometry.CornerRadius(24f * u))
            val yuk = listOf(22f, 46f, 66f, 40f, 16f)
            yuk.forEachIndexed { i, h ->
                val t = (dalga.value * 1.6f - i * 0.12f).coerceIn(0f, 1f)
                val k = 1f - 0.5f * kotlin.math.sin(Math.PI.toFloat() * t)
                val boy = h * k * u
                drawRoundRect(
                    Vurgu, Offset((20f + i * 16f) * u, 54f * u - boy / 2),
                    androidx.compose.ui.geometry.Size(8f * u, boy), androidx.compose.ui.geometry.CornerRadius(4f * u)
                )
            }
        }
    }
}

@Composable
fun Uygulama(onMik: (Boolean) -> Unit, onIzin: (Array<String>) -> Unit = {}) {
    // Yan panel ya da ayarlar açılınca klavye açık kalmasın
    val klavye = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val odakYonet = androidx.compose.ui.platform.LocalFocusManager.current
    val metinDisiIs = Motor.menuAcik || Motor.ayarAcik || Motor.ekPaneli || Motor.modelPaneli || Motor.mesajMenusu >= 0 ||
        Motor.mesajUyari != null || Motor.onay != null || Motor.ekGoruntule != null || Motor.ekCiz != null || Motor.dosyaPaneli != null
    LaunchedEffect(metinDisiIs) {
        if (metinDisiIs) { odakYonet.clearFocus(); klavye?.hide() }
    }
    Box(
        Modifier.fillMaxSize().background(Visne)
    ) {
        if (Motor.kurulumGoster) {
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { KurulumEkrani(onIzin) }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                UstCubuk { Motor.menuAcik = true }
                Sohbet(Modifier.weight(1f))
                GirisCubugu(onMik)
            }
            YanPanel()
            if (Motor.ayarAcik) AyarlarEkrani { Motor.ayarAcik = false }
            if (Motor.egitimAcik) EgitimEkrani()
            OnayDiyalogu()
            AracIzinDiyalogu()
            ModelPaneli()
            IslemPaneli()
            MesajMenusu()
            EkPaneli()
            EkGoruntuleyici()
            EkCizimKatmani()
            DosyaPaneli()
            MesajUyarisi()
            GuncellemePaneli()
            IpucuPaneli()
        }
        AcilisAnimasyonu()
    }
}

@Composable
fun OnayDiyalogu() {
    val o = Motor.onay ?: return
    AlertDialog(
        onDismissRequest = { Motor.onayCevap(false) },
        containerColor = Krem,
        title = { Text("Onay gerekiyor", color = MetinKoyu) },
        text = { Text(o.soru, color = MetinKoyu) },
        confirmButton = {
            Text("Evet", Modifier.clickable { Motor.onayCevap(true) }.padding(12.dp), color = Vurgu, fontWeight = FontWeight.SemiBold)
        },
        dismissButton = {
            Text("Hayır", Modifier.clickable { Motor.onayCevap(false) }.padding(12.dp), color = SolukKoyu)
        }
    )
}

/** Bir uzantı aracı "Sor" modundayken kullanılmak istendiğinde açılan izin penceresi. */
@Composable
fun AracIzinDiyalogu() {
    val o = Motor.aracIzni ?: return
    AlertDialog(
        onDismissRequest = { Motor.aracIzniCevap("yok0") },
        containerColor = Krem,
        title = { Text("Araç izni", color = MetinKoyu) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("“${o.uzanti}” uzantısından “${o.arac}” aracı kullanılmak isteniyor.", color = MetinKoyu, fontSize = 15.sp)
                if (o.aciklama.isNotBlank()) Text(o.aciklama.take(160), color = SolukKoyu, fontSize = 12.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(4.dp))
                val sekil = RoundedCornerShape(50)
                listOfNotNull(
                    if (silmeAraci(o.arac)) null else Triple("her", "Her zaman izin ver", true),
                    Triple("bir", "Bu seferlik izin ver", silmeAraci(o.arac)),
                    Triple("yok0", "İzin verme", false),
                    Triple("yok", "Bir daha kullanma", false)
                ).forEach { (kod, yazi, vurgulu) ->
                    Box(
                        Modifier.fillMaxWidth().height(42.dp).clip(sekil).background(if (vurgulu) Visne else KremKoyu)
                            .clickable { Motor.aracIzniCevap(kod) },
                        contentAlignment = Alignment.Center
                    ) { Text(yazi, color = if (vurgulu) MetinKrem else MetinKoyu, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun UstCubuk(menu: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        CamDugme("menu", menu)
        Spacer(Modifier.weight(1f))
        CamDugme("yeni_sohbet") { Motor.yeniSohbet() }
    }
}

/** Yarı saydam film + ince parlak kenar: bulanıklık olmadan cam hissi verir. */
@Composable
fun CamDugme(simge: String, tikla: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).background(Yuzey)
            .border(1.dp, YuzeyKenar, CircleShape).clickable(onClick = tikla),
        contentAlignment = Alignment.Center
    ) { Simge(simge, MetinKrem, Modifier.size(22.dp)) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun YanPanel() {
    BackHandler(enabled = Motor.menuAcik) { Motor.menuAcik = false }
    var silinecek by remember { mutableStateOf<SohbetBaslik?>(null) }
    var menuId by remember { mutableStateOf<String?>(null) }
    var adDegisecek by remember { mutableStateOf<SohbetBaslik?>(null) }
    var yeniAd by remember { mutableStateOf("") }
    AnimatedVisibility(visible = Motor.menuAcik, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(Color(0x59000000))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.menuAcik = false }
        )
    }
    AnimatedVisibility(
        visible = Motor.menuAcik,
        enter = slideInHorizontally { -it },
        exit = slideOutHorizontally { -it }
    ) {
        val sekil = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
        Column(
            Modifier.fillMaxHeight().width(304.dp).clip(sekil).background(VisneKoyu)
                .border(1.dp, YuzeyKenar, sekil)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .statusBarsPadding().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Krem),
                    contentAlignment = Alignment.Center
                ) { Simge("canli", Vurgu, Modifier.size(22.dp)) }
                Spacer(Modifier.width(12.dp))
                Text("E.D.I.T.H.", Modifier.weight(1f), color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 22.sp)
                CamDugme("ayar") { Motor.menuAcik = false; Motor.ayarAcik = true }
            }
            androidx.compose.material3.Surface(onClick = { Motor.yeniSohbet() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Krem, contentColor = MetinKoyu) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Simge("yeni", MetinKoyu, Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Yeni sohbet", color = MetinKoyu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Text("SOHBETLER", Modifier.padding(start = 8.dp, top = 4.dp), color = SolukKrem, fontSize = 11.sp, letterSpacing = 1.2.sp)
            if (Motor.sohbetler.isEmpty()) {
                Text("Henüz sohbet yok.", Modifier.padding(start = 6.dp), color = SolukKrem, fontSize = 13.sp)
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(Motor.sohbetler, key = { it.id }) { sb ->
                    val secili = sb.id == Motor.aktifId
                    Box {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(if (secili) YuzeyAcik else Color.Transparent)
                                .combinedClickable(onClick = { Motor.sohbetAc(sb.id) }, onLongClick = { menuId = sb.id })
                                .padding(start = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.width(3.dp).height(20.dp).clip(RoundedCornerShape(50)).background(if (secili) Krem else Color.Transparent))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                sb.baslik, Modifier.weight(1f).padding(vertical = 12.dp), color = MetinKrem, fontSize = 15.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Yuvarlak(Modifier.size(40.dp), Color.Transparent, { menuId = sb.id }) { Simge("daha", SolukKrem, Modifier.size(20.dp)) }
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = menuId == sb.id,
                            onDismissRequest = { menuId = null },
                            offset = androidx.compose.ui.unit.DpOffset(96.dp, 0.dp),
                            modifier = Modifier.width(208.dp),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = Krem,
                            tonalElevation = 0.dp,
                            shadowElevation = 12.dp,
                            border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)
                        ) {
                            @Composable
                            fun MenuSatiri(simge: String, yazi: String, renk: Color, tikla: () -> Unit) {
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(yazi, color = renk, fontFamily = FontFamily.Serif, fontSize = 16.sp) },
                                    leadingIcon = {
                                        Box(Modifier.size(34.dp).clip(CircleShape).background(KremKoyu), contentAlignment = Alignment.Center) {
                                            Simge(simge, renk, Modifier.size(18.dp))
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(14.dp)),
                                    onClick = tikla
                                )
                            }
                            MenuSatiri("kalem", "Ad değiştir", MetinKoyu) { menuId = null; adDegisecek = sb; yeniAd = sb.baslik }
                            MenuSatiri("cop", "Sil", Hata) { menuId = null; silinecek = sb }
                        }
                    }
                }
            }
        }
    }
    adDegisecek?.let { sb ->
        AlertDialog(
            onDismissRequest = { adDegisecek = null },
            containerColor = Krem,
            title = { Text("Sohbet adı", color = MetinKoyu) },
            text = {
                androidx.compose.material3.TextField(
                    value = yeniAd, onValueChange = { yeniAd = it.take(60) }, singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = KremAcik, unfocusedContainerColor = KremAcik,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = Vurgu, focusedTextColor = MetinKoyu, unfocusedTextColor = MetinKoyu
                    )
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { Motor.sohbetAdDegistir(sb.id, yeniAd); adDegisecek = null }) {
                    Text("Kaydet", color = Vurgu, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { adDegisecek = null }) { Text("Vazgeç", color = SolukKoyu) } }
        )
    }
    silinecek?.let { sb ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            containerColor = Krem,
            title = { Text("Sohbet silinsin mi?", color = MetinKoyu) },
            text = { Text("“${sb.baslik}” bu telefondan kalıcı olarak silinir.", color = MetinKoyu) },
            confirmButton = {
                Text(
                    "Sil", Modifier.clickable { Motor.sohbetSil(sb.id); silinecek = null }.padding(12.dp),
                    color = Hata, fontWeight = FontWeight.SemiBold
                )
            },
            dismissButton = { Text("Vazgeç", Modifier.clickable { silinecek = null }.padding(12.dp), color = SolukKoyu) }
        )
    }
}

@Composable
fun Sohbet(mod: Modifier) {
    val liste = rememberLazyListState()
    val alt = remember {
        listOf("Bugün ne yapıyoruz?", "Nasılsınız?", "E.D.I.T.H.'e hoş geldiniz", "Size nasıl yardımcı olabilirim?").random()
    }
    val canliVar = false   // sesli mesaj artık sohbette değil, yazı kutusunda canlı yazılır
    val akan = Motor.akanMetin.isNotBlank() && (Motor.faz == Faz.ISLE || Motor.faz == Faz.KONUS)
    val adet = Motor.mesajlar.size + (if (Motor.faz == Faz.ISLE || akan) 1 else 0) + (if (canliVar) 1 else 0) +
        (if (Motor.hata != null) 1 else 0)
    LaunchedEffect(adet, Motor.canli, Motor.akanMetin.length / 40) { if (adet > 0) liste.animateScrollToItem(adet - 1) }

    if (Motor.mesajlar.isEmpty() && Motor.faz != Faz.ISLE && !canliVar) {
        Box(mod.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(karsilama(), color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 32.sp)
                Text(alt, color = SolukKrem, fontFamily = FontFamily.Serif, fontSize = 17.sp, textAlign = TextAlign.Center)
                Motor.indirme?.let { Text(it, color = VurguAcik, fontSize = 13.sp) }
                Motor.hata?.let { Text(it, color = HataAcik, fontSize = 13.sp) }
            }
        }
        return
    }
    LazyColumn(
        mod.fillMaxWidth(),
        state = liste,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        val sonAsistan = Motor.mesajlar.indexOfLast { !it.kullanici && !it.not }
        itemsIndexed(Motor.mesajlar) { i, m ->
            if (m.not) NotSatiri(m.metin) else if (m.kullanici) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EkGosterimi(m.ekler)
                    if (m.metin.isNotBlank()) KullaniciBalonu(m.metin, 1f) { Motor.mesajMenusu = i }
                }
            }
            else {
                val okuyor = Motor.faz == Faz.KONUS && (if (Motor.okunanMesaj >= 0) i == Motor.okunanMesaj else i == sonAsistan)
                AsistanMesaji(m, okuyor, onSes = { if (okuyor) Motor.sesDuraklat() else Motor.mesajiOku(i) }, tikla = { Motor.mesajMenusu = i })
            }
        }
        if (akan) item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (Motor.canliIslemler.isNotEmpty()) AracSatiri(Motor.canliIslemler, Motor.islemEtiket, Motor.canliDetayId, Motor.islemSimgesi)
                    Spacer(Modifier.weight(1f))
                    val okuyor = Motor.faz == Faz.KONUS && Motor.okunanMesaj < 0
                    SesDugmesi(okuyor) { if (okuyor) Motor.sesDuraklat() }
                }
                AsistanMetni(Motor.akanMetin)
            }
        } else if (Motor.faz == Faz.ISLE) item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Motor.canliIslemler.isNotEmpty()) AracSatiri(Motor.canliIslemler, Motor.islemEtiket, Motor.canliDetayId, Motor.islemSimgesi)
                Dusunuyor()
            }
        }
        Motor.indirme?.let { t -> item { Text(t, color = VurguAcik, fontSize = 13.sp) } }
        Motor.hata?.let { h -> item { Text(h, color = HataAcik, fontSize = 13.sp) } }
    }
}

@Composable
fun NotSatiri(metin: String) {
    Text(metin, Modifier.fillMaxWidth(), color = SolukKrem, fontSize = 12.sp, textAlign = TextAlign.Center)
}

@Composable
fun KullaniciBalonu(metin: String, alfa: Float, tikla: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(
            metin,
            Modifier.widthIn(max = 300.dp).alpha(alfa)
                .cam(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .clickable(enabled = tikla != null) { tikla?.invoke() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            color = MetinKoyu, fontSize = 16.sp
        )
    }
}

@Composable
fun AsistanMetni(metin: String) {
    SelectionContainer {
        Text(metin, color = MetinKrem, fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 27.sp)
    }
}

/** Mesajın üstündeki ses düğmesi: o an okunan cevapta duraklat, diğerlerinde hoparlör (dokununca o mesaj yeniden okunur). */
@Composable
fun SesDugmesi(okuyor: Boolean, tikla: () -> Unit) {
    Yuvarlak(Modifier.size(36.dp), if (okuyor) Vurgu else Color.Transparent, tikla) {
        androidx.compose.animation.AnimatedContent(
            targetState = okuyor,
            transitionSpec = { (fadeIn(tween(140)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.6f)) },
            label = "ses"
        ) { o -> Simge(if (o) "duraklat" else "hoparlor", if (o) OnVurgu else SolukKrem, Modifier.size(if (o) 18.dp else 21.dp)) }
    }
}

/** Düşünürken parlayan yazı; araç çalışırken hangi araç olduğu da görünür. */
@Composable
fun Dusunuyor() {
    val t = rememberInfiniteTransition(label = "dusunuyor")
    val kay by t.animateFloat(-260f, 700f, infiniteRepeatable(tween(1700, easing = LinearEasing)), label = "kay")
    val soluk = MetinKrem.copy(alpha = 0.5f)
    val firca = Brush.linearGradient(listOf(soluk, MetinKrem, soluk), start = Offset(kay, 0f), end = Offset(kay + 260f, 0f))
    val yazi = if (Motor.adim.isNotBlank()) Motor.adim + "…" else "Düşünüyor…"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DusunenIkon(MetinKrem)
        Text(yazi, style = TextStyle(brush = firca, fontFamily = FontFamily.Serif, fontSize = 16.sp))
    }
}

@Composable
fun AsistanMesaji(m: Mesaj, okuyor: Boolean, onSes: () -> Unit, tikla: () -> Unit = {}) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = tikla), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (m.araclar.isNotEmpty()) AracSatiri(m.araclar, detayId = m.detayId)
            Spacer(Modifier.weight(1f))
            SesDugmesi(okuyor, onSes)
        }
        AsistanMetni(m.metin)
        if (m.kisiler.isNotEmpty()) KisiKartlari(m.kisiler, m.waTur, m.waMetin)
        m.sarki?.let { SarkiKarti(it) }
        if (m.sira.isNotEmpty()) SiraKartlari(m.sira)
        m.ekler.filter { it.tur == "uretilen" }.forEach { DosyaSatiri(it) }
    }
}

/** "İşlemler ⌄" satırı: dokununca kullanılan işlemler alttan açılan bir panelde listelenir. */
@Composable
fun AracSatiri(araclar: List<String>, etiket: String = "", detayId: String = "", simge: String = "") {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable {
            Motor.islemDetayId = detayId
            Motor.islemSohbetId = Motor.aktifId ?: ""
            Motor.islemler = araclar
        }.padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (etiket.isNotBlank()) {
            Simge(islemSimge(simge), SolukKrem, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(etiket.ifBlank { "İşlemler" }, color = SolukKrem, fontSize = 13.sp)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(20.dp).clip(CircleShape).background(SolukKrem.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Simge("ok_asagi", SolukKrem, Modifier.size(12.dp))
        }
    }
}

/** İşlem türüne uygun simge adı. */
fun islemSimge(ad: String): String = when {
    ad == "web_ara" -> "web"
    ad == "dosya_olustur" -> "dosya"
    ad.startsWith("tel_fener") -> "fener"
    ad == "tel_kisi_ara" -> "kullanici"
    ad == "tel_ara" -> "telefon"
    ad.startsWith("tel_muzik") -> "nota"
    ad == "tel_whatsapp" -> "gonder"
    else -> "ayar"
}

fun islemAdi(s: String): String = when (s) {
    "web_ara" -> "Web'de arama yapıldı"
    "dosya_olustur" -> "Dosya oluşturuldu"
    "tel_fener_ac" -> "Fener açıldı"
    "tel_fener_kapat" -> "Fener kapatıldı"
    "tel_fener" -> "Fener denendi"
    "tel_ara" -> "Arama başlatıldı"
    "tel_kisi_ara" -> "Rehberde kişi arandı"
    "tel_muzik" -> "Müzik denetlendi"
    "tel_muzik_baslat" -> "Müzik başlatıldı"
    "tel_muzik_durdur" -> "Müzik durduruldu"
    "tel_muzik_sonraki" -> "Sonraki şarkıya geçildi"
    "tel_muzik_sira" -> "Sıradaki şarkılar listelendi"
    "tel_whatsapp" -> "WhatsApp işlemi"
    "tel_muzik_onceki" -> "Önceki şarkıya dönüldü"
    else -> islemAdiGenel(s)
}

private fun islemAdiGenel(s: String): String =
    s.substringAfterLast("__").replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

/** Bir işlemin ayrıntısı: web aramasında sorgu ve kaynaklar, araçlarda gönderilen değerler ve dönen sonuç. */
@Composable
private fun IslemDetayi(d: Detay) {
    val baglam = androidx.compose.ui.platform.LocalContext.current
    fun ac(url: String) = runCatching {
        baglam.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val web = d.ad == "web_ara"
    val tel = d.ad.startsWith("tel_")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(KremKoyu).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (web) "Aranan" else if (tel) "Komut" else "Gönderilen değerler", color = SolukKoyu, fontSize = 11.sp)
        Text(d.girdi, color = MetinKoyu, fontSize = 13.sp, fontFamily = if (web || tel) FontFamily.Default else FontFamily.Monospace)
        if (d.kaynaklar.isNotEmpty()) {
            Text("Bulunan siteler", color = SolukKoyu, fontSize = 11.sp)
            d.kaynaklar.forEach { k ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { ac(k.adres) }.padding(vertical = 2.dp)) {
                    Text(k.baslik.ifBlank { k.adres }, color = Vurgu, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(k.adres.removePrefix("https://").removePrefix("http://"), color = SolukKoyu, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        if (d.sonuc.isNotBlank()) {
            Text(if (web) "Özet" else if (tel) "Sonuç" else "Dönen sonuç", color = SolukKoyu, fontSize = 11.sp)
            Text(d.sonuc.take(if (web) 500 else 700) + if (d.sonuc.length > (if (web) 500 else 700)) "…" else "", color = MetinKoyu, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/** Müzik komutundan sonra çalan şarkı: kapak, ad, sanatçı ve durum. */
@Composable
fun SarkiKarti(s: Sarki) {
    val kapak by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, s.kapak) {
        value = if (s.kapak.isBlank()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { android.graphics.BitmapFactory.decodeFile(s.kapak) }.getOrNull()
        }
    }
    val sekil = RoundedCornerShape(16.dp)
    androidx.compose.material3.Surface(Modifier.fillMaxWidth(), shape = sekil, color = KremAcik, border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)) {
    Row(
        Modifier.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(KremKoyu), contentAlignment = Alignment.Center) {
            val b = kapak
            if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Simge("nota", Vurgu, Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (s.durum.isNotBlank()) Text(s.durum, color = Vurgu, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(s.baslik, color = MetinKoyu, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (s.sanatci.isNotBlank()) Text(s.sanatci, color = SolukKoyu, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
    }
}

/** Müzik uygulamasının çalma sırası: kapak, ad, sanatçı ve "çal" düğmesi. */
@Composable
fun SiraKartlari(liste: List<SiraSarki>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        liste.forEach { s ->
            val kapak by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, s.kapak) {
                value = if (s.kapak.isBlank()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { android.graphics.BitmapFactory.decodeFile(s.kapak) }.getOrNull()
                }
            }
            androidx.compose.material3.Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = KremAcik, border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(KremKoyu), contentAlignment = Alignment.Center) {
                        val b = kapak
                        if (b != null) androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else Simge("nota", Vurgu, Modifier.size(24.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(s.baslik, color = MetinKoyu, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        if (s.sanatci.isNotBlank()) Text(s.sanatci, color = SolukKoyu, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Yuvarlak(Modifier.size(42.dp), Vurgu, { Motor.siraCal(s) }) { Simge("oynat", OnVurgu, Modifier.size(20.dp)) }
                }
            }
        }
    }
}

/** Rehberden bulunan kişiler: resim (varsa), ad, numara ve "Ara" düğmesi; her kartın yanında seçim numarası. */
@Composable
fun KisiKartlari(kisiler: List<Kisi>, waTur: String = "", waMetin: String = "", baslangic: Int = 0) {
    val baglam = androidx.compose.ui.platform.LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        kisiler.forEachIndexed { i, k ->
            val resim by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, k.foto) {
                value = if (k.foto.isBlank()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { baglam.contentResolver.openInputStream(android.net.Uri.parse(k.foto))?.use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull()
                }
            }
            val sekil = RoundedCornerShape(16.dp)
            androidx.compose.material3.Surface(Modifier.fillMaxWidth(), shape = sekil, color = KremAcik, border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${baslangic + i + 1}", color = SolukKoyu, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(14.dp))
                Box(Modifier.size(40.dp).clip(CircleShape).background(KremKoyu), contentAlignment = Alignment.Center) {
                    val b = resim
                    if (b != null) androidx.compose.foundation.Image(
                        b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    ) else Text(k.ad.take(1).uppercase(), color = Vurgu, fontFamily = FontFamily.Serif, fontSize = 18.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text(k.ad, color = MetinKoyu, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text((if (k.etiket.isNotBlank()) k.etiket + " · " else "") + k.numara + (if (waTur.isNotEmpty()) " · WhatsApp" else ""), color = SolukKoyu, fontSize = 12.sp)
                }
                Yuvarlak(Modifier.size(42.dp), Vurgu, { if (waTur.isNotEmpty()) Motor.whatsappKart(k, waTur, waMetin) else Motor.kisiAra(k) }) { Simge(if (waTur == "mesaj") "gonder" else "telefon", OnVurgu, Modifier.size(20.dp)) }
            }
            }
        }
    }
}

/** Panelde kişi kartları: en çok 2'şerli sayfalar halinde kaydırılır; altta hangi sayfada olunduğunu gösteren noktalar. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun KisiSayfali(kisiler: List<Kisi>, waTur: String = "", waMetin: String = "") {
    if (kisiler.size <= 2) { KisiKartlari(kisiler, waTur, waMetin); return }
    val sayfalar = kisiler.chunked(2)
    val durum = androidx.compose.foundation.pager.rememberPagerState { sayfalar.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.pager.HorizontalPager(durum, Modifier.fillMaxWidth(), pageSpacing = 10.dp, verticalAlignment = Alignment.Top) { n ->
            KisiKartlari(sayfalar[n], waTur, waMetin, baslangic = n * 2)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            sayfalar.indices.forEach { n ->
                val sec = durum.currentPage == n
                val gen by androidx.compose.animation.core.animateDpAsState(if (sec) 16.dp else 6.dp, tween(200), label = "nokta")
                Box(Modifier.height(6.dp).width(gen).clip(CircleShape).background(if (sec) Vurgu else KremKoyu))
            }
        }
    }
}

/** İşlemler listesi: alttan açılır, her işlem ayrı bir satırda. */
@Composable
fun IslemPaneli() {
    val liste = Motor.islemler
    BackHandler(liste != null) { Motor.islemler = null }
    val detaylar by androidx.compose.runtime.produceState(emptyList<Detay>(), Motor.islemDetayId, liste) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            IslemDetay.al(Motor.ctx, Motor.islemSohbetId, Motor.islemDetayId)
        }
    }
    AnimatedVisibility(visible = liste != null, enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.islemler = null },
            contentAlignment = Alignment.BottomCenter
        ) {
            val sekil = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                Modifier.fillMaxWidth().clip(sekil).background(Krem).border(1.dp, KremKoyu, sekil)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("İşlemler", color = MetinKoyu, fontFamily = FontFamily.Serif, fontSize = 20.sp)
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Her işlem kendi kartında: aynı türden kaç tane olursa olsun hepsi ayrı listelenir
                    (liste ?: emptyList()).withIndex().toList().forEach { (sira, ad) ->
                        val k = RoundedCornerShape(16.dp)
                        val kacinci = (liste ?: emptyList()).take(sira + 1).count { it == ad }
                        val buDetay = detaylar.filter { it.ad == ad }.drop(kacinci - 1).take(1)
                        var acik by remember(liste) { mutableStateOf(false) }
                        androidx.compose.material3.Surface(
                            onClick = { acik = !acik }, enabled = buDetay.isNotEmpty(), modifier = Modifier.fillMaxWidth().animateContentSize(),
                            shape = k, color = KremAcik, border = androidx.compose.foundation.BorderStroke(1.dp, KremKoyu)
                        ) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Simge(islemSimge(ad), Vurgu, Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(islemAdi(ad), Modifier.weight(1f), color = MetinKoyu, fontSize = 15.sp)
                                if (buDetay.isNotEmpty()) {
                                    val donus by androidx.compose.animation.core.animateFloatAsState(if (acik) 180f else 0f, label = "ok")
                                    Box(Modifier.size(24.dp).clip(CircleShape).background(KremKoyu), contentAlignment = Alignment.Center) {
                                        Simge("ok_asagi", SolukKoyu, Modifier.size(14.dp).graphicsLayer { rotationZ = donus })
                                    }
                                }
                            }
                            if (acik) buDetay.forEach { d -> IslemDetayi(d) }
                        }
                        }
                    }
                }
            }
        }
    }
}

/** Model seçici düğme: simge olarak durur; dinleme sırasında küçülüp ✕'e döner (dinlemeyi iptal edip yazılanı siler). */
@Composable
fun ModelDugmesi(dinliyor: Boolean, iptal: () -> Unit) {
    val boy by androidx.compose.animation.core.animateDpAsState(
        if (dinliyor) 34.dp else 42.dp,
        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 300f), label = "model"
    )
    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
        Yuvarlak(Modifier.size(boy), YuzeyAcik, { if (dinliyor) iptal() else Motor.modelPaneli = true }, YuzeyKenar) {
            AnimatedContent(
                targetState = dinliyor,
                transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.5f)) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.5f)) },
                label = "model-ikon"
            ) { d -> Simge(if (d) "kapat" else "model", MetinKrem, Modifier.size(if (d) 14.dp else 22.dp)) }
        }
    }
}

@Composable
fun GirisCubugu(onMik: (Boolean) -> Unit) {
    var metin by remember { mutableStateOf("") }
    // Gönderilmemiş yazı sohbet başına taslak olarak saklanır; sohbete dönünce kaldığın yerden devam edersin
    val taslakId = Motor.aktifId ?: ""
    var taslakHazir by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(taslakId) {
        // Yeni (boş) oturumda taslak yüklenmez; 0.3.51'den kalmış eski kayıt da temizlenir
        if (taslakId.isEmpty()) Motor.ayarlar.taslakYaz("", "") else metin = Motor.ayarlar.taslakOku(taslakId)
        taslakHazir = taslakId
    }
    // Yalnızca başlamış (en az bir mesajı olan) sohbetlerin taslağı saklanır; boş yeni oturumunki saklanmaz
    LaunchedEffect(metin) { if (taslakHazir == taslakId && taslakId.isNotEmpty() && !Motor.dikte) Motor.ayarlar.taslakYaz(taslakId, metin) }
    var onEk by remember { mutableStateOf("") }   // dikte başlarken kutuda olan yazı
    val dinliyor = Motor.faz == Faz.KOMUT
    val dikte = dinliyor && Motor.dikte
    val canliDinleme = dinliyor && !Motor.dikte
    val bekliyor = Motor.faz == Faz.ISLE
    val duzenle = Motor.duzenleIndex >= 0
    LaunchedEffect(Motor.duzenleIndex) { if (Motor.duzenleIndex >= 0) metin = Motor.duzenleMetin }
    // Dikte: söylenenler kutuya canlı yazılır ve kutuda kalır
    LaunchedEffect(Motor.canli, dikte) {
        if (dikte) metin = if (Motor.canli.isBlank()) onEk else (onEk.trimEnd() + " " + Motor.canli).trim()
    }
    // Canlı (otomatik gönderen) dinlemede söylenenler yalnızca kutuda gösterilir
    val gosterilen = if (canliDinleme) Motor.canli else metin
    val yaziVar = metin.isNotBlank() || (Motor.ekler.isNotEmpty() && !dinliyor)
    val klavyeAcik = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val genis = klavyeAcik || gosterilen.isNotBlank() || dinliyor || Motor.ekler.isNotEmpty()
    val sekil = RoundedCornerShape(if (genis) 28.dp else 32.dp)
    val tekDugme = canliDinleme || bekliyor
    val odak = remember { androidx.compose.ui.focus.FocusRequester() }

    /** Dinlemeyi bırakır; söylenenler kutuda kalır, istenirse elle düzenlenir ya da mikrofonla devam edilir. */
    fun sesiDurdur() {
        val t = if (canliDinleme) Motor.canli.trim() else metin
        Motor.dinlemeyiIptal()
        metin = t
    }

    /** ✕: dinlemeyi iptal eder; bu dinlemede yazılanlar silinir. */
    fun sesiIptalEt() {
        Motor.dinlemeyiIptal()
        metin = if (dikte) onEk else metin
    }

    /** İlk kullanımda kısa bir açıklama paneli gösterir; "Başla" denince eylem yapılır. */
    fun ipucuylaYap(tur: String, eylem: () -> Unit) {
        val a = Motor.ayarlar
        val goruldu = if (tur == "dikte") a.ipucuDikte else a.ipucuCanli
        if (goruldu) eylem() else { Motor.ipucu = tur; Motor.ipucuSonra = eylem }
    }

    val butonlar: @Composable () -> Unit = {
        val yay = androidx.compose.animation.core.spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.55f, stiffness = 280f)
        // Soldaki düğme: mikrofon (dikte) ya da dikteyi durduran kare. Canlı dinleme ve bekleme sırasında sağdakine kayıp kaybolur.
        val tek = canliDinleme || bekliyor
        val solGen by androidx.compose.animation.core.animateDpAsState(if (tek) 0.dp else 42.dp, yay, label = "sol")
        val aralik by androidx.compose.animation.core.animateDpAsState(if (tek) 0.dp else 8.dp, yay, label = "aralik")
        if (solGen > 1.dp) {
            Yuvarlak(
                Modifier.width(solGen.coerceAtLeast(0.dp)).height(42.dp), if (dikte) Vurgu else YuzeyAcik,
                { if (dikte) sesiDurdur() else ipucuylaYap("dikte") { onEk = metin; onMik(true) } }, YuzeyKenar
            ) {
                if (solGen > 28.dp) AnimatedContent(
                    targetState = dikte,
                    transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.5f)) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.5f)) },
                    label = "sol-ikon"
                ) { d -> Simge(if (d) "durdur" else "mik", if (d) OnVurgu else MetinKrem, Modifier.size(if (d) 16.dp else 21.dp)) }
            }
            Spacer(Modifier.width(aralik.coerceAtLeast(0.dp)))
        }
        val sag = when {
            bekliyor || canliDinleme -> 2      // kare: durdur (canlıda durdurup gönderir)
            dikte || yaziVar -> 1              // gönder
            else -> 0                          // canlı konuşma
        }
        Yuvarlak(Modifier.size(42.dp), if (sag == 1 && dikte) Yesil else Vurgu, {
                when {
                    bekliyor -> Motor.durdur()
                    canliDinleme -> {
                        val t = Motor.canli.trim()
                        Motor.dinlemeyiIptal()
                        if (t.isNotEmpty()) Motor.gonder(t, sesli = true)
                    }
                    dikte -> {
                        val t = metin.trim()
                        Motor.dinlemeyiIptal()
                        if (t.isNotEmpty()) { Motor.gonder(t, sesli = true); metin = "" }
                    }
                    duzenle -> if (yaziVar) { Motor.duzenleGonder(metin.trim()); metin = "" }
                    yaziVar -> { Motor.gonder(metin, sesli = false); metin = "" }
                    else -> ipucuylaYap("canli") { onMik(false) }
                }
            }) {
            AnimatedContent(
                targetState = sag,
                transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f)) },
                label = "sag-ikon"
            ) { d -> Simge(when (d) { 2 -> "durdur"; 1 -> "gonder"; else -> "canli" }, OnVurgu, Modifier.size(if (d == 2) 16.dp else 22.dp)) }
        }
    }

    val yaziStili = androidx.compose.ui.text.TextStyle(color = MetinKoyu, fontSize = 17.sp, lineHeight = 23.sp)
    val alan: @Composable (Modifier) -> Unit = { mod ->
        androidx.compose.foundation.text.BasicTextField(
            value = gosterilen,
            onValueChange = { if (!dinliyor) metin = it },
            readOnly = dinliyor,
            textStyle = yaziStili,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Vurgu),
            maxLines = if (genis) 6 else 1,
            modifier = mod.focusRequester(odak).onFocusChanged { if (it.isFocused && Motor.faz == Faz.KOMUT) sesiDurdur() },
            decorationBox = { ic ->
                Box(Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = if (genis) 8.dp else 0.dp), contentAlignment = Alignment.CenterStart) {
                    if (gosterilen.isEmpty()) Text(if (dinliyor) "Dinleniyor…" else "Mesaj yaz…", color = MetinKoyu.copy(alpha = 0.55f), fontSize = 17.sp)
                    ic()
                }
            }
        )
    }

    Column {
        EkSeridi()
        if (duzenle) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mesaj düzenleniyor · bundan sonrası silinecek", Modifier.weight(1f), color = SolukKrem, fontSize = 13.sp)
                Text("Vazgeç", Modifier.clip(RoundedCornerShape(8.dp)).clickable { Motor.duzenleIptal(); metin = "" }.padding(6.dp), color = MetinKrem, fontSize = 13.sp)
            }
        }
        // Alan her iki düzende de Box'ın ilk çocuğudur: yer değiştirmediği için odak ve klavye korunur.
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
                .cam(sekil)
                .animateContentSize(tween(180))
                .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 5.dp)
        ) {
            alan(
                Modifier.fillMaxWidth().padding(
                    start = if (genis) 13.dp else 52.dp,
                    end = if (genis) 8.dp else if (tekDugme) 50.dp else 100.dp,
                    top = if (genis) 4.dp else 0.dp,
                    bottom = if (genis) 52.dp else 0.dp
                ).align(Alignment.TopStart)
            )
            // Hücre bölünmesi gibi: model düğmesi "+" düğmesinin altından yana doğru çıkar, yazı bitince geri girer
            val bolun by androidx.compose.animation.core.animateFloatAsState(
                if (genis && !dinliyor) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.65f, stiffness = 260f), label = "bolun"
            )
            Box(Modifier.align(if (genis) Alignment.BottomStart else Alignment.CenterStart).width(42.dp + 50.dp * bolun).height(42.dp)) {
                if (YerelMotor.yerelMi(Motor.secim)) {
                    // Yerel modelde fotoğraf eki yok: "+" yerine yalnızca model listesini açan düğme durur
                    ModelDugmesi(dinliyor) { sesiIptalEt() }
                } else {
                    if (bolun > 0.01f) Box(
                        Modifier.offset(x = (50.dp * bolun)).graphicsLayer {
                            alpha = bolun.coerceIn(0f, 1f); scaleX = 0.5f + 0.5f * bolun.coerceIn(0f, 1f); scaleY = 0.5f + 0.5f * bolun.coerceIn(0f, 1f)
                        }
                    ) { ModelDugmesi(false) {} }
                    ArtiDugmesi(dinliyor = dinliyor, iptal = { sesiIptalEt() })
                }
            }
            if (genis) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 52.dp, end = 104.dp).height(42.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(visible = dinliyor, enter = fadeIn(tween(200)), exit = fadeOut(tween(150))) {
                        Dalga(Modifier.fillMaxWidth().height(32.dp))
                    }
                }
            }
            Row(
                Modifier.align(if (genis) Alignment.BottomEnd else Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically
            ) { butonlar() }
        }
    }
}

/** Silme/düzenleme sonrasındaki mesajlar da gideceği için kullanıcıyı uyarır. */
@Composable
fun MesajUyarisi() {
    val u = Motor.mesajUyari ?: return
    val sil = u.first == "sil"
    val tekrar = u.first == "tekrar"
    AlertDialog(
        onDismissRequest = { Motor.mesajUyari = null },
        containerColor = Krem,
        title = { Text(if (sil) "Mesaj silinsin mi?" else if (tekrar) "Yeniden denensin mi?" else "Mesaj düzenlensin mi?", color = MetinKoyu, fontFamily = FontFamily.Serif) },
        text = {
            Text(
                if (sil) "Bu ve sonrasındaki mesajlar silinecek." else if (tekrar) "Bu mesajdan sonrası silinecek; aynı mesaj ve ekleriyle istek yeniden gönderilir." else "Bu ve sonrasındaki mesajlar silinecek. Düzenlediğini gönderince cevap yeniden üretilir.",
                color = SolukKoyu, fontSize = 14.sp, lineHeight = 20.sp
            )
        },
        confirmButton = {
            Text(
                if (sil) "Sil" else if (tekrar) "Dene" else "Düzenle",
                Modifier.clickable { Motor.mesajUyari = null; if (sil) Motor.mesajSil(u.second) else if (tekrar) Motor.yenidenDene(u.second) else Motor.duzenleBaslat(u.second) }.padding(12.dp),
                color = if (sil) Hata else Vurgu, fontWeight = FontWeight.SemiBold
            )
        },
        dismissButton = { Text("Vazgeç", Modifier.clickable { Motor.mesajUyari = null }.padding(12.dp), color = SolukKoyu) }
    )
}

/** Mesaja dokununca alttan açılan eylem paneli: kopyala, düzenle (yalnızca kendi mesajların), sil. */
@Composable
fun MesajMenusu() {
    val i = Motor.mesajMenusu
    val m = Motor.mesajlar.getOrNull(i)
    BackHandler(m != null) { Motor.mesajMenusu = -1 }
    val pano = androidx.compose.ui.platform.LocalClipboardManager.current
    AnimatedVisibility(visible = m != null, enter = fadeIn(tween(150)), exit = fadeOut(tween(120))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.mesajMenusu = -1 },
            contentAlignment = Alignment.BottomCenter
        ) {
            val sekil = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                Modifier.fillMaxWidth().clip(sekil).background(Krem).border(1.dp, KremKoyu, sekil)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                @Composable
                fun Satir(simge: String, yazi: String, renk: Color, tikla: () -> Unit) {
                    val k = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(k).background(KremAcik).border(1.dp, KremKoyu, k)
                            .clickable { Motor.mesajMenusu = -1; tikla() }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Simge(simge, renk, Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(yazi, color = renk, fontSize = 16.sp, fontFamily = FontFamily.Serif)
                    }
                }
                Satir("kopya", "Kopyala", MetinKoyu) { m?.let { pano.setText(androidx.compose.ui.text.AnnotatedString(it.metin)) } }
                if (m?.kullanici == true) Satir("kalem", "Düzenle", MetinKoyu) { Motor.duzenleIste(i) }
                if (m?.not != true) Satir("yenile", "Yeniden dene", MetinKoyu) { Motor.yenidenDeneIste(i) }
                Satir("cop", "Sil", Hata) { Motor.mesajSilIste(i) }
            }
        }
    }
}

/** Seçimi ("servis|model") kutuya sığacak kısa bir ada çevirir. */
private fun kisaModel(secim: String): String {
    val m = secim.substringAfter("|", "").substringAfterLast("/").removePrefix("gemini-").removeSuffix(".litertlm")
    return m.ifBlank { "model" }
}

/** Giriş çubuğunun solundaki küçük kutucuk: seçili modeli gösterir, dokununca alt paneli açar. */
@Composable
fun ModelKutusu(mod: Modifier = Modifier) {
    val sekil = RoundedCornerShape(14.dp)
    Text(
        kisaModel(Motor.secim),
        mod.widthIn(max = 92.dp).clip(sekil).background(YuzeyAcik)
            .border(1.dp, YuzeyKenar, sekil)
            .clickable { Motor.modelPaneli = true }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        color = MetinKoyu, fontSize = 11.sp, maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
    )
}

/** Alttan açılan panel: anahtarı girilmiş bütün servislerin seçili modelleri; birine dokunarak geçilir. */
@Composable
fun ModelPaneli() {
    BackHandler(Motor.modelPaneli) { Motor.modelPaneli = false }
    val a = Motor.ayarlar
    AnimatedVisibility(
        visible = Motor.modelPaneli,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(120))
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.modelPaneli = false },
            contentAlignment = Alignment.BottomCenter
        ) {
            val sekil = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                Modifier.fillMaxWidth().clip(sekil).background(Krem)
                    .border(1.dp, KremKoyu, sekil)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Model seç", color = MetinKoyu, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontSize = 20.sp)
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val servisler = Ayarlar.YAPAY_ZEKA_SERVISLER.filter { a.servisAnahtar(it).isNotBlank() }
                val yerelModeller = ModelDeposu.liste(Motor.ctx)
                if (servisler.isEmpty() && yerelModeller.isEmpty()) {
                    Text("Henüz API anahtarı girilmedi. Ayarlar → Yapay zeka bölümünden bir servis ekle.", color = SolukKoyu, fontSize = 14.sp)
                }
                if (yerelModeller.isNotEmpty()) {
                    Text("Bu telefonda", color = SolukKoyu, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    yerelModeller.forEach { f ->
                        val deger = "yerel|${f.name}"
                        val secili = Motor.secim == deger
                        val s2 = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.fillMaxWidth().clip(s2)
                                .background(if (secili) Vurgu.copy(alpha = 0.16f) else KremAcik)
                                .border(1.dp, if (secili) Vurgu else KremKoyu, s2)
                                .clickable { Motor.modelSec(deger) }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(f.name.removeSuffix(".litertlm"), Modifier.weight(1f), color = MetinKoyu, fontSize = 15.sp)
                            if (secili) Text("✓", color = Vurgu, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                servisler.forEach { servis ->
                    Text(Ayarlar.YAPAY_ZEKA_AD[servis] ?: servis, color = SolukKoyu, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    val modeller = a.servisModelleri(servis)
                    if (modeller.isEmpty()) Text("Model seçilmedi (Ayarlar → Yapay zeka).", color = SolukKoyu, fontSize = 13.sp)
                    modeller.forEach { m ->
                        val deger = "$servis|$m"
                        val secili = Motor.secim == deger
                        val s2 = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.fillMaxWidth().clip(s2)
                                .background(if (secili) Vurgu.copy(alpha = 0.16f) else KremAcik)
                                .border(1.dp, if (secili) Vurgu else KremKoyu, s2)
                                .clickable { Motor.modelSec(deger) }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(m, Modifier.weight(1f), color = MetinKoyu, fontSize = 15.sp)
                            if (secili) Text("✓", color = Vurgu, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                }
            }
        }
    }
}
