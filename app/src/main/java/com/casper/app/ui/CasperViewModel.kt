package com.casper.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.casper.app.data.CasperDatabase
import com.casper.app.BuildConfig
import com.casper.app.data.ChatMessage
import com.casper.app.data.ChatMessageEntity
import com.casper.app.data.ChatRepository
import com.casper.app.data.ChatTurn
import com.casper.app.data.SavedMemoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

private const val WELCOME_MESSAGE = "أهلاً! أنا كاسبر. ما الذي يشغل بالك اليوم؟"

data class CasperState(
    val messages: List<ChatMessage> = listOf(ChatMessage(-1, WELCOME_MESSAGE, false, "local")),
    val busy: Boolean = false,
    val mood: String = "فضولي",
    val mode: String = "هجين"
)

class CasperViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("casper_learning", android.content.Context.MODE_PRIVATE)
    private val database = CasperDatabase.create(app)
    private val dao = database.casperDao()
    private val memory = mutableListOf<String>()
    private val repo = ChatRepository(
        baseUrl = BuildConfig.DEFAULT_API_BASE,
        appToken = BuildConfig.APP_API_TOKEN
    )
    private val session = prefs.getString("conversation_id", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("conversation_id", it).apply()
    }
    private val _state = MutableStateFlow(CasperState())
    val state: StateFlow<CasperState> = _state

    private val initialization = viewModelScope.async(Dispatchers.IO) {
        val oldMemory = prefs.getStringSet("memory", emptySet()).orEmpty()
        dao.insertMemories(oldMemory.map { SavedMemoryEntity(it) })
        if (oldMemory.isNotEmpty()) prefs.edit().remove("memory").apply()
        memory.addAll(dao.getMemories().map { it.fact })
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            initialization.await()
            dao.observeMessages(session).collect { stored ->
                val messages = stored.map {
                    ChatMessage(it.id, it.text, it.fromUser, it.source)
                }.ifEmpty {
                    listOf(ChatMessage(-1, WELCOME_MESSAGE, false, "local"))
                }
                _state.value = _state.value.copy(messages = messages)
            }
        }
    }

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                initialization.await()
                learnFromInstruction(clean)
                val history = dao.getRecentMessages(session, 20).asReversed().map {
                    ChatTurn(if (it.fromUser) "user" else "assistant", it.text)
                }
                dao.insertMessage(ChatMessageEntity(conversationId = session, text = clean, fromUser = true))
                val result = repo.answer(clean, session, memory.toList(), history)
                dao.insertMessage(ChatMessageEntity(
                    conversationId = session,
                    text = result.reply,
                    fromUser = false,
                    source = result.source
                ))
                _state.value = _state.value.copy(
                    busy = false, mood = result.mood,
                    mode = if (result.source == "cloud") "متصل" else "محلي"
                )
            } catch (exception: Exception) {
                Log.e("CasperViewModel", "Failed to save or load local conversation data", exception)
                _state.value = _state.value.copy(
                    messages = _state.value.messages + ChatMessage(
                        System.currentTimeMillis(),
                        "تعذّر حفظ المحادثة على هذا الجهاز. تحقق من مساحة التخزين ثم حاول مجدداً.",
                        false,
                        "local"
                    ),
                    busy = false
                )
            }
        }
    }

    fun clear() {
        viewModelScope.launch(Dispatchers.IO) {
            initialization.await()
            dao.clearConversation(session)
        }
    }

    private suspend fun learnFromInstruction(text: String) {
        val normalized = text.trim()
        val prefixes = listOf("تذكر أن ", "تذكري أن ", "احفظ أن ")
        val fact = prefixes.firstOrNull { normalized.startsWith(it) }
            ?.let { normalized.removePrefix(it).trim().trimEnd('.', '!', '؟') }
        if (!fact.isNullOrBlank()) {
            if (!memory.contains(fact)) {
                dao.insertMemory(SavedMemoryEntity(fact))
                memory.add(fact)
                while (memory.size > 20) {
                    dao.deleteMemory(memory.removeAt(0))
                }
            }
        }

        if (normalized.startsWith("انسَ ") || normalized.startsWith("انسى ")) {
            val forgotten = normalized.removePrefix("انسَ ").removePrefix("انسى ").trim()
            val forgottenFacts = memory.filter { it.contains(forgotten) }
            forgottenFacts.forEach {
                dao.deleteMemory(it)
                memory.remove(it)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        database.close()
    }
}
