# scrobble

Tells ListenBrainz and Last.fm what someone listens to. Kotlin Multiplatform, on
[Ktor](https://ktor.io): Android, JVM (desktop), iOS, macOS, tvOS, watchOS, Linux, Windows, JavaScript
and Wasm.

## Use

Say who you are:

```kotlin
val clientInfo = ClientInfo("MyPlayer", "1.0", "https://example.com")
val storage = DefaultScrobbleStorage()

val listenBrainz = ListenBrainzScrobbler(clientInfo, storage)
val lastFm = LastFmScrobbler(apiKey, secret, clientInfo, storage)
```

`DefaultScrobbleStorage` keeps the listens not yet sent and the account's name: in user
defaults on Apple systems, in `localStorage` in a browser, and in files elsewhere. To keep them elsewhere, or on Node.js,
implement `ScrobbleStorage` with `get(key)` and `set(key, value)`.

**Tokens are yours to keep.** The library holds them in memory only, so keep them somewhere safe
and sign in on every start.

Both are a `Scrobbler`. Sign in, then say what the player does:

```kotlin
listenBrainz.signIn(userToken)
lastFm.signIn(sessionKey)

scrobbler.play(track)                                 // a new song
scrobbler.playbackChanged(playing = true, speed = 1f) // play, pause, speed
```

The song playing now is sent, a listen counts after half of the song or 4 minutes, and what
couldn't be sent is tried again every 5 minutes and after signing in. A player that counts listens
itself calls `listening` and `submit` instead.

Last.fm signs in with a session key, which comes from a browser sign in and doesn't run out:

```kotlin
openBrowser(lastFm.authorizeUrl("myapp://lastfm"))
// with the `token` sent to your callback
val session = lastFm.createSession(token)
if (session is SessionResult.Signed) {
    keepSecurely(session.key)
    lastFm.signIn(session.key)
}
```

`signIn` asks Last.fm whose the key is. To sign in without asking, give the name too:
`lastFm.signIn(userName, sessionKey)`.

With Koin:

```kotlin
single<ScrobbleStorage> { DefaultScrobbleStorage() }
single { ListenBrainzScrobbler(get(), get()) } bind Scrobbler::class
single { LastFmScrobbler(API_KEY, API_SECRET, get(), get()) } bind Scrobbler::class
```

## Tests on the real services

`./gradlew build` and `jvmTest` include tests that talk to ListenBrainz and Last.fm. They read
accounts from the environment and skip what they don't find. `./gradlew liveTest` runs only them. Use accounts made for testing, what is sent stays in their history.

| Variable | For |
|---|---|
| `LISTENBRAINZ_TOKEN` | ListenBrainz tests |
| `LASTFM_API_KEY`, `LASTFM_API_SECRET` | Last.fm tests |
| `LASTFM_SESSION_KEY` | Last.fm tests that sign in |
| `SCROBBLE_LIVE_SUBMIT=true` | The tests that add listens to the history |
| `LISTENBRAINZ_USER`, `LASTFM_USER` | Optional, the account's name, checked against what the service returns |

## License

[Apache-2.0](LICENSE)
