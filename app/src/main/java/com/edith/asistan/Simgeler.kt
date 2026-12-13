package com.edith.asistan

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/** Sade, geometrik çizgi simgeleri (24 birimlik tuval). */
@Composable
fun Simge(tur: String, renk: Color, mod: Modifier = Modifier) {
    Canvas(mod) {
        val u = size.minDimension / 24f
        val kalem = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tur) {
            "ses" -> { // ses çubukları
                val yuk = listOf(6f, 12f, 17f, 10f, 5f)
                yuk.forEachIndexed { i, h ->
                    val x = (4f + i * 4f) * u
                    drawLine(renk, Offset(x, (12f - h / 2) * u), Offset(x, (12f + h / 2) * u), 2.2f * u, StrokeCap.Round)
                }
            }
            "uyan" -> { // iç içe halkalar
                drawCircle(renk, 2.6f * u, Offset(12f * u, 12f * u))
                drawCircle(renk, 6.6f * u, Offset(12f * u, 12f * u), style = kalem)
                drawCircle(renk.copy(alpha = 0.55f), 10.4f * u, Offset(12f * u, 12f * u), style = kalem)
            }
            "mik" -> {
                drawRoundRect(renk, Offset(9f * u, 3f * u), Size(6f * u, 11f * u), CornerRadius(3f * u), style = kalem)
                drawArc(renk, 0f, 180f, false, Offset(6f * u, 7f * u), Size(12f * u, 10f * u), style = kalem)
                drawLine(renk, Offset(12f * u, 17f * u), Offset(12f * u, 21f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(8.5f * u, 21f * u), Offset(15.5f * u, 21f * u), 1.9f * u, StrokeCap.Round)
            }
            "hoparlor", "hoparlor_kapali" -> {
                val g = Path()
                g.moveTo(4f * u, 9.5f * u); g.lineTo(8f * u, 9.5f * u); g.lineTo(13f * u, 5.5f * u)
                g.lineTo(13f * u, 18.5f * u); g.lineTo(8f * u, 14.5f * u); g.lineTo(4f * u, 14.5f * u); g.close()
                drawPath(g, renk, style = kalem)
                if (tur == "hoparlor") {
                    drawArc(renk, -45f, 90f, false, Offset(9f * u, 8f * u), Size(9f * u, 8f * u), style = kalem)
                    drawArc(renk, -50f, 100f, false, Offset(7f * u, 4.5f * u), Size(14f * u, 15f * u), style = kalem)
                } else {
                    drawLine(renk, Offset(16f * u, 9f * u), Offset(21f * u, 15f * u), 1.9f * u, StrokeCap.Round)
                    drawLine(renk, Offset(21f * u, 9f * u), Offset(16f * u, 15f * u), 1.9f * u, StrokeCap.Round)
                }
            }
            "daha" -> for (y in listOf(5f, 12f, 19f)) drawCircle(renk, 1.8f * u, Offset(12f * u, y * u))
            "ok_asagi" -> {
                val p = Path(); p.moveTo(6f * u, 9f * u); p.lineTo(12f * u, 15f * u); p.lineTo(18f * u, 9f * u)
                drawPath(p, renk, style = kalem)
            }
            "canli" -> { // beş çubuk: canlı konuşma
                val yuk = listOf(6f, 12f, 17f, 12f, 6f)
                yuk.forEachIndexed { i, h ->
                    val x = (3f + i * 4.5f) * u
                    drawLine(renk, Offset(x, (12f - h / 2) * u), Offset(x, (12f + h / 2) * u), 2.6f * u, StrokeCap.Round)
                }
            }
            "kalem" -> {
                val p = Path()
                p.moveTo(4f * u, 20f * u); p.lineTo(5f * u, 15f * u); p.lineTo(15f * u, 5f * u)
                p.lineTo(19f * u, 9f * u); p.lineTo(9f * u, 19f * u); p.close()
                drawPath(p, renk, style = kalem)
                drawLine(renk, Offset(13f * u, 7f * u), Offset(17f * u, 11f * u), 1.9f * u, StrokeCap.Round)
            }
            "kopya" -> {
                drawRoundRect(renk, Offset(8f * u, 8f * u), Size(12f * u, 12f * u), CornerRadius(2.5f * u), style = kalem)
                val p = Path(); p.moveTo(16f * u, 8f * u); p.lineTo(16f * u, 5f * u); p.lineTo(5f * u, 5f * u)
                p.lineTo(5f * u, 16f * u); p.lineTo(8f * u, 16f * u)
                drawPath(p, renk, style = kalem)
            }
            "model", "ai" -> { // ayar çubukları: model / yapay zeka
                drawLine(renk, Offset(4f * u, 8f * u), Offset(20f * u, 8f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(4f * u, 16f * u), Offset(20f * u, 16f * u), 1.9f * u, StrokeCap.Round)
                drawCircle(YuzeyAcik, 2.6f * u, Offset(9f * u, 8f * u))
                drawCircle(renk, 2.6f * u, Offset(9f * u, 8f * u), style = kalem)
                drawCircle(YuzeyAcik, 2.6f * u, Offset(15f * u, 16f * u))
                drawCircle(renk, 2.6f * u, Offset(15f * u, 16f * u), style = kalem)
            }
            "kullanici" -> { // kişi
                drawCircle(renk, 3.6f * u, Offset(12f * u, 8f * u), style = kalem)
                val p = Path()
                p.moveTo(5f * u, 20f * u)
                p.cubicTo(5f * u, 15f * u, 8f * u, 13.5f * u, 12f * u, 13.5f * u)
                p.cubicTo(16f * u, 13.5f * u, 19f * u, 15f * u, 19f * u, 20f * u)
                drawPath(p, renk, style = kalem)
            }
            "arti" -> {
                drawLine(renk, Offset(12f * u, 5f * u), Offset(12f * u, 19f * u), 2.1f * u, StrokeCap.Round)
                drawLine(renk, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), 2.1f * u, StrokeCap.Round)
            }
            "kamera" -> {
                val p = Path()
                p.moveTo(4f * u, 8.5f * u); p.lineTo(8f * u, 8.5f * u); p.lineTo(9.5f * u, 6f * u); p.lineTo(14.5f * u, 6f * u)
                p.lineTo(16f * u, 8.5f * u); p.lineTo(20f * u, 8.5f * u); p.lineTo(20f * u, 18f * u); p.lineTo(4f * u, 18f * u); p.close()
                drawPath(p, renk, style = kalem)
                drawCircle(renk, 3.3f * u, Offset(12f * u, 13f * u), style = kalem)
            }
            "foto" -> {
                drawRoundRect(renk, Offset(4f * u, 5f * u), androidx.compose.ui.geometry.Size(16f * u, 14f * u), androidx.compose.ui.geometry.CornerRadius(2.5f * u), style = kalem)
                drawCircle(renk, 1.6f * u, Offset(9f * u, 10f * u))
                val p = Path()
                p.moveTo(4.5f * u, 17f * u); p.lineTo(9.5f * u, 13f * u); p.lineTo(13f * u, 16f * u); p.lineTo(15.5f * u, 14f * u); p.lineTo(19.5f * u, 17.5f * u)
                drawPath(p, renk, style = kalem)
            }
            "dosya" -> {
                val p = Path()
                p.moveTo(6f * u, 4f * u); p.lineTo(14f * u, 4f * u); p.lineTo(18.5f * u, 8.5f * u); p.lineTo(18.5f * u, 20f * u); p.lineTo(6f * u, 20f * u); p.close()
                drawPath(p, renk, style = kalem)
                drawLine(renk, Offset(14f * u, 4f * u), Offset(14f * u, 8.5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(14f * u, 8.5f * u), Offset(18.5f * u, 8.5f * u), 1.9f * u, StrokeCap.Round)
            }
            "yenile" -> { // dairesel ok: boşluğun ucunda dolu ok başı
                val p = Path()
                p.arcTo(androidx.compose.ui.geometry.Rect(5f * u, 5f * u, 19f * u, 19f * u), 40f, 280f, true)
                drawPath(p, renk, style = kalem)
                val ok = Path()
                ok.moveTo(20.4f * u, 9.6f * u); ok.lineTo(15.4f * u, 9.2f * u); ok.lineTo(18.2f * u, 4.9f * u); ok.close()
                drawPath(ok, renk)
            }
            "goz", "goz_kapali" -> {
                val g = Path()
                g.moveTo(2.5f * u, 12f * u); g.cubicTo(6f * u, 6f * u, 18f * u, 6f * u, 21.5f * u, 12f * u)
                g.cubicTo(18f * u, 18f * u, 6f * u, 18f * u, 2.5f * u, 12f * u); g.close()
                drawPath(g, renk, style = kalem)
                drawCircle(renk, 3f * u, Offset(12f * u, 12f * u), style = kalem)
                if (tur == "goz_kapali") drawLine(renk, Offset(4.5f * u, 4.5f * u), Offset(19.5f * u, 19.5f * u), 1.9f * u, StrokeCap.Round)
            }
            "paylas" -> { // açık kutu (iki yan çizgi + alt çizgi) ve ortadan yukarı çıkan ok
                drawLine(renk, Offset(5f * u, 14f * u), Offset(5f * u, 19f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(19f * u, 14f * u), Offset(19f * u, 19f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(5f * u, 19f * u), Offset(19f * u, 19f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(12f * u, 15f * u), Offset(12f * u, 5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(8.5f * u, 8.5f * u), Offset(12f * u, 5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(15.5f * u, 8.5f * u), Offset(12f * u, 5f * u), 1.9f * u, StrokeCap.Round)
            }
            "indir" -> { // aşağı ok + tepsi
                drawLine(renk, Offset(12f * u, 4.5f * u), Offset(12f * u, 14.5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(8f * u, 10.5f * u), Offset(12f * u, 14.5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(16f * u, 10.5f * u), Offset(12f * u, 14.5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(5f * u, 19f * u), Offset(19f * u, 19f * u), 1.9f * u, StrokeCap.Round)
            }
            "bilgi" -> { // daire içinde "i"
                drawCircle(renk, 8.5f * u, Offset(12f * u, 12f * u), style = kalem)
                drawLine(renk, Offset(12f * u, 11f * u), Offset(12f * u, 16.5f * u), 1.9f * u, StrokeCap.Round)
                drawCircle(renk, 1.15f * u, Offset(12f * u, 7.9f * u))
            }
            "nota" -> { // müzik notası (kapak yokken)
                drawLine(renk, Offset(15.5f * u, 5.5f * u), Offset(15.5f * u, 16.5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(15.5f * u, 5.5f * u), Offset(9f * u, 7.2f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(9f * u, 7.2f * u), Offset(9f * u, 17.5f * u), 1.9f * u, StrokeCap.Round)
                drawCircle(renk, 2.7f * u, Offset(6.7f * u, 17.8f * u))
                drawCircle(renk, 2.7f * u, Offset(13.2f * u, 16.8f * u))
            }
            "oynat" -> { // yuvarlak köşeli üçgen
                val p = Path()
                p.moveTo(8f * u, 5.5f * u); p.lineTo(18.5f * u, 12f * u); p.lineTo(8f * u, 18.5f * u); p.close()
                drawPath(p, renk)
                drawPath(p, renk, style = kalem)
            }
            "telefon" -> { // ahize
                val p = Path()
                p.moveTo(6.6f * u, 3.5f * u)
                p.lineTo(9.4f * u, 3.5f * u)
                p.lineTo(10.6f * u, 7.6f * u)
                p.lineTo(8.6f * u, 9.2f * u)
                p.cubicTo(9.6f * u, 11.3f * u, 11.2f * u, 13.0f * u, 14.8f * u, 15.4f * u)
                p.lineTo(16.4f * u, 13.4f * u)
                p.lineTo(20.5f * u, 14.6f * u)
                p.lineTo(20.5f * u, 17.4f * u)
                p.cubicTo(20.5f * u, 19.0f * u, 19.2f * u, 20.5f * u, 17.4f * u, 20.5f * u)
                p.cubicTo(10.0f * u, 20.0f * u, 4.0f * u, 14.0f * u, 3.5f * u, 6.6f * u)
                p.cubicTo(3.5f * u, 4.8f * u, 5.0f * u, 3.5f * u, 6.6f * u, 3.5f * u)
                p.close()
                drawPath(p, renk)
            }
            "kapat" -> {
                drawLine(renk, Offset(6f * u, 6f * u), Offset(18f * u, 18f * u), 2.2f * u, StrokeCap.Round)
                drawLine(renk, Offset(18f * u, 6f * u), Offset(6f * u, 18f * u), 2.2f * u, StrokeCap.Round)
            }
            "duraklat" -> {
                drawRoundRect(renk, Offset(6.5f * u, 5f * u), Size(4f * u, 14f * u), CornerRadius(1.6f * u))
                drawRoundRect(renk, Offset(13.5f * u, 5f * u), Size(4f * u, 14f * u), CornerRadius(1.6f * u))
            }
            "durdur" -> drawRoundRect(renk, Offset(5f * u, 5f * u), Size(14f * u, 14f * u), CornerRadius(3f * u))
            "klavye" -> {
                drawRoundRect(renk, Offset(2.5f * u, 6f * u), Size(19f * u, 12f * u), CornerRadius(2.5f * u), style = kalem)
                for (x in listOf(6.5f, 10.2f, 13.8f, 17.5f)) drawCircle(renk, 0.9f * u, Offset(x * u, 10f * u))
                drawLine(renk, Offset(7f * u, 14.5f * u), Offset(17f * u, 14.5f * u), 1.6f * u, StrokeCap.Round)
            }
            "baglanti" -> { // birbirine geçen iki halka
                drawRoundRect(renk, Offset(2.5f * u, 8.5f * u), Size(11f * u, 7f * u), CornerRadius(3.5f * u), style = kalem)
                drawRoundRect(renk, Offset(10.5f * u, 8.5f * u), Size(11f * u, 7f * u), CornerRadius(3.5f * u), style = kalem)
            }
            "panel" -> { // telefon ve alttan açılan panel
                drawRoundRect(renk, Offset(6f * u, 2.5f * u), Size(12f * u, 19f * u), CornerRadius(3f * u), style = kalem)
                drawRoundRect(renk, Offset(8.5f * u, 15.5f * u), Size(7f * u, 3.2f * u), CornerRadius(1.6f * u))
            }
            "menu" -> {
                for (y in listOf(7f, 12f, 17f)) drawLine(renk, Offset(4f * u, y * u), Offset(20f * u, y * u), 2f * u, StrokeCap.Round)
            }
            "ayar" -> { // kaydırıcılar
                val satirlar = listOf(6f to 15f, 12f to 8f, 18f to 14f)
                for ((y, x) in satirlar) {
                    drawLine(renk, Offset(4f * u, y * u), Offset(20f * u, y * u), 1.9f * u, StrokeCap.Round)
                    drawCircle(renk, 2.7f * u, Offset(x * u, y * u))
                }
            }
            "gonder" -> {
                drawLine(renk, Offset(12f * u, 19f * u), Offset(12f * u, 6f * u), 2.2f * u, StrokeCap.Round)
                val p = Path()
                p.moveTo(6.5f * u, 11.5f * u)
                p.lineTo(12f * u, 6f * u)
                p.lineTo(17.5f * u, 11.5f * u)
                drawPath(p, renk, style = Stroke(width = 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            "web" -> { // küre
                drawCircle(renk, 8f * u, Offset(12f * u, 12f * u), style = kalem)
                drawLine(renk, Offset(4f * u, 12f * u), Offset(20f * u, 12f * u), 1.5f * u, StrokeCap.Round)
                drawOval(renk, Offset(8.2f * u, 4f * u), androidx.compose.ui.geometry.Size(7.6f * u, 16f * u), style = Stroke(width = 1.5f * u))
            }
            "fener" -> { // el feneri
                val f = Path()
                f.moveTo(8f * u, 3.5f * u); f.lineTo(16f * u, 3.5f * u); f.lineTo(15f * u, 8f * u); f.lineTo(9f * u, 8f * u); f.close()
                drawPath(f, renk, style = kalem)
                drawRoundRect(renk, Offset(9f * u, 8f * u), androidx.compose.ui.geometry.Size(6f * u, 12.5f * u), androidx.compose.ui.geometry.CornerRadius(2f * u), style = kalem)
                drawLine(renk, Offset(12f * u, 11.5f * u), Offset(12f * u, 14f * u), 1.9f * u, StrokeCap.Round)
            }
            "kare" -> drawRoundRect(renk, Offset(7f * u, 7f * u), androidx.compose.ui.geometry.Size(10f * u, 10f * u), androidx.compose.ui.geometry.CornerRadius(1.6f * u))
            "ucgen" -> {
                val t = Path()
                t.moveTo(8f * u, 5.5f * u); t.lineTo(18.5f * u, 12f * u); t.lineTo(8f * u, 18.5f * u); t.close()
                drawPath(t, renk)
            }
            "carpi" -> {
                drawLine(renk, Offset(6.5f * u, 6.5f * u), Offset(17.5f * u, 17.5f * u), 2f * u, StrokeCap.Round)
                drawLine(renk, Offset(17.5f * u, 6.5f * u), Offset(6.5f * u, 17.5f * u), 2f * u, StrokeCap.Round)
            }
            "anahtar" -> {
                drawCircle(renk, 3.6f * u, Offset(8f * u, 15.5f * u), style = kalem)
                drawLine(renk, Offset(10.6f * u, 12.9f * u), Offset(19f * u, 4.5f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(15.8f * u, 7.7f * u), Offset(18.2f * u, 10.1f * u), 1.9f * u, StrokeCap.Round)
            }
            "yeni_sohbet" -> { // konuşma balonu, ortasında artı
                val p = Path()
                p.moveTo(6.5f * u, 4.5f * u); p.lineTo(17.5f * u, 4.5f * u)
                p.quadraticBezierTo(20f * u, 4.5f * u, 20f * u, 7f * u); p.lineTo(20f * u, 14f * u)
                p.quadraticBezierTo(20f * u, 16.5f * u, 17.5f * u, 16.5f * u); p.lineTo(11f * u, 16.5f * u)
                p.lineTo(7f * u, 20f * u); p.lineTo(7f * u, 16.5f * u)
                p.quadraticBezierTo(4f * u, 16.5f * u, 4f * u, 14f * u); p.lineTo(4f * u, 7f * u)
                p.quadraticBezierTo(4f * u, 4.5f * u, 6.5f * u, 4.5f * u); p.close()
                drawPath(p, renk, style = kalem)
                drawLine(renk, Offset(12f * u, 7.8f * u), Offset(12f * u, 13.2f * u), 1.8f * u, StrokeCap.Round)
                drawLine(renk, Offset(9.3f * u, 10.5f * u), Offset(14.7f * u, 10.5f * u), 1.8f * u, StrokeCap.Round)
            }
            "yeni" -> {
                drawLine(renk, Offset(12f * u, 5f * u), Offset(12f * u, 19f * u), 2f * u, StrokeCap.Round)
                drawLine(renk, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), 2f * u, StrokeCap.Round)
            }
            "cop" -> {
                drawLine(renk, Offset(5f * u, 7f * u), Offset(19f * u, 7f * u), 1.9f * u, StrokeCap.Round)
                drawLine(renk, Offset(10f * u, 4f * u), Offset(14f * u, 4f * u), 1.9f * u, StrokeCap.Round)
                drawRoundRect(renk, Offset(7f * u, 9.5f * u), Size(10f * u, 10.5f * u), CornerRadius(2.5f * u), style = kalem)
            }
            "geri" -> {
                val p = Path()
                p.moveTo(15f * u, 5f * u)
                p.lineTo(8f * u, 12f * u)
                p.lineTo(15f * u, 19f * u)
                drawPath(p, renk, style = kalem)
            }
        }
    }
}
