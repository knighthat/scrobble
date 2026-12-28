# scrobble

Tells ListenBrainz and Last.fm what someone listens to. Kotlin Multiplatform, on
[Ktor](https://ktor.io): Android, JVM (desktop), iOS, macOS, tvOS, watchOS, Linux, Windows, JavaScript
and Wasm.

## Supported platforms

| Platform | Targets | HTTP engine | `DefaultScrobbleStorage` |
|---|---|---|---|
| Android (minSdk 24) | `android` | OkHttp | Files, left out of backups |
| JVM (desktop, server) | `jvm` | CIO | Files in the user's data directory |
| iOS | `iosArm64`, `iosSimulatorArm64`, `iosX64` | Darwin | User defaults |
| macOS | `macosArm64` | Darwin | User defaults |
| tvOS | `tvosArm64`, `tvosSimulatorArm64` | Darwin | User defaults, tvOS allows them little room |
| watchOS | `watchosArm64`, `watchosDeviceArm64`, `watchosSimulatorArm64` | Darwin | User defaults |
| Linux | `linuxX64`, `linuxArm64` | Curl | Files in the user's data directory |
| Windows | `mingwX64` | WinHttp | Files in the user's data directory |
| JavaScript | `js` (browser, Node.js) | Ktor's JS engine | `localStorage` in a browser, none on Node.js |
| Wasm | `wasmJs` (browser, Node.js) | Ktor's JS engine | `localStorage` in a browser, none on Node.js |

Where there is no default storage, or you want your own, implement `ScrobbleStorage`. You can also
pass your own `HttpClient`, see [Your own HttpClient](#your-own-httpclient).

Not supported: Intel Macs (`macosX64`), `tvosX64`, `watchosX64` and `watchosArm32`, which Kotlin no
longer compiles, and Android NDK and WASI targets, which Ktor's client doesn't cover.

In a browser no `User-Agent` header is sent, and each service has to allow requests from your
page's origin (CORS).

## Examples

[`examples`](examples) has a small program for each kind of platform: desktop, Android, browser,
Node.js, native Linux, Windows and macOS, and Apple devices.

## Implement

Releases are on [Maven Central](https://central.sonatype.com/artifact/me.knighthat/scrobble), one
version a day named `YYYY.MM.DD` when something changed. Take the newest from the
[releases](https://github.com/knighthat/scrobble/releases).

Maven Central is a default repository in most projects. If yours doesn't have it, in
`settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

Then the library. In a Kotlin Multiplatform project, once, in the common source set:

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("me.knighthat:scrobble:<version>")
        }
    }
}
```

In an Android or a JVM only project, the same line goes in `dependencies { }`.

On Android, the library brings a consumer rule for R8, and `androidx.startup` gives
`DefaultScrobbleStorage` its context, so don't turn it off.

### As a submodule

Instead of Maven Central, put the repository in your project and let Gradle build it with your app.

Add it, and commit `.gitmodules` and the new folder:

```sh
git submodule add https://github.com/knighthat/scrobble.git scrobble
git submodule update --init
```

Whoever clones your project then runs `git clone --recurse-submodules`, or
`git submodule update --init` after a plain clone. To move to a newer version, `cd scrobble`,
check out a tag or a commit, and commit the change in your project.

Include it in `settings.gradle.kts`, which replaces the dependency from Maven Central:

```kotlin
includeBuild("scrobble")
```

Then depend on it as `me.knighthat:scrobble`, the group the build has on its own. Gradle swaps in
the submodule for the dependency, so no version is needed:

```kotlin
commonMain.dependencies {
    implementation("me.knighthat:scrobble")
}
```

The submodule is built with your project's Gradle, not its own wrapper, and with JDK 21 or newer. [`examples`](examples) is set up the same way, with
`includeBuild("..")`.

## Use

`ListenBrainz` and `LastFm` each have two kinds of calls:

| Calls | For |
|---|---|
| `signIn`, `nowPlaying`, `scrobble`, `sendNow` | Sending listens: they are saved, and sent again when that fails. |
| Grouped, like `listenBrainz.users` or `lastFm.track` | Everything the service offers. One call is one request, nothing is kept. |

`PlayTracker` turns what a player does into "started" and "listened to".

The API may still change, so opt in where you use it, with `@OptIn(ExperimentalScrobbleApi::class)`.

### Setting up

Say who you are, then make one of each service for the whole app:

```kotlin
val clientInfo = ClientInfo("MyPlayer", "1.0", "https://example.com")

val listenBrainz = ListenBrainz(clientInfo)
val lastFm = LastFm(apiKey, secret, clientInfo)
```

What can be changed goes in a block:

```kotlin
val listenBrainz = ListenBrainz(clientInfo) {
    httpClient = myHttpClient
    limiter = RequestLimiter(requests = 1, window = 2.seconds)
    storage = myStorage
    network = { connectivity.isOnline() }
}
```

| Setting | Otherwise |
|---|---|
| `httpClient` | One with a 60 second timeout, on OkHttp for Android and CIO for the JVM |
| `limiter` | 1 request a second for ListenBrainz, 5 for Last.fm, each tried 3 times |
| `storage` | `DefaultScrobbleStorage` |
| `rules` | `DefaultRetryRules` |
| `failures` | Nothing hears of them |
| `network` | Always there |
| `retryDelay` | 5 minutes |
| `scope` | One of the library's |

`DefaultScrobbleStorage` keeps the listens not yet sent and the account's name: in user
defaults on Apple systems, in `localStorage` in a browser, and in files elsewhere. To keep them elsewhere, or on Node.js,
implement `ScrobbleStorage` with `get(key)` and `set(key, value)`. It is first touched when you sign
in or ask about listens, an app that only reads from a service never does.

**Tokens are yours to keep.** The library holds them in memory only, so keep them somewhere safe
and sign in on every start.

### Sending listens

Both are a `Scrobbler`. Sign in, then tell a tracker what the player does:

```kotlin
listenBrainz.signIn(userToken)
lastFm.signIn(sessionKey)

val scrobblers = listOf<Scrobbler>(listenBrainz, lastFm)
val tracker = PlayTracker(
    onStarted = { track -> scrobblers.forEach { it.nowPlaying(track) } },
    onListened = { track, startedAt -> scrobblers.forEach { it.scrobble(track, startedAt) } },
)

tracker.play(track)                                 // a new song
tracker.playbackChanged(playing = true, speed = 1f) // play, pause, speed
```

A listen counts after half of the song or 4 minutes. A player that counts listens itself leaves
the tracker out and calls `nowPlaying` and `scrobble`.

The token given to `signIn` is used by these calls only. The grouped ones take a token as an
argument, so they work for any account. `lastFm.track.scrobble` and
`listenBrainz.users.submitListens` also send listens, but nothing that fails is kept or retried.

Last.fm signs in with a session key, which comes from a browser sign in and doesn't run out:

```kotlin
openBrowser(lastFm.auth.authorizeUrl("myapp://lastfm"))
// with the `token` sent to your callback
val session = lastFm.auth.getSession(token)
if (session is SessionResult.Signed) {
    keepSecurely(session.key)
    lastFm.signIn(session.key)
}
```

`signIn` asks Last.fm whose the key is. To sign in without asking, give the name too:
`lastFm.signIn(userName, sessionKey)`.

### When sending fails

`rules` say what becomes of the listens: `Resend` them after a while and with the next listen,
`Hold` them until the user signs in again or `sendNow()` is called, or `Drop` them for good. By
default what the service can't read is dropped, everything is held while the sign in is rejected,
and the rest is sent again. To change some of it:

```kotlin
ListenBrainz(clientInfo) {
    rules = RetryRules { failure ->
        if (failure.attempts > 20) RetryAction.Drop else DefaultRetryRules.decide(failure)
    }
    failures = ListenFailureReporter { result, isReply ->
        if (isReply || result != FlushResult.NO_NETWORK) notify(result)
    }
}
```

`failure` says why (`reason`), with which `code`, how many `listens` were sent and how many
`attempts` failed in a row. When one listen of a batch can't be read, they are sent one at a time,
so only that one is given to the rules.

`failures` hears of a send that failed, with a `FlushResult` saying why and whether
`isRetryable`. A notification's retry button calls `sendNow()`; `sending` and `signInRejected` show
what it is doing.

### Rate limits and your own HttpClient

Every request to a service waits its turn in its `RequestLimiter`, listens included, and is sent
again when the server answers that there were too many.

An `HttpClient` you pass is used as you set it up, its timeouts, retries, logging and proxy
included. A retry of your client's happens inside one turn of the limiter, so it isn't paced.

### With Koin

```kotlin
single<ScrobbleStorage> { DefaultScrobbleStorage() }
single { ListenBrainz(get()) { storage = get() } } bind Scrobbler::class
single { LastFm(API_KEY, API_SECRET, get()) { storage = get() } } bind Scrobbler::class
```

## The rest of the APIs

`ListenBrainz` and `LastFm` offer what their service does beyond scrobbling, in groups:

```kotlin
@OptIn(ExperimentalScrobbleApi::class)
suspend fun loved(userName: String) {
    when (val answer = lastFm.user.getLovedTracks(userName)) {
        is LastFmAnswer.Success -> answer.body.tracks.forEach { println(it.name) }
        is LastFmAnswer.Refused -> println("Error ${answer.code}")
        LastFmAnswer.Unreachable -> println("No answer")
    }
}
```

Answers are data classes. Fields are optional where a service may leave them out.

### Coming from the old scrobblers

`ListenBrainzScrobbler` and `LastFmScrobbler` are gone. Listens they left waiting are sent by the
new services, given the same storage and `ClientInfo` name.

| Before | Now |
|---|---|
| `ListenBrainzScrobbler(clientInfo, storage)` | `ListenBrainz(clientInfo) { storage = ... }` |
| `LastFmScrobbler(apiKey, secret, clientInfo, storage)` | `LastFm(apiKey, secret, clientInfo) { storage = ... }` |
| `scrobbler.play`, `playbackChanged` | `PlayTracker` |
| `scrobbler.listening`, `submit` | `nowPlaying`, `scrobble` |
| `scrobbler.user` | `userName` |
| `scrobbler.api.users` | `listenBrainz.users` |
| `lastFm.authorizeUrl`, `createSession` | `lastFm.auth.authorizeUrl`, `getSession` |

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
