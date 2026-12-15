package com.example.smartvehicledashboard.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.core.Http
import com.example.smartvehicledashboard.core.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** A newer version found on GitHub. */
data class UpdateInfo(
    val versionCode: Int,
    /** Such as "Drive Pulse 2.0.123". */
    val title: String,
    val notes: String,
    val apkUrl: String,
    val apkBytes: Long,
)

/**
 * Updates the app from the repository's GitHub Releases. Each push builds a
 * release tagged "build-<versionCode>" with DrivePulse.apk attached
 * (.github/workflows/release.yml); a higher number than this app's
 * versionCode means there is something new.
 */
class AppUpdater(private val context: Context) {

    val enabled: Boolean
        get() = AppConfig.GITHUB_REPO.isNotBlank() && !AppConfig.GITHUB_REPO.startsWith("YOUR-")

    /** The newest release if it's newer than [currentVersion], otherwise null. Throws [HttpException]. */
    suspend fun check(currentVersion: Int): UpdateInfo? {
        if (!enabled) return null
        val json = Http.getJson(
            "https://api.github.com/repos/${AppConfig.GITHUB_REPO}/releases/latest",
            mapOf("Accept" to "application/vnd.github+json"),
        )
        return ReleaseParser.parse(json, currentVersion, AppConfig.UPDATE_APK_NAME)
    }

    /** Downloads the APK into the app's cache, reporting 0..1 to [onProgress]. */
    suspend fun download(update: UpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // old downloads
        val file = File(dir, AppConfig.UPDATE_APK_NAME)

        val request = Request.Builder().url(update.apkUrl).header("Accept", "application/octet-stream").build()
        try {
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpException("Download failed (${response.code})")
                val body = response.body ?: throw HttpException("Download failed: empty file")
                val total = body.contentLength().takeIf { it > 0 } ?: update.apkBytes
                body.byteStream().use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } catch (e: HttpException) {
            file.delete()
            throw e
        } catch (e: IOException) {
            file.delete()
            throw HttpException("Download failed: ${e.message ?: "no connection"}")
        }
        file
    }

    /** Android 8+ asks once per app before it may install updates. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the settings switch "Allow from this source" for this app. */
    fun openInstallPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Hands the APK to Android's installer, which asks "Do you want to update this app?". */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            throw HttpException("This phone has no app installer")
        }
    }
}

/** Reads GitHub's "latest release" reply. Plain Kotlin, tested on the computer. */
object ReleaseParser {

    /** The release's version from its tag: "build-123" → 123. Null if the tag has no number. */
    fun versionOf(tag: String): Int? = Regex("(\\d+)$").find(tag.trim())?.value?.toIntOrNull()

    fun parse(json: JSONObject, currentVersion: Int, apkName: String): UpdateInfo? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val version = versionOf(json.optString("tag_name")) ?: return null
        if (version <= currentVersion) return null

        val assets = json.optJSONArray("assets") ?: return null
        var url: String? = null
        var size = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.equals(apkName, ignoreCase = true) || (url == null && name.endsWith(".apk", ignoreCase = true))) {
                url = asset.optString("browser_download_url").ifBlank { null } ?: continue
                size = asset.optLong("size")
                if (name.equals(apkName, ignoreCase = true)) break
            }
        }
        if (url == null) return null

        return UpdateInfo(
            versionCode = version,
            title = json.optString("name").ifBlank { "Version $version" },
            notes = json.optString("body").trim(),
            apkUrl = url,
            apkBytes = size,
        )
    }
}
