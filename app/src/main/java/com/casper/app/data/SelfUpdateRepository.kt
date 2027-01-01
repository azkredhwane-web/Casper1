package com.casper.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class SelfUpdateRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val releaseUrl =
        "https://api.github.com/repos/azkredhwane-web/Casper1/releases"

    fun downloadLatestUpdate(): Pair<String, Uri> {
        val request = Request.Builder()
            .url(releaseUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Casper-Android")
            .build()
        val releases = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Update check returned ${response.code}")
            json.decodeFromString<List<GitHubRelease>>(
                response.body?.string() ?: error("Empty update response")
            )
        }
        val release = releases.firstOrNull { candidate ->
            !candidate.draft && candidate.assets.any {
                it.name.endsWith(".apk", ignoreCase = true)
            }
        }
            ?: error("No published update is available")
        val asset = release.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true)
        } ?: error("No APK asset is attached to the latest update")

        val updateRequest = Request.Builder()
            .url(asset.browser_download_url)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "Casper-Android")
            .build()
        val updateDirectory = File(context.cacheDir, "updates")
        if (!updateDirectory.exists() && !updateDirectory.mkdirs()) {
            error("Unable to create update directory")
        }
        val apk = File(updateDirectory, "Casper-update.apk")
        val temporaryApk = File(updateDirectory, "Casper-update.apk.tmp")
        try {
            client.newCall(updateRequest).execute().use { response ->
                if (!response.isSuccessful) error("APK download returned ${response.code}")
                val copiedBytes = response.body?.byteStream()?.use { input ->
                    temporaryApk.outputStream().use { output -> input.copyTo(output) }
                } ?: error("APK download returned an empty response")
                if (copiedBytes <= 0 || (asset.size > 0 && copiedBytes != asset.size)) {
                    error("APK download size did not match the release metadata")
                }
            }
            if (apk.exists() && !apk.delete()) error("Unable to replace the previous update")
            if (!temporaryApk.renameTo(apk)) error("Unable to finalize the downloaded update")
        } catch (exception: Exception) {
            temporaryApk.delete()
            throw exception
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        return release.tag_name to uri
    }
}
