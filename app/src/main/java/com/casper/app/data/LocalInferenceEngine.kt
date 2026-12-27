package com.casper.app.data

import java.io.File

/** JNI boundary for llama.cpp. Missing native code is reported honestly, never routed to a cloud LLM. */
class LocalInferenceEngine {
    data class RuntimeStatus(val available: Boolean, val detail: String)

    private val libraryLoaded = try {
        System.loadLibrary("casper_llama")
        true
    } catch (_: UnsatisfiedLinkError) { false }
      catch (_: SecurityException) { false }

    private var handle: Long = 0L

    fun status() = if (libraryLoaded)
        RuntimeStatus(true, "محرك الاستدلال المحلي متاح.")
    else RuntimeStatus(false, "مكتبة llama.cpp الأصلية لم تدمج في هذا البناء بعد.")

    @Synchronized
    fun load(model: File, contextSize: Int = 2048): Boolean {
        if (!libraryLoaded || !model.isFile || !model.name.endsWith(".gguf", true)) return false
        close()
        handle = nativeLoadModel(model.absolutePath, contextSize.coerceIn(512, 4096))
        return handle != 0L
    }

    @Synchronized
    fun generate(prompt: String, maxTokens: Int = 256): String {
        check(handle != 0L) { "لم يتم تحميل نموذج محلي." }
        return nativeGenerate(handle, prompt, maxTokens.coerceIn(16, 512))
    }

    @Synchronized
    fun close() {
        if (handle != 0L && libraryLoaded) nativeReleaseModel(handle)
        handle = 0L
    }

    fun isLoaded() = handle != 0L

    private external fun nativeLoadModel(path: String, contextSize: Int): Long
    private external fun nativeGenerate(handle: Long, prompt: String, maxTokens: Int): String
    private external fun nativeReleaseModel(handle: Long)
}
