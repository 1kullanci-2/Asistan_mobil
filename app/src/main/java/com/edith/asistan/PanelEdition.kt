package com.edith.asistan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * "[AEK] Edition": arka planı olmayan panel. Ekranın hangi arayüzünde açıldıysa küre onun üstünde döner;
 * yazılar sağda (sen) ve solda (yapay zeka) durur, kartlar alttan kayarak gelir.
 */
@Composable
fun DinlemePaneliEdition(tamEkran: Boolean, kapat: () -> Unit) {
    val ctx = LocalContext.current
    val yazi = Motor.panelYazi
    var metin by remember { mutableStateOf("") }
    val odak = remember { FocusRequester() }
    val klavye = LocalSoftwareKeyboardController.current
    val titresim = LocalHapticFeedback.current
    val kapsam = rememberCoroutineScope()
    val sarsinti = remember { Animatable(0f) }
    var surukle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(yazi) {
        if (!tamEkran) OverlayHost.yaziModu(ctx, yazi)
        if (yazi) {
            kotlinx.coroutines.delay(150)
            runCatching { odak.requestFocus(); klavye?.show() }
        }
    }

    val cevap = if (Motor.akanMetin.isNotBlank()) Motor.akanMetin
    else if (Motor.faz != Faz.ISLE) Motor.mesajlar.lastOrNull { !it.kullanici && !it.not }?.metin.orEmpty() else ""
    val sonMesaj = Motor.mesajlar.lastOrNull { !it.kullanici && !it.not }
    val kartVar = Motor.panelCevap && Motor.faz != Faz.ISLE && sonMesaj != null && (sonMesaj.kisiler.isNotEmpty() || sonMesaj.sarki != null)
    val cevapVar = Motor.panelCevap && cevap.isNotBlank()
    val kullaniciMetin = if (Motor.faz == Faz.KOMUT && Motor.canli.isNotBlank()) Motor.canli
    else Motor.mesajlar.lastOrNull { it.kullanici }?.metin.orEmpty().takeIf { Motor.panelCevap || Motor.faz == Faz.ISLE }.orEmpty()

    val dis = if (tamEkran) Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { Motor.disaDokunuldu() }
    else Modifier.fillMaxWidth().height(520.dp)
    val golge = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 8f)

    Box(dis) {
        // Küre (dalgalara dokunmak hiçbir şey yapmaz)
        Box(
            Modifier.align(if (tamEkran) Alignment.Center else Alignment.TopCenter).then(if (tamEkran) Modifier.offset(y = (-30).dp) else Modifier.padding(top = 70.dp)).size(270.dp)
        ) { AekKure() }

        if (tamEkran && Motor.kapatSorusu) Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { KapatSorusu(kapat) }

        // Ses aç/kapat: sağ üstte küçük
        Box(
            Modifier.align(Alignment.TopEnd).padding(12.dp).size(38.dp).clip(CircleShape).clickable { Motor.sesDegistir() },
            contentAlignment = Alignment.Center
        ) { Simge(if (Motor.sesKapaliMi()) "hoparlor_kapali" else "hoparlor", Color.White.copy(alpha = 0.85f), Modifier.size(22.dp)) }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .then(if (tamEkran) Modifier.imePadding() else Modifier).navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Senin yazın: sağda, tema renginde. Yazıya dokununca yazı/mikrofon kipi değişir.
            Column(
                Modifier.align(Alignment.End).widthIn(max = 280.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (yazi) { Motor.panelYazi = false; Motor.sesliKomut() }
                        else { Motor.dinlemeyiIptal(); Motor.panelYazi = true }
                    }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.End
            ) {
                Simge(if (yazi) "mik" else "klavye", lerp(Vurgu, Color.White, 0.5f), Modifier.size(18.dp))
                val gosterilen = if (kullaniciMetin.isNotBlank()) kullaniciMetin else if (!yazi && Motor.faz == Faz.KOMUT) "Dinliyorum…" else ""
                if (gosterilen.isNotBlank()) Text(
                    gosterilen, textAlign = TextAlign.End, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = TextStyle(color = lerp(Vurgu, Color.White, 0.4f), fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 25.sp, shadow = golge)
                )
            }

            // Yapay zeka cevabı: solda, soluk. Basılı tutunca titrer; sonra yukarı kaydırınca sohbet açılır.
            if (cevapVar) Text(
                cevap, maxLines = 6, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Start).widthIn(max = 300.dp)
                    .offset { IntOffset(sarsinti.value.toInt(), 0) }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                surukle = 0f
                                titresim.performHapticFeedback(HapticFeedbackType.LongPress)
                                kapsam.launch {
                                    repeat(3) { sarsinti.animateTo(8f, tween(40)); sarsinti.animateTo(-8f, tween(40)) }
                                    sarsinti.animateTo(0f, tween(40))
                                }
                            },
                            onDragEnd = { if (surukle < -110f) { Motor.uygulamayiAc(); Motor.panelKapat(); Panel.gizle() }; surukle = 0f },
                            onDragCancel = { surukle = 0f }
                        ) { _, d -> surukle += d.y }
                    },
                style = TextStyle(color = Color.White.copy(alpha = 0.68f), fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 22.sp, shadow = golge)
            )
            if (Motor.faz == Faz.ISLE && cevap.isBlank() && Motor.adim.isNotBlank()) Text(
                Motor.adim + "…", modifier = Modifier.align(Alignment.Start),
                style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, shadow = golge)
            )

            // Kişi / şarkı kartları: alttan yaylanarak kayar
            AnimatedVisibility(
                visible = kartVar,
                enter = slideInVertically(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow)) { it + 80 } + fadeIn(tween(250)),
                exit = slideOutVertically(tween(220)) { it + 80 } + fadeOut(tween(180))
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sonMesaj != null) {
                        if (sonMesaj.kisiler.isNotEmpty()) KisiSayfali(sonMesaj.kisiler, sonMesaj.waTur, sonMesaj.waMetin)
                        sonMesaj.sarki?.let { SarkiKarti(it) }
                    }
                }
            }

            if (yazi) {
                val bekliyor = Motor.faz == Faz.ISLE
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.TextField(
                        value = metin, onValueChange = { metin = it },
                        modifier = Modifier.weight(1f).focusRequester(odak),
                        placeholder = { Text("Mesaj yaz…", color = Color.White.copy(alpha = 0.6f)) },
                        maxLines = 3,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                        colors = androidx.compose.material3.TextFieldDefaults.colors(
                            focusedContainerColor = Color.Black.copy(alpha = 0.35f), unfocusedContainerColor = Color.Black.copy(alpha = 0.35f),
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = Vurgu, focusedTextColor = Color.White, unfocusedTextColor = Color.White
                        )
                    )
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(if (!bekliyor && metin.isBlank()) Vurgu.copy(alpha = 0.5f) else Vurgu)
                            .clickable {
                                if (bekliyor) Motor.durdur()
                                else if (metin.isNotBlank()) { Motor.gonder(metin, sesli = false); metin = "" }
                            },
                        contentAlignment = Alignment.Center
                    ) { Simge(if (bekliyor) "durdur" else "gonder", OnVurgu, Modifier.size(if (bekliyor) 18.dp else 22.dp)) }
                }
            }
        }
    }
}

