package com.meshtalk.ui.peers

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meshtalk.data.AppGraph
import com.meshtalk.data.PeerListItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PeersViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = AppGraph.chatRepository

    val peers: StateFlow<List<PeerListItem>> = repository.peers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Собственный ник — показывается в шапке и edit-диалоге. */
    val ownNickname: StateFlow<String> = AppGraph.settings.nickname
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** Смена своего ника: сохраняем локально и сразу рассылаем HELLO открытым чатам. */
    fun renameSelf(name: String) {
        viewModelScope.launch {
            AppGraph.settings.setNickname(name)
            AppGraph.nearby.refreshHello()
        }
    }
}
