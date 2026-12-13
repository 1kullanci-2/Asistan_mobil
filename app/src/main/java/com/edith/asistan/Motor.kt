package com.edith.asistan

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.vosk.Model
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.zip.ZipInputStream

enum class Faz { BOS, KOMUT, ISLE, KONUS }

class OnayIstegi(val soru: String, val sonuc: CompletableDeferred<Boolean>)

/** Uzantı aracı ilk kez (ya da "Sor" modundayken) kullanılmak istendiğinde sorulan izin: "her", "bir" ya da "yok". */
class AracIzinIstegi(val uzanti: String, val arac: String, val aciklama: String, val sonuc: CompletableDeferred<String>)

/**
 * Uygulamanın beyni (tek örnek): sohbet, dinleme, ses, MCP ve panel durumu. Ön plan servisi yalnızca süreci canlı
 * tutar; arayüz buradaki durumları izler.
 */
object Motor : DinleyiciGeri {
    private const val TR_MODEL = "vosk-model-small-tr-0.3"
    private const val EN_MODEL = "vosk-model-small-en-us-0.15"
    const val OGREN_HEDEF = 8

    private var basladi = false
    lateinit var ctx: Context
        private set
    lateinit var ayarlar: Ayarlar
        private set

    // ── Sohbet ve genel durum
    val mesajlar = mutableStateListOf<Mesaj>()
    var canliDetayId by mutableStateOf("")
    var islemDetayId by mutableStateOf("")       // İşlemler panelinde gösterilen mesajın ayrıntı kimliği
    var islemSohbetId by mutableStateOf("")
    var bekleyenWa by mutableStateOf(Pair("", ""))   // bekleyen kartlar WhatsApp içinse (tür, metin)
    var bekleyenKisiler by mutableStateOf<List<Kisi>>(emptyList())   // kart olarak gösterilen, seçim bekleyen kişiler
    var canliIslemler by mutableStateOf<List<String>>(emptyList())   // bu cevapta şimdiye kadar çalışan işlemler
    var islemSimgesi by mutableStateOf("")   // şu an çalışan işlemin gerçek adı (simgesi için)
    var islemEtiket by mutableStateOf("")    // şu an çalışan işlemin adı; boşsa "İşlemler" görünür
    var adim by mutableStateOf("")           // "Araç çalışıyor · …" gibi anlık durum
    var akanMetin by mutableStateOf("")      // cevap yazılırken canlı görünen metin
    var menuAcik by mutableStateOf(false)
    /** Yazı kutusuna eklenmiş, henüz gönderilmemiş dosyalar. */
    val ekler = androidx.compose.runtime.mutableStateListOf<Ek>()
    var ekPaneli by mutableStateOf(false)
    var ekCiz by mutableStateOf<Ek?>(null)
    var dosyaPaneli by mutableStateOf<Ek?>(null)   // yapay zekanın ürettiği dosya için indir/paylaş paneli
    var ekGoruntule by mutableStateOf<Pair<List<Ek>, Int>?>(null)
    val sohbetler = mutableStateListOf<SohbetBaslik>()
    var aktifId by mutableStateOf<String?>(null)
    private val kayitlar = mutableMapOf<String, SohbetKaydi>()
    @Volatile private var aktif: SohbetKaydi? = null
    var faz by mutableStateOf(Faz.BOS)
        private set
    var mikAcik by mutableStateOf(false)
    var canli by mutableStateOf("")
    var seviye by mutableStateOf(0f)
    var hata by mutableStateOf<String?>(null)
    var ayarAcik by mutableStateOf(false)
    var indirme by mutableStateOf<String?>(null)
    var panelGorunur by mutableStateOf(false)
    var panelYazi by mutableStateOf(false)          // panelde dinleme yerine yazı kutusu
    var secim by mutableStateOf("gemini|")          // etkin sohbetin "servis|model" seçimi
    var modelPaneli by mutableStateOf(false)
    var kapatSorusu by mutableStateOf(false)      // panelde "Kapatılsın mı?" sorusu
    // Güncelleme
    var guncelleme by mutableStateOf<GuncellemeBilgisi?>(null)
    var guncellemePaneli by mutableStateOf(false)
    var guncelOran by mutableStateOf(-1f)          // -1: indirme yok
    var guncelDurum by mutableStateOf("")
    var guncelKontrolHata by mutableStateOf<String?>(null)
    var guncelKontrolEdiliyor by mutableStateOf(false)
    private var guncelIndirmeId = -1L
    var acilisGoruldu = false                        // açılış animasyonu bu işlemde oynadı mı
    var okunanMesaj by mutableStateOf(-1)            // yeniden okutulan mesajın sırası; -1: canlı cevap
    private var tekrarIsi: Job? = null
    var dikte by mutableStateOf(false)               // dinleme dikte modunda (sessizlikte göndermez)
    private var dikteBekliyor = false
    private var bekleyenDikte = false
    var mesajUyari by mutableStateOf<Pair<String, Int>?>(null)   // ("sil"|"duzenle", mesaj sırası) onayı
    var ipucu by mutableStateOf<String?>(null)       // "dikte" | "canli": ilk kullanım paneli
    var ipucuSonra: (() -> Unit)? = null
    var duzenleIndex by mutableStateOf(-1)          // düzenlenen mesajın sırası (-1: yok)
    var duzenleMetin by mutableStateOf("")
    var mesajMenusu by mutableStateOf(-1)           // eylem paneli açık olan mesajın sırası
    var islemler by mutableStateOf<List<String>?>(null)   // alttan açılan işlemler paneli
    var panelCevap by mutableStateOf(false)       // panelde güncel cevap kartı gösteriliyor
    val sesKapaliSohbetler = mutableStateListOf<String>()   // kullanıcının hoparlörü kapattığı sohbetler (oturum boyunca)
    private var sorudaDinliyordu = false
    var kurulumGoster by mutableStateOf(false)    // kurulum sihirbazı
    var kurulumSadeceYeni by mutableStateOf(false) // true: yalnızca daha önce görülmemiş adımlar gösterilir
    var kurulumOran by mutableStateOf(0f)
    @Volatile var onde = false

    // ── Mikrofon testi ve uyandırma öğrenme
    var testAktif by mutableStateOf(false)
    var testEnMetni by mutableStateOf("—")
    var testTrMetni by mutableStateOf("—")
    var ogrenKelime by mutableStateOf<String?>(null)
    val ogrenOrnekler = mutableStateListOf<String>()
    var ogrenMesaj by mutableStateOf<String?>(null)
    var ogrenCanli by mutableStateOf("")
    var ogrenSurum by mutableStateOf(0)
    // Tam ekran uyandırma eğitimi
    var egitimAcik by mutableStateOf(false)
    var egitimAdim by mutableStateOf(0)
    var egitimMetin by mutableStateOf("")
    var egitimKesin by mutableStateOf(false)
    var egitimOzet by mutableStateOf<String?>(null)
    val egitimKabul = mutableStateListOf<String>()
    private var testIcinAcildi = false

    // ── ElevenLabs verileri
    var elevenSesler by mutableStateOf<List<ElevenSes>>(emptyList())
    var elevenModeller by mutableStateOf<List<ElevenModel>>(emptyList())
    var elevenKredi by mutableStateOf<ElevenKredi?>(null)
    var elevenMesaj by mutableStateOf<String?>(null)
    var elevenYukleniyor by mutableStateOf(false)
    var onizleme by mutableStateOf<String?>(null)

    // ── MCP
    val mcpDurum = mutableStateMapOf<String, String>()
    var onay by mutableStateOf<OnayIstegi?>(null)

