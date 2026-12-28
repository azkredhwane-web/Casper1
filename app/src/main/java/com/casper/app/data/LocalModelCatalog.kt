package com.casper.app.data

data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val repository: String,
    val fileName: String,
    val approximateBytes: Long,
    val license: String,
    val contextLength: Int,
    val notes: String
) {
    val downloadUrl: String
        get() = "https://huggingface.co/$repository/resolve/main/$fileName"
}

object LocalModelCatalog {
    // Jais-3 is the Arabic-first experimental option. K2 Horizon support is
    // present in the pinned llama.cpp revision; the app uses a minimal K2
    // turn wrapper for local text chat (no Jinja tool-calling features).
    // Keep Qwen as a smaller fallback for devices that cannot load 3.7B.
    val models = listOf(
        LocalModelSpec(
            id = "jais3-3.7b-q4km",
            displayName = "Jais 3 · 3.7B · Q4_K_M (تجريبي)",
            repository = "IFM/Jais-3-3.7B-GGUF",
            fileName = "Jais-3-3.7B-Q4_K_M.gguf",
            approximateBytes = 3_160L * 1024L * 1024L,
            license = "Apache-2.0",
            contextLength = 2048,
            notes = "خيار عربي تجريبي. يتطلب ذاكرة تشغيل كبيرة؛ قد يتوقف على الهواتف ذات RAM 4GB. اختبر السرعة والحرارة."
        ),
        LocalModelSpec(
            id = "qwen3-0.6b-q8",
            displayName = "Qwen3 0.6B · Q8_0",
            repository = "Qwen/Qwen3-0.6B-GGUF",
            fileName = "Qwen3-0.6B-Q8_0.gguf",
            approximateBytes = 639L * 1024L * 1024L,
            license = "Apache-2.0",
            contextLength = 2048,
            notes = "خيار احتياطي أصغر متعدد اللغات؛ يجب قياس السرعة وجودة العربية على الهاتف."
        )
    )
}
