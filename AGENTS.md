# AGENTS.md

Guidance for AI coding agents working in this repository.

## Overview

Android Skat (German card game) score-keeping app. Kotlin + Jetpack Compose, Material3 Expressive. Single module `:app`, package `net.meekorah.skat`. minSdk 31, compileSdk/targetSdk 37, JVM 17. Groovy Gradle (`build.gradle`, `settings.gradle`), version catalog in `gradle/libs.versions.toml`. Unit tests under `app/src/test` (pure JVM, no Android).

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

Everything that scores a table is **data-driven**: the app loads a table definition (JSON, spec in `docs/tischdefinition/`) and evaluates games against it. The official Skatordnung is such a definition shipped as `app/src/main/assets/skatordnung.json` (a test enforces that it is byte-identical to `docs/tischdefinition/examples/skatordnung.json`; edit the docs copy, then copy it over). House rules (Kontra, Bock, Ramsch, ...) exist only in loaded definitions; the app knows no rule by name.

Layers under `app/src/main/kotlin/net/meekorah/skat/`:

- `table/` — pure Kotlin (no Android), implements `docs/tischdefinition/spec.md`:
  - `Json` strict JSON (ints only, no duplicate keys, no BOM); `Expr` lexer/parser/type-checking compiler to closures (typed int/bool/text/player/playerSet, 32-bit checked arithmetic, step limit); `Definition`/`DefinitionLoader` validates structure, names, visibility (spec 3.1) and inheritance and turns a file into a `Definition`; `Engine` (`TableEngine`) evaluates a game in the fixed order of spec section 9 (`enter`, `preview`, `fieldStatus`, `obligationMessages`, `availableGameTypes`). Errors: `DefinitionError` (load), `EvalError` (a game is discarded; state unchanged).
