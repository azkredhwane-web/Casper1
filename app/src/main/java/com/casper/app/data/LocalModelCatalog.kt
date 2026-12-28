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
    // Official Qwen repository; Apache-2.0. Publisher lists Q8_0 at about 639 MB.
    // Use a conservative 2048-token context on phones with 4 GB physical RAM.
    val models = listOf(
        LocalModelSpec(
            id = "qwen3-0.6b-q8",
            displayName = "Qwen3 0.6B · Q8_0",
            repository = "Qwen/Qwen3-0.6B-GGUF",
            fileName = "Qwen3-0.6B-Q8_0.gguf",
            approximateBytes = 639L * 1024L * 1024L,
            license = "Apache-2.0",
            contextLength = 2048,
            notes = "نموذج صغير متعدد اللغات؛ يجب قياس السرعة والذاكرة والحرارة على الهاتف."
        )
    )
}
