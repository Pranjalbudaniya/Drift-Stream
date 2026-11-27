# Drift Stream (Desktop): Agent Rules

- This folder is GPL-3.0-or-later; do not copy code from it into the Android app, and keep the third-party notices current.

Desktop app (Windows and Linux) that consumes Stremio addons, with a built-in torrent streaming engine and a vlcj/VLC player.
Kotlin, Compose Multiplatform Desktop, Material 3, Clean Architecture + MVVM. Package `com.drift.stream`, platform code in `com.drift.stream.platform`. JDK 21, Compose Multiplatform Desktop, the `desktop/` Gradle build. English only.

## Source of truth
- Spec: `docs/PC_PLAN.md` (desktop) and `docs/NEXUS_STREAM_PROJECT_MEMORY.md` (Android decisions). Read the sections your prompt lists before coding.
- Prompt format and workflow: `docs/PROMPT_STRUCTURE.md`.
- Prompts: `docs/prompts/`. Agent reports: `docs/reports/`.
- Spec legend: ✅ confirmed, 🟡 assumed, ⚠️ unverified. Never treat a ⚠️ item as fact. Use only what the prompt marks as verified.

## Architecture
presentation -> domain <- data. Single Gradle module (`desktop/`), packages by layer; platform code in `com.drift.stream.platform`.

## Rules
- If a prompt conflicts with the spec, STOP and report. Don't choose silently.
- If a fact the prompt calls "verified" proves wrong, STOP and report. Don't guess.
- JDK 21, Compose Multiplatform Desktop, the `desktop/` Gradle build.
- No hardcoded colors or hex outside `presentation/theme/tokens/`. Use `MaterialTheme.colorScheme` or `NexusTheme.extended`.
- Use spacing, shape and type tokens. No magic dp/sp values in feature code.
- `domain/` has no UI or platform framework imports. DTOs and entities never leave `data/`.
- No new dependency that isn't listed in `docs/PC_PLAN.md` or in the prompt. If one is needed, STOP and ask.
- All user-visible text goes in `src/main/composeResources/values/strings.xml` and uses generated `Res.string.*`.
- Koin (`module { }`, `koinInject()`, `koinViewModel()`), dispatchers as named Koin qualifiers. Inject dispatchers. No `GlobalScope`. No blocking calls on Main.
- Every ViewModel exposes `uiState` (StateFlow), `effects` (Flow) and `onEvent()`.
- Every list or network screen implements loading (static skeleton, no animation), error (retry) and empty states.
- Compose Desktop `@Preview` once the tooling dependency exists (PC01); required for screen-level composables from then on.
- Keep diffs small. Don't refactor unrelated files. List unrelated issues in the report instead.
- Don't add features, settings or screens the prompt doesn't list.
- Window-insets rule: Not applicable (no system bars); window content padding is applied once at the window root.

## Stop and ask when
- an ambiguity changes the architecture
- a new dependency is needed
- the prompt conflicts with the spec
- a "verified" fact is wrong
- a required permission or system behavior differs from the prompt

## Verify
Run `cd desktop && ./gradlew checkAll` (compile, unit tests, detekt, spotless, hexGuard) and make it pass before reporting done.

## Releases
PC releases: see `docs/PC_PLAN.md` section 5.

## Git
- One branch per prompt, named like `p00-bootstrap`, `p01-theme-tokens` (desktop: `pc00-bootstrap-desktop`, `pc01-theme-tokens`).
- Small commits with clear messages.
- Never commit directly to `main`, and never push, unless the prompt says so.

## Report
End every prompt with the report format in `docs/PROMPT_STRUCTURE.md` section 5.
Save it to `docs/reports/<prompt-id>_report.md`.
Use exactly the report headings given in the prompt. A report in any other format counts as incomplete.

## Code quality
- Think first: write a short plan (files, functions, reused code) before writing code.
- Write the least code that meets the spec. No dead code, no unused parameters, imports or resources, no speculative abstractions, no copy-paste (extract on the second use).
- Prefer platform and library APIs over custom code. Reuse existing components before adding new ones.
- Keep functions short and single-purpose. Composables take state and lambdas and read state as late as possible (lambda modifiers) to avoid needless recomposition.
- Memoize expensive work (`remember`, `derivedStateOf`). Keep work that belongs in a ViewModel or a pure function out of composition.
- Comments explain why, never what.
- Before reporting, do a cleanup pass: remove anything unused and list what you simplified.
- Animations: only stock Compose, Material, Navigation and Coil animations with default specs. No custom animation frameworks, motion tokens, per-frame color interpolation or animation settings.
- Buttons, chips, FABs, cards and image containers take their shape from NexusTheme.shapes (button, chip, card, poster); use the Nexus* button wrappers, never the Material defaults.
- Every control and piece of information appears once per screen. No duplicate buttons or repeated text.
- Content lists use AddonRepository.observeActive and ContentFilter so Family mode applies everywhere.
