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
    private val workspace = com.casper.app.workspace.CasperWorkspace(context)
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
    private val releaseUrl =
        "https://api.github.com/repos/azkredhwane-web/Casper1/releases"

    fun downloadLatestUpdate(): Uri {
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
        val release = releases.firstOrNull { !it.draft && it.assets.isNotEmpty() }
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
        client.newCall(updateRequest).execute().use { response ->
            if (!response.isSuccessful) error("APK download returned ${response.code}")
            response.body?.byteStream()?.use { input ->
                apk.outputStream().use { output -> input.copyTo(output) }
            } ?: error("APK download returned an empty response")
        }
        // Keep an archival copy in app-private storage; installation still uses FileProvider cache.
        runCatching {
            val archive = File(workspace.directory(com.casper.app.workspace.WorkspaceArea.UPDATES), asset.name)
            apk.copyTo(archive, overwrite = true)
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
    }

    fun latestReleaseName(): String {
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
        return releases.firstOrNull { !it.draft && it.assets.isNotEmpty() }
            ?.tag_name ?: error("No update is available")
    }
}
