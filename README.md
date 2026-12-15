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

A Last.fm session key comes from a browser sign in. It doesn't run out:

```kotlin
openBrowser(lastFm.authorizeUrl("myapp://lastfm"))
// with the `token` sent to your callback
val session = lastFm.createSession(token)
if (session is SessionResult.Signed) {
    keepSecurely(session.key)
    lastFm.signIn(session.key)
}
```

With Koin:

```kotlin
single<ScrobbleStorage> { DefaultScrobbleStorage() }
single { ListenBrainzScrobbler(get(), get()) } bind Scrobbler::class
single { LastFmScrobbler(API_KEY, API_SECRET, get(), get()) } bind Scrobbler::class
```

## License

[Apache-2.0](LICENSE)
