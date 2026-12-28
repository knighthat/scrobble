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
pass your own `HttpClient`.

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

**Failures and retrying.** Pass `failures` to hear of a send that failed, with a `FlushResult` saying
why and whether `isRetryable`, and `network` to say when the device is offline. A notification's
retry button calls `sendNow()`; `sending` and `signInRejected` show what it is doing:

```kotlin
ListenBrainzScrobbler(
    clientInfo, storage,
    failures = { failure, isReply -> if (isReply || failure != FlushResult.NO_NETWORK) notify(failure) },
    network = { connectivity.isOnline() },
)
```

With Koin:

```kotlin
single<ScrobbleStorage> { DefaultScrobbleStorage() }
single { ListenBrainzScrobbler(get(), get()) } bind Scrobbler::class
single { LastFmScrobbler(API_KEY, API_SECRET, get(), get()) } bind Scrobbler::class
```

## The rest of the APIs

Each scrobbler has an `api` with what its service offers beyond scrobbling, in groups. It is
experimental, names and types may still change:

```kotlin
@OptIn(ExperimentalScrobbleApi::class)
suspend fun loved(userName: String) {
    when (val answer = lastFm.api.user.getLovedTracks(userName)) {
        is LastFmAnswer.Success -> answer.body.tracks.forEach { println(it.name) }
        is LastFmAnswer.Refused -> println("Error ${answer.code}")
        LastFmAnswer.Unreachable -> println("No answer")
    }
}
```

Answers are data classes. Fields are optional where a service may leave them out.

The same can be had without a scrobbler, when nothing has to be queued:

```kotlin
@OptIn(ExperimentalScrobbleApi::class)
fun services(clientInfo: ClientInfo) {
    val lastFm = LastFm(API_KEY, API_SECRET, clientInfo)
    val listenBrainz = ListenBrainz(clientInfo)
}
```

Such a one paces its requests apart from any scrobbler's, so with one at hand, take its `api`.

`api.track.scrobble` and `api.users.submitListens` send without the scrobbler's queue: nothing
that fails is kept or retried.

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
