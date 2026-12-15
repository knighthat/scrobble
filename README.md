# scrobble

Tells ListenBrainz and Last.fm what someone listens to. Kotlin Multiplatform, on
[Ktor](https://ktor.io): Android, JVM (desktop), JavaScript and Wasm.

## Use

```kotlin
val clientInfo = ClientInfo("MyPlayer", "1.0", "https://example.com")

val listenBrainz = ListenBrainzClient(httpClient, clientInfo)
val lastFm = LastFmClient(httpClient, apiKey, secret, clientInfo)
```

The clients are enough to send songs yourself. `QueuedScrobbler` also keeps the listens until the
service takes them:

```kotlin
val scrobbler = QueuedScrobbler(
    name = "ListenBrainz",
    service = ListenBrainzService(listenBrainz),
    queue = ListenQueue(store),
    settings = settings,
    scope = appScope,
)
ListenBrainz(listenBrainz, scrobbler).signIn(userToken)

scrobbler.nowPlaying(track)
scrobbler.listened(track, startedAt)
```

## License

[Apache-2.0](LICENSE)
