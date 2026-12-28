# Babel Android app v0.1 — build spec

You are writing a brand-new native Android app in `E:\code\babel\app-v01\android\` (a git checkout, branch `claude/project-thread-zpb2ph`).
Write ONLY inside `android/`. Do not touch anything else in the repo. Do not run git commit/push (I will).
This PC has NO JDK and NO Android SDK, so you cannot compile. Write careful, compile-correct code; it will be built in the cloud with `gradle assembleDebug`.

## Already in place (do not move)
- `android/app/src/main/assets/` — course data copied as-is:
  - `curriculum/index.json` (langs → stages → units, unit has `file` like `curriculum/ja/1-1.json` or `todo`)
  - `curriculum/{en,es,ja}/*.json` unit files (format: read `E:\code\art\app_v01\curriculum_format.md`, and open a few real files, e.g. `curriculum/ja/1-1.json`, `curriculum/es/1-2.json`, `curriculum/en/1-3.json`)
  - word lists: `data/words.json` (English), `ja/words.json`, `es/words.json` (inspect their structure before parsing; parse leniently)
  - other files (ja/d, ja/z, es/dict, accent, yomi…) are unused in v0.1
- `android/app/src/main/res/drawable-nodpi/scene_workshop.jpg`, `scene_towertop.jpg` (1536×2752), `scene_panorama.png` (1080×2340)

## Project setup
- Gradle Kotlin DSL, version catalog optional. AGP 8.7.3, Kotlin 2.0.21 with `org.jetbrains.kotlin.plugin.compose`, Gradle wrapper 8.10.2 (`gradle/wrapper/gradle-wrapper.properties`; the wrapper jar may be absent, that is OK; also write `gradlew`/`gradlew.bat` only if you can produce the standard ones verbatim, otherwise skip).
- `settings.gradle.kts`, root `build.gradle.kts`, `app/build.gradle.kts`, `gradle.properties` (android.useAndroidX=true, nonTransitiveRClass), `android/.gitignore` (build/, .gradle/, local.properties, *.iml, .idea/).
- namespace/applicationId `com.babel.tower`, minSdk 26, targetSdk/compileSdk 35, versionName "0.1".
- Dependencies: Compose BOM 2024.12.01, material3, activity-compose, navigation-compose, lifecycle-viewmodel-compose, kotlinx-serialization-json (use `JsonElement` for lenient parsing), DataStore preferences. No Room (keep it simple: DataStore + a JSON blob for the review queue). No network permission. No accounts.
- Large assets: add `androidResources { noCompress += "json" }` is not required; fine either way.

## Screens (all UI text in Chinese)
Bottom nav, 4 tabs: **工坊 / 塔 / 修补 / 词典**. Lesson player is a full-screen route outside the tabs.

### 1. 工坊 (home)
- Full-width `scene_workshop` image (ContentScale.Crop, top-aligned, FilterQuality.High OK).
- Top bar over the image: language chip (日 / 西 / 英, tap to switch; persist), "第 N 层" (N = current stage index+1 … use unit index within the language as the floor: floor = index of the unit containing the next lesson, 1-based), and "砖 n/12" where n = bricks laid in the current unit … use `bricks laid in this unit / lessons in this unit`.
- Two cards in the lower part over a dark translucent panel:
  - "修补裂砖 N" — N = review items due today for the current language; tap → 修补 tab. If 0, show "今天没有裂砖".
  - "开始这一课" — subtitle = next lesson title (first lesson in course order whose id is not completed, only units that have `file`). Tap → lesson player.
- Total bricks counter somewhere small ("共 X 块砖").

### 2. Lesson player
Plays one lesson from the unit JSON as-is. One step per screen.
- Header: lesson title, progress bar (step i / total), back arrow (paging back to previous step; already-answered questions show their recorded answer + explanation and cannot be re-answered), close button.
- Step types to render (field names per curriculum_format.md and the real files; be defensive, every field optional):
  - Japanese/Spanish v2-style steps have `sec` / `act` labels: show `act` (or `sec`) as a small section label above the step.
  - `intro`: title, dialogue `lines` [[speaker, text, zh]], `note`.
  - `teach`: title, `body` paragraphs (strip simple HTML tags or render <b> as bold), `ex` examples [[target, zh]], `tip`; if `check` exists, it becomes its own following question screen.
  - `key`: split into screens: what+why → zh + ex → err ([wrong, right, reason]) + sum → each `drill` item as a question screen.
  - `word`: word `w`; look up the language's words.json for reading/meaning/example if only `w` is given; else use `s`, `x`, `p`. Show `hint`.
  - `c` (choice): `q`, options `o`, answer index `a`, explanation `e`; Japanese files may have `why` (per-option explanation array) — show the chosen option's `why` entry.
  - `f` (fill): text field; `a` = list of accepted answers; case-insensitive, trim, ignore trailing punctuation.
  - `tr` (translate): show `zh`, text field, accepted `a` list (normalize: lowercase, strip punctuation/spaces). If wrong, show reference answers and a "我答的意思对" button that marks it correct.
  - `o` (order): chips from `p` if present, else `a` split by spaces, shuffled; tap to build; compare to `a` ignoring spaces.
  - `dict`, `speak`: no audio in v0.1 — show the sentence `a`/`text` + `zh`, with "下一步".
  - `rw`, `free`, `write`, `revise`: show `prompt`/`q`/`zh` text, a multiline field, then a "看参考" button that reveals `model`/`a`/`ref` (whatever exists); self-graded, never blocks.
  - `read`: title + lines [[target, zh]] with a toggle to show translations.
  - `sum`: bullet `points`.
  - ANY unknown type: render all string fields of the step as plain text with a "下一步" button. Never crash on malformed data (wrap parsing in runCatching).
- Feedback: correct → green highlight + "答对了"; wrong → red + correct answer + explanation. Then "继续".
- Old-format lessons without `steps` (have `words`/`grammar`/`exercises`): convert to steps: each word → word step, each grammar block → teach step, each exercise → its question step, final sum.
- Finish screen: "烧好一块砖！" + "+1 砖", button "回到工坊". Completing = all steps visited.

### 3. Progress & review (data layer)
- DataStore: current language, set of completed lesson ids (per language), in-progress step index per lesson (resume).
- Finishing a lesson: mark completed (+1 brick). Collect the lesson's new words: `word` steps' `w`, plus top-level `words`/`core`/`gloss` arrays if present (strings or objects with `w`). Add each to the review queue (key = lang + word) with stage 0, due = today + 1 day. Intervals by stage: 1, 3, 7, 15, 30 days; after 30 → mastered (removed from due list).
- 修补 tab: list count due today for current language; card-by-card review: show word → tap "看答案" → reading + meaning (+ one example if available from words.json or stored at add time) → "记得" (stage+1, schedule next) / "不记得" (stage = 0, due tomorrow). Store the meaning/reading snapshot in the queue item when adding, so review does not depend on lookup.
- Empty state: "没有需要修补的砖".

### 4. 塔 tab
- `scene_panorama` full-width. Overlay a list/card: for the current language, each unit with `file`: "第 k 层 · unit title" + bar (completed lessons / lesson count) and a check mark when complete. Tap a unit → list its lessons; tap a lesson → lesson player (any lesson may be replayed).

### 5. 词典 tab
- Search box; search the current language's words.json by headword prefix / contains, and also matching Chinese meaning. Show up to 100 results: word, reading/pron, meaning. Tap → detail with examples. Load lazily on a background dispatcher and cache.

## Style
- Dark warm theme: background #231F2B, panel #2B2129, text #F4E9D1, accent #E06D44, secondary #68A38E, muted #D8C398. No rounded corners on cards/buttons (RectangleShape), 2dp borders in #120F16. Use the default font for now (pixel fonts later).
- Keep code organized: `data/` (CourseRepository parsing assets with kotlinx JsonElement, Progress store, ReviewQueue), `ui/` (screens), `MainActivity.kt`, `BabelApp.kt` (NavHost).
- Load JSON off the main thread (Dispatchers.IO); unit files are loaded on demand, index.json at start.

## Done means
- All files written; a `android/README.md` in Chinese explaining how to build (`gradle assembleDebug` / Android Studio) and what v0.1 contains.
- Re-read your Kotlin for compile errors (imports, experimental opt-ins like `@OptIn(ExperimentalMaterial3Api::class)`, missing `@Serializable` not needed since you use JsonElement).
- Print a short summary of files created at the end.
