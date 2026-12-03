# NOTES — архитектура «Чат без интернета»

Приложение для текстового чата между телефонами в одной комнате **без интернета и без сервера**
(Kotlin, Jetpack Compose + Material 3, MVVM + StateFlow, Room, DataStore, Google Nearby Connections).

## Слои

```
protocol/   чистый Kotlin, без Android API
            Frame.kt        — типы кадров HELLO / MSG / ACK / PING
            FrameCodec.kt   — байтовый кодек [magic 2B][version 1B][type 1B][length 4B BE][body]
                              + инкрементальный FrameDecoder (склейка кусков, несколько кадров в буфере)
            LamportClock.kt — логические часы (max(local, received) + 1)
            Ordering.kt     — порядок отображения (lamport, senderUuid)
            MessageDeduplicator.kt — ключ (senderUuid, msgId)
            ResendPolicy.kt — DELIVERED только по ACK, FAILED после 3 попыток, очередь переотправки

transport/  всё, что касается Nearby
            NearbyManager.kt     — advertise + discover одновременно (P2P_CLUSTER),
                                   соединение, кадры, переподключение, переотправка
            ConnectionService.kt — foreground-сервис connectedDevice, владеет соединением в фоне
            Notifications.kt     — каналы и уведомление о входящем (тап открывает чат)

data/       Room + DataStore
            PeerEntity / MessageEntity — таблицы; уникальный индекс (senderUuid, msgId) = дедупликация
            PeerDao / MessageDao      — запросы: список чатов с последним сообщением и непрочитанными
            ChatRepository            — единая точка записи/чтения, seq и lamport исходящих
            SettingsRepository        — UUID устройства (генерируется один раз) и ник, DataStore
            AppGraph                  — ручной DI-контейнер (без сторонних библиотек)

ui/         Compose
            PermissionScreen — экран-обоснование разрешений + путь в настройки
            PeersScreen      — ник, онлайн/офлайн, последнее сообщение, счётчик непрочитанных
            ChatScreen       — пузыри, статусы исходящих, поле ввода
            PeersViewModel / ChatViewModel — StateFlow поверх Flow из Room
            AppNavHost       — Маршруты «собеседники → чат», переход из уведомления
```

## Ключевые решения

1. **Идентичность.** UUID генерируется при первом запуске и хранится в DataStore. `endpointId`
   Nearby меняется при каждом соединении, поэтому идентичностью не является.
2. **Имя endpoint'а = UUID.** Поэтому UUID собеседника известен ещё до соединения, и правило
   «инициирует только меньший UUID» проверяется до `requestConnection`. Это исключает двойные
   соединения: вторая сторона просто принимает входящее.
3. **Один канал данных — Payload.BYTES.** Внутри — собственные кадры с магией, версией и длиной.
   Декодер при мусоре бросает `FrameDecodeException`, транспорт отбрасывает буфер — краша нет.
4. **Порядок сообщений.** Часы Лэмпорта: при приёме `max(local, received) + 1`, при отправке `+1`.
   Wall-clock не используется вообще. Отображение — сортировка по `(lamport, senderUuid)`.
   Часы восстанавливаются из истории (`observeExternal`), поэтому после перезапуска порядок не ломается.
5. **Доставка.** ACK на каждое MSG (в том числе на дубль). DELIVERED — только по ACK; после 3
   попыток без ACK — FAILED. После переподключения сразу за HELLO переотправляются все
   SENDING/FAILED в порядке seq; `lastReceivedSeq` из HELLO работает как неявный ACK.
6. **Фон.** ConnectionService держит Nearby и постоянное уведомление; UI читает Room и на транспорт
   не завязан. Пока сервис жив, соединение переживает уход приложения в фон.
7. **Переподключение.** Discovery не останавливается никогда. При потере собеседника — повторные
   попытки с паузой 1 → 2 → 4 → 8 → 16 → 30 с (максимум 30 с). Возврат в зону действия
   обнаруживается обычным discovery, дальше срабатывает то же правило меньшего UUID.
8. **Уведомления.** Входящее в фоне даёт уведомление с `PendingIntent` (extra `chat_uuid`);
   `MainActivity` в режиме singleTop открывает нужный чат. Непрочитанные сбрасываются при
   открытии чата (и пока он открыт).

## Как проверялось

- `assembleDebug`, `test` (32 JUnit-теста protocol/), `lintDebug` — проходят; lint без ошибок.
- На двух реальных телефонах (Samsung SM-G780F через adb + SM-S926B): обнаружение, соединение
  `ENCRYPTED_WIFI_LAN`, обмен кадрами в обе стороны, в Room — собеседник с ником `SM-S926B`,
  семь сообщений в обе стороны со статусом `DELIVERED` и корректной последовательностью lamport.

## Ограничения

- Nearby Connections требует установленных Google Play services и включённого Bluetooth/Wi‑Fi.
- В приложении нет экрана настроек: ник по умолчанию — модель устройства.
- История не шифруется на уровне приложения (канал Nearby шифруется транспортом).