- `protocol/` — `Canonical` (RFC 8785 form + SHA-256 id of a definition), `Spielprotokoll` (XML `spielliste.xml`, parse, `verify` = recompute a table from a protocol), `SpielprotokollQr` (QR v2 bit layout derived from the definition).
- `viewmodel/SkatViewModel` — holds `LoadedDefinition` (bytes + parsed), setup state, the `TableEngine`, `screen` (`SETUP`/`TABLE`) and a `version` counter that bumps after each game so Compose re-reads engine state. Loads the standard definition from assets; definition files are imported via the SAF file picker in `SetupScreen` ("back to official rules" resets).
- `pdf/` — `SpiellistePdf` draws one A4 page (android `PdfDocument`) from `SheetData`; columns follow the definition (no, game name, `showInSheet` fields, abbreviations, value, outcome, per-player deltas, totals, legend from definition + notes); player columns are labelled "Spieler 1..N" on purpose. `PdfExport` saves to Downloads (`MediaStore`) and embeds, via `PdfAttachment` (PDFBox-Android, `AFRelationship=Data`, not PDF/A-3), the **unchanged definition file** as `tischdefinition.json` plus `spielliste.xml`; a QR v2 code is drawn top right. Falls back to the plain PDF if embedding throws.
- `ui/` — `SetupScreen` (rules card, player count within the definition's limits, names), `TableScreen` (rows from `GameResult`, obligation banners), `RoundEntrySheet` (generated from `fieldStatus`: game types from `availableGameTypes`, one editor per field type, live preview from `preview`, confirm disabled when the engine rejects). `SkatApp` switches screens via `AnimatedContent` (no nav library).

Test-only reference core (hand-written official rules): `app/src/test/.../logic/{GameValueCalculator,SeegerScoring}` and `model/{Round,GameType,Suit}`. `ReferenceEquivalenceTest` runs ~2000 random games through both the reference and the shipped definition. Conformance vectors: `docs/tischdefinition/examples/*.vectors.json` (run by `VectorTest`); owner-rule scenarios: `UnserTischTest`.

## Behavior notes (verified from source)

- All state lives in `SkatViewModel` (Compose snapshot state) and the `TableEngine`. No persistence: process death or app restart loses the table. No Room/DataStore. Games are append-only: no edit/undo/delete (by design).
- Player count, dealer rotation, who sits out, sheet length and sheet continuation all come from the definition (`table`, `sheet`); the app has no 3–5 / 12×n constants.
- A rejected game (`EnterResult.Rejected`: field invalid, obligation, validation, evaluation error) changes nothing; the sheet shows the reason and disables the confirm button using `preview`.
- UI strings live in `res/values/strings.xml` (English, default) and `values-de/strings.xml`; no hard-coded user-visible text (see Hestia `docs/localization-principles.md`: numbered placeholders, no concatenation). Texts of the game itself (names, labels, hints) come from the definition as localized objects (`{"de": ..., "en": ...}`; fallback en, de, first). Default player names are resolved in the UI (`startGame { n -> ... }`).
- Theme: `SkatTheme` wraps `FormaTheme` with `rememberSharedFormaConfig()` (device-wide shared Forma config via forma-provider; manifest `<queries>` lists the provider). UI patterns follow `../Hestia` (LazyColumn + `FormaSpacing`, `FormaExpressiveGroup` per section, `FormaMenuTopAppBar`). UI uses Forma only (no direct `androidx.compose.material3` imports): `FormaScaffold`, `FormaTopAppBar`/`FormaMenuTopAppBar`, `FormaText`, `FormaIcon`, `FormaDivider(visible = true)`, `FormaConfirmationDialog`, `FormaEmptyState`, `FormaListItem`, `FormaSelectListItem`, `FormaDesign.colorScheme/typography`. Keep it that way. **Never modify `../Forma`** (independent project, other apps depend on it). If a Forma change seems necessary, report it to the maintainer and, at most, prepare it as a PR for review; until merged, build a local workaround in this app. Manifest theme `Theme.Material.Light.NoActionBar` matches the Forma sample; theming comes from `FormaTheme`.

## Table definitions: status and what is left

**Direction (decided):** house rules are NOT built-in modules. A table definition (JSON, optionally signed later; loading is a paid feature) carries names, input fields, value formulas, scoring, state, triggers and obligations; the app only knows a small vocabulary plus a safe expression language. Documentation (spec, JSON Schema, authoring guide, worked examples): `docs/tischdefinition/` (start at its README). Each definition file is complete and standalone (no mixing between files); the file embedded in a PDF must let another conforming parser recompute the table (spec section 12). Rule changes (also of the Skatordnung) are data updates, not code changes.

**Done:** spec + schema + guide; strict parser/loader/engine (`table/`); conformance vectors and acceptance tests; generated UI; generic export (PDF columns, embedded definition, Spielprotokoll XML, QR v2).

**Left:** (a) signature check before parsing a loaded file and gating of loading (paid feature; spec section 13 point 3); (b) device testing of PDF/QR/UI (nothing has run on a device yet); (c) optional: a verifier UI that reads a PDF's attachments (`Spielprotokoll.verify` exists); (d) CI run (repo/Forma access).

Owner's rules for "Unser Tisch" (acceptance criteria, now `UnserTischTest` + `unser-tisch.vectors.json`): Kontra/Re each x2 on the game value (also Null); a won Kontra/Re starts a Bock block (N games, next game on, queued, never stacked); Ramsch value = loser's Augen, loser scores -2x, Jungfrau x2 (only one; two would be a Durchmarsch), Durchmarsch = +120 and Bock, Grand Hand may replace a Ramsch; mandatory Ramsch for the last game of the sheet, for a Schnapszahl (all digits equal, negatives too, only when reached, one per player), for a geteilter Arsch (soloist exactly 60 Augen or tie of Ramsch losers); the sheet continues while mandatory Ramsch games are pending; Sächsische Spitze = Grand value; "Heil Satanas" (+/-666 reached negates all totals) as an old example rule.

## Known gaps

- Opponent bonus (40 for 3 players, 30 for 4–5, dealer included) follows the Skatordnung as recalled, not verified against the source text; it is in `skatordnung.json` (scoring `opponents`).
- Base scope is the official Skatordnung. Kontra/Re, Bock, Ramsch etc. exist only in loadable table definitions, never in the default rules. No persistence, no paused tables, no edit/undo — by design, do not add. Loading definitions is currently ungated and unsigned.
- PDF layout is modelled on the Spielliste from memory, not from the official form; with long sheets (up to 84 rows) text becomes small; needs visual review on a device.
- No app icon, no UI/instrumented tests. The old fixed UI (`Round`-based) is gone; nothing of the new UI has been run on a device.

## Conventions / gotchas

- Expressions are compiled once at load into closures; names visible per location are fixed by spec 3.1 and enforced by `DefinitionLoader` (scopes). When adding vocabulary, change spec, `schema.json`, loader, engine, examples and tests together; unknown keys in a definition are errors.
- The `Examples` helper in tests reads `../docs/tischdefinition/examples` (working dir of unit tests is `app/`).
- Compose opt-ins for Material3 Expressive/Experimental APIs are set globally via `freeCompilerArgs` in `app/build.gradle`; no per-file `@OptIn` needed.
