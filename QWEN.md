# QWEN.md — «Чат без интернета» (Meshtalk)

Instructional context for future agent sessions. Keep it current when architecture changes.

## Project overview

Android app for **text chat between phones in the same room, with no internet and no server**.
Phones find each other over Google Nearby Connections (Bluetooth / Wi-Fi LAN), exchange a small
custom protocol over `Payload.BYTES`, and persist chat history locally in Room.

- Package / applicationId: `com.meshtalk`
- UI language: **Russian** (all user-facing strings live in `app/src/main/res/values/strings.xml`)
- App name (launcher label): **Meshtalk**; all UI text is Russian
- Architecture: single-activity, Jetpack Compose + Material 3, MVVM with `StateFlow`,
  Navigation Compose, manual DI container (`AppGraph`) — no Hilt/Koin.
- Status: all functional requirements (F1–F3) and technical ones (T1–T3) implemented;
  build, 32 unit tests and lint pass; discovery/connection/message exchange verified on two
  physical devices (Samsung SM-G780F over adb + SM-S926B).

## Tech stack (locked — do not change)

| Item | Version |
|---|---|
| Kotlin | 2.2.10 (AGP 9 **built-in Kotlin**, no `org.jetbrains.kotlin.android` plugin) |
| AGP / Gradle wrapper | 9.4.1 / 9.6.0 |
| compileSdk / targetSdk / minSdk | 37 / **35** / **26** |
| Compose BOM / Material 3 | 2026.02.01 |
| Navigation Compose | 2.9.1 |
| Room (+ KSP) | 2.7.2 / KSP `2.2.10-2.0.2` |
| DataStore Preferences | 1.1.7 |
| Google Nearby Connections | `com.google.android.gms:play-services-nearby` 19.3.0 |
| kotlinx-serialization-json / coroutines | 1.9.0 / 1.10.2 |
| Lifecycle (viewmodel-compose, runtime-compose) | 2.11.0 |
| Tests | JUnit4 4.13.2 |

Versions are declared in `gradle/libs.versions.toml`. **Do not add dependencies** beyond this list,
and do not bump `minSdk` / `targetSdk` or the protocol wire format without asking the user.

## Architecture

```
app/src/main/java/com/meshtalk/
├── MainActivity.kt          permissions gate → AppNavHost; starts ConnectionService; notification intent
├── MeshtalkApp.kt        Application: AppGraph.init, clock restore, identity warm-up
├── AppVisibility.kt         foreground flag → background notifications
├── protocol/                PURE Kotlin (no Android imports) — unit-tested on the JVM
│   ├── Frame.kt             FrameType HELLO/MSG/ACK/PING + sealed Frame hierarchy
│   ├── FrameCodec.kt        encode/decode + incremental FrameDecoder + FrameDecodeException
│   ├── LamportClock.kt      onSend()=+1, onReceive(r)=max(counter,r)+1, observeExternal()
│   ├── Ordering.kt          display order (lamport, senderUuid)
│   ├── MessageDeduplicator.kt  unique key (senderUuid, msgId)
│   └── ResendPolicy.kt      DELIVERED only on ACK, FAILED after 3 attempts, resend queue
├── transport/
│   ├── NearbyManager.kt     advertise+discover (P2P_CLUSTER), sessions, frames, reconnect, resend, ping
│   ├── ConnectionService.kt foreground service (foregroundServiceType="connectedDevice")
│   └── Notifications.kt     channels + incoming-message notification (PendingIntent extra chat_uuid)
├── data/
│   ├── PeerEntity.kt, MessageEntity.kt   Room tables; unique index (senderUuid, msgId)
│   ├── PeerDao.kt, MessageDao.kt         queries (peer list with last msg + unread, chat history)
│   ├── AppDatabase.kt                    Room v1, exportSchema = false
│   ├── ChatRepository.kt                 all DB writes; seq/lamport assignment for outgoing
│   ├── SettingsRepository.kt             DataStore: device UUID (once) + nickname (default Build.MODEL)
│   ├── FakeData.kt                       seed demo data — ENABLED = false in production
│   └── AppGraph.kt                       manual DI: database, settings, clock, repository, nearby
└── ui/
    ├── AppNavHost.kt        routes "peers" and "chat/{chatUuid}"; opens chat from notification
    ├── permission/          PermissionScreen + PermissionCatalog (per-API-level runtime permissions)
    ├── peers/               PeersScreen + PeersViewModel (nickname, online, last message, unread)
    ├── chat/                ChatScreen + ChatViewModel (bubbles, statuses, composer)
    └── theme/               Material3 theme (MeshtalkTheme)
```

