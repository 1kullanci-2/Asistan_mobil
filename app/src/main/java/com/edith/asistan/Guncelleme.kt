package com.edith.asistan

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SurumNotu(val surum: String, val maddeler: List<String>)

/** [yeni]: yüklü sürümden daha yeni bir sürüm var mı. [notlar]: yüklü sürümden 2 önceki sürümden başlayarak en yeniye kadar (yeniden eskiye). */
data class GuncellemeBilgisi(
    val surum: String,
    val apkUrl: String,
    val yeni: Boolean,
    val notlar: List<SurumNotu>
)

object Guncelleme {
    private const val PREFS = "edith_update"
    private const val PENDING_ID = "pending_download_id"
    const val INDIRME_TAMAMLANDI = DownloadManager.ACTION_DOWNLOAD_COMPLETE
    private const val ILK_DEPO = "1kullanci-2/Asistan_mobil"

    /** Depo kimliği bir kez öğrenilince sabit kimlikle istek atılır: depo adı ya da sahibi değişse de doğru yere ulaşır. */
    private fun releaseApi(c: Context?): String {
        val id = c?.let { GitHubBilgi.oku(it).depoId } ?: 0L
        return if (id > 0) "https://api.github.com/repositories/$id/releases/tags/son-surum"
        else "https://api.github.com/repos/$ILK_DEPO/releases/tags/son-surum"
    }

    fun bildirimAcik(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("bildirim_acik", true)
    fun bildirimAyarla(c: Context, v: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("bildirim_acik", v).apply()

    private val istemci = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun kontrol(c: Context? = null): GuncellemeBilgisi? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val request = Request.Builder()
            .url(releaseApi(c))
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        istemci.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (response.code == 404) {
                    error("Güncelleme deposuna erişilemedi (depo herkese açık olmalı).")
                }
                error("Güncelleme sunucusuna ulaşılamadı (${response.code}).")
            }
            val json = JSONObject(raw)
            val assets = json.optJSONArray("assets") ?: return@withContext null
            var apk: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") == "app-debug.apk") {
                    apk = asset.optString("browser_download_url").takeIf { it.startsWith("https://") }
                    break
                }
            }
            val body = json.optString("body")
            val version = Regex("""Sürüm:\s*([0-9]+(?:[.][0-9]+){1,3})""", RegexOption.IGNORE_CASE)
                .find(body)?.groupValues?.get(1)
            if (apk == null || version == null) return@withContext null
            GuncellemeBilgisi(version, apk, yeniSurum(version, BuildConfig.VERSION_NAME), notlariAyir(body))
        }
    }

    /** Sürüm gövdesindeki "## 0.3.N" başlıklarını ve altındaki "- madde" satırlarını okur; yüklü sürümün 2 öncesinden itibaren olanları döndürür. */
    private fun notlariAyir(body: String): List<SurumNotu> {
        fun no(s: String) = s.substringAfterLast('.').toIntOrNull() ?: 0
        val liste = mutableListOf<SurumNotu>()
        var ad: String? = null
        var maddeler = mutableListOf<String>()
        fun bitir() { ad?.let { liste.add(SurumNotu(it, maddeler)) } }
        for (satir in body.lines()) {
            if (satir.startsWith("## ")) {
                bitir()
                ad = satir.removePrefix("## ").trim()
                maddeler = mutableListOf()
            } else if (ad != null && satir.startsWith("- ")) maddeler.add(satir.removePrefix("- ").trim())
        }
        bitir()
        return liste.filter { no(it.surum) >= 15 }.sortedByDescending { no(it.surum) }   // sürüm geçmişi 0.3.15'ten başlar
    }

    private fun yeniSurum(uzak: String, yerel: String): Boolean {
        fun sayilar(s: String) = s.split(".").map { it.toIntOrNull() ?: 0 }
        val a = sayilar(uzak)
        val b = sayilar(yerel)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun indir(context: Context, url: String, surum: String): Long {
        require(url.startsWith("https://")) { "Güvenli olmayan indirme adresi." }
        runCatching {
            java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "edith-guncelleme.apk").delete()
        }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("E.D.I.T.H. güncellemesi")
            .setDescription("Yeni sürüm indiriliyor…")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "edith-guncelleme.apk")
        val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("apk_id", id).putString("apk_surum", surum).apply()
        return id
    }

    /** Bu sürüm daha önce eksiksiz indirilmişse indirme kimliğini döndürür (yeniden indirmeye gerek yok). */
    fun hazirIndirme(context: Context, surum: String): Long? {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = sp.getLong("apk_id", -1L)
        if (id < 0L || sp.getString("apk_surum", "") != surum) return null
        return if (ilerleme(context, id)?.third == DownloadManager.STATUS_SUCCESSFUL) id else null
    }

    /** İndirilen dosya, yalnızca uygulama gerçekten o sürüme (ya da üstüne) güncellenince silinir. */
    fun eskiyiTemizle(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val surum = sp.getString("apk_surum", "") ?: ""
        val id = sp.getLong("apk_id", -1L)
        if (surum.isBlank() || yeniSurum(surum, BuildConfig.VERSION_NAME)) return
        runCatching { if (id >= 0L) (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(id) }
        runCatching { java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "edith-guncelleme.apk").delete() }
        sp.edit().remove("apk_id").remove("apk_surum").apply()
    }

    /** İndirme durumu: (indirilen bayt, toplam bayt, DownloadManager durumu). */
    fun ilerleme(context: Context, id: Long): Triple<Long, Long, Int>? {
        val m = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        m.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) return null
            return Triple(
                c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            )
        }
        return null
    }

    fun bekleyenKurulumuAc(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getLong(PENDING_ID, -1L)
        if (id >= 0L && (android.os.Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls())) {
            prefs.edit().remove(PENDING_ID).apply()
            yukle(context, id)
        }
    }

    fun yukle(context: Context, indirmeId: Long) {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri = manager.getUriForDownloadedFile(indirmeId) ?: return
        if (android.os.Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(PENDING_ID, indirmeId).apply()
            val izin = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(izin)
            return
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(PENDING_ID).apply()
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}


/** Hakkında sayfasındaki GitHub kartı için bilgiler: ağdan alınır, çevrimdışıyken son alınan gösterilir. */
data class GitHubKaydi(val depoId: Long, val depoAdi: String, val depoUrl: String, val kullanici: String, val profilUrl: String, val avatarUrl: String = "")

object GitHubBilgi {
    private const val PREFS = "edith_github"
    private val istemci = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    fun oku(c: Context): GitHubKaydi {
        val sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return GitHubKaydi(
            sp.getLong("id", 0L),
            sp.getString("depo", "1kullanci-2/Asistan_mobil") ?: "",
            sp.getString("depo_url", "https://github.com/1kullanci-2/Asistan_mobil") ?: "",
            sp.getString("kullanici", "1kullanci-2") ?: "",
            sp.getString("profil_url", "https://github.com/1kullanci-2") ?: "",
            sp.getString("avatar_url", "") ?: ""
        )
    }

    /** Ağdan yeniler; başarılıysa kaydeder ve yeni kaydı döndürür, ulaşılamazsa fırlatır. */
    suspend fun yenile(c: Context): GitHubKaydi = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val onceki = oku(c)
        val url = if (onceki.depoId > 0) "https://api.github.com/repositories/${onceki.depoId}"
        else "https://api.github.com/repos/${onceki.depoAdi}"
        val istek = Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
        istemci.newCall(istek).execute().use { r ->
            val s = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("GitHub bilgisi alınamadı (${r.code}).")
            val j = JSONObject(s)
            val o = j.getJSONObject("owner")
            val yeni = GitHubKaydi(
                j.getLong("id"), j.getString("full_name"), j.getString("html_url"),
                o.getString("login"), o.getString("html_url"), o.optString("avatar_url")
            )
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("id", yeni.depoId).putString("depo", yeni.depoAdi).putString("depo_url", yeni.depoUrl)
                .putString("kullanici", yeni.kullanici).putString("profil_url", yeni.profilUrl).putString("avatar_url", yeni.avatarUrl)
                .putLong("zaman", System.currentTimeMillis()).apply()
            // Profil resmi bir kez indirilir; çevrimdışıyken son indirilen gösterilir
            val dosya = java.io.File(c.filesDir, "github_avatar.png")
            if (yeni.avatarUrl.isNotBlank() && (onceki.avatarUrl != yeni.avatarUrl || !dosya.exists())) {
                runCatching {
                    val ar = Request.Builder().url(yeni.avatarUrl + (if ("?" in yeni.avatarUrl) "&" else "?") + "s=240").build()
                    istemci.newCall(ar).execute().use { x -> if (x.isSuccessful) x.body?.bytes()?.let { dosya.writeBytes(it) } }
                }
            }
            yeni
        }
    }

    fun avatar(c: Context): android.graphics.Bitmap? = runCatching {
        val d = java.io.File(c.filesDir, "github_avatar.png")
        if (d.exists()) android.graphics.BitmapFactory.decodeFile(d.absolutePath) else null
    }.getOrNull()
}

