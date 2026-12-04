package com.edith.asistan

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Telefonda çalışan yerel model (LiteRT-LM): model bir kez yüklenir, başka model seçilene kadar bellekte kalır. */
object YerelMotor {
    private var motor: Engine? = null
    private var yuklu: String? = null
    private val kilit = Mutex()

    /** Seçim "yerel|dosya-adı" biçimindedir. */
    fun yerelMi(secim: String) = secim.substringBefore("|") == "yerel"

    private suspend fun yukle(dosya: String): Engine {
        val yol = ModelDeposu.dosya(Motor.ctx, dosya)
        require(yol.exists()) { "Model dosyası bulunamadı: $dosya (Ayarlar → Yapay zeka → Yerel modeller)." }
        if (yuklu == dosya) motor?.let { return it }
        runCatching { motor?.close() }
        motor = null; yuklu = null
        Motor.adim = "Model yükleniyor…"
        try {
            val e = withContext(Dispatchers.IO) {
                Engine(EngineConfig(modelPath = yol.absolutePath, backend = Backend.CPU(), cacheDir = Motor.ctx.cacheDir.path)).also { it.initialize() }
            }
            motor = e; yuklu = dosya
            return e
        } finally {
            Motor.adim = ""
        }
    }

    /** Belleği boşaltır (model silinince ya da gerek kalmayınca). */
    fun birak() { runCatching { motor?.close() }; motor = null; yuklu = null }

    suspend fun sor(
        dosya: String, ayar: Ayarlar, ozet: String, gecmis: List<Mesaj>, mesaj: String,
        akis: (String) -> Unit, baslik: (String) -> Unit, ekler: List<Ek>
    ): Cevap = kilit.withLock {
        val engine = try { yukle(dosya) } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Throwable) { throw IllegalStateException("Yerel model yüklenemedi: ${e.message ?: e.javaClass.simpleName}") }
        val sistem = "Adın E.D.I.T.H. Kullanıcının telefonundaki sesli asistansın. Türkçe, kısa ve doğal cevap ver; kullanıcının yazdığını tekrar etme." +
            (if (ayar.hitap.isNotBlank()) " Kullanıcıya \"${ayar.hitap}\" diye hitap et." else "")
        // Küçük modellerin bağlamı sınırlı: yalnızca son birkaç mesaj gönderilir
        val ilk = gecmis.filter { !it.not && it.metin.isNotBlank() }.takeLast(8).map {
            val t = it.metin.take(1200)
            if (it.kullanici) Message.user(t) else Message.model(t)
        }
        val ek = if (ekler.isNotEmpty()) "\n\n[Kullanıcı bir fotoğraf ya da dosya ekledi; bu model şimdilik ekleri göremiyor, bunu kısaca söyle.]" else ""
        val suzgec = AkisSuzgeci(akis, baslik)
        withContext(Dispatchers.IO) {
            val konusma = engine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(sistem),
                    initialMessages = ilk,
                    samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7)
                )
            )
            try {
                konusma.sendMessageAsync(mesaj + ek).collect { suzgec.ekle(it.toString()) }
            } finally {
                runCatching { konusma.close() }
            }
        }
        suzgec.bitir()
        val metin = suzgec.tumu.toString().trim()
        Cevap(metin.ifBlank { "(Boş cevap geldi)" }, metin.trimEnd().endsWith("?"))
    }
}