Key flows / invariants:

1. **Identity** — a UUID is generated once on first launch and stored in DataStore. Nearby's
   `endpointId` changes per connection and is never used as identity. The advertised endpoint
   *name* **is** the UUID, so the peer's UUID is known before connecting; only the
   lexicographically **smaller** UUID initiates `requestConnection`, the other side accepts.
2. **Wire format** — `[magic 2B "OC"][version 1B][type 1B][body length 4B big-endian][body]`,
   body ≤ 1 MiB, strings ≤ 65535 bytes. Decoder rejects bad magic/version/type/length with
   `FrameDecodeException` (never crashes); transport drops the corrupted buffer.
   **Full spec: `PROTOCOL.md`** (Russian, one page).
3. **Delivery** — `ACK(msgId)` per message (also for duplicates). `DELIVERED` only on ACK or via
   the HELLO `lastReceivedSeq` watermark; 3 send attempts without ACK → `FAILED`; immediately
   after HELLO every `SENDING`/`FAILED` message is re-sent in `seq` order.
4. **Ordering** — Lamport clock only (`+1` on send, `max(local, received)+1` on receive);
   never wall-clock. Display order `(lamport, senderUuid)`.
5. **Dedup** — unique DB index `(senderUuid, msgId)`; duplicates are dropped but still ACKed.
6. **Background** — `ConnectionService` (connectedDevice) owns Nearby + persistent notification;
   UI only reads Room. Reconnect uses exponential backoff 1→2→4→8→16→30 s; discovery never stops.

## Build, run, test

**This machine has no global `JAVA_HOME`** — every Gradle call must bootstrap it, using cmd syntax
(the shell is `cmd.exe`, not PowerShell):

```bat
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr" && gradlew.bat assembleDebug --console=plain
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr" && gradlew.bat test --console=plain
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr" && gradlew.bat lintDebug --console=plain
```

- APK: `app/build/outputs/apk/debug/app-debug.apk`
- Unit test results: `app/build/test-results/testDebugUnitTest/TEST-*.xml` (32 tests, 5 suites)
- Lint report: `app/build/reports/lint-results-debug.txt` — expect **0 errors** and ~28 warnings
  (`OldTargetApi` for the locked targetSdk 35, dependency-update notices, template `colors.xml`).

Install and smoke-test on the connected phone (Samsung SM-G780F, adb id `RZ8R1218M9R`):

```bat
adb -s RZ8R1218M9R install -r app\build\outputs\apk\debug\app-debug.apk
adb -s RZ8R1218M9R shell pm grant com.meshtalk android.permission.POST_NOTIFICATIONS
adb -s RZ8R1218M9R shell pm grant com.meshtalk android.permission.NEARBY_WIFI_DEVICES
adb -s RZ8R1218M9R shell pm grant com.meshtalk android.permission.BLUETOOTH_SCAN
adb -s RZ8R1218M9R shell pm grant com.meshtalk android.permission.BLUETOOTH_ADVERTISE
adb -s RZ8R1218M9R shell pm grant com.meshtalk android.permission.BLUETOOTH_CONNECT
adb -s RZ8R1218M9R shell am start -n com.meshtalk/.MainActivity
```