/** Uygulama kapalıyken de arada bir yeni sürüme bakıp bildirim gönderir. */
class GuncellemeIsi(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Guncelleme.bildirimAcik(c)) return Result.success()
        val b = try { Guncelleme.kontrol(c) } catch (e: Exception) { return Result.retry() } ?: return Result.success()
        val sp = c.getSharedPreferences("edith_update", Context.MODE_PRIVATE)
        if (b.yeni && sp.getString("bildirilen", "") != b.surum) {
            runCatching {
                val nm = c.getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel("edith_guncelleme", "Güncellemeler", NotificationManager.IMPORTANCE_DEFAULT))
                val ac = PendingIntent.getActivity(
                    c, 7001, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                nm.notify(
                    7001,
                    Notification.Builder(c, "edith_guncelleme")
                        .setContentTitle("Yeni sürüm var")
                        .setContentText("E.D.I.T.H. ${b.surum} yayınlandı. Güncellemek için dokun.")
                        .setSmallIcon(R.drawable.ic_bildirim).setContentIntent(ac).setAutoCancel(true).build()
                )
            }
            sp.edit().putString("bildirilen", b.surum).apply()
        }
        return Result.success()
    }

    companion object {
        fun planla(c: Context) {
            val is_ = PeriodicWorkRequestBuilder<GuncellemeIsi>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("edith_guncelleme", ExistingPeriodicWorkPolicy.KEEP, is_)
        }
        fun iptal(c: Context) { WorkManager.getInstance(c).cancelUniqueWork("edith_guncelleme") }
    }
}
