package com.casper.app.data

import kotlinx.serialization.Serializable

@Serializable
data class ChatRequest(
    val message: String,
    val conversationId: String,
    val memory: List<String> = emptyList(),
    val history: List<ChatTurn> = emptyList(),
    val imageData: String? = null,
    val personality: String = "كاسبر شخصية مستقلة وذكية وعفوية، لها رأيها الخاص."
)
@Serializable
data class ChatTurn(val role: String, val content: String)
@Serializable
data class ChatResponse(
    val reply: String,
    val source: String,
    val conversationId: String,
    val mood: String = "فضولي"
)
@Serializable
data class ImageGenerationRequest(val prompt: String)
@Serializable
data class ImageGenerationResponse(val imageData: String)
data class ChatMessage(
    val id: Long,
    val text: String,
    val fromUser: Boolean,
    val source: String = "",
    val imagePath: String? = null
)
