package com.edith.asistan

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Bir renk teması: ana zemin, kart yüzeyleri, yazı ve vurgu renkleri. */
class Palet(
    val kod: String, val ad: String,
    val visne: Color, val yuzey: Color, val yuzeyAcik: Color, val yuzeyKenar: Color, val visneKoyu: Color, val visneAcik: Color,
    val krem: Color, val kremKoyu: Color, val kremAcik: Color,
    val metinKoyu: Color, val metinKrem: Color, val solukKoyu: Color, val solukKrem: Color, val vurgu: Color, val vurguAcik: Color
) {
    /** Karanlık kip: aynı temanın koyu zemin ve açık yazılı hali. */
    val koyu: Palet by lazy {
        fun k(c: Color, f: Float) = androidx.compose.ui.graphics.lerp(c, Color.Black, f)
        fun a(c: Color, f: Float) = androidx.compose.ui.graphics.lerp(c, Color.White, f)
        Palet(
            kod, ad,
            k(visne, 0.78f), k(visne, 0.68f), k(visne, 0.60f), k(visne, 0.45f), k(visne, 0.85f), k(visne, 0.66f),
            a(metinKoyu, 0.03f), a(metinKoyu, 0.18f), a(metinKoyu, 0.09f),
            krem, metinKrem, a(solukKoyu, 0.30f), solukKrem, a(vurgu, 0.22f), vurguAcik
        )
    }

    companion object {
        val GUL = Palet(
            "gul", "Gül kurusu",
            Color(0xFFA76C80), Color(0xFFB58394), Color(0xFFC194A3), Color(0xFFC79CAB), Color(0xFF86506A), Color(0xFFBC8396),
            Color(0xFFF7ECF0), Color(0xFFEBD9E0), Color(0xFFFCF6F8), Color(0xFF3B2230), Color(0xFFFFF8FA), Color(0xFF8E6A78), Color(0xFFF3DCE5),
            Color(0xFF8C4A63), Color(0xFFCFDDC0)
        )
        val OKYANUS = Palet(
            "okyanus", "Okyanus",
            Color(0xFF4F7FA3), Color(0xFF6591B3), Color(0xFF77A0BF), Color(0xFF86AAC6), Color(0xFF3A6585), Color(0xFF6C98B8),
            Color(0xFFECF3F8), Color(0xFFD8E5EE), Color(0xFFF6FAFC), Color(0xFF1F3342), Color(0xFFF5FAFD), Color(0xFF5F7F96), Color(0xFFD9E8F2),
            Color(0xFF2F6A94), Color(0xFFD6E8C4)
        )
        val ORMAN = Palet(
            "orman", "Orman",
            Color(0xFF5E8A6B), Color(0xFF729A7E), Color(0xFF82A68D), Color(0xFF8FB09A), Color(0xFF466F53), Color(0xFF7A9F85),
            Color(0xFFEFF5EF), Color(0xFFDCE8DD), Color(0xFFF8FBF8), Color(0xFF24362A), Color(0xFFF7FBF7), Color(0xFF62806B), Color(0xFFDDEBDF),
            Color(0xFF357048), Color(0xFFF1E3B3)
        )
        val KEHRIBAR = Palet(
            "kehribar", "Kehribar",
            Color(0xFFB07A4A), Color(0xFFBC8B5E), Color(0xFFC79A70), Color(0xFFCFA57F), Color(0xFF8E5E34), Color(0xFFC08F63),
            Color(0xFFFAF1E8), Color(0xFFF0DFCE), Color(0xFFFDF8F3), Color(0xFF3A2816), Color(0xFFFFF9F2), Color(0xFF8A6B4F), Color(0xFFF6E3D0),
            Color(0xFF9A5A22), Color(0xFFD4E3C2)
        )
        val MOR = Palet(
            "mor", "Mor",
            Color(0xFF7D6AA8), Color(0xFF8E7CB5), Color(0xFF9D8CC0), Color(0xFFA899C8), Color(0xFF61508A), Color(0xFF8D7BB4),
            Color(0xFFF2EEF8), Color(0xFFE2DAEE), Color(0xFFF9F7FC), Color(0xFF2C2340), Color(0xFFFAF8FE), Color(0xFF75699A), Color(0xFFE6DEF2),
            Color(0xFF5E4496), Color(0xFFD3E3C4)
        )
        val KOMUR = Palet(
            "komur", "Kömür",
            Color(0xFF3A3F4B), Color(0xFF4A505D), Color(0xFF59606E), Color(0xFF656C7A), Color(0xFF2B2F39), Color(0xFF474D5A),
            Color(0xFFEEF0F3), Color(0xFFDDE1E7), Color(0xFFF7F8FA), Color(0xFF1E222B), Color(0xFFF4F6F8), Color(0xFF6B7482), Color(0xFFD5DAE2),
            Color(0xFF3C5A8A), Color(0xFFCFE3C0)
        )
        private fun ac(c: Color, f: Float) = androidx.compose.ui.graphics.lerp(c, Color.White, f)
        private fun kr(c: Color, f: Float) = androidx.compose.ui.graphics.lerp(c, Color.Black, f)

        /** Tek bir ana renkten tüm tonları türetir. */
        private fun uret(kod: String, ad: String, t: Color) = Palet(
            kod, ad,
            t, ac(t, 0.09f), ac(t, 0.17f), ac(t, 0.23f), kr(t, 0.2f), ac(t, 0.05f),
            ac(t, 0.89f), ac(t, 0.78f), ac(t, 0.95f), kr(t, 0.68f), ac(t, 0.96f), kr(t, 0.12f), ac(t, 0.82f),
            kr(t, 0.22f), Color(0xFFD3E3C4)
        )
        val KIRAZ = uret("kiraz", "Kiraz", Color(0xFFB0485A))
        val TURKUAZ = uret("turkuaz", "Turkuaz", Color(0xFF3E8E8B))
        val SEFTALI = uret("seftali", "Şeftali", Color(0xFFC9775A))
        val INDIGO = uret("indigo", "İndigo", Color(0xFF5560A8))
        val ZEYTIN = uret("zeytin", "Zeytin", Color(0xFF7B8450))
        val KUM = uret("kum", "Kum taşı", Color(0xFF8F8470))

        val TUMU = listOf(GUL, OKYANUS, ORMAN, KEHRIBAR, MOR, KOMUR, KIRAZ, TURKUAZ, SEFTALI, INDIGO, ZEYTIN, KUM)
        fun bul(kod: String) = TUMU.firstOrNull { it.kod == kod } ?: GUL

        /** Seçili temanın taban (aydınlık) hali ve görünüm kipi: "aydinlik", "karanlik" ya da "sistem". */
        var taban by androidx.compose.runtime.mutableStateOf(GUL)
        var kip by androidx.compose.runtime.mutableStateOf("aydinlik")
        var sistemKoyu by androidx.compose.runtime.mutableStateOf(false)
        fun koyuMu() = kip == "karanlik" || (kip == "sistem" && sistemKoyu)

        /** Şu an uygulanan tema; seçimler ve kip değişince renkleri okuyan her şey yeniden çizilir. */
        val aktif: Palet get() = if (koyuMu()) taban.koyu else taban
    }
}

