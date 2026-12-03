package com.offlinechat.ui.peers

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlinechat.data.AppGraph
import com.offlinechat.data.PeerListItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class PeersViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = AppGraph.chatRepository

    val peers: StateFlow<List<PeerListItem>> = repository.peers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