`adb` lives at `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`. Useful checks:
`adb shell dumpsys activity services com.meshtalk` (expect `isForeground=true`) and
`adb logcat -d | findstr /i "NearbyConnections NearbyMediums"` (expect `ENCRYPTED_WIFI_LAN`,
KEEP_ALIVE, `onPayloadReceived`).

## Testing

- **Unit tests** (`app/src/test/java/com/meshtalk/protocol/`) cover only `protocol/`:
  encode/decode round trip (all frame types, Unicode, empty text), rejection of garbage magic,
  bad version/type, truncated header/body, oversize length, random-buffer robustness, two frames
  per buffer, frame split across feeds, Lamport update rule, ordering with skewed clocks,
  dedup, resend/retry rules. Add tests here for any protocol change.
- **Nearby cannot be exercised on an emulator** — it needs a real second device on the same
  transport. Manual matrix (two phones, airplane mode ON, Bluetooth + Wi-Fi ON):
  1. peer appears in «Собеседники»; messages flow both ways with «отправляется» → «доставлено»;
  2. leave range → «не в сети»; return → auto-reconnect ≤ 30 s, queued messages delivered in order;
  3. app in background ≥ 5 min → incoming messages arrive, notification appears;
  4. tap notification → exactly that chat opens, unread badge resets;
  5. messages sent while the peer is away show «ошибка» after 3 attempts and become «доставлено»
     after the peer returns;
  6. nothing is duplicated after reconnects.

## Development conventions

- Put code in the layer it belongs to: `protocol/` stays **pure Kotlin** (`java.util.UUID`,
  `java.io` only — no `android.*`) so it is unit-testable without Robolectric.
- All DB access goes through `ChatRepository` (suspend DAO calls on `AppGraph.scope`
  / `viewModelScope`); UI observes Room `Flow`s via ViewModels → `StateFlow` →
  `collectAsStateWithLifecycle`.
- Any new user-facing text goes to `strings.xml` in Russian; hard-coded Russian literals in
  Compose are a code smell except trivially numeric badges.
- KDoc is expected on the codec, clock and resend logic (course requirement); elsewhere write
  comments only for non-obvious invariants (in Russian, matching the existing style).
- If you touch the wire format: bump `FrameCodec.VERSION`, keep old frames decodable, update
  `PROTOCOL.md` **and** the tests in the same change.
- Do not add accounts, internet/server code, image assets or unlisted features.

## Gotchas

- `gradle.properties` contains `android.disallowKotlinSourceSets=false`. KSP 2.x registers its
  generated sources through the `kotlin.sourceSets` DSL, which AGP 9's built-in Kotlin forbids by
  default — removing the flag breaks the build with "Using kotlin.sourceSets DSL … is not allowed".
- `gradle/gradle-daemon-jvm.properties` pins the daemon to JDK 25 via the foojay toolchain; the
  wrapper still needs *any* JDK as `JAVA_HOME` bootstrap (Android Studio's `jbr` is fine).
- `targetSdk = 35` is a spec lock, so the lint `OldTargetApi` warning is expected and not a defect.
- `FakeData.ENABLED` must remain `false`: demo peers would pollute a real chat list.
- Runtime permissions differ by API level: Bluetooth (31+), NEARBY_WIFI_DEVICES and
  POST_NOTIFICATIONS (33+), ACCESS_FINE_LOCATION (≤32). `PermissionScreen` requests exactly these.
- Nearby Connections requires Google Play services on both phones; if GMS is missing, discovery
  simply finds nothing (no crash).
- Notification tap needs `MainActivity` `launchMode="singleTop"` plus the
  `Notifications.EXTRA_CHAT_UUID` extra — keep both when touching navigation.

## Docs

- `PROTOCOL.md` — frame byte layout, message flow, ACK/retry/reconnect rules, Lamport worked
  example, dedup rule (Russian, for the oral defense).
- `NOTES.md` — architecture overview, key decisions, verification notes, limitations (Russian).
