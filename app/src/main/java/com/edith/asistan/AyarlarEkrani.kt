package com.edith.asistan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AyarlarEkrani(kapat: () -> Unit) {
    var sayfa by remember { mutableStateOf("ana") }
    val ust = mapOf("ses_gemini" to "ses", "ses_eleven" to "ses", "ai_yerel" to "ai") + Ayarlar.YAPAY_ZEKA_SERVISLER.associate { "ai_$it" to "ai" }
    BackHandler { if (sayfa == "ana") kapat() else sayfa = ust[sayfa] ?: "ana" }
    DisposableEffect(Unit) { onDispose { Motor.testiBitir() } }
    val klavye = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val odakYonet = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(sayfa) { Motor.izinYenile(); odakYonet.clearFocus(); klavye?.hide() }

    when (sayfa) {
        "ai" -> SayfaYapayZeka(geri = { sayfa = "ana" }, git = { sayfa = it })
        "ai_gemini", "ai_groq", "ai_mistral", "ai_cerebras" -> SayfaServis(sayfa.removePrefix("ai_")) { sayfa = "ai" }
        "ai_yerel" -> SayfaYerelModel { sayfa = "ai" }
        "guncelleme" -> SayfaHakkinda { sayfa = "ana" }
        "ses" -> SayfaSes(geri = { sayfa = "ana" }, git = { sayfa = it })
        "ses_gemini" -> SayfaGemini { sayfa = "ses" }
        "ses_eleven" -> SayfaEleven { sayfa = "ses" }
        "uyan" -> SayfaUyanMik { sayfa = "ana" }
        "bag" -> SayfaBaglanti { sayfa = "ana" }
        "panel" -> SayfaPanel { sayfa = "ana" }
        "profil" -> SayfaProfil { sayfa = "ana" }
        else -> AnaAyarlar(kapat) { sayfa = it }
    }
}

@Composable
private fun AnaAyarlar(kapat: () -> Unit, git: (String) -> Unit) {
    SayfaCerceve("Ayarlar", kapat) {
        val a = Motor.ayarlar
        val satirlar = listOf(
            listOf(Triple("bilgi", "Hakkında", "Sürüm, güncelleme ve değişiklikler")),
            listOf(
                Triple("kullanici", "Profil ve görünüm", "Hitap, renk teması"),
                Triple("ai", "Yapay zeka", "Gemini, Groq, Mistral, Cerebras ve modelleri")
            ),
            listOf(
                Triple("ses", "Ses", "Motor sırası, Gemini ve ElevenLabs sesleri"),
                Triple("uyan", "Uyandırma ve mikrofon", "Kelimeler, algılama, test, süreler, modeller")
            ),
            listOf(
                Triple("baglanti", "Uzantılar", "Yapay zekanın kullanabildiği dış araçlar"),
                Triple("panel", "Özellikler ve izinler", "Telefon komutları, sesli uyandırma, izinler")
            ),
        )
        val hedef = mapOf("kullanici" to "profil", "ai" to "ai", "ses" to "ses", "uyan" to "uyan", "baglanti" to "bag", "panel" to "panel", "bilgi" to "guncelleme")
        for (satir in satirlar) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                for ((simge, baslik, alt) in satir) {
                    KategoriKarti(simge, baslik, alt, Modifier.weight(1f).fillMaxHeight()) { git(hedef.getValue(simge)) }
                }
            }
        }
        Text(
            (if (a.apiKey.isBlank()) "Gemini API anahtarı henüz girilmemiş.\n" else "") + "Ayarlar yalnızca bu telefonda saklanır.",
            Modifier.padding(horizontal = 24.dp), color = SolukKrem, fontSize = 12.sp, lineHeight = 17.sp
        )
    }
}
