package com.casper.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

/** Stores GGUF models in app-private filesDir/models so app updates preserve them. */
class LocalModelManager(context: Context) {
    private val directory = File(context.filesDir, "models").apply { mkdirs() }
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun installedModels(): List<File> =
        directory.listFiles { file -> file.isFile && file.extension.equals("gguf", true) }
            ?.filter(::isValidGguf)
            ?.sortedBy { file -> if (file.name.startsWith("Jais-3-", true)) 0 else 1 }
            .orEmpty()

    fun availableBytes(): Long = directory.usableSpace
    fun modelDirectory(): File = directory

    suspend fun download(
        spec: LocalModelSpec,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        require(spec.downloadUrl.startsWith("https://huggingface.co/")) { "مصدر النموذج غير موثوق." }
        val destination = File(directory, spec.fileName)
        if (destination.exists() && isValidGguf(destination)) return@withContext destination
        val needed = spec.approximateBytes + 256L * 1024L * 1024L
        check(availableBytes() >= needed) { "المساحة الحرة غير كافية لتنزيل النموذج بأمان." }
        val temporary = File(directory, spec.fileName + ".part")
        temporary.delete()
        val request = Request.Builder().url(spec.downloadUrl)
            .header("User-Agent", "CASPER-Android-LocalModelManager").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "فشل التنزيل: HTTP ${response.code}" }
            val body = response.body ?: error("استجابة التنزيل فارغة.")
            val total = body.contentLength().takeIf { it > 0 } ?: spec.approximateBytes
            body.byteStream().use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var countTotal = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        countTotal += count
                        onProgress(countTotal, total)
                    }
                    output.flush()
                }
            }
        }
        check(isValidGguf(temporary)) {
            temporary.delete()
            "الملف المنزّل لا يحمل ترويسة GGUF صحيحة."
        }
        if (destination.exists()) destination.delete()
        check(temporary.renameTo(destination)) { "تعذر اعتماد ملف النموذج." }
        destination
    }

    fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isValidGguf(file: File): Boolean {
        if (!file.isFile || file.length() < 1024L * 1024L) return false
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                raf.readFully(magic)
                magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            }
        } catch (_: Exception) { false }
    }
}
