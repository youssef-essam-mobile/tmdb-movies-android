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
- **AI assistant**: a sentence in your own words ("a light horror movie for the family") goes to
  Gemini, which calls TMDB tools and answers with cards: poster, title, year and the reason it
  picked each movie.
- **Offline fallback**: every successful genre response is written to Room. When a request fails,
  the repository serves the cached rows for that genre instead of an empty screen. Search falls
  back to the cached titles too. When there is nothing cached either, the screen shows the real
  error message instead of crashing.

## Architecture

```
app/src/main/java/com/youssef/movies/
  presentation/     Fragments + ViewModels (StateFlow<Resource<T>>), DataBinding layouts
    assistant/      AssistantFragment + AssistantViewModel: the AI screen
  domain/           Models and the MainRepo interface
  data/
    repository/     MainRepoImp: network first, Room cache as the fallback
    db/             Room entity, DAO, database, type converters
  network/          Retrofit EndPoint + the interceptor that adds the API key, GeminiEndPoint
  ai/               Tool declarations, the answer schema, the TMDB tool executor, the parser
  data/ai/          GeminiMovieAssistant: the tool-calling loop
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

## AI assistant (Gemini)

A second screen asks Gemini for movie suggestions and draws the answer as cards instead of raw
text. It is grounded: the model can only recommend a movie it got back from TMDB.

### How one request runs

1. The user's sentence goes to `generateContent` with three function declarations:
   `search_movies`, `movie_details` and `similar_movies`.
2. The model answers with a function call. `TmdbToolExecutor` runs it against the real TMDB API
   (`/search/movie`, `/movie/{id}`, `/movie/{id}/similar`) and the trimmed result goes back to the
   model as a `functionResponse`. That repeats, up to four rounds.
3. When the model stops asking for tools, one more request runs without tools, with
   `generationConfig.responseMimeType: application/json` plus a `responseSchema`, streamed with
   `streamGenerateContent?alt=sse`. The final answer is JSON: a short summary and up to three
   recommendations, each with `title`, `year`, `reason` and `tmdb_id`.
4. `AssistantResponseParser` turns the finished JSON into `Recommendation` cards. The poster,
   overview and rating on each card are filled from the TMDB rows the tools returned, so the screen
   never shows a poster the model made up.

### Streaming

The answer request is the same JSON request as before, read as it is generated. Every server-sent
event carries another fragment of that JSON, and `PartialJsonSummary` reads the `summary` string out
of the partial text and emits it, so the summary is written on the screen while the rest of the
answer is still being produced. When the stream ends, the finished text is parsed once into cards,
and the cards appear in a single step after the text.

That is how the two things share one call: the summary streams out of JSON that is still arriving,
and the cards can only be parsed once that JSON is complete. No second request, no extra tokens, and
no half-parsed recommendation on the screen.

An escape split across two events is held back rather than drawn: a lone backslash or a `\u06` cut
in half would otherwise show up as a broken character.

The model's own turns are echoed back to it exactly as they arrived. Gemini 3 attaches a thought
signature to a function call, and a turn rebuilt from the fields this app happens to know about
would drop it and break the next request.

The screen says `Grounded with N TMDB lookups` under the summary, which is the count of tool calls
that actually ran for that answer.

### The Gemini key

Same rule as the TMDB key: read from `local.properties`, never committed.

```properties
GEMINI_API_KEY=your_key_here
# optional: use a different model
GEMINI_MODEL=gemini-3.8-flash
```

A free key is at <https://aistudio.google.com/apikey>. The default model is `gemini-3.8-flash`
because `gemini-2.5-flash` is retired and now routes to another model; the current list is at
<https://ai.google.dev/gemini-api/docs/models>.

**If the key is missing**, the assistant screen opens with
`No Gemini API key found. Add GEMINI_API_KEY=your_key to local.properties and rebuild.` and sends
nothing. Nothing crashes.

## How to run

Requirements: JDK 17 and an Android SDK with platform 36.

```bash
# put your key in local.properties first
./gradlew :app:assembleDebug        # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # unit tests
```

## Tests

`./gradlew :app:testDebugUnitTest` runs 48 unit tests, all on the JVM:

- `MainRepoImpTest` (5 tests): a successful response is returned and cached under its genre; a
  network failure falls back to the cached rows; a failure with an empty cache surfaces the
  original exception; search falls back to cached titles; an empty genre response does not wipe
  the cache.
- `MainViewModelTest` (4 tests): a missing API key produces the clear message without a request;
  a successful load ends in `SUCCESS` with the movies; a failing load ends in `ERROR` with the
  reason; genres load into the genre state.
- `TmdbToolExecutorTest` (7 tests): the three tools read TMDB and trim the payload, a year narrows
  the search, and an unknown tool or a failing TMDB call comes back as tool data the model can read
  instead of an exception.
- `AssistantResponseParserTest` (6 tests): the model's JSON becomes cards, including an answer
  wrapped in a code fence and a year sent as text; an entry without a title is dropped; text with
  no JSON raises a format error.
- `GeminiMovieAssistantTest` (7 tests): a tool call really runs and its result goes back to
  the model, the model's turn is echoed with its thought signature, the summary streams in pieces
  before the cards arrive, no key means no request, an HTTP error shows Gemini's own message, an
  unreadable answer and the round limit end cleanly.
- `GeminiStreamParserTest` (6 tests): the text fragment is read out of a `data:` event, and the
  `[DONE]` marker, blank lines, non-event lines, empty chunks and thought parts are skipped.
- `PartialJsonSummaryTest` (7 tests): the summary is readable while the JSON is still
  incomplete, including escaped quotes, an escape split across two events, and a key that has not
  arrived yet.
- `AssistantViewModelTest` (6 tests): missing key, blank question, a successful answer, a
  streamed summary shown before the cards, an empty answer, and a failure.

Every one of them runs without a Gemini or TMDB key: the HTTP clients are faked, so the suite works
offline.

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
