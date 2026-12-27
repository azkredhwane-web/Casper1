package com.casper.app.data

import java.io.File

/** JNI bridge to the pinned llama.cpp CPU runtime. */
class LocalInferenceEngine {
    data class RuntimeStatus(val available: Boolean, val detail: String)

    private val libraryLoaded = try {
        System.loadLibrary("casper_llama")
        true
    } catch (_: UnsatisfiedLinkError) { false }
      catch (_: SecurityException) { false }

    private var handle: Long = 0L
    private var loadedPath: String? = null

    fun status() = if (libraryLoaded)
        RuntimeStatus(true, if (isLoaded()) "تم تحميل نموذج محلي." else "محرك كاسبر جاهز؛ أضف ملف GGUF.")
    else RuntimeStatus(false, "مكتبة الاستدلال المحلية غير متاحة في هذا البناء.")

    @Synchronized
    fun load(model: File, contextSize: Int = 2048): Boolean {
        if (!libraryLoaded || !model.isFile || !model.name.endsWith(".gguf", true)) return false
        if (handle != 0L && loadedPath == model.absolutePath) return true
        close()
        handle = nativeLoadModel(model.absolutePath, contextSize.coerceIn(512, 4096))
        loadedPath = if (handle != 0L) model.absolutePath else null
        return handle != 0L
    }

    @Synchronized
    fun generate(prompt: String, maxTokens: Int = 192): String {
        check(handle != 0L) { "لم يتم تحميل نموذج محلي." }
        return nativeGenerate(handle, prompt, maxTokens.coerceIn(16, 192))
    }

    @Synchronized
    fun close() {
        if (handle != 0L && libraryLoaded) nativeReleaseModel(handle)
        handle = 0L
        loadedPath = null
    }

    fun isLoaded() = handle != 0L

    private external fun nativeLoadModel(path: String, contextSize: Int): Long
    private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    private external fun nativeReleaseModel(handle: Long)
}
