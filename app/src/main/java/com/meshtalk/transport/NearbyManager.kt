package com.meshtalk.transport

import android.content.Context
import android.util.Log
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.meshtalk.AppVisibility
import com.meshtalk.R
import com.meshtalk.data.ChatRepository
import com.meshtalk.data.MessageEntity
import com.meshtalk.data.SettingsRepository
import com.meshtalk.protocol.AckFrame
import com.meshtalk.protocol.Frame
import com.meshtalk.protocol.FrameCodec
import com.meshtalk.protocol.FrameDecodeException
import com.meshtalk.protocol.FrameDecoder
import com.meshtalk.protocol.HelloFrame
import com.meshtalk.protocol.LamportClock
import com.meshtalk.protocol.MsgFrame
import com.meshtalk.protocol.PingFrame
import com.meshtalk.protocol.ResendPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Транспорт: advertise + discover одновременно (P2P_CLUSTER), обмен кадрами через Payload.BYTES.
 *
 * - Именем endpoint'а служит собственный UUID, поэтому собеседник известен ещё до соединения.
 * - Чтобы не было двойных соединений, инициирует только устройство с лексикографически
 *   меньшим UUID; вторая сторона принимает входящее соединение.
 * - Переподключение: discovery продолжает работать; к известному собеседнику выполняется
 *   повторная попытка с экспоненциальной паузой (1 → 2 → 4 → … → 30 с максимум).
 */
