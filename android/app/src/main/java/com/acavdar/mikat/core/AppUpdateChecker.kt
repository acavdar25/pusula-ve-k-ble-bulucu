package com.acavdar.mikat.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String
)

/**
 * GitHub Releases üzerinden otomatik yeni sürüm kontrolü yapar,
 * APK dosyasını canlı yüzde ilerlemesiyle indirir ve Android paket yükleyicisini başlatır.
 */
object AppUpdateChecker {
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/acavdar25/pusula-ve-k-ble-bulucu/releases/latest"

    fun getCurrentVersionName(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "2.1.0"
        }.getOrDefault("2.1.0")
    }

    /** Semantik sürüm karşılaştırması (ör. "2.2.0" > "2.1.0" -> true). */
    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseSemver(latestRaw)
        val current = parseSemver(currentRaw)
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseSemver(v: String): List<Int> {
        val clean = v.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split(".").map { it.toIntOrNull() ?: 0 }
    }

    /** Arka planda (IO thread) GitHub'daki son sürümü kontrol eder. Yeni sürüm varsa UpdateInfo döner. */
    fun checkForUpdate(context: Context): UpdateInfo? {
        val currentVersion = getCurrentVersionName(context)
        return runCatching {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "IkraAndroid/$currentVersion")
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").removePrefix("v").removePrefix("V")
            if (tag.isBlank() || !isNewerVersion(tag, currentVersion)) return null

            val assets = json.optJSONArray("assets")
            var apkUrl = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }
            if (apkUrl.isBlank()) return null

            UpdateInfo(
                latestVersion = tag,
                currentVersion = currentVersion,
                releaseNotes = json.optString("body", "Yeni özellikler ve iyileştirmeler içerir.").trim(),
                apkDownloadUrl = apkUrl,
                releasePageUrl = json.optString("html_url", "https://github.com/acavdar25/pusula-ve-k-ble-bulucu/releases")
            )
        }.getOrNull()
    }

    /** Yeni APK'yı uygulama önbelleğine indirir ve yüzde ilerlemesini (0f..1f) bildirir. */
    fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): File? {
        return runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "ikra-update.apk")
            if (outFile.exists()) outFile.delete()

            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10000
                readTimeout = 20000
                setRequestProperty("User-Agent", "IkraAndroid")
            }
            if (conn.responseCode != 200) {
                conn.disconnect()
                return null
            }

            val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect()
            outFile
        }.getOrNull()
    }

    /** İndirilen APK için yerel Android kurulum ekranını açar. */
    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
                return false
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }
}
