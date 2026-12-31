# Notes for contributors and coding agents

- Run `./gradlew testDebugUnitTest :app:assembleDebug` before you open a pull request.
- Look and feel: one light theme, Baloo 2 for headings and numbers, Synonym for everything else, and the app's own
  components in `ui/Components.kt`. One main action on a screen, and the shortest words that say it.
- Never rename the keys of saved progress or change how they are encoded: learners would lose their progress.
- No ads, no account. Analytics are anonymous.
- Never commit the Synonym font files, `google-services.json`, signing keys or logs of prompts.
- Word entries follow `wordbank/SPEC.md` and `wordbank/SPEC_LEVELS.md`. `WordBankTest` checks every row.