    // ── İzinler
    var izinOverlay by mutableStateOf(false)
    var izinMikrofon by mutableStateOf(false)
    var izinRehber by mutableStateOf(false)
    var izinArama by mutableStateOf(false)
    var izinMedya by mutableStateOf(false)
    var izinBildirim by mutableStateOf(false)
    var asistanSecili by mutableStateOf(false)
    var pilMuaf by mutableStateOf(false)
    var modellerHazir by mutableStateOf(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var modelTr: Model? = null
    private var modelEn: Model? = null
    private var dinleyici: Dinleyici? = null
    private val isler = java.util.concurrent.ConcurrentHashMap<String, Job>()   // sohbet → çalışan istek
    private val kismi = java.util.concurrent.ConcurrentHashMap<String, String>() // sohbet → yazılmakta olan cevap
    private val sessiz = java.util.concurrent.ConcurrentHashMap.newKeySet<String>() // sesi kapatılan sohbetler
    private var gorevSayisi = 0
    private val yuklendi = CompletableDeferred<Unit>()
    private val modelKilit = Mutex()
    private var onizleJob: Job? = null
    private var oynatici: MediaPlayer? = null
    private var bekleyenTakip = false
    private val mcp = java.util.concurrent.ConcurrentHashMap<String, McpIstemci>()

    fun init(c: Context) {
        if (basladi) return
        basladi = true
        ctx = c.applicationContext
        ayarlar = Ayarlar(ctx)
        secim = ayarlar.varsayilanSecim()
        izinYenile()
        // İlk kurulum yalnızca ilk yüklemede gösterilir; modelleri zaten olan eski kurulumlar atlar.
        if (modellerHazir) ayarlar.kurulumTamam = true
        // Sihirbaz sürümler boyunca büyür: eski kurulumlar, o zamana kadarki adımları görmüş sayılır; sonradan eklenenler tek tek gösterilir
        if (!ayarlar.kurulumGocu) {
            if (ayarlar.kurulumTamam) ayarlar.kurulumGorulen = ayarlar.kurulumGorulen + KurulumAdimlari.ESKILER
            ayarlar.kurulumGocu = true
        }
        val gorulmeyen = KurulumAdimlari.gorulmeyen(ayarlar)
        kurulumSadeceYeni = ayarlar.kurulumTamam && gorulmeyen.isNotEmpty()
        kurulumGoster = !ayarlar.kurulumTamam || gorulmeyen.isNotEmpty()
        scope.launch {
            val l = withContext(Dispatchers.IO) { Depo.yukle(ctx) }
            l.forEach { kayitlar[it.id] = it }
            listeYenile()
            yuklendi.complete(Unit)
        }
        scope.launch(Dispatchers.IO) { Gemini.isin() }
        if (!kurulumGoster) guncellemeKontrol(true)
        modelleriTazele()
        if (Guncelleme.bildirimAcik(ctx)) GuncellemeIsi.planla(ctx)
        scope.launch(Dispatchers.IO) { Guncelleme.eskiyiTemizle(ctx) }
        if (!Kuyruk.bosMu(ctx)) Kuyruk.planla(ctx)   // önceki oturumdan kalan, gönderilmemiş mesajlar var
        scope.launch { // MCP bağlantıları arka planda hazır tutulur
            while (true) {
                mcpTazele()
                delay(60_000)
            }
        }
    }

    /** Açılışta sessizce; Hakkında sayfasında hata da gösterilir. Panel, her yeni sürüm için yalnızca bir kez açılır. */
    fun guncellemeKontrol(sessizKontrol: Boolean) {
        if (guncelKontrolEdiliyor) return
        guncelKontrolEdiliyor = true
        guncelKontrolHata = null
        scope.launch {
            try {
                val b = Guncelleme.kontrol(ctx)
                guncelleme = b
                if (b != null && b.yeni && ayarlar.duyurulanSurum != b.surum && sessizKontrol) {
                    ayarlar.duyurulanSurum = b.surum
                    guncellemePaneli = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!sessizKontrol) { UygulamaLog.kaydet(ctx, "Güncelleme kontrolü", e); guncelKontrolHata = UygulamaLog.kullaniciMesaji(e) }
            }
            guncelKontrolEdiliyor = false
        }
    }

    fun guncelleIndir() {
        val b = guncelleme ?: return
        if (guncelOran >= 0f) return
        Guncelleme.hazirIndirme(ctx, b.surum)?.let { id ->
            // Daha önce indirilmiş: yeniden indirmeden doğrudan kurulumu aç (kurulum başarısız olduysa tekrar denenebilir)
            guncelDurum = "Önceden indirilen dosyayla kurulum açılıyor…"
            runCatching { Guncelleme.yukle(ctx, id) }
            return
        }
        try {
            guncelIndirmeId = Guncelleme.indir(ctx, b.apkUrl, b.surum)
        } catch (e: Exception) {
            UygulamaLog.kaydet(ctx, "APK indirme", e)
            guncelDurum = UygulamaLog.kullaniciMesaji(e)
            return
        }
        guncelOran = 0f
        guncelDurum = "İndiriliyor…"
        scope.launch {
            while (true) {
                delay(300)
                val d = withContext(Dispatchers.IO) { Guncelleme.ilerleme(ctx, guncelIndirmeId) }
                if (d == null) { guncelOran = -1f; guncelDurum = "İndirme bulunamadı."; return@launch }
                val (inen, toplam, durum) = d
                if (toplam > 0) guncelOran = (inen.toFloat() / toplam).coerceIn(0f, 1f)
                when (durum) {
                    android.app.DownloadManager.STATUS_SUCCESSFUL -> {
                        guncelOran = 1f
                        guncelDurum = "İndirildi, kurulum açılıyor…"
                        delay(1500)
                        guncelOran = -1f
                        return@launch
                    }
                    android.app.DownloadManager.STATUS_FAILED -> {
                        guncelOran = -1f
                        guncelDurum = "İndirme başarısız oldu. Tekrar dene."
                        return@launch
                    }
                }
            }
        }
    }

    /** Açılışta anahtarı olan servislerin model listesini getirir, önbellekle farkını alır (yeniler eklenir, kalkanlar silinir). */
    fun modelleriTazele() {
        scope.launch(Dispatchers.IO) {
            Ayarlar.YAPAY_ZEKA_SERVISLER.filter { ayarlar.servisAnahtar(it).isNotBlank() }.forEach { s ->
                runCatching { ModelKatalog.yenile(ctx, ayarlar, s) }
            }
        }
    }

    fun fazAyarla(f: Faz) {
        faz = f
        if (f != Faz.KOMUT) dikte = false
        Panel.guncelle()
    }

    // ───────────── İzinler ve sistem durumu ─────────────

    fun izinYenile() {
        izinOverlay = Settings.canDrawOverlays(ctx)
        izinMikrofon = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        izinRehber = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        izinMedya = Komutlar.medyaErisimi(ctx)
        izinArama = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        izinBildirim = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            ctx, android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        asistanSecili = asistanMi()
        pilMuaf = runCatching {
            ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
        }.getOrDefault(false)
        modellerHazir = modelHazirMi(TR_MODEL) && modelHazirMi(EN_MODEL)
    }

    fun asistanMi(): Boolean = runCatching {
        Settings.Secure.getString(ctx.contentResolver, "assistant").orEmpty().startsWith(ctx.packageName + "/")
    }.getOrDefault(false)

    fun ayarIntent(tur: String): Intent = when (tur) {
        "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        "asistan" -> Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
        "varsayilan" -> Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        "pil" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun ayarAc(tur: String) {
        try {
            ctx.startActivity(ayarIntent(tur))
        } catch (e: Exception) {
            runCatching { ctx.startActivity(ayarIntent("uygulama")) }
        }
    }

    fun uygulamayiAc() {
        runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ───────────── Mikrofon / dinleme ─────────────

    fun mikrofonAc() {
        if (mikAcik) return
        mikAcik = true
        hata = null
        if (ayarlar.surekliDinleme) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, EdithServisi::class.java)) }
        }
        scope.launch {
            if (!modelleriHazirla()) {
                mikrofonKapat()
                return@launch
            }
            if (mikAcik && dinleyici == null) dinleyiciBaslat()
        }
    }

    private fun dinleyiciBaslat() {
        val tr = modelTr ?: return
        val en = modelEn ?: return
        val d = Dinleyici(tr, en, this)
        d.testModu = testAktif || ogrenKelime != null
        dinleyici = d
        d.start()
        if (bekleyenTakip) {
            bekleyenTakip = false
            d.takipIste(bekleyenDikte)
            bekleyenDikte = false
        }
    }

    fun mikrofonKapat() {
        mikAcik = false
        dinleyici?.calisiyor = false
        dinleyici = null
        canli = ""
        seviye = 0f
        testAktif = false
        ogrenKelime = null
        if (faz == Faz.KOMUT) fazAyarla(Faz.BOS)
        runCatching { ctx.stopService(Intent(ctx, EdithServisi::class.java)) }
    }

    /** Sohbet ekranındaki mikrofon düğmesi: "hey edit" beklemeden hemen komut dinler. */
    /** Mikrofon düğmesi: söylenenleri mesaj kutusuna yazar; sessizlikte göndermez. */
    fun dikteBaslat() {
        panelCevap = false
        if (faz == Faz.ISLE || faz == Faz.KONUS) {
            aktifIsiDurdur(); Ses.kes(); akanMetin = ""; fazAyarla(Faz.BOS)
        }
        dikteBekliyor = true
        if (!mikAcik) {
            bekleyenTakip = true
            bekleyenDikte = true
            mikrofonAc()
        } else dinleyici?.takipIste(true)
    }

    fun sesliKomut() {
        panelCevap = false
        dikteBekliyor = false
        if (faz == Faz.ISLE || faz == Faz.KONUS) {
            aktifIsiDurdur()
            Ses.kes()
            akanMetin = ""
            fazAyarla(Faz.BOS)
        }
        if (!mikAcik) {
            bekleyenTakip = true
            mikrofonAc()
        } else dinleyici?.takipIste()
    }

    fun dinlemeyiIptal() {
        bekleyenTakip = false
        dinleyici?.iptalIste()
        if (faz == Faz.KOMUT) {
            canli = ""
            fazAyarla(Faz.BOS)
        }
    }

    /** İzinler → Sesli Uyandırma anahtarı. */
    fun surekliAyarla(v: Boolean) {
        ayarlar.surekliDinleme = v
        if (v) {
            if (mikAcik) runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, EdithServisi::class.java)) }
            else mikrofonAc()
        } else if (!onde) mikrofonKapat()
        else runCatching { ctx.stopService(Intent(ctx, EdithServisi::class.java)) }
    }

    /** Sistem, varsayılan asistan olarak bizi açtığında (uzun basma vb.): hemen dinlemeye başla. */
    fun asistanAcildi() {
        panelGorunur = true
        panelCevap = false
        if (!mikAcik) {
            bekleyenTakip = true
            mikrofonAc()
        } else dinleyici?.takipIste()
    }

    /** Panel kapanınca konuşma susar ama düşünen/yazılan cevap iptal edilmez; bitince bildirim gelir. */
    fun panelKapat() {
        panelYazi = false
        panelCevap = false
        kapatSorusu = false
        aktifId?.let { sessiz.add(it) }
        Ses.kes()
        canli = ""
        akanMetin = ""
        fazAyarla(Faz.BOS)
    }

    /** Panelin dışına dokunuldu: dinlemeyi durdur, "Kapatılsın mı?" diye sor. */
    fun disaDokunuldu() {
        if (kapatSorusu) return
        if (faz != Faz.KOMUT) {   // dinlemiyorsa soru sormadan kapat
            panelKapat()
            Panel.gizle()
            return
        }
        kapatSorusu = true
        sorudaDinliyordu = faz == Faz.KOMUT
        if (sorudaDinliyordu) dinlemeyiIptal()
        Panel.guncelle()
    }

    fun kapatCevap(evet: Boolean) {
        if (evet) {
            panelKapat()
            Panel.gizle()
        } else {
            kapatSorusu = false
            if (sorudaDinliyordu) sesliKomut()
            sorudaDinliyordu = false
        }
    }

    fun sesKapaliMi() = (aktifId ?: "") in sesKapaliSohbetler

    /** Hoparlör simgesi: açıksa kapatır (çalan ses kesilir, bu oturumda ses istenmez); kapalıysa açar. */
    fun sesDegistir() {
        val k = aktifId ?: ""
        if (k in sesKapaliSohbetler) sesKapaliSohbetler.remove(k)
        else {
            sesKapaliSohbetler.add(k)
            Ses.kes()
            if (faz == Faz.KONUS) fazAyarla(Faz.BOS)
        }
    }

    /** Okunan cevabın duraklat düğmesi: ses durur ve bu sohbetin sonraki cevapları sessiz kalır. */
    fun sesDuraklat() {
        sesKapaliSohbetler.add(aktifId ?: "")
        tekrarIsi?.cancel()
        Ses.kes()
        if (faz == Faz.KONUS) fazAyarla(Faz.BOS)
        okunanMesaj = -1
    }

    /** Bir mesajın hoparlörüne dokunma: o mesaj yeniden seslendirilir, sonraki cevaplar sesli olur. */
    fun mesajiOku(i: Int) {
        val m = mesajlar.getOrNull(i) ?: return
        if (m.kullanici || m.not || m.metin.isBlank()) return
        val k = aktifId ?: ""
        sesKapaliSohbetler.remove(k)
        aktifId?.let { sessiz.remove(it) }
        if (faz == Faz.ISLE) return   // cevap geliyor: yalnızca ses açıldı, sonraki parçalar okunur
        tekrarIsi?.cancel()
        Ses.kes()
        okunanMesaj = i
        tekrarIsi = scope.launch {
            try {
                val parcalar = mutableListOf<String>()
                var kalan = m.metin
                while (kalan.isNotBlank()) {
                    val bul = if (kalan.length > 250) cumleSonu.find(kalan, 250) else null
                    if (bul == null) { parcalar.add(kalan); break }
                    parcalar.add(kalan.substring(0, bul.range.last + 1))
                    kalan = kalan.substring(bul.range.last + 1)
                }
                // supervisorScope: ses üretimi hata verirse (kredi bitti, ağ yok) uygulamayı çökertmez, aşağıda yakalanır
                kotlinx.coroutines.supervisorScope {
                    var siradaki = async(Dispatchers.IO) { Ses.sentez(ayarlar, parcalar.first()) }
                    for (n in parcalar.indices) {
                        val pcm = siradaki.await()
                        if (n + 1 < parcalar.size) { val c = parcalar[n + 1]; siradaki = async(Dispatchers.IO) { Ses.sentez(ayarlar, c) } }
                        if (pcm != null) {
                            if (faz != Faz.KONUS) fazAyarla(Faz.KONUS)
                            Ses.cal(pcm)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UygulamaLog.kaydet(ctx, "Mesajı okuma", e)
                hata = "Ses üretilemedi: ${UygulamaLog.kullaniciMesaji(e)}"
            } finally {
                if (okunanMesaj == i) okunanMesaj = -1
                if (faz == Faz.KONUS) fazAyarla(Faz.BOS)
            }
        }
    }

    /** Gönder düğmesi bekleme sırasında kare (durdur) olur: istek iptal edilir, yeni mesaj yazılabilir. */
    fun durdur() {
        aktifIsiDurdur()
        Ses.kes()
        akanMetin = ""
        adim = ""
        fazAyarla(Faz.BOS)
    }

    private fun aktifIsiDurdur() {
        tekrarIsi?.cancel()
        aktifId?.let { isler[it]?.cancel() }
    }

    private fun titret() {
        if (!ayarlar.titresim) return
        runCatching {
            ctx.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    // ── Dinleyici geri bildirimleri (ana iş parçacığı)

    override fun uyandi(kes: Boolean) {
        dikte = false
        if (kes) {
            aktifIsiDurdur()
            Ses.kes()
            akanMetin = ""
        }
        canli = ""
        fazAyarla(Faz.KOMUT)
    }

    override fun takipBasladi() {
        titret()
        dikte = dikteBekliyor
        dikteBekliyor = false
        canli = ""
        fazAyarla(Faz.KOMUT)
    }

    override fun canli(metin: String) { canli = metin }
    override fun seviye(v: Float) { seviye = v }

    override fun komut(metin: String) {
        canli = ""
        gonder(metin, sesli = true)
    }

    override fun komutBos() {
        canli = ""
        fazAyarla(Faz.BOS)
    }

    override fun hata(mesaj: String) {
        hata = mesaj
        mikrofonKapat()
    }

    // ───────────── Sohbet geçmişi ─────────────

    private fun listeYenile() {
        val l = kayitlar.values.filter { it.mesajlar.isNotEmpty() }
            .sortedByDescending { it.guncelleme }.map { SohbetBaslik(it.id, it.baslik, it.guncelleme) }
        sohbetler.clear()
        sohbetler.addAll(l)
    }

    private fun kaydetKayit(k: SohbetKaydi) {
        val ic = Depo.json(k)
        listeYenile()
        scope.launch(Dispatchers.IO) { Depo.yaz(ctx, k.id, ic) }
    }

    /** Mesajı sohbet kaydına ekler; sohbet ekrandaysa ekrandaki listeye de yansıtır. Yalnızca ana iş parçacığında. */
    private fun ekle(k: SohbetKaydi, m: Mesaj) {
        k.mesajlar.add(m)
        if (aktif === k) mesajlar.add(m)
        k.guncelleme = System.currentTimeMillis()
        kaydetKayit(k)
    }

    private fun detayiKaydet(k: SohbetKaydi, detayId: String, var_: Boolean) {
        if (!var_) return
        scope.launch(Dispatchers.IO) { runCatching { IslemDetay.kaydet(ctx, k.id, detayId) } }
    }

    /** Telefon komutunun sonucunu sohbete yazar (yapay zekaya gitmeden). */
    private fun telefonKomutu(kayit: SohbetKaydi, ks: KomutSonucu, sesli: Boolean) {
        val bekle = ks.sonradan
        if (bekle != null) {
            // Müzik gibi bekleme gerektiren komutlar: sonuç hazır olunca yazılır
            if (aktif === kayit) { fazAyarla(Faz.ISLE); adim = "Müzik denetleniyor…" }
            scope.launch {
                val son = runCatching { bekle() }.getOrElse { KomutSonucu("Müzik denetlenemedi.", ks.islemAd, ks.girdi, it.message ?: "Hata") }
                telefonKomutu(kayit, son, sesli)
            }
            return
        }
        val detayId = UUID.randomUUID().toString().take(10)
        IslemDetay.ekle(detayId, Detay(ks.islemAd, ks.girdi, ks.sonuc))
        bekleyenKisiler = ks.kisiler
        bekleyenWa = Pair(ks.waTur, ks.waMetin)
        ekle(kayit, Mesaj(false, ks.cevap, listOf(ks.islemAd), detayId = detayId, kisiler = ks.kisiler, sarki = ks.sarki, sira = ks.sira, waTur = ks.waTur, waMetin = ks.waMetin))
        detayiKaydet(kayit, detayId, true)
        if (aktif === kayit) { akanMetin = ""; adim = ""; fazAyarla(Faz.BOS) }
        if (sesli && mikAcik && ks.kisiler.isNotEmpty()) dinleyici?.takipIste()
    }

    /** Karttaki "Ara" düğmesi. */
    fun kisiAra(k: Kisi) {
        val kayit = aktif ?: return
        val ks = runCatching { Komutlar.aramayiBaslat(ctx, k, "(kart)") }.getOrElse {
            KomutSonucu("Arama başlatılamadı.", "tel_ara", "(kart)", it.message ?: "Hata")
        }
        telefonKomutu(kayit, KomutSonucu(ks.cevap, ks.islemAd, ks.girdi, ks.sonuc), false)
    }

    /** WhatsApp kartındaki düğme: seçilen kişiye WhatsApp işlemini yapar. */
    fun whatsappKart(k: Kisi, tur: String, metin: String) {
        val kayit = aktif ?: return
        val ks = runCatching { Komutlar.whatsappKisi(ctx, k, tur, metin, "(kart)") }.getOrElse {
            KomutSonucu("WhatsApp açılamadı.", "tel_whatsapp", "(kart)", it.message ?: "Hata")
        }
        telefonKomutu(kayit, KomutSonucu(ks.cevap, ks.islemAd, ks.girdi, ks.sonuc), false)
    }

    /** Sıra kartındaki "çal" düğmesi: o şarkıya atlar ve yeni şarkı kartını gösterir. */
    fun siraCal(s: SiraSarki) {
        val kayit = aktif ?: return
        telefonKomutu(kayit, KomutSonucu("", "tel_muzik_sira", "(kart)", "", sonradan = { Komutlar.siraCal(ctx, s.id, "(kart)") }), false)
    }

    private fun notlariSil(k: SohbetKaydi, metin: String) {
        k.mesajlar.removeAll { it.not && it.metin == metin }
        if (aktif === k) mesajlar.removeAll { it.not && it.metin == metin }
    }

    /** Ekrandaki sohbetin durumuna göre faz: istek sürüyorsa "düşünüyor", yoksa boş. */
    private fun fazSenkron() {
        val calisiyor = aktifId?.let { isler[it]?.isActive == true } == true
        when {
            faz == Faz.KOMUT -> {}
            calisiyor -> if (faz != Faz.ISLE) fazAyarla(Faz.ISLE)
            faz == Faz.ISLE || faz == Faz.KONUS -> fazAyarla(Faz.BOS)
        }
    }

    fun yeniSohbet() {
        Ses.kes()
        aktif = null
        aktifId = null
        secim = ayarlar.varsayilanSecim()   // her yeni sohbet Gemini'nin en hızlı modeliyle başlar
        mesajlar.clear()
        akanMetin = ""
        adim = ""
        hata = null
        menuAcik = false
        fazSenkron()
    }

    /** Alt panelden seçim: etkin sohbet (varsa) kaydedilir, yoksa sonraki mesajla başlayacak sohbete uygulanır. */
    fun modelSec(s: String) {
        secim = s
        modelPaneli = false
        aktif?.let { it.model = s; kaydetKayit(it) }
    }

    /** Seçili servis/model artık yoksa (anahtar silindi, model kaldırıldı) varsayılana döner. */
    fun gecerliSecim(s: String): String {
        val (servis, model) = s.split("|", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        if (servis == "yerel") return if (model.isNotBlank() && ModelDeposu.dosya(ctx, model).exists()) s else ayarlar.varsayilanSecim()
        val ok = ayarlar.servisAnahtar(servis).isNotBlank() && model.isNotBlank()
        return if (ok) s else ayarlar.varsayilanSecim()
    }

    fun sohbetAc(id: String) {
        val k = kayitlar[id] ?: return
        Ses.kes()
        aktif = k
        aktifId = id
        secim = gecerliSecim(k.model.ifBlank { ayarlar.varsayilanSecim() })
        mesajlar.clear()
        mesajlar.addAll(k.mesajlar)
        akanMetin = kismi[id].orEmpty()
        adim = ""
        hata = null
        menuAcik = false
        Bildirimler.temizle(ctx, id)
        fazSenkron()
    }

    /** Bildirimden gelindiğinde sohbet listesi henüz yüklenmemiş olabilir; yüklenince açar. */
    fun sohbetAcSonra(id: String) {
        scope.launch {
            yuklendi.await()
            sohbetAc(id)
        }
    }

    // ── Mesaj eylemleri: sil / düzenle (kopyalama arayüzde)
    /** Mesaj ve ondan sonraki her şey silinir (sonraki konuşma ona dayandığı için). */
    fun mesajSil(i: Int) {
        val k = aktif ?: return
        if (i !in k.mesajlar.indices) return
        if (faz == Faz.ISLE || faz == Faz.KONUS) { aktifIsiDurdur(); Ses.kes() }
        while (k.mesajlar.size > i) k.mesajlar.removeAt(k.mesajlar.lastIndex)
        while (mesajlar.size > i) mesajlar.removeAt(mesajlar.lastIndex)
        k.ozet = ""; k.ozetKapsam = 0
        kaydetKayit(k)
    }

    /** Silme/düzenleme sonrası mesajlar da gideceği için önce uyarır; sonrasında mesaj yoksa doğrudan yapar. */
    fun mesajSilIste(i: Int) {
        if (mesajlar.size - i > 1) mesajUyari = "sil" to i else mesajSil(i)
    }

    fun duzenleIste(i: Int) {
        if (mesajlar.size - i > 1) mesajUyari = "duzenle" to i else duzenleBaslat(i)
    }

    fun duzenleBaslat(i: Int) {
        val m = mesajlar.getOrNull(i) ?: return
        if (!m.kullanici) return
        duzenleIndex = i
        duzenleMetin = m.metin
    }

    /** Yeniden denenecek kullanıcı mesajının sırası: kullanıcı mesajıysa kendisi, cevapsa ondan önceki kullanıcı mesajı. */
    private fun denemeSirasi(i: Int): Int {
        var j = i
        while (j >= 0 && (mesajlar.getOrNull(j)?.kullanici != true)) j--
        return j
    }

    fun yenidenDeneIste(i: Int) {
        val u = denemeSirasi(i)
        if (u < 0) return
        if (mesajlar.size - u > 2) mesajUyari = "tekrar" to u else yenidenDene(u)
    }

    /** Mesaj ve sonrası silinir; aynı metin ve aynı eklerle istek yeniden gönderilir. */
    fun yenidenDene(i: Int) {
        val k = aktif ?: return
        val u = denemeSirasi(i)
        val m = mesajlar.getOrNull(u) ?: return
        if (faz == Faz.ISLE || faz == Faz.KONUS) { aktifIsiDurdur(); Ses.kes() }
        val metin = m.metin
        val ek = m.ekler
        while (k.mesajlar.size > u) k.mesajlar.removeAt(k.mesajlar.lastIndex)
        while (mesajlar.size > u) mesajlar.removeAt(mesajlar.lastIndex)
        k.ozet = ""; k.ozetKapsam = 0
        kaydetKayit(k)
        ekler.clear()
        ekler.addAll(ek)
        gonder(metin, sesli = false)
    }

    fun duzenleIptal() { duzenleIndex = -1; duzenleMetin = "" }

    /** Düzenlenen mesaj ve sonrası geçmişten silinir; yeni metin, ondan önceki geçmişle yeniden gönderilir. */
    fun duzenleGonder(yeni: String) {
        val i = duzenleIndex
        val k = aktif
        if (k == null || i !in k.mesajlar.indices || yeni.isBlank()) { duzenleIptal(); return }
        if (faz == Faz.ISLE || faz == Faz.KONUS) { aktifIsiDurdur(); Ses.kes() }
        while (k.mesajlar.size > i) k.mesajlar.removeAt(k.mesajlar.lastIndex)
        while (mesajlar.size > i) mesajlar.removeAt(mesajlar.lastIndex)
        k.ozet = ""; k.ozetKapsam = 0
        duzenleIptal()
        kaydetKayit(k)
        gonder(yeni, sesli = false)
    }

    fun sohbetAdDegistir(id: String, ad: String) {
        val k = kayitlar[id] ?: return
        val t = ad.trim()
        if (t.isEmpty()) return
        k.baslik = t.take(60)
        kaydetKayit(k)
    }

    fun sohbetSil(id: String) {
        isler.remove(id)?.cancel()
        kismi.remove(id)
        Kuyruk.sohbetiSil(ctx, id)
        if (aktifId == id) yeniSohbet()
        kayitlar.remove(id)
        listeYenile()
        scope.launch(Dispatchers.IO) { Depo.sil(ctx, id) }
    }

    private fun baslikAyarla(k: SohbetKaydi, b: String) {
        scope.launch {
            k.baslik = b.take(40)
            kaydetKayit(k)
        }
    }

    /** Konuşma uzadıkça eski kısmı arka planda özetler; sohbetler arasında gezmek istek harcamaz. */
    private fun ozetGuncelle(k: SohbetKaydi) {
        if (ayarlar.apiKey.isBlank()) return   // özet Gemini ile çıkarılır; anahtar yoksa mekanik kısaltma kullanılır
        val tum = k.mesajlar.filter { !it.not }
        val hedef = tum.size - 6
        if (hedef - k.ozetKapsam < 6) return
        val parca = tum.subList(k.ozetKapsam, hedef).toList()
        scope.launch {
            val y = runCatching { Gemini.ozetle(ayarlar, k.ozet, parca) }.getOrNull() ?: return@launch
            if (y.isNotBlank()) {
                k.ozet = y
                k.ozetKapsam = hedef
                kaydetKayit(k)
            }
        }
    }

    // ───────────── Arka plan görevi ─────────────

    private fun gorevBasla() {
        if (gorevSayisi++ == 0) {
            // Ek bildirim göstermemek için ön plan servisi başlatılmaz; yalnızca cevap gelince bildirim çıkar
        }
    }

    private fun gorevBitir() {
        if (--gorevSayisi <= 0) {
            gorevSayisi = 0
            runCatching { ctx.stopService(Intent(ctx, GorevServisi::class.java)) }
        }
    }

    // ───────────── Sohbet ─────────────

    private val cumleSonu = Regex("""[.!?…]["”')»]*\s+|\n+""")
    private const val CEVRIMDISI = "Çevrim dışısınız — mesaj kaydedildi, internet gelince otomatik gönderilecek."

    fun gonder(metin: String, sesli: Boolean) {
        val m = metin.trim()
        if (m.isEmpty() && ekler.isEmpty()) return
        if (m.isNotEmpty() && ekler.isEmpty() && Uyandirma.ayarKomutuMu(m)) {
            ayarAcik = true
            if (!onde) uygulamayiAc()
            if (sesli) fazAyarla(Faz.BOS)
            return
        }
        okunanMesaj = -1
        if (faz == Faz.ISLE || faz == Faz.KONUS) {
            aktifIsiDurdur()
            Ses.kes()
        }
        akanMetin = ""
        adim = ""
        var k = aktif
        if (k == null) {
            k = SohbetKaydi(UUID.randomUUID().toString().take(12), m.ifBlank { "Ekler" }.take(32), System.currentTimeMillis())
            aktif = k
            aktifId = k.id
            kayitlar[k.id] = k
        }
        if ("" in sesKapaliSohbetler) { sesKapaliSohbetler.remove(""); sesKapaliSohbetler.add(k.id) }
        if (panelGorunur) panelCevap = true
        if (k.model.isBlank()) k.model = secim.ifBlank { ayarlar.varsayilanSecim() }
        val kayit: SohbetKaydi = k
        val ilk = kayit.mesajlar.none { !it.kullanici && !it.not }
        val buEkler = ekler.toList()
        ekler.clear()
        ekle(kayit, Mesaj(true, m, ekler = buEkler))
        hata = null
        if (ayarlar.telefonKomutlari && buEkler.isEmpty()) {
            // Kartlardan seçim yanıtları (1, ikinci, evet, hayır, isim) her zaman yerelde işlenir; diğer komutlar yapay zeka kapalıysa ya da internet yoksa
            val bek = bekleyenKisiler
            val ks = runCatching {
                (if (bek.isNotEmpty()) {
                    val (wt, wm) = bekleyenWa
                    if (wt.isNotEmpty()) Komutlar.secimYaniti(ctx, m, bek) { Komutlar.whatsappKisi(ctx, it, wt, wm, m) } else Komutlar.secimYaniti(ctx, m, bek)
                } else null)
                    ?: (if (!(ayarlar.komutYZ && Ag.bagliMi(ctx)) || YerelMotor.yerelMi(secim)) Komutlar.dene(ctx, m, ayarlar) else null)
            }.getOrNull()
            if (ks != null) { telefonKomutu(kayit, ks, sesli); return }
        }
        bekleyenKisiler = emptyList()
        bekleyenWa = Pair("", "")
        if (!Ag.bagliMi(ctx) && !YerelMotor.yerelMi(gecerliSecim(kayit.model.ifBlank { secim }))) {
            kuyruga(kayit, listOf(m))
            return
        }
        calistir(kayit, listOf(m), sesli, ilk)
    }

    /** İnternet yok: mesaj zaten sohbette görünüyor; telefona kaydedilir, bağlantı gelince gönderilir. */
    private fun kuyruga(k: SohbetKaydi, parcalar: List<String>) {
        parcalar.forEach { Kuyruk.ekle(ctx, k.id, it) }
        notlariSil(k, CEVRIMDISI)
        ekle(k, Mesaj(false, CEVRIMDISI, not = true))
        Kuyruk.planla(ctx)
        if (aktif === k && faz == Faz.ISLE) fazAyarla(Faz.BOS)
    }

    /** İnternet geldiğinde (uygulama kapalı olsa da) bekleyen mesajları sohbetlerine göre gönderir; cevapları bekler. */
    suspend fun kuyrukBosalt() {
        yuklendi.await()
        if (!Ag.bagliMi(ctx)) return
        val bekleyen = Kuyruk.al(ctx)
        val isListesi = bekleyen.mapNotNull { (id, liste) ->
            withContext(Dispatchers.Main) {
                val k = kayitlar[id] ?: return@withContext null
                notlariSil(k, CEVRIMDISI)
                kaydetKayit(k)
                val ilk = k.mesajlar.none { !it.kullanici && !it.not }
                calistir(k, liste, false, ilk)
            }
        }
        isListesi.forEach { it.join() }
    }

    /**
     * Bir sohbet için isteği başlatır. Kullanıcının mesajları sohbet kaydında zaten vardır; cevap, kullanıcı başka
     * sohbete geçse ya da uygulamadan çıksa bile bu sohbete yazılır, sonunda gerekirse bildirim gösterilir.
     */
    private fun calistir(kayit: SohbetKaydi, parcalar: List<String>, sesli: Boolean, ilk: Boolean): Job {
        isler.remove(kayit.id)?.cancel()
        sessiz.remove(kayit.id)
        val m = parcalar.joinToString("\n")
        val (ozet, yakin) = Baglam.hazirla(kayit, kayit.mesajlar.filter { !it.not }.dropLast(parcalar.size))
        kismi[kayit.id] = ""
        if (aktif === kayit) {
            akanMetin = ""
            adim = ""
            fazAyarla(Faz.ISLE)
        }
        gorevBasla()

        val job = scope.launch {
            val bu = coroutineContext[Job]
            var soru = false
            var bitti = false
            var cevrimDisiKaldi = false
            var sonCevap = ""
            val kullanilan = mutableListOf<String>()
            val detayId = UUID.randomUUID().toString().take(10)
            var kartlar: List<Kisi> = emptyList()   // araçların gösterdiği rehber kartları
            var kartWa = Pair("", "")
            var siraKartlari: List<SiraSarki> = emptyList()
            val uretilen = ArrayList<Ek>()
            var sarkiKarti: Sarki? = null           // müzik komutunun gösterdiği şarkı kartı
            if (aktif === kayit) { canliIslemler = emptyList(); islemEtiket = ""; canliDetayId = detayId }
            val konus = sesli || !ayarlar.sadeceSesliKomutta
            val cumleler = Channel<String>(Channel.UNLIMITED)
            val sesler = Channel<ByteArray>(2)
            val tampon = StringBuilder()
            var ilkGitti = false
            var sesHatasi = false
            dinleyici?.kendiWake = false

            // Konuşma yalnızca sohbet ekrandayken ve kullanıcı o an uygulamadaysa / panel açıksa sürer.
            fun sesAcik() = konus && aktif === kayit && kayit.id !in sessiz && kayit.id !in sesKapaliSohbetler && (onde || panelGorunur || sesli)
            fun adimYaz(s: String) { if (aktif === kayit) adim = s }
            fun islemBasla(gercek: String, etiket: String) {
                kullanilan.add(gercek)
                if (aktif === kayit) { canliIslemler = kullanilan.toList(); islemEtiket = etiket; islemSimgesi = gercek }
            }
            fun islemBitti() { if (aktif === kayit) { islemEtiket = ""; islemSimgesi = "" } }

            fun cumleGonder(c: String) {
                if (c.isBlank()) return
                if (Uyandirma.ara(c, false) != null) dinleyici?.kendiWake = true
                cumleler.trySend(c)
            }

            // İlk parça kısa (hemen konuşmaya başlasın), sonrakiler uzun (ses motoru istek sayısı az kalsın).
            fun cumleCikar(son: Boolean) {
                while (true) {
                    val s = tampon.toString()
                    if (!son && Regex("```").findAll(s).count() % 2 == 1) return
                    val esik = if (ilkGitti) 250 else 25
                    val bul = if (s.length > esik) cumleSonu.find(s, esik) else null
                    if (bul != null) {
                        val c = s.substring(0, bul.range.last + 1)
                        tampon.delete(0, bul.range.last + 1)
                        ilkGitti = true
                        cumleGonder(c)
                    } else {
                        if (son && s.isNotBlank()) {
                            cumleGonder(s)
                            tampon.setLength(0)
                        }
                        return
                    }
                }
            }

            try {
                try {
                    coroutineScope {
                        if (konus) {
                            launch(Dispatchers.IO) {
                                try {
                                    for (c in cumleler) {
                                        if (!sesAcik()) continue
                                        val pcm = try {
                                            Ses.sentez(ayarlar, c)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            if (hata == null) { UygulamaLog.kaydet(ctx, "Ses sentezi", e); hata = "Ses üretilemedi: ${UygulamaLog.kullaniciMesaji(e)}" }
                                            sesHatasi = true
                                            null
                                        }
                                        if (sesHatasi) break
                                        if (pcm != null) sesler.send(pcm)
                                    }
                                } finally {
                                    sesler.close()
                                }
                            }
                            launch {
                                for (pcm in sesler) {
                                    if (!sesAcik()) continue
                                    if (faz != Faz.KONUS) fazAyarla(Faz.KONUS)
                                    Ses.cal(pcm)
                                }
                            }
                        }

                        mcpBekle()
                        val (araclar, esle) = mcpAraclari()
                        val cevap = Gemini.sor(
                            ayarlar, gecerliSecim(kayit.model.ifBlank { secim }), ozet, yakin, m, ilk, araclar,
                            ekler = kayit.mesajlar.filter { !it.not }.takeLast(parcalar.size).flatMap { it.ekler },
                            akis = { d ->
                                val t = (kismi[kayit.id] ?: "") + d
                                kismi[kayit.id] = t
                                if (aktif === kayit) akanMetin = t
                                if (sesAcik()) {
                                    tampon.append(d)
                                    cumleCikar(false)
                                }
                            },
                            bildir = { n -> scope.launch { ekle(kayit, Mesaj(false, n, not = true)) } },
                            baslik = { b -> if (ilk && b.isNotBlank()) baslikAyarla(kayit, b) },
                            cagir = cagir@{ ad, args ->
                                if (ad == "web_ara") {
                                    islemBasla("web_ara", "Web'de aranıyor…")
                                    adimYaz("Web'de aranıyor")
                                    try {
                                        val sorgu = args.optString("sorgu")
                                        val ws = Gemini.webAra(ayarlar, sorgu)
                                        IslemDetay.ekle(detayId, Detay("web_ara", sorgu, ws.metin, ws.kaynaklar))
                                        return@cagir ws.modeleVer()
                                    } finally {
                                        adimYaz(""); islemBitti()
                                    }
                                }
                                if (ad == "dosya_olustur") {
                                    islemBasla("dosya_olustur", "Dosya hazırlanıyor…")
                                    adimYaz("Dosya hazırlanıyor")
                                    try {
                                        val adi = args.optString("ad")
                                        val icerik = args.optString("icerik")
                                        val ek = Uretim.olustur(ctx, adi, icerik)
                                        uretilen.add(ek)
                                        IslemDetay.ekle(detayId, Detay("dosya_olustur", ek.ad, "${icerik.length} karakter"))
                                        return@cagir "Dosya oluşturuldu ve kullanıcıya dosya kartı olarak gösterildi: ${ek.ad}. İçeriği sohbette tekrar yazma; yalnızca kısa bir açıklama yap."
                                    } catch (x: Exception) {
                                        return@cagir "Dosya oluşturulamadı: ${x.message}"
                                    } finally {
                                        adimYaz(""); islemBitti()
                                    }
                                }
                                if (kilitliMi() && ad.startsWith("telefon_") && ad != "telefon_fener" && ad != "telefon_muzik") {
                                    return@cagir "Telefon kilitli; bu işlem için kullanıcının önce telefonun kilidini açması gerekiyor. Kullanıcıya bunu söyle."
                                }
                                if (ad.startsWith("telefon_")) {
                                    if (aktif === kayit) islemEtiket = "Telefon komutu çalışıyor…"
                                    adimYaz("Telefon komutu çalışıyor")
                                    try {
                                        val ks = Komutlar.arac(ctx, ad, args, ayarlar, m)
                                        islemBasla(ks.islemAd, ks.cevap)
                                        IslemDetay.ekle(detayId, Detay(ks.islemAd, args.toString(), ks.sonuc))
                                        if (ks.kisiler.isNotEmpty()) { kartlar = ks.kisiler; kartWa = Pair(ks.waTur, ks.waMetin) }
                                        if (ks.sarki != null) sarkiKarti = ks.sarki
                                        if (ks.sira.isNotEmpty()) siraKartlari = ks.sira
                                        return@cagir ks.modele.ifBlank { ks.cevap }
                                    } finally {
                                        adimYaz(""); islemBitti()
                                    }
                                }
                                val (ist, gercek, bag) = esle[ad] ?: return@cagir "Bilinmeyen araç: $ad"
                                if (kilitliMi()) return@cagir "Telefon kilitli; uzantı araçları kilit açılana kadar kullanılamaz. Kullanıcıya önce kilidi açmasını söyle."
                                val izinDurumu = ayarlar.baglantilar.firstOrNull { it.id == bag.id }?.izin(gercek) ?: "sor"
                                if (izinDurumu == "yok") return@cagir "Bu araç kullanıcı tarafından kapatılmış; kullanılamıyor."
                                if (izinDurumu == "sor") {
                                    val aciklama = ist.araclar.firstOrNull { it.ad == gercek }?.aciklama.orEmpty()
                                    if (!aracIzniSor(bag, gercek, aciklama)) return@cagir "Kullanıcı bu aracın kullanılmasına izin vermedi."
                                } else if (ayarlar.mcpSilmeOnayi && "sil" in gercek.lowercase().split("_")) {
                                    if (!onayIste("“$gercek” aracı çalıştırılsın mı? (silme işlemi)")) {
                                        return@cagir "Kullanıcı bu işlemi onaylamadı."
                                    }
                                }
                                islemBasla(gercek, islemAdi(gercek) + " çalışıyor…")
                                adimYaz("Araç çalışıyor · $gercek")
                                val girdi = args.toString()
                                try {
                                    val sonuc = try {
                                        ist.cagir(gercek, args)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        // oturum düşmüş olabilir: bir kez yeniden bağlan, tekrar dene
                                        mcpBaglan(bag)
                                        val yeni = mcp[bag.id] ?: throw e
                                        yeni.cagir(gercek, args)
                                    }
                                    IslemDetay.ekle(detayId, Detay(gercek, girdi, sonuc.toString()))
                                    sonuc
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    IslemDetay.ekle(detayId, Detay(gercek, girdi, "Hata: " + (e.message ?: e.javaClass.simpleName)))
                                    throw e
                                } finally {
                                    adimYaz(""); islemBitti()
                                }
                            }
                        )
                        soru = cevap.soru
                        sonCevap = cevap.metin
                        bitti = true
                        ekle(kayit, Mesaj(false, cevap.metin, kullanilan.toList(), detayId = if (kullanilan.isEmpty()) "" else detayId, kisiler = kartlar, sarki = sarkiKarti, sira = siraKartlari, ekler = uretilen.toList(), waTur = kartWa.first, waMetin = kartWa.second))
                        if (kartlar.isNotEmpty()) { bekleyenKisiler = kartlar; bekleyenWa = kartWa }
                        detayiKaydet(kayit, detayId, kullanilan.isNotEmpty())
                        kismi.remove(kayit.id)
                        if (aktif === kayit) akanMetin = ""
                        if (konus) {
                            cumleCikar(true)
                            cumleler.close()
                        }
                    } // ses bitene kadar bekler
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val yarim = kismi[kayit.id].orEmpty().trim()
                    if (yarim.isEmpty() && !Ag.bagliMi(ctx)) {
                        cevrimDisiKaldi = true   // bağlantı koptu: mesaj kuyruğa alınır, hata gösterilmez
                    } else {
                        UygulamaLog.kaydet(ctx, "Asistan isteği", e)
                        val h = UygulamaLog.kullaniciMesaji(e)
                        if (aktif === kayit) hata = h else ekle(kayit, Mesaj(false, h, not = true))
                        if (yarim.isNotEmpty()) {
                            ekle(kayit, Mesaj(false, yarim, kullanilan.toList(), detayId = if (kullanilan.isEmpty()) "" else detayId, kisiler = kartlar, sarki = sarkiKarti, sira = siraKartlari, ekler = uretilen.toList(), waTur = kartWa.first, waMetin = kartWa.second))
                            detayiKaydet(kayit, detayId, kullanilan.isNotEmpty())
                        }
                    }
                }
                if (cevrimDisiKaldi) kuyruga(kayit, parcalar)
                kismi.remove(kayit.id)
                val aktifMi = aktif === kayit
                if (aktifMi) {
                    akanMetin = ""
                    adim = ""
                    if (faz != Faz.KOMUT) fazAyarla(Faz.BOS)
                }
                if (bitti && sonCevap.isNotBlank() && ((!onde && !panelGorunur) || !aktifMi)) {
                    Bildirimler.cevap(ctx, kayit.id, kayit.baslik, sonCevap)
                }
                if (sesli && aktifMi && mikAcik && hata == null && ((soru && ayarlar.soruSorunca) || ayarlar.herCevapta)) {
                    dinleyici?.takipIste()
                }
                ozetGuncelle(kayit)
            } finally {
                gorevBitir()
                if (bu != null) isler.remove(kayit.id, bu)
            }
        }
        isler[kayit.id] = job
        return job
    }

    // ───────────── Ses: deneme, önizleme, ElevenLabs verileri ─────────────

    fun sesDene(motor: String) {
        scope.launch {
            hata = null
            try {
                Ses.cal(Ses.motorDene(ayarlar, motor, Ses.DENEME_CUMLESI))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UygulamaLog.kaydet(ctx, "Ses motoru/$motor", e)
                hata = "${Ayarlar.MOTOR_AD[motor]}: ${UygulamaLog.kullaniciMesaji(e)}"
            }
        }
    }

    private fun onizlemeDurdur() {
        onizleJob?.cancel()
        Ses.kes()
        runCatching { oynatici?.release() }
        oynatici = null
    }

    fun geminiOnizle(ses: String) {
        ayarlar.geminiSes = ses
        onizlemeDurdur()
        onizleme = ses
        onizleJob = scope.launch {
            try {
                Ses.cal(Ses.geminiOnizleme(ctx, ayarlar.apiKey, ses))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UygulamaLog.kaydet(ctx, "Ses önizleme", e)
                hata = "Önizleme: ${UygulamaLog.kullaniciMesaji(e)}"
            } finally {
                if (onizleme == ses) onizleme = null
            }
        }
    }

    fun elevenOnizle(s: ElevenSes) {
        ayarlar.elevenSes = s.id
        ayarlar.elevenSesAdi = s.ad
        onizlemeDurdur()
        if (s.onizleme.isBlank()) return
        onizleme = s.id
        try {
            val p = MediaPlayer()
            oynatici = p
            p.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            p.setDataSource(s.onizleme)
            p.setOnPreparedListener { it.start() }
            p.setOnCompletionListener { onizlemeDurdur(); if (onizleme == s.id) onizleme = null }
            p.setOnErrorListener { _, _, _ -> onizlemeDurdur(); onizleme = null; true }
            p.prepareAsync()
        } catch (e: Exception) {
            onizleme = null
            UygulamaLog.kaydet(ctx, "ElevenLabs önizleme", e)
            hata = "Önizleme: ${UygulamaLog.kullaniciMesaji(e)}"
        }
    }

    fun elevenCek() {
        val k = ayarlar.elevenKey
        if (k.isBlank()) {
            elevenMesaj = "Önce ElevenLabs API anahtarını gir."
            return
        }
        elevenYukleniyor = true
        elevenMesaj = null
        scope.launch {
            val h = mutableListOf<String>()
            runCatching { Ses.elevenSesler(k) }.onSuccess { elevenSesler = it }.onFailure { h.add("Sesler: ${it.message}") }
            runCatching { Ses.elevenModeller(k) }.onSuccess { elevenModeller = it }.onFailure { h.add("Modeller: ${it.message}") }
            runCatching { Ses.elevenKredi(k) }.onSuccess { elevenKredi = it }.onFailure { h.add("Kredi: ${it.message}") }
            elevenMesaj = if (h.isEmpty()) null else h.joinToString("\n")
            elevenYukleniyor = false
        }
    }

    fun elevenTemizle() {
        ayarlar.elevenKey = ""
        elevenSesler = emptyList()
        elevenModeller = emptyList()
        elevenKredi = null
        elevenMesaj = null
    }

    // ───────────── Mikrofon testi ve uyandırma öğrenme ─────────────

    private fun testModuGuncelle() { dinleyici?.testModu = testAktif || ogrenKelime != null }

    fun testDegistir() {
        testAktif = !testAktif
        if (testAktif && !mikAcik) {
            testIcinAcildi = true
            mikrofonAc()
        }
        testModuGuncelle()
    }

    fun testiBitir() {
        testAktif = false
        ogrenKelime = null
        testModuGuncelle()
        if (testIcinAcildi) {
            testIcinAcildi = false
            mikrofonKapat()
        }
    }

    fun ogrenBaslat(w: String) {
        if (ogrenKelime != null) return
        ogrenKelime = w
        ogrenOrnekler.clear()
        egitimAdim = 0; egitimMetin = ""; egitimKesin = false; egitimOzet = null; egitimKabul.clear()
        egitimAcik = true
        if (!mikAcik) {
            testIcinAcildi = true
            mikrofonAc()
        }
        testModuGuncelle()
    }

    private fun egitimIlerle() {
        egitimMetin = ""; egitimKesin = false
        egitimAdim++
        if (egitimAdim < OGREN_HEDEF) return
        val w = ogrenKelime ?: return
        val yeni = egitimKabul.distinct().filter { t ->
            Uyandirma.varyasyonUygun(t) && t != w && t !in Uyandirma.TOHUM[w].orEmpty() && t !in ayarlar.ogrenilen(w)
        }
        if (yeni.isNotEmpty()) ayarlar.ogrenilen(w, (ayarlar.ogrenilen(w) + yeni).toSortedSet().take(40))
        egitimOzet = "$OGREN_HEDEF uyandırma cümlesinden ${egitimKabul.size}'si eşleşti ve ${yeni.size} adet varyasyon listeye eklendi."
        ogrenSurum++
    }

    /** Duyulan cümle doğruysa kabul edilir, sıradakine geçilir. */
    fun egitimDevam() {
        if (!egitimKesin || egitimMetin.isBlank()) return
        egitimKabul.add(egitimMetin)
        egitimIlerle()
    }

    /** Bu söyleyiş sayılmaz; sıradakine geçilir. */
    fun egitimGec() = egitimIlerle()

    fun egitimKapat() {
        egitimAcik = false
        ogrenKelime = null
        testModuGuncelle()
        if (testIcinAcildi && !testAktif) {
            testIcinAcildi = false
            mikrofonKapat()
        }
    }

    fun ogrenSifirla(w: String) {
        ayarlar.ogrenilen(w, emptyList())
        ogrenSurum++
    }

    fun ogrenBitir(iptal: Boolean) {
        val w = ogrenKelime ?: return
        val say = ogrenOrnekler.groupingBy { it }.eachCount()
        ogrenKelime = null
        testModuGuncelle()
        val yeni = if (iptal) emptyList() else say.filter { (t, c) ->
            c >= 2 && Uyandirma.varyasyonUygun(t) && t != w && t !in Uyandirma.TOHUM[w].orEmpty()
        }.keys.toList()
        if (yeni.isNotEmpty()) {
            ayarlar.ogrenilen(w, (ayarlar.ogrenilen(w) + yeni).toSortedSet().take(40))
            ogrenMesaj = "Öğrenildi: " + yeni.joinToString(", ")
        } else {
            ogrenMesaj = if (iptal) "İptal edildi." else "Yeterince tutarlı örnek çıkmadı; tekrar deneyin."
        }
        ogrenCanli = ""
        ogrenSurum++
        scope.launch {
            delay(4000)
            if (ogrenKelime == null) ogrenMesaj = null
        }
        if (testIcinAcildi && !testAktif) {
            testIcinAcildi = false
            mikrofonKapat()
        }
    }

    override fun testEn(metin: String, kesin: Boolean) {
        if (testAktif && metin.isNotEmpty()) {
            testEnMetni = metin + if (Uyandirma.ara(metin, false) != null) "   ✓ uyandırma kelimesi" else ""
        }
        val w = ogrenKelime ?: return
        if (egitimAcik) {
            if (egitimOzet != null || egitimKesin) return
            if (metin.isNotEmpty()) egitimMetin = metin
            if (kesin && metin.isNotEmpty() && metin.split(" ").size <= 4) egitimKesin = true
            return
        }
        if (!kesin) {
            ogrenCanli = "Duyuyorum: $metin"
            return
        }
        if (metin.isNotEmpty() && metin.split(" ").size <= 4) ogrenOrnekler.add(metin)
        val n = ogrenOrnekler.size
        ogrenMesaj = "“$w” de, yarım saniye bekle — $n / $OGREN_HEDEF"
        ogrenCanli = "Duyulan: " + ogrenOrnekler.joinToString(", ")
        if (n >= OGREN_HEDEF) ogrenBitir(false)
    }

    override fun testTr(metin: String, kesin: Boolean) {
        if (testAktif && metin.isNotEmpty()) testTrMetni = metin
    }

    // ───────────── MCP ─────────────

    suspend fun mcpBaglan(b: Baglanti) {
        mcpDurum[b.id] = "Bağlanıyor…"
        try {
            val i = McpIstemci(b.url, b.baslik)
            val n = i.baglan()
            mcp[b.id] = i
            mcpDurum[b.id] = "Bağlı · $n araç"
        } catch (e: Exception) {
            mcp.remove(b.id)
            UygulamaLog.kaydet(ctx, "MCP/${b.ad}", e)
            mcpDurum[b.id] = UygulamaLog.kullaniciMesaji(e)
        }
    }

    suspend fun mcpDene(url: String, baslik: String): Int = try {
        McpIstemci(url, baslik).baglan()
    } catch (e: Exception) {
        UygulamaLog.kaydet(ctx, "MCP bağlantı testi", e)
        throw IllegalStateException(UygulamaLog.kullaniciMesaji(e), e)
    }

    fun mcpSil(b: Baglanti) {
        mcp.remove(b.id)
        mcpDurum.remove(b.id)
        mcpSon.remove(b.id)
    }

    fun mcpAraclarListesi(b: Baglanti): List<McpArac> = mcp[b.id]?.araclar.orEmpty()

    private var mcpIs: Job? = null
    private val mcpSon = mutableMapOf<String, Long>()

    /** Açık bağlantıları arka planda kurar/tazeler: bağlı olanı 10 dk'da bir, düşmüş olanı 20 sn'de bir dener. */
    private fun mcpTazele() {
        if (mcpIs?.isActive == true) return
        mcpIs = scope.launch {
            for (b in ayarlar.baglantilar) {
                if (!b.acik) continue
                val yas = System.currentTimeMillis() - (mcpSon[b.id] ?: 0L)
                val limit = if (mcp.containsKey(b.id)) 10 * 60_000L else 20_000L
                if (yas < limit) continue
                mcpSon[b.id] = System.currentTimeMillis()
                mcpBaglan(b)
            }
        }
    }

    private suspend fun mcpBekle() {
        mcpTazele()
        withTimeoutOrNull(10_000) { mcpIs?.join() }
    }

    private fun mcpAraclari(): Pair<List<GeminiArac>, Map<String, Triple<McpIstemci, String, Baglanti>>> {
        val liste = mutableListOf<GeminiArac>()
        val esle = mutableMapOf<String, Triple<McpIstemci, String, Baglanti>>()
        liste.addAll(Komutlar.aracBildirimleri(ayarlar))
        liste.add(
            GeminiArac(
                "web_ara",
                "İnternette güncel bilgi arar (haberler, fiyatlar, hava, spor, son gelişmeler vb.). Güncel ya da bilmediğin bir şey sorulduğunda kullan.",
                JSONObject().put("type", "object")
                    .put("properties", JSONObject().put("sorgu", JSONObject().put("type", "string").put("description", "Aranacak ifade")))
                    .put("required", org.json.JSONArray().put("sorgu"))
            )
        )
        liste.add(
            GeminiArac(
                "dosya_olustur",
                "ZORUNLU: Kullanıcı bir dosya, web sayfası, belge, script ya da bütün bir program (kod, HTML, PDF, metin, CSV, JSON vb.) istediğinde, ya da uzun bir kod/belge yazman gerektiğinde dosyayı mutlaka bu araçla oluştur; içeriği sohbete YAZMA, dosya kullanıcıya kart olarak gösterilir. PDF için içeriği düz metin olarak ver ('# ' başlık, '## ' alt başlık, '- ' madde kullanılabilir). Dosya adını uzantısıyla ver.",
                JSONObject().put("type", "object")
                    .put("properties", JSONObject()
                        .put("ad", JSONObject().put("type", "string").put("description", "Uzantılı dosya adı, örn. rapor.pdf, sayfa.html, kod.py"))
                        .put("icerik", JSONObject().put("type", "string").put("description", "Dosyanın tam içeriği")))
                    .put("required", org.json.JSONArray().put("ad").put("icerik"))
            )
        )
        ayarlar.baglantilar.forEachIndexed { i, b ->
            if (!b.acik) return@forEachIndexed
            val ist = mcp[b.id] ?: return@forEachIndexed
            for (a in ist.araclar) {
                if (b.izin(a.ad) == "yok") continue
                val ad = ("m${i}_" + a.ad.replace(Regex("[^A-Za-z0-9_]"), "_")).take(64)
                liste.add(GeminiArac(ad, a.aciklama, a.sema))
                esle[ad] = Triple(ist, a.ad, b)
            }
        }
        return liste to esle
    }

    suspend fun onayIste(soru: String): Boolean {
        val d = CompletableDeferred<Boolean>()
        onay = OnayIstegi(soru, d)
        if (!onde) uygulamayiAc()
        val sonuc = withTimeoutOrNull(60_000) { d.await() } ?: false
        onay = null
        return sonuc
    }

    fun onayCevap(evet: Boolean) { onay?.sonuc?.complete(evet) }

    /** Telefon kilitli mi (kilit ekranı gösteriliyor mu)? */
    fun kilitliMi(): Boolean = runCatching { ctx.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)

    var aracIzni by mutableStateOf<AracIzinIstegi?>(null)

    /** Aracın izni "sor" iken kullanıcıya sorar; "her" ya da "yok" seçilirse kalıcı olarak kaydeder. */
    suspend fun aracIzniSor(b: Baglanti, arac: String, aciklama: String): Boolean {
        val d = CompletableDeferred<String>()
        aracIzni = AracIzinIstegi(b.ad, arac, aciklama, d)
        if (!onde) uygulamayiAc()
        val c = withTimeoutOrNull(90_000) { d.await() } ?: "yok0"
        aracIzni = null
        if (c == "her" || c == "yok") {
            ayarlar.baglantilar = ayarlar.baglantilar.map { if (it.id == b.id) it.izinVer(arac, c) else it }
        }
        return c == "her" || c == "bir"
    }

    fun aracIzniCevap(c: String) { aracIzni?.sonuc?.complete(c) }

    // ───────────── Vosk modelleri ─────────────

    private fun modelHazirMi(ad: String) = File(File(File(ctx.filesDir, "vosk"), ad), ".hazir").exists()

    fun modelleriYenidenIndir() {
        if (mikAcik) mikrofonKapat()
        modelTr = null
        modelEn = null
        File(ctx.filesDir, "vosk").deleteRecursively()
        izinYenile()
        scope.launch {
            modelleriHazirla()
            izinYenile()
        }
    }

    fun modelleriIndir() {
        scope.launch {
            modelleriHazirla()
            izinYenile()
        }
    }

    /** Uygulama her açıldığında: modeller yoksa indirir, varsa belleğe arka planda yükler. */
    fun acilistaYukle() {
        if (!::ctx.isInitialized || (modelTr != null && modelEn != null)) return
        scope.launch {
            modelleriHazirla()
            izinYenile()
        }
    }

    /** İlk kurulum ekranındaki "Başla". */
    fun kurulumBitti() {
        ayarlar.kurulumTamam = true
        kurulumGoster = false
        guncellemeKontrol(true)
        if (izinMikrofon && onde && modellerHazir && !mikAcik) mikrofonAc()
    }

    // Tek ilerleme çubuğu: iki modelin boyutuna göre ağırlıklı (TR ≈ 35 MB, EN ≈ 40 MB); son %5 belleğe yükleme.
    private const val AG_TR = 0.45f
    private const val AG_EN = 0.50f

    private suspend fun modelleriHazirla(): Boolean = modelKilit.withLock {
        if (modelTr != null && modelEn != null) return@withLock true
        try {
            kurulumOran = 0f
            withContext(Dispatchers.IO) {
                val tr = modelDizini(TR_MODEL, "Türkçe", 0f, AG_TR)
                val en = modelDizini(EN_MODEL, "İngilizce", AG_TR, AG_EN)
                indirme = "Modeller belleğe yükleniyor…"
                kurulumOran = AG_TR + AG_EN
                if (modelTr == null) modelTr = Model(tr)
                if (modelEn == null) modelEn = Model(en)
            }
            kurulumOran = 1f
            indirme = null
            modellerHazir = true
            true
        } catch (e: Exception) {
            indirme = null
            UygulamaLog.kaydet(ctx, "Ses modeli", e)
            hata = "Ses modeli hazırlanamadı: ${UygulamaLog.kullaniciMesaji(e)}"
            false
        }
    }

    private fun modelDizini(ad: String, etiket: String, taban: Float, agirlik: Float): String {
        val hedef = File(File(ctx.filesDir, "vosk"), ad)
        if (File(hedef, ".hazir").exists()) {
            kurulumOran = taban + agirlik
            return hedef.absolutePath
        }
        hedef.deleteRecursively()
        hedef.mkdirs()

        val zip = File(ctx.cacheDir, "$ad.zip")
        val bag = URL("https://alphacephei.com/vosk/models/$ad.zip").openConnection() as HttpURLConnection
        bag.connectTimeout = 20000
        bag.readTimeout = 30000
        try {
            if (bag.responseCode != 200) throw RuntimeException("İndirme hatası (HTTP ${bag.responseCode})")
            val toplam = bag.contentLengthLong
            var alinan = 0L
            var sonYuzde = -1
            bag.inputStream.use { girdi ->
                zip.outputStream().use { cikti ->
                    val b = ByteArray(64 * 1024)
                    while (true) {
                        val n = girdi.read(b)
                        if (n < 0) break
                        cikti.write(b, 0, n)
                        alinan += n
                        if (toplam > 0) {
                            val y = (alinan * 100 / toplam).toInt()
                            if (y != sonYuzde) {
                                sonYuzde = y
                                indirme = "$etiket model indiriliyor %$y"
                                kurulumOran = taban + agirlik * 0.85f * y / 100f
                            }
                        }
                    }
                }
            }
        } finally {
            bag.disconnect()
        }

        indirme = "$etiket model açılıyor…"
        kurulumOran = taban + agirlik * 0.9f
        val kok = hedef.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val yol = e.name.substringAfter('/', "")
                if (yol.isEmpty()) continue
                val dosya = File(hedef, yol)
                if (!dosya.canonicalPath.startsWith(kok)) continue // zip-slip koruması
                if (e.isDirectory) dosya.mkdirs() else {
                    dosya.parentFile?.mkdirs()
                    dosya.outputStream().use { z.copyTo(it) }
                }
            }
        }
        zip.delete()
        File(hedef, ".hazir").writeText("ok")
        kurulumOran = taban + agirlik
        return hedef.absolutePath
    }
}
