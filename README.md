# TMDB Movies

An Android movie browser built on the TMDB API: genres, a movie grid per genre, details, and
search, with a local Room cache so the last loaded data still opens when the phone is offline.

## Why this exists

It is a small app on purpose, with the parts that matter in a real client: a real HTTP API, a
local database that is not just decoration, dependency injection, and state that survives a
dead connection. The interesting decisions are all in the data layer, and they are the reason
this project exists rather than being another screen-shuffle demo.

## What it does

- **Genres** as tabs, loaded once from `GET /genre/movie/list`.
- **Movies per genre** in a two-column grid (`GET /genre/{id}/movies`).
- **Movie details**: poster, rating, release date and overview.
- **Search** by title (`GET /search/movie`).
- **Offline fallback**: every successful genre response is written to Room. When a request fails,
  the repository serves the cached rows for that genre instead of an empty screen. Search falls
  back to the cached titles too. When there is nothing cached either, the screen shows the real
  error message instead of crashing.

## Architecture

```
app/src/main/java/com/youssef/movies/
  presentation/     Fragments + MainViewModel (StateFlow<Resource<T>>), DataBinding layouts
  domain/           Models and the MainRepo interface
  data/
    repository/     MainRepoImp: network first, Room cache as the fallback
    db/             Room entity, DAO, database, type converters
  network/          Retrofit EndPoint + the interceptor that adds the API key
  di/               Hilt modules (API, database, dispatcher, config)
  config/           TmdbConfig: wraps the build-time key so the ViewModel is testable
```

The screen state is a `Resource<T>` (`LOADING` / `SUCCESS` / `ERROR` + message) exposed as a
`StateFlow` and collected with `repeatOnLifecycle`, so the UI never touches a coroutine directly
and a failed request cannot reach a fragment as an exception.

The repository is deliberately the only place that knows about both the API and the database:

1. call the API;
2. on success, replace the cached rows for that genre in Room;
3. on failure, read the cache for that genre;
4. only fail when the network failed *and* the cache is empty.

## The API key

TMDB requires a key. This repository does not contain one, and it must not: keys committed to git
leak. Add your own free key from <https://www.themoviedb.org/settings/api> to `local.properties`
(which is git-ignored):

```properties
TMDB_API_KEY=your_key_here
```

`local.properties` also needs `sdk.dir` for your Android SDK. The key is read at build time and
exposed through `BuildConfig.TMDB_API_KEY`.

**If the key is missing**, the app does not crash and does not send a doomed request: every screen
shows `No TMDB API key found. Add TMDB_API_KEY=your_key to local.properties and rebuild.`

## How to run

Requirements: JDK 17 and an Android SDK with platform 36.

```bash
# put your key in local.properties first
./gradlew :app:assembleDebug        # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # unit tests
```

## Tests

`./gradlew :app:testDebugUnitTest` runs 9 unit tests, all on the JVM:

- `MainRepoImpTest` (5 tests): a successful response is returned and cached under its genre; a
  network failure falls back to the cached rows; a failure with an empty cache surfaces the
  original exception; search falls back to cached titles; an empty genre response does not wipe
  the cache.
- `MainViewModelTest` (4 tests): a missing API key produces the clear message without a request;
  a successful load ends in `SUCCESS` with the movies; a failing load ends in `ERROR` with the
  reason; genres load into the genre state.

`AppContextTest` is the one instrumented test (it needs a device or emulator).

## Toolchain

| Item | Version |
| --- | --- |
| Android Gradle Plugin | 8.13.2 |
| Gradle | 8.14.8 |
| Kotlin | 2.4.21 |
| compileSdk / targetSdk | 36 |
| minSdk | 24 |
| Hilt | 2.57.2 (kapt) |
| Room | 2.8.5 (kapt) |
| Retrofit / OkHttp | 2.12.0 / 4.12.0 |
| Navigation | 2.10.2 |

Room 2.8.x reads Kotlin metadata through `kotlin-metadata-jvm`, which has to match the compiler,
so that artifact is added to the kapt configuration. KSP has no release for Kotlin 2.4 yet, which
is why Hilt and Room use kapt here.

## What is not here

- No pagination: each genre loads its first page. The TMDB API returns 20 per page; a paging
  implementation is the obvious next step.
- No pull-to-refresh or offline banner: the cache serves silently.
- No screenshots in this repository: it was prepared on a machine with no Android emulator, so
  there is no honest screenshot to attach. The build was verified there (`assembleDebug` succeeds,
  the unit tests pass), but nobody has driven the UI on a device yet.
