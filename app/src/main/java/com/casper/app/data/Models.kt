package com.casper.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

@Serializable
data class ChatRequest(
    val message: String,
    val conversationId: String,
    val memory: List<String> = emptyList(),
    val history: List<ChatTurn> = emptyList(),
    val imageData: String? = null,
    val taskMode: String = "chat",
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
@Serializable
data class TranslationRequest(val text: String)
@Serializable
data class TranslationResponse(val text: String)
@Serializable
data class HealthResponse(
    val status: String,
    @SerialName("cloud_configured") val cloudConfigured: Boolean,
    @SerialName("device_bound") val deviceBound: Boolean
)
@Serializable
data class GitHubAsset(
    val name: String,
    val browser_download_url: String,
    val size: Long = 0
)
@Serializable
data class GitHubRelease(
    val tag_name: String,
    val draft: Boolean = false,
    val assets: List<GitHubAsset>
)
data class ChatMessage(
    val id: Long,
    val text: String,
    val fromUser: Boolean,
    val source: String = "",
    val imagePath: String? = null
)