val Visne: Color get() = Palet.aktif.visne
val Yuzey: Color get() = Palet.aktif.yuzey
val YuzeyAcik: Color get() = Palet.aktif.yuzeyAcik
val YuzeyKenar: Color get() = Palet.aktif.yuzeyKenar
val VisneKoyu: Color get() = Palet.aktif.visneKoyu
val VisneAcik: Color get() = Palet.aktif.visneAcik
val Krem: Color get() = Palet.aktif.krem
val KremKoyu: Color get() = Palet.aktif.kremKoyu
val KremAcik: Color get() = Palet.aktif.kremAcik
val MetinKoyu: Color get() = Palet.aktif.metinKoyu
val MetinKrem: Color get() = Palet.aktif.metinKrem
val SolukKoyu: Color get() = Palet.aktif.solukKoyu
val SolukKrem: Color get() = Palet.aktif.solukKrem
/** Vurgu rengi üstündeki simge ve yazılar (her kipte açık renk). */
val OnVurgu = Color(0xFFFFF8FA)
val Vurgu: Color get() = Palet.aktif.vurgu
val VurguAcik: Color get() = Palet.aktif.vurguAcik
val Yesil = Color(0xFF3F8F5F)
val YesilAcik = Color(0xFFCFDDC0)
val Hata = Color(0xFFB3261E)
val HataAcik = Color(0xFFFFE3DC)

@Composable
fun EdithTema(icerik: @Composable () -> Unit) {
    remember { runCatching { Palet.taban = Palet.bul(Motor.ayarlar.tema); Palet.kip = Motor.ayarlar.gorunum }; 0 }
    Palet.sistemKoyu = androidx.compose.foundation.isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Vurgu, onPrimary = OnVurgu, background = Visne, surface = Krem,
            onSurface = MetinKoyu, onBackground = MetinKrem, surfaceVariant = KremKoyu, outline = KremKoyu
        ),
        shapes = androidx.compose.material3.Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp)
        ),
        content = {
            // Dalga efekti gül kurusu vurgu renginde; Material düğmeleri 48dp'ye şişmesin (ince mesaj çubuğu bozulmasın)
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.foundation.LocalIndication provides androidx.compose.material3.ripple(color = Vurgu),
                androidx.compose.material3.LocalMinimumInteractiveComponentSize provides androidx.compose.ui.unit.Dp.Unspecified,
                content = icerik
            )
        }
    )
}

/** Yuvarlak Material3 düğme (dalga efektli, anlamsal olarak düğme); içerik ortalanır. */
@Composable
fun Yuvarlak(
    mod: Modifier, renk: Color, tikla: () -> Unit, kenar: Color? = null, icerik: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    androidx.compose.material3.Surface(
        onClick = tikla, modifier = mod, shape = androidx.compose.foundation.shape.CircleShape, color = renk, contentColor = MetinKrem,
        border = kenar?.let { androidx.compose.foundation.BorderStroke(1.dp, it) }
    ) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center, content = icerik) }
}
