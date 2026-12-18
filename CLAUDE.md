# The Sundered Sea agent guide

Start with the workspace map for ownership and the project handoff for build and world state. Terrain and ore rules live under `mod/src/main/java/sea`. The exporter in `build_world.py` replaces region files. For the current generator use `tools/build_mod.py` and `tools/check_mod.py` as documented in the handoff.

[Repository map](WORKSPACE_MAP.md) · [Plugin conventions](CONVENTIONS.md) · [Map build and deployment history](PROJECT_HANDOFF.md)

- Known bugs and what is still to test live in [TESTING.md](TESTING.md), one GitHub issue per entry. Add an entry when you find a bug or leave something untested, then run `scripts/sync_issues.py` from ucucraft/.github to open its issue.