class NearbyManager(
    private val context: Context,
    private val repository: ChatRepository,
    private val settings: SettingsRepository,
    private val clock: LamportClock,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client: ConnectionsClient = Nearby.getConnectionsClient(context)

    /** Активные соединения по endpointId. */
    private val sessions = ConcurrentHashMap<String, Session>()

    /** Обнаруженные собеседники: uuid → endpointId (endpointId меняется от соединения к соединению). */
    private val discovered = ConcurrentHashMap<String, String>()

    /** Соединения в процессе установки (защита от дублей). */
    private val connecting = ConcurrentHashMap.newKeySet<String>()

    /** UUID собеседника для endpointId, полученный при onConnectionInitiated. */
    private val pendingPeers = ConcurrentHashMap<String, String>()

    /** Счётчик неудачных попыток переподключения: uuid → attempts. */
    private val reconnectAttempts = ConcurrentHashMap<String, Int>()

    private var ownUuid: String = ""
    private var ownNickname: String = ""

    @Volatile
    private var started: Boolean = false

    private class Session(val endpointId: String) {
        val decoder = FrameDecoder()
        var peerUuid: String? = null
        var peerNickname: String? = null
        var pingJob: Job? = null
    }

    /** Запускает advertise и discover. Повторный вызов безопасен. */
    fun start() {
        if (started) return
        started = true
        Notifications.ensureChannels(context)
        scope.launch {
            val identity = settings.ensureIdentity()
            ownUuid = identity.uuid
            ownNickname = identity.nickname
            startNearby()
        }
    }

    /** Останавливает всё: сервис уничтожается, собеседники становятся offline. */
    fun stop() {
        if (!started) return
        started = false
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        val uuids = sessions.values.mapNotNull { it.peerUuid }
        sessions.values.forEach { it.pingJob?.cancel() }
        sessions.clear()
        scope.launch { uuids.forEach { repository.setPeerOnline(it, false) } }
    }

    /**
     * Рассылает свежий HELLO открытым соединениям — чтобы собеседники сразу увидели
     * новый ник или переподхватили водяной знак после правки профиля.
     */
    fun refreshHello() {
        scope.launch {
            val identity = settings.ensureIdentity()
            ownUuid = identity.uuid
            ownNickname = identity.nickname
            for (session in sessions.values.toList()) {
                val peerUuid = session.peerUuid ?: continue
                val lastReceivedSeq = repository.lastReceivedSeq(peerUuid)
                sendFrame(session, HelloFrame(UUID.fromString(identity.uuid), identity.nickname, lastReceivedSeq))
            }
        }
    }

    /** Отправка исходящего сообщения в уже открытое соединение; иначе останется SENDING до HELLO. */
    fun sendMessage(message: MessageEntity) {
        val session = sessions.values.firstOrNull { it.peerUuid == message.chatUuid } ?: return
        scope.launch {
            val attempts = message.attempts + 1
            repository.markAttemptFailed(message.msgId, attempts, attempts >= ResendPolicy.MAX_ATTEMPTS)
            sendFrame(session, msgFrameOf(message))
        }
    }

    private fun msgFrameOf(message: MessageEntity) = MsgFrame(
        msgId = UUID.fromString(message.msgId),
        senderUuid = UUID.fromString(message.senderUuid),
        seq = message.seq,
        lamport = message.lamport,
        text = message.text,
    )

    private fun startNearby() {
        val advertising = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startAdvertising(ownUuid, SERVICE_ID, connectionCallback, advertising)
            .addOnFailureListener { e -> Log.w(TAG, "startAdvertising failed", e) }

        val discovery = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startDiscovery(SERVICE_ID, discoveryCallback, discovery)
            .addOnFailureListener { e -> Log.w(TAG, "startDiscovery failed", e) }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val peerUuid = info.endpointName
            if (peerUuid == ownUuid) return
            discovered[peerUuid] = endpointId
            tryInitiate(peerUuid, endpointId)
        }

        override fun onEndpointLost(endpointId: String) {
            for (entry in discovered.entries.toList()) {
                if (entry.value == endpointId) discovered.remove(entry.key, entry.value)
            }
        }
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            pendingPeers[endpointId] = info.endpointName
            // Инициирует только меньший UUID, поэтому входящее соединение всегда принимаем.
            client.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            connecting.remove(endpointId)
            val peerUuid = pendingPeers.remove(endpointId)
                ?: discovered.entries.firstOrNull { it.value == endpointId }?.key
            if (result.status.isSuccess && peerUuid != null) {
                if (peerUuid == ownUuid) {
                    client.disconnectFromEndpoint(endpointId)
                    return
                }
                val session = Session(endpointId).also { it.peerUuid = peerUuid }
                sessions[endpointId] = session
                scope.launch { sendHello(session) }
            } else if (peerUuid != null) {
                scheduleReconnect(peerUuid)
            }
        }

        override fun onDisconnected(endpointId: String) {
            connecting.remove(endpointId)
            pendingPeers.remove(endpointId)
            val session = sessions.remove(endpointId) ?: return
            session.pingJob?.cancel()
            val peerUuid = session.peerUuid ?: return
            reconnectAttempts.remove(peerUuid)
            scope.launch { repository.setPeerOnline(peerUuid, false) }
            scheduleReconnect(peerUuid)
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val session = sessions[endpointId] ?: return
            val bytes = payload.asBytes() ?: return
            val frames = try {
                session.decoder.feed(bytes)
            } catch (e: FrameDecodeException) {
                Log.w(TAG, "dropping corrupted payload", e)
                session.decoder.reset()
                return
            }
            frames.forEach { handleFrame(session, it) }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private fun handleFrame(session: Session, frame: Frame) {
        when (frame) {
            is HelloFrame -> handleHello(session, frame)
            is MsgFrame -> handleMsg(session, frame)
            is AckFrame -> scope.launch { repository.markDelivered(frame.msgId.toString()) }
            is PingFrame -> Unit // keepalive, ответ не требуется
        }
    }

    private fun handleHello(session: Session, frame: HelloFrame) {
        val peerUuid = frame.uuid.toString()
        if (peerUuid == ownUuid) {
            client.disconnectFromEndpoint(session.endpointId)
            return
        }
        session.peerUuid = peerUuid
        session.peerNickname = frame.nickname
        reconnectAttempts.remove(peerUuid)
        startPinging(session)
        scope.launch {
            repository.upsertPeer(peerUuid, frame.nickname, online = true)
            repository.markDeliveredUpTo(peerUuid, frame.lastReceivedSeq)
            resendPending(session, peerUuid)
        }
    }

    private fun handleMsg(session: Session, frame: MsgFrame) {
        clock.onReceive(frame.lamport)
        val senderUuid = frame.senderUuid.toString()
        val chatUuid = session.peerUuid ?: senderUuid
        val msgId = frame.msgId.toString()
        scope.launch {
            val isNew = repository.insertIncoming(
                chatUuid = chatUuid,
                msgId = msgId,
                senderUuid = senderUuid,
                seq = frame.seq,
                lamport = frame.lamport,
                text = frame.text,
            )
            // ACK отправляется всегда, в том числе на повторные копии.
            sendFrame(session, AckFrame(frame.msgId))
            if (isNew && !AppVisibility.isForeground) {
                Notifications.showMessage(
                    context = context,
                    title = session.peerNickname ?: context.getString(R.string.notif_peer_fallback),
                    text = frame.text,
                    chatUuid = chatUuid,
                )
            }
        }
    }

    private suspend fun sendHello(session: Session) {
        val peerUuid = session.peerUuid
        val lastReceivedSeq = if (peerUuid != null) repository.lastReceivedSeq(peerUuid) else 0
        if (ownUuid.isEmpty()) return
        sendFrame(session, HelloFrame(UUID.fromString(ownUuid), ownNickname, lastReceivedSeq))
    }

    /** После HELLO: переотправка всех не подтверждённых сообщений в порядке seq. */
    private suspend fun resendPending(session: Session, peerUuid: String) {
        for (message in repository.pendingFor(peerUuid)) {
            val attempts = message.attempts + 1
            repository.markAttemptFailed(message.msgId, attempts, attempts >= ResendPolicy.MAX_ATTEMPTS)
            sendFrame(session, msgFrameOf(message))
        }
    }

    private fun startPinging(session: Session) {
        if (session.pingJob != null) return
        session.pingJob = scope.launch {
            while (started) {
                delay(PING_INTERVAL_MS)
                if (sessions[session.endpointId] !== session) break
                sendFrame(session, PingFrame)
            }
        }
    }

    private fun sendFrame(session: Session, frame: Frame) {
        client.sendPayload(session.endpointId, Payload.fromBytes(FrameCodec.encode(frame)))
            .addOnFailureListener { e -> Log.w(TAG, "sendPayload failed", e) }
    }

    /** Инициация соединения: только меньший UUID, и только если собеседник виден. */
    private fun tryInitiate(peerUuid: String, endpointId: String) {
        if (!started || ownUuid.isEmpty() || ownUuid >= peerUuid) return
        if (sessions.values.any { it.peerUuid == peerUuid }) return
        if (!connecting.add(endpointId)) return
        client.requestConnection(ownUuid, endpointId, connectionCallback)
            .addOnFailureListener {
                connecting.remove(endpointId)
                scheduleReconnect(peerUuid)
            }
    }

    private fun scheduleReconnect(peerUuid: String) {
        if (!started || ownUuid.isEmpty() || ownUuid >= peerUuid) return
        val attempt = reconnectAttempts.merge(peerUuid, 1) { a, b -> a + b } ?: 1
        val delayMs = minOf(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl minOf(attempt - 1, 5))
        scope.launch {
            delay(delayMs)
            tryConnect(peerUuid)
        }
    }

    private fun tryConnect(peerUuid: String) {
        if (!started || ownUuid.isEmpty() || ownUuid >= peerUuid) return
        val endpointId = discovered[peerUuid] ?: return
        tryInitiate(peerUuid, endpointId)
    }

    private companion object {
        const val TAG = "NearbyManager"
        const val SERVICE_ID = "com.meshtalk"
        const val PING_INTERVAL_MS = 20_000L
        const val BASE_BACKOFF_MS = 1_000L
        const val MAX_BACKOFF_MS = 30_000L
    }
}
