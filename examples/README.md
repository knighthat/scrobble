# Examples

One small program for each kind of platform. They all do the same: sign in, play a made up song,
and let a `PlayTracker` count it and the service send it. They run against the library in the folder
above, so they always match its code. An app of your own depends on `me.knighthat:scrobble` instead,
see the main README.

| Example | Platform | Shows |
|---|---|---|
| [`jvm`](jvm) | Desktop, server | Signing in to Last.fm in a browser, with a local callback page, and reading the history back |
| [`android`](android) | Android | A screen, and where the app keeps the token |
| [`web`](web) | Browser, as JavaScript and Wasm | A page with buttons, showing a failed send |
| [`node`](node) | Node.js | Writing your own `ScrobbleStorage`, which Node.js needs |
| [`native`](native) | Linux, Windows, macOS without a JVM | A console program |
| [`apple`](apple) | iOS, macOS, tvOS, watchOS | What Swift sees of the library, and a SwiftUI screen |

## Accounts

The library keeps tokens in memory only, so each example gives them again on every start. The
console examples read them from the environment:

```
LISTENBRAINZ_TOKEN=...
LASTFM_API_KEY=...  LASTFM_API_SECRET=...  LASTFM_SESSION_KEY=...
```

Use accounts made for testing, what is sent stays in their history. A Last.fm session key comes
from a browser sign in, `jvm` has a command that does it:

```
LASTFM_API_KEY=... LASTFM_API_SECRET=... ../gradlew :jvm:run --args=lastfm-login
```

## Running them

From this folder, with the wrapper of the library:

```
../gradlew :jvm:run                        # desktop
../gradlew :android:installDebug           # a connected device or emulator
../gradlew :web:jsBrowserDevelopmentRun    # or :web:wasmJsBrowserDevelopmentRun
../gradlew :node:jsNodeProductionRun
../gradlew :native:runDebugExecutableLinuxX64   # or MingwX64, MacosArm64
../gradlew :apple:linkDebugFrameworkIosSimulatorArm64   # on a Mac
```

An Android app needs the `INTERNET` permission, and `android.useAndroidX=true`, because the library
uses `androidx.startup` to get the app's context.

## Not tried

The `jvm`, `web`, `node` and `native` (Linux) examples compile. Nothing was run with real accounts.

- `android` and `apple` haven't been compiled against the current API, and neither has `native` for
  Windows or macOS.
- `apple` has no Xcode project. Make an app in Xcode, add `swift/ContentView.swift`, and build the
  framework with a run script phase that calls `:apple:embedAndSignAppleFrameworkForXcode`.
- `web` has never been opened in a browser, and ListenBrainz has to allow requests from the page's
  origin (CORS) for it to work.
