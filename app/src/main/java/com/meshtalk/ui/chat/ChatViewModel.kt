package com.meshtalk.ui.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meshtalk.data.AppGraph
import com.meshtalk.data.MessageEntity
import com.meshtalk.data.PeerEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatViewModel(app: Application, private val chatUuid: String) : AndroidViewModel(app) {

    private val repository = AppGraph.chatRepository

    val messages: StateFlow<List<MessageEntity>> = repository.messages(chatUuid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val peer: StateFlow<PeerEntity?> = repository.peer(chatUuid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Непрочитанные сбрасываются при открытии чата и при новых сообщениях,
        // пока чат открыт. Запись идёт только пока счётчик > 0 — без цикла инвалидаций.
        viewModelScope.launch {
            repository.unread(chatUuid).collect { unread ->
                if (unread > 0) repository.markChatRead(chatUuid)
            }
        }
    }

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val message = repository.insertOutgoing(chatUuid, trimmed)
            // Если соединение открыто — уходит сразу, иначе останется SENDING
            // и будет переотправлено после следующего HELLO.
            if (message != null) AppGraph.nearby.sendMessage(message)
        }
    }

    /** Локальное переименование собеседника; null — вернуть имя из HELLO. */
    fun renamePeer(name: String?) {
        viewModelScope.launch { repository.renamePeer(chatUuid, name) }
    }
}
