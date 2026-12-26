package com.casper.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.casper.app.BuildConfig
import com.casper.app.data.ChatMessage
import com.casper.app.data.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class CasperState(
    val messages: List<ChatMessage> = listOf(ChatMessage(1, "أهلاً! أنا كاسبر. ما الذي يشغل بالك اليوم؟", false, "local")),
    val busy: Boolean = false,
    val mood: String = "فضولي",
    val mode: String = "هجين"
)

class CasperViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("casper_learning", android.content.Context.MODE_PRIVATE)
    private val memory = prefs.getStringSet("memory", linkedSetOf())?.toMutableList() ?: mutableListOf()
    private val repo = ChatRepository(
        baseUrl = BuildConfig.DEFAULT_API_BASE,
        appToken = BuildConfig.APP_API_TOKEN
    )
    private val ids = AtomicLong(2)
    private val session = UUID.randomUUID().toString()
    private val _state = MutableStateFlow(CasperState())
    val state: StateFlow<CasperState> = _state

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.busy) return
        learnFromInstruction(clean)
        _state.value = _state.value.copy(
            messages = _state.value.messages + ChatMessage(ids.getAndIncrement(), clean, true),
            busy = true
        )
        viewModelScope.launch(Dispatchers.IO) {
            val result = repo.answer(clean, session, memory.toList())
            _state.value = _state.value.copy(
                messages = _state.value.messages + ChatMessage(ids.getAndIncrement(), result.reply, false, result.source),
                busy = false, mood = result.mood,
                mode = if (result.source == "cloud") "متصل" else "محلي"
            )
        }
    }

    fun clear() { _state.value = CasperState() }

    private fun learnFromInstruction(text: String) {
        val normalized = text.trim()
        val prefixes = listOf("تذكر أن ", "تذكري أن ", "احفظ أن ")
        val fact = prefixes.firstOrNull { normalized.startsWith(it) }
            ?.let { normalized.removePrefix(it).trim().trimEnd('.', '!', '؟') }
        if (!fact.isNullOrBlank()) {
            if (!memory.contains(fact)) {
                memory.add(fact)
                if (memory.size > 20) memory.removeAt(0)
                prefs.edit().putStringSet("memory", memory.toSet()).apply()
            }
        }

        if (normalized.startsWith("انسَ ") || normalized.startsWith("انسى ")) {
            val forgotten = normalized.removePrefix("انسَ ").removePrefix("انسى ").trim()
            val removed = memory.removeAll { it.contains(forgotten) }
            if (removed) prefs.edit().putStringSet("memory", memory.toSet()).apply()
        }
    }
}
