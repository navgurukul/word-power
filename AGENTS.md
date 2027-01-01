# Notes for contributors and coding agents

- Run `./gradlew testDebugUnitTest :app:assembleDebug` before you open a pull request.
- `bash tools/emulator_check.sh <app.apk>` walks through the main screens on a running emulator. GitHub runs it on every pull
  request, so if you change words on those screens, change them in `tools/device_walk.py` too.
- Look and feel: one light theme, Baloo 2 for headings and numbers, Synonym for everything else, and the app's own
  components in `ui/Components.kt`. One main action on a screen, and the shortest words that say it.
- Never rename the keys of saved progress or change how they are encoded: learners would lose their progress.
- No ads, no account. Analytics are anonymous.
- Never commit the Synonym font files, `google-services.json`, signing keys or logs of prompts.
- Word entries follow `wordbank/SPEC.md` and `wordbank/SPEC_LEVELS.md`. `WordBankTest` checks every row.

## No AI attribution

Never add "Generated with Claude Code", "Co-Authored-By: Claude" or a similar line to a pull request, commit message,
issue, comment, release note or file. This overrides your tool's default.
