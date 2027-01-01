package com.casper.app.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class ProviderConnection(
    val id: String,
    val endpoint: String,
    val model: String,
    val apiKey: String
)

data class ProviderConnectionSummary(
    val id: String,
    val label: String,
    val endpoint: String,
    val model: String,
    val hasApiKey: Boolean
)

data class InstalledAppSummary(
    val packageName: String,
    val label: String
)

class ProviderConnectionStore(context: Context) {
    @Suppress("DEPRECATION")
    private val preferences = EncryptedSharedPreferences.create(
        context,
        "casper_provider_connections",
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun load(id: String): ProviderConnection {
        val defaults = defaults(id)
        return ProviderConnection(
            id = id,
            endpoint = preferences.getString("$id.endpoint", defaults.endpoint).orEmpty(),
            model = preferences.getString("$id.model", defaults.model).orEmpty(),
            apiKey = preferences.getString("$id.api_key", "").orEmpty()
        )
    }

    fun save(id: String, endpoint: String, model: String, apiKey: String) {
        preferences.edit()
            .putString("$id.endpoint", endpoint)
            .putString("$id.model", model)
            .putString("$id.api_key", apiKey)
            .apply()
    }

    fun apiKey(id: String): String =
        preferences.getString("$id.api_key", "").orEmpty()

    fun saveApiKey(id: String, apiKey: String) {
        preferences.edit().putString("$id.api_key", apiKey).apply()
    }

    fun removeApiKey(id: String) {
        preferences.edit().remove("$id.api_key").apply()
    }

    fun hasApiKey(id: String): Boolean =
        preferences.getString("$id.api_key", null)?.isNotBlank() == true

    private fun defaults(id: String): ProviderConnection = when (id) {
        "chatgpt" -> ProviderConnection(
            id,
            "https://api.openai.com/v1",
            "gpt-4o",
            ""
        )
        "openai" -> ProviderConnection(
            id,
            "https://api.openai.com/v1",
            "gpt-4o",
            ""
        )
        "claude" -> ProviderConnection(
            id,
            "https://api.anthropic.com/v1",
            "claude-sonnet-5-6",
            ""
        )
        else -> error("Unknown provider: $id")
    }
}
