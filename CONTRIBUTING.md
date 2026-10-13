# Contributing to Sutoor · المساهمة في سطور

Sutoor is a private project. Changes land through pull requests on `main` and are reviewed by the owner.

## Ground rules
- **Arabic first, every language next.** Every new string goes into all 17 locales (`app/src/main/res/values-*/`); RTL layouts must mirror correctly. `I18nResourcesTest` must stay green.
- **Permissive licences only.** No GPL/AGPL/LGPL code linked into the app. Add every new dependency to [`docs/LICENSES.md`](docs/LICENSES.md) and the in-app credits (`integration/Licences.kt`).
- **$0 running cost, privacy by default.** No ads, no account needed to read, and no book title or content leaves the device unless the user sends it on purpose.
- **Glass design system.** Screens compose the components in `ui/glass/`; see the design notes before adding new UI.
- **A test for every feature.** Unit tests (Robolectric) and, for UI, Roborazzi screenshots in Arabic and English.
- **No secrets in the repo.** Keystores, API tokens, pairing codes and account ids stay out of git.

## Workflow
1. Branch from `main` (`feature/<short-name>`).
2. `gradle :app:testDebugUnitTest :app:assembleDebug` (and `cd backend && npm test` for Worker changes).
3. Open a PR with a short description, screenshots for UI work, and the feature number from the 1.0 plan if there is one.

Commits that only touch the README, docs or `.github/assets/` skip the Android build automatically.
