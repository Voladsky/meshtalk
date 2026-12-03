package com.meshtalk.ui.chat

import android.app.Application
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meshtalk.R
import com.meshtalk.data.MessageEntity
import com.meshtalk.data.displayName
import com.meshtalk.protocol.DeliveryStatus
import com.meshtalk.ui.components.NicknameDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(chatUuid: String, onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as Application
    val screenModel: ChatViewModel = viewModel(key = chatUuid) { ChatViewModel(app, chatUuid) }
    val messages by screenModel.messages.collectAsStateWithLifecycle()
    val peer by screenModel.peer.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    var editPeerName by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(peer?.displayName ?: stringResource(R.string.chat_title_fallback)) },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.chat_back))
                    }
                },
                actions = {
                    TextButton(onClick = { editPeerName = true }, enabled = peer != null) {
                        Text(stringResource(R.string.peers_rename_action))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                tonalElevation = 0.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.chat_input_hint)) },
                        maxLines = 4
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            screenModel.send(input)
                            input = ""
                        },
                        enabled = input.isNotBlank()
                    ) {
                        Text(stringResource(R.string.chat_send))
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                MessageBubble(message)
            }
        }
    }

    if (editPeerName && peer != null) {
        NicknameDialog(
            title = stringResource(R.string.nick_dialog_title_peer),
            description = stringResource(R.string.nick_desc_peer),
            initial = peer?.displayName ?: "",
            onSave = {
                screenModel.renamePeer(it)
                editPeerName = false
            },
            onReset = {
                screenModel.renamePeer(null)
                editPeerName = false
            },
            onDismiss = { editPeerName = false },
        )
    }
}

@Composable
private fun MessageBubble(message: MessageEntity) {
    val outgoing = message.isOutgoing
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.widthIn(max = 300.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (outgoing) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.74f)
                },
                // Явно: contentColorFor() не узнаёт цвет с альфой и вернул бы чёрный.
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                if (outgoing) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = statusLabel(message.status),
                        style = MaterialTheme.typography.labelSmall,
                        color = when (message.status) {
                            DeliveryStatus.FAILED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: DeliveryStatus): String = stringResource(
    when (status) {
        DeliveryStatus.SENDING -> R.string.status_sending
        DeliveryStatus.DELIVERED -> R.string.status_delivered
        DeliveryStatus.FAILED -> R.string.status_failed
    }
)
