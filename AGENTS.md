# AGENTS.md

Guidance for AI coding agents working in this repository.

## Overview

Android Skat (German card game) score-keeping app. Kotlin + Jetpack Compose, Material3 Expressive. Single module `:app`, package `net.meekorah.skat`. minSdk 31, compileSdk/targetSdk 37, JVM 17. Groovy Gradle (`build.gradle`, `settings.gradle`), version catalog in `gradle/libs.versions.toml`. Unit tests under `app/src/test` (logic only).

## Commands

Windows; use `gradlew.bat` (or `./gradlew` in Git Bash).

- Build debug APK: `./gradlew :app:assembleDebug`
- Install on device/emulator: `./gradlew :app:installDebug`
- Lint: `./gradlew :app:lint`
- Unit tests: `./gradlew :app:testDebugUnitTest`; single test: `--tests "net.meekorah.skat.logic.SeegerScoringTest"`
- Forma elsewhere than `..\Forma`: pass `-PformaDir=C:/path/to/Forma` to every Gradle call.

## CI

`.github/workflows/preview.yml` (modelled on Hestia's `release.yml`): on push/PR to `main` it checks out Forma next to the app (`-PformaDir=forma`), runs unit tests, builds a debug APK and uploads it as artifact; on `main` pushes it also replaces the `preview` pre-release with `Skat-preview.apk` + SHA-256. `PREVIEW_BUILD=true` sets `versionName` to `1.0-preview.<run>`. Debug-signed only; no release signing yet.

## Critical external dependency

`settings.gradle` uses `includeBuild("../Forma")` — sibling repo at `..\Forma` (composite build) substituting `net.meekorah.forma:forma-*` modules. Build fails if that checkout is missing. App depends on `forma-components` and wraps UI in `FormaTheme` (see `SkatApp.kt`); shared UI/theming lives in Forma, not here. Repos mode is `FAIL_ON_PROJECT_REPOS` — declare repos only in `settings.gradle`.

## Architecture

Layers under `app/src/main/kotlin/net/meekorah/skat/`:

- `model/` — plain data: `Round` (immutable data class), `GameType`, `Suit`, `Player`.
- `logic/` — pure `object`s, no Android deps:
  - `GameValueCalculator.calculate(round)` returns a copy of `Round` with `gameValue` and `ueberreizt` filled. Null games = fixed values; Farbspiel/Grand = base × multiplier. Überreizt → value becomes smallest multiple of base ≥ `reizwert`.
  - `SeegerScoring.scoreDeltas(round, playerCount)` turns a calculated round into per-player deltas (Seeger/Seeger-Fabian: win +50+value; loss/überreizt −50−2×value and every other player, dealer included, +40 with 3 players / +30 with 4–5).
  - Pipeline: entered `Round` → `GameValueCalculator` → `SeegerScoring`.
- `logic/TableEngine` — deterministic replay of a whole table under a `TableRules` set (`model/TableRules.kt`; `OFFICIAL` = plain Skatordnung, the only rule set reachable from the UI so far). Order per regular game: base value → ×Kontra/Re → ×Bock → Seeger. Modules (all optional): `kontra` (Kontra/Re), `bock` (blocks of N games, start with the next game, queue behind existing blocks, never stack), `ramsch` (loser pays `loserFactor`×Augen, Jungfrau, Durchmarsch, Grand-Hand override, last-game / Schnapszahl / geteilter-Arsch obligations), `extraGames` (Grand-like games with own base value, e.g. Sächsische Spitze). `SkatViewModel` stores inputs and calls `replay` on every added round; `rounds`/`players.scores` are derived from it.
- `viewmodel/SkatViewModel` — holds state incl. `screen` (`Screen.SETUP` / `Screen.TABLE`).
- `pdf/` — `SpiellistePdf` draws one A4 page (android `PdfDocument`, 595×842 pt) in Spielliste style; `PdfExport` saves it to public Downloads via `MediaStore` (no permission needed on API 31+) and opens it with `ACTION_VIEW`. Columns are labelled "Spieler 1..N" on purpose (entered names not used yet). Triggered by the PDF icon in `TableScreen`.
- `export/` — `SpiellisteXml` (XML attachment) and `SpiellisteQr` (binary QR payload), pure Kotlin. `pdf/PdfAttachment` embeds the XML into the PDF with PDFBox-Android (`AFRelationship=Data`, not claimed PDF/A-3); `PdfExport` falls back to the plain PDF if embedding throws. Format spec: `docs/spielliste-xml.md` — bump versions there and in code together.
- `ui/` — `SetupScreen`, `TableScreen`, `RoundEntrySheet`. `SkatApp` switches screens via `AnimatedContent` keyed on `viewModel.screen` (no nav library).

## Behavior notes (verified from source)

- All state lives in `SkatViewModel` (Compose snapshot state). No persistence: process death or app restart loses the table. No Room/DataStore.
- Player count 3–5. Dealer rotates only for 4+ players and is excluded from soloist choice (`activePlayerIndices()`). Max rounds = playerCount × 12 (36/48/60, `maxRounds`); FAB hides after that.
- Rounds are append-only: no edit/undo/delete. `Player.scores` holds one delta per round; `TableScreen` indexes it by round index.
- `SkatViewModel.previewGameValue` powers the live value in `RoundEntrySheet`; `addRound` runs the same calculator, so UI preview and stored value cannot diverge.
- `GameValueCalculator` enforces rules independent of the UI: angesagt/Ouvert count only with Hand; Schwarz implies Schneider (and Schwarz angesagt implies Schneider angesagt). The sheet mirrors this by resetting dependent switches.
- `TableScreen` back arrow / system back asks for confirmation, then `backToSetup()`; `startGame()` clears the old table.
- Null variants are chosen in two steps in the sheet: "Null" game type, then variant row (Null/Hand/Ouvert/O.Hand).
- UI strings live in `res/values/strings.xml` (English, default) and `values-de/strings.xml`; no hard-coded user-visible text (see Hestia `docs/localization-principles.md`: numbered placeholders, no concatenation). Skat terms (Grand, Null, Hand, Schneider, Schwarz, Ouvert, suit names) are `translatable="false"`. Model enums expose `labelRes`, not strings. Default player names are resolved in the UI (`startGame { n -> ... }`); the ViewModel stores blanks.
- Theme: `SkatTheme` wraps `FormaTheme` with `rememberSharedFormaConfig()` (device-wide shared Forma config via forma-provider; manifest `<queries>` lists the provider). UI patterns follow `../Hestia` (LazyColumn + `FormaSpacing`, `FormaExpressiveGroup` per section, `FormaMenuTopAppBar`). UI uses Forma only (no direct `androidx.compose.material3` imports): `FormaScaffold`, `FormaTopAppBar`/`FormaMenuTopAppBar`, `FormaText`, `FormaIcon`, `FormaDivider(visible = true)`, `FormaConfirmationDialog`, `FormaEmptyState`, `FormaDesign.colorScheme/typography`. Keep it that way. **Never modify `../Forma`** (independent project, other apps depend on it). If a Forma change seems necessary, report it to the maintainer and, at most, prepare it as a PR for review; until merged, build a local workaround in this app. Manifest theme `Theme.Material.Light.NoActionBar` matches the Forma sample; theming comes from `FormaTheme`.

## Planned: table definitions (spec stage)

**Direction (decided):** house rules are NOT built-in modules. A table definition (JSON, optionally signed later; loading is a paid feature) carries names, input fields, value formulas, scoring, state, triggers and obligations; the app only knows a small vocabulary plus a safe expression language. Documentation (spec, JSON Schema, authoring guide, worked examples): `docs/tischdefinition/` (start at its README); reference definitions in `docs/tischdefinition/examples/` (`skatordnung.json` = the official rules expressed in the format, `unser-tisch.json`, `heil-satanas.json`; each is a complete standalone file, no `extends`/mixing between files; `*.vectors.json` = hand-checked conformance vectors). The definition embedded in a PDF must let another conforming parser recompute the table (see spec section 12). The official rules ship as a data file, so rule changes are a data update, not a code change. Status: spec, JSON Schema, authoring guide, worked examples and vectors written; no engine/parser code yet.

**The current `model/TableRules.kt` and `logic/TableEngine.kt` are a throw-away prototype** with hard-coded Kontra/Bock/Ramsch modules; they will be replaced by the generic engine. Their scenario tests (`TableEngineTest`) are to be kept as acceptance tests: loading `unser-tisch.json` must reproduce the same results. Until the replacement exists do not build UI on them, and QR v1 / the XML do not carry their fields.

Planned order: (1) spec review, (2) expression parser/type checker + definition loader/validator with strict errors, (3) generic engine, proven against the hand-written official core via `skatordnung.json`, (4) UI generated from the definition (fields, banners, badges), (5) generic export (PDF columns from `name`/`abbr`/`outcome`, embedded definition, QR v2 with definition hash), (6) signature check.

Owner's rules for "Unser Tisch" (kept as acceptance criteria): Kontra/Re each x2 on the game value; a won Kontra/Re starts a Bock block (N games, next game on, queued, never stacked); Ramsch value = loser's Augen, loser scores -2x, Jungfrau x2 (only one; two would be a Durchmarsch), Durchmarsch = +120 and Bock, Grand Hand may replace a Ramsch; mandatory Ramsch for the last game of the sheet, for a Schnapszahl (all digits equal, negatives too, only when reached, one per player), for a geteilter Arsch (soloist exactly 60 Augen or tie of Ramsch losers); the sheet continues while mandatory Ramsch games are pending; Sächsische Spitze = Grand value; "Heil Satanas" (+/-666 reached negates all totals) as an old example rule.

## Known gaps

- Opponent bonus (40 for 3 players, 30 for 4–5, dealer included) follows the Skatordnung as recalled, not verified against the source text; constants live in `SeegerScoring`.
- Base scope is the official Skatordnung. Kontra/Re, Bock, Ramsch etc. exist only as opt-in modules of a loadable table definition (see above), never in the default rules. No persistence, no paused tables, no edit/undo — by design, do not add.
- PDF layout is modelled on the Spielliste from memory, not from the official form; row count and columns may need adjusting after visual review. Series length (12 deals per player) is an assumption.
- No app icon, no UI/instrumented tests, unused imports in UI files.

## Conventions / gotchas

- `Round.sppielen` (sic, existing field name) = "Spitzen + Spiel" combined multiplier, min 2; calculator adds Hand/Schneider/Schwarz/Ouvert flags on top.
- Compose opt-ins for Material3 Expressive/Experimental APIs are set globally via `freeCompilerArgs` in `app/build.gradle`; no per-file `@OptIn` needed.
