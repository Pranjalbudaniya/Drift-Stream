# Drift Stream Desktop

The PC app (Windows and Linux) of Drift Stream — work in progress.

## Requirements

- JDK 21

## Commands

Run from `desktop/`:

- Run the app: `./gradlew run`
- Run all quality checks and tests: `./gradlew checkAll`
- Build an application image: `./gradlew createDistributable`

Settings are stored in `%APPDATA%\DriftStream\settings\settings.preferences_pb` on Windows and `$XDG_DATA_HOME/drift-stream/settings/settings.preferences_pb` (or `~/.local/share/drift-stream/settings/settings.preferences_pb`) on Linux. Override the base folder with `-Ddrift.data.dir=<path>`.

Windows and Linux installers (`.msi` and `.deb`) are built by GitHub Actions CI (`.github/workflows/desktop-ci.yml`).

## License

`desktop/` is licensed under **GPL-3.0-or-later** (see [LICENSE](LICENSE)) because it will bundle VLC through `vlcj`.
The Android app in the parent directory is unaffected by this license.

## Project notes

Desktop architecture, decisions, and roadmap live in `docs/PC_PLAN.md` (local project memory, not in the repository).