/** İç içe geçmiş dalgalı halkalar: dinlerken sesle kabarır, düşünürken döner, konuşurken nefes alır. */
@Composable
fun AekKure() {
    var t by remember { mutableFloatStateOf(0f) }
    var donus by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var son = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { n ->
                if (son != 0L) {
                    val dt = (n - son) / 1e9f
                    t += dt
                    donus += dt * (if (Motor.faz == Faz.ISLE) 1.1f else 0.12f)
                }
                son = n
            }
        }
    }
    val hedef = when (Motor.faz) {
        Faz.KOMUT -> 0.1f + Motor.seviye * 0.9f
        else -> 0f
    }
    val genlik by animateFloatAsState(hedef, tween(110), label = "aekGenlik")
    val acik = lerp(Vurgu, Color.White, 0.55f)
    Canvas(Modifier.fillMaxSize()) {
        val taban = size.minDimension * 0.2f
        val nefes = if (Motor.faz == Faz.KONUS) 1f + 0.06f * sin(t * 2.2f) else 1f
        val moda = Motor.faz
        for (k in 0 until 5) {
            val r0 = taban * (0.55f + k * 0.32f) * nefes
            val yon = if (k % 2 == 0) 1f else -1f
            val p = Path()
            val n = 120
            for (i in 0..n) {
                val a = (i.toFloat() / n) * 2f * PI.toFloat()
                val loplar = 6 + k
                val w = sin(a * loplar + t * (1.4f + k * 0.4f) * yon + donus * 3f) * 0.5f + sin(a * 3f - t * 1.1f + k) * 0.5f
                val oynak = when (moda) {
                    Faz.KOMUT -> taban * 0.5f * genlik * (1f + k * 0.15f)
                    Faz.ISLE -> taban * 0.12f
                    else -> taban * 0.05f
                }
                val rr = r0 + w * oynak
                val ac = a + donus * yon
                val x = center.x + cos(ac) * rr
                val y = center.y + sin(ac) * rr
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            val renk = lerp(acik, Vurgu, k / 4f)
            val kalin = (3.4f - k * 0.38f).dp.toPx()
            drawPath(p, Color.Black.copy(alpha = 0.28f), style = Stroke(kalin + 2.5.dp.toPx(), join = StrokeJoin.Round))
            drawPath(p, renk.copy(alpha = 1f - k * 0.1f), style = Stroke(kalin, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val cr = taban * 0.42f * nefes
        drawCircle(Color.Black.copy(alpha = 0.25f), cr + 2.dp.toPx(), center)
        drawCircle(Brush.radialGradient(listOf(Color.White, acik), center - Offset(cr * 0.3f, cr * 0.3f), cr * 1.4f), cr, center)
    }
}
