# AGENTS.md — Dsyphr

This document is the operating policy for AI coding agents working on Dsyphr.
It is deliberately opinionated: follow it unless a human explicitly overrides a
rule for a specific task. When policy and code disagree, stop and surface the
conflict instead of silently choosing one.

Last updated: **30 November 2026**.

---

## 1. What Dsyphr is

Dsyphr is an Android chat app for two people who do not share a first language.
Each person writes in the language they know; messages arrive translated into
the language they chose. Translation runs entirely on the phone with AI4Bharat
IndicTrans2 exported to INT8 ONNX.

The product is a **closed, invite-only, 18+ beta**, distributed as a signed APK.
It is not a public launch and has no Play Store listing.

| Item | Current decision |
|---|---|
| Android package | `io.github.dsyphr` |
| Current release line | `v1.0.x` closed beta |
| Distribution | Signed APK from GitHub Releases |
| Auth | Google OAuth only, consent screen in **Testing** |
| Backend | Supabase Free (Auth, Postgres, RLS, Realtime, Edge Functions) |
| Push | Firebase Cloud Messaging |
| Translation | On-device IndicTrans2 INT8 + IndicXlit INT8 + ONNX Runtime |
| Models | Bundled in the release APK; copied to app storage on first use |
| Age | 18+ gate before sign-in |
| Play Store | Deferred / out of scope |
| SMTP / Resend / domain | Not used; never introduce one for this beta |

---

## 2. Repositories and responsibilities

| Repository | Responsibility |
|---|---|
| [`Dsyphr/App`](https://github.com/Dsyphr/App) | Android app, translation modules, Supabase schema/functions, release pipeline |
| [`Dsyphr/dsyphr.github.io`](https://github.com/Dsyphr/dsyphr.github.io) | Public website, privacy policy, terms, support, deletion and licences |
| [`Dsyphr/.github`](https://github.com/Dsyphr/.github) | Org profile and shared community health files |

`App` is the source of truth for product, security and release policy.
The website must never contradict the app or this file.

---

## 3. Non-negotiable rules

These are release blockers, not suggestions.

### Access and product scope

1. **Keep Google OAuth in Testing.** The test-user list is the only access gate.
   Do not disable Testing, add public signup, or add an alternate auth provider
   without an explicit human decision.
2. **Keep the Email provider disabled.** No passwords, SMTP, Resend, confirmation
   links or sending domain.
3. **Do not turn this into a public launch.** Play Store, public signup, CAPTCHA
   and marketing beyond the current site are deferred.
4. **Keep the 18+ and Terms/Privacy gate** before Google sign-in. Do not persist
   acceptance in a way that bypasses a fresh install’s gate.
5. **Keep the group small.** Access is granted manually by email. Do not publish
   an open download link outside the closed beta without approval.

### Privacy and security

6. **Never send message content to a translation API, analytics service, crash
   reporter or model host.** Translation is local. The models are bundled.
7. **No ads, analytics, trackers, session replay or third-party SDKs** beyond the
   current Supabase, Firebase, Google Identity, AndroidX/Compose and ONNX stack.
8. **Never commit secrets.** This includes `google-services.json`, Supabase secret
   keys, access tokens, keystores, passwords and service-account JSON. The
   Supabase publishable key is public by design; RLS still protects every row.
9. **Preserve RLS and triggers.** Every new table needs RLS, explicit policies and
   grants. User-writable tables need rate limits or other abuse guards.
10. **Server owns identity and time.** `auth.uid()` checks, canonical DM chat IDs,
    server-stamped `created_at`, immutable message identity and English pivot
    rules must not be weakened.
11. **Blocking is one-way and symmetric in effect.** A block hides the pair from
    both Home lists and rejects messages in both directions. Do not change this
    into a soft mute.
12. **Keep encrypted session storage, disabled app-data backup/transfer,
    fail-closed push and private lock-screen notifications.** These were
    deliberate hardening decisions.
13. **Do not log tokens, Authorization headers or message bodies.** PostgREST
    exceptions can contain request headers. Log sanitized messages only.

### Data and migrations

14. **Never edit an applied migration.** Add a new timestamped migration.
15. **Apply migrations from `main` only**, through `supabase-migrate.yml`.
    Never run ad-hoc writes against production data.
16. **Do not delete user data without explicit approval.** Test-fixture cleanup is
    allowed only through a reviewed migration that targets known fixture accounts.
17. **Keep `blocks` and `reports` server-authoritative.** Reports are for manual
    moderation; do not expose them to other users.

### Release and repository governance

18. **Never push directly to `main`.** Both main branches are protected; admins
    are enforced. Use a branch, PR and green required checks.
19. **Do not force-push, delete `main`, or weaken branch protection** to get a
    change through.
20. **Do not change `applicationId` or the upload signing key.** Existing testers
    must be able to update in place.
21. **Never reuse a `versionCode`.** New release = new code.
22. **Do not overwrite a published release.** Ship a patch (`1.0.2`, `1.0.3`, …).
23. **Keep the model bundles in release builds.** The full install APK must be
    self-contained; the downloader is a development fallback, not the beta path.
    Slim update APKs are allowed only for devices that already have the same
    model version.
24. **Preserve third-party notices.** IndicTrans2 and ONNX Runtime are MIT; their
    copyright and permission notices must ship with the app and website.
25. **Keep updates Wi-Fi-first and verified.** Automatic checks, prompts and
    downloads are Wi-Fi-only by default. Users may opt into mobile data. Every
    update must pass SHA-256 and signer verification before Android’s installer.
26. **Do not attempt silent installs.** They are not available to sideloaded
    consumer apps; the user must confirm the install. Do not add root/MDM
    requirements or Play-policy workarounds.

---

## 4. Architecture map

### Android modules

| Module | Contents |
|---|---|
| `:app` | Compose UI, navigation, view models, repositories, FCM, Supabase client |
| `:translation-core` | Tokenizer, preprocessor, IndicXlit engine, ONNX engine, downloader, integrity checks, tokenizer assets |
| `:translation-android` | Manifest parsing, bundled-model install, Xlit assets, model state, `IndicTranslationManager` |

Important paths:

- `app/src/main/java/io/github/dsyphr/ui/chat/ChatViewModel.kt` — chat state,
  sending, translation, block/report.
- `app/src/main/java/io/github/dsyphr/ui/chat/MessageSource.kt` — romanized
  source classification for the translation caveat.
- `app/src/main/java/io/github/dsyphr/screens/chat/ChatScreen.kt` — chat UI,
  empty state, overflow menu and dialogs.
- `app/src/main/java/io/github/dsyphr/screens/home/SettingsScreen.kt` — profile,
  appearance, privacy/safety, legal and deletion.
- `app/src/main/java/io/github/dsyphr/data/repo/ChatRepository.kt` —
  `ensureChat`, messages, send, read receipts, Realtime.
- `app/src/main/java/io/github/dsyphr/data/repo/SafetyRepository.kt` —
  block/report/blocklist.
- `app/src/main/java/io/github/dsyphr/update/` — release manifest, download,
  verification, installer hand-off and post-update changelog.
- `translation-android/src/main/assets/it2/manifest.json` — model URLs, sizes and
  SHA-256 for both directions.
- `translation-core/src/main/resources/it2/` — tokenizer assets and bundled
  third-party notices.
- `translation-core/src/main/resources/xlit/` — English keep-lists for the
  romanized-input gate.
- `translation-android/src/main/assets/xlit/` — IndicXlit INT8 assets and
  `manifest.json`.
- `supabase/migrations/` — schema, RLS, guards and cleanup migrations.
- `supabase/functions/` — `delete-account` and `send-push`.
- `.github/workflows/` — translation CI, quality/CodeQL, release, migrations,
  auth config and limits.

### Backend data model

Main tables: `profiles`, `contacts`, `chats`, `messages`, `device_tokens`,
`blocks`, `reports`.

Key invariants:

- DM chat ID = `least(user_a, user_b) || '_' || greatest(user_a, user_b)`.
- A `chats` row must exist before a message can be inserted.
- `messages.sender_id = auth.uid()` and `chat_id` is one of the caller’s chats.
- `created_at` is set by the server; message body/identity are immutable.
- Only the sender may write `eng_body`; chat members may set `read_at`.
- Blocked pairs cannot read each other’s chats or insert messages.

### Translation flow

1. Home/Chat asks `TranslationProvider.translate()` or
   `translateBatchWithConfidence()`.
2. `IndicTranslationManager.translateInternal()` transliterates romanized Indic
   input with the bundled IndicXlit INT8 model before the MT call.
3. `IndicTranslationManager.engineFor()` calls `ModelRepository.ensure()`.
4. If the direction is not installed, the app copies the bundled files into
   `filesDir/it2-models/<direction>/`, verifies size + SHA-256, then loads ONNX.
5. Development builds without bundled assets fall back to `ModelDownloader`
   (HTTPS, redirects, range resume, `.part`, SHA-256, atomic rename).
6. Indic↔Indic pivots through English. English users need no model.
7. Decoder log-probability/margin is diagnostics only; it must not be used as a
   user-facing confidence badge.

The release APK contains both directions. Do not reintroduce a mandatory
first-run download.

---

## 5. UI and design policy

- Design language: **Quiet Signal** — near-black canvas, violet/fuchsia brand,
  coral signal color, restrained type, crisp surfaces.
- Themes: **System / Light / Dark**, default System. System bars follow.
- Use `DsyphrColors`, `DsyphrSpacing`, `DsyphrShapes`, `DsyphrTypography` and the
  shared components in `ui/components/`; do not hardcode random colors.
- Prefer a composed empty state over a bare text label.
- Chat must respect IME insets, keep the composer reachable and preserve message
  semantics for TalkBack.
- Icon-only controls need content descriptions. Do not convey state by colour
  alone. Keep AA contrast.
- New user-visible copy should go through `strings.xml` where practical. Do not
  mass-refactor existing hardcoded strings unless the task is explicitly about
  localization.
- Do not add Material dialogs that visually break Quiet Signal; use
  `DsyphrDialog` / `DsyphrBottomSheet`.
- Preserve the 18+ gate, legal links and access-request copy.
- Keep **View original** / **View translation** on received translations, and
  the romanized-source caveat on translations from romanized text.
- Screenshots for UI changes belong in `docs/design/demo/`; recapture them when
  the affected screen changes.

---

## 6. Translation, models and attribution

- Model family: AI4Bharat IndicTrans2 200M distilled and IndicXlit v1.0, both
  INT8 ONNX, via ONNX Runtime Android.
- Release assets: `assets/it2/indic-en/` and `assets/it2/en-indic/`, five files
  each, about 516 MB total, plus the ~13 MB IndicXlit bundle in
  `assets/xlit/`.
- The bundled manifest is the source of truth for file names, sizes and hashes.
  Any model change requires updated export output, manifest hashes and release
  verification.
- Release builds use `-PbundleModels=true -Pit2ModelsDir=...`; CI downloads the
  bundles and runs `tools/verify_model_bundles.py` before building.
- Do not commit model weights to git (files exceed GitHub’s 100 MB limit). Use
  the export/download pipeline.
- Keep `ATTRIBUTION.txt` and `THIRD_PARTY_NOTICES.txt` in the packaged assets.
- The public licences page is `/licenses/`; it must contain the full MIT notices
  for AI4Bharat IndicTrans2, AI4Bharat IndicXlit and ONNX Runtime, plus the
  wordfreq CC BY-SA 4.0 attribution.
- Model download fallback exists only for development builds. It must keep
  SHA-256 verification and HTTPS.
- Slim update APKs are built without weights and are only offered when
  `hasInstalledModels()` is true and the manifest `modelVersion` matches.
- Do not claim cloud translation, “AI magic” or flawless accuracy. Translation
  is automated and can make mistakes.

---

## 7. Database and migration policy

- Create `supabase/migrations/YYYYMMDDHHMMSS_description.sql`.
- Make migrations idempotent where practical (`if not exists`, `create or
  replace`, `drop ... if exists`).
- Enable RLS on every new public table and add policies + grants in the same
  migration.
- Add indexes for new query patterns, especially `sender_id`, `created_at` and
  foreign keys used by RLS.
- Add guards for user-writable tables: message/report rate limits, immutable
  identity fields, block checks.
- Do not edit or delete old migrations; the tracker will not replay them.
- Run the migration workflow from `main`, then verify the resulting schema and
  test the affected flow on a device.
- Seed/test data must never include real users or real messages.
- Deletion must cascade cleanly through profiles, contacts, chats, messages,
  blocks, reports and device tokens.

---

## 8. Security and privacy policy

- Supabase publishable key may ship. Supabase secret/service-role keys must only
  exist in Edge Function secrets or CI secrets.
- Google OAuth is the only auth path. The web client ID is public; the Android
  OAuth client must match the release signing SHA-1.
- Sessions are stored encrypted; do not switch to plain SharedPreferences.
- App data backup and device transfer stay disabled.
- Push delivery must fail closed when authorization is missing. Lock-screen
  notifications stay private (no message text by default).
- Never log message content, tokens or personal data.
- Treat reports and blocklists as sensitive. Only the reporter sees their report;
  the service role may read reports for moderation.
- Do not add a feature that lets one user enumerate another user’s contacts,
  blocks, reports or messages.
- If a security issue is found, do not open a public issue with exploit details;
  follow `SECURITY.md`.

---

## 9. Testing and quality gates

Required before merge:

```bash
./gradlew spotlessCheck
./gradlew :app:lintDebug
./gradlew :app:testDebugUnitTest
./gradlew :translation-core:test
./gradlew :translation-android:testDebugUnitTest
```

For release changes, also build with models:

```bash
IT2_MODEL_DIR=/path/to/models ./gradlew :app:assembleRelease \
  -PbundleModels=true -Pit2ModelsDir=/path/to/models
```

CI:

- `translation-ci.yml` — tokenizer/preprocessor, translation-android and app
  tests, debug APK. Docs-only changes skip the build; `feat/**` pushes do not
  duplicate the PR run.
- `quality.yml` — Spotless/ktlint, Android Lint, migration replay lint and a
  Python compile check. Docs-only changes skip the Gradle jobs.
- `onnx-parity.yml` — manual real ONNX parity run with cached INT8 bundles.
- CodeQL default setup — required on `main`. Keep Kotlin below the extractor’s
  supported ceiling (currently `< 2.4.30`); the Kotlin group is pinned in
  `dependabot.yml` until the bundled CodeQL CLI supports a newer version.
- `release.yml` — signed APK/AAB, model verification, checksums, GitHub release.
- Website: `npm run lint` for HTML/CSS plus lychee links/fragments.

Rules:

- Add tests for behaviour changes, especially chat creation, translation and
  safety flows.
- Do not delete or weaken tests to make CI pass.
- New user-facing behaviour needs a CHANGELOG entry.
- Required checks on `main`: **Build app + translation modules**, **Spotless
  style**, **Android Lint**, **Migration replay lint**, **CodeQL** and
  **Analyze (java-kotlin)**. All must pass before merge; never use `--admin` to
  bypass. The aggregate `CodeQL` check can report `NEUTRAL` when a language job
  fails, so the Kotlin analysis is required explicitly.
- After merging, delete the branch.

---

## 10. Branch, commit and PR policy

- Branch from `main`; use `feat/`, `fix/`, `chore/`, `docs/`, `ci/`.
- Conventional commits: `feat(chat): ...`, `fix(auth): ...`, `docs(site): ...`.
- One concern per PR; keep mechanical formatting separate from behaviour changes
  where possible.
- Update `CHANGELOG.md` for user-visible changes.
- Include device testing notes and screenshots for UI changes.
- Resolve review conversations before merge.
- Do not commit generated build outputs, `node_modules`, `local.properties`,
  model weights or screenshots that expose real conversations.
- Do not leave temporary debug workflows, diagnostic branches or test accounts
  behind. Delete them after use.
- `main` protection on all three repos requires a PR, required checks,
  conversation resolution, and blocks force pushes/deletions. Admins are enforced.

---

## 11. Release policy

Version scheme: `versionCode = major × 10000 + minor × 100 + patch`.

| Release | versionName | versionCode |
|---|---|---|
| `v0.9.99` | `0.9.99` | `999` |
| `v1.0.0` | `1.0.0` | `10000` |
| `v1.0.1` | `1.0.1` | `10001` |
| `v1.0.2` | `1.0.2` | `10002` |
| `v1.0.3` | `1.0.3` | `10003` |
| `v1.0.4` | `1.0.4` | `10004` |
| `v1.0.5` | `1.0.5` | `10005` |
| `v1.0.6` | `1.0.6` | `10006` |
| `v1.0.7` | `1.0.7` | `10007` |
| `v1.0.8` | `1.0.8` | `10008` |
| `v1.0.9` | `1.0.9` | `10009` |
| `v1.0.10` | `1.0.10` | `10010` |
| `v1.0.11` | `1.0.11` | `10011` |

Process:

1. Merge the release PR with version defaults, CHANGELOG and docs.
2. Run **Release** from `main` with the version name/code and `draft=true`.
3. Wait for the signed build, model verification and checksums.
4. Download the assets, verify `SHA256SUMS`, `versionCode`, `versionName`, ABI
   list and upload-key certificate. Confirm both model directions are in the APK.
5. Edit the draft: title, hotfix/feature notes, `--prerelease` as appropriate.
6. Publish with `--draft=false --latest` when approved.
7. Verify `releases/latest/download/Dsyphr.apk` and `SHA256SUMS`.
8. Update repo descriptions/topics and the site if the release changes copy.

Never publish a draft that has not been verified. Never reuse a version code.

### In-app updates

Releases publish a full APK (`Dsyphr.apk`) for new installs and a slim update
APK (`Dsyphr-update.apk`) for devices that already have the models. The release
workflow builds both with the same `versionCode`, verifies the model assets, and
generates `latest.json`.

The app checks:
`https://github.com/Dsyphr/App/releases/latest/download/latest.json` with a
cache-busting query, because GitHub caches the latest-release redirect.

Rules:

- Checks are throttled to once per 24 hours and are Wi-Fi-only by default. The
  **Settings → Updates** switch may allow mobile data.
- Do not prompt on mobile data while Wi-Fi-only is on.
- Choose the slim artifact only when the local model manifest version matches
  `modelVersion`; otherwise use the full APK.
- Verify SHA-256 and the APK certificate against the installed app before
  opening the installer.
- Never attempt a silent install. Android requires user confirmation; the app
  may need to open “Install unknown apps” settings first.
- Store the downloaded update in app-private external storage and expose it
  through the declared `FileProvider`.
- Before opening the installer, store the release notes for the new version so
  the first launch after the update can show a **What’s new** prompt.
- If Play Store distribution is added later, remove the self-updater from the
  Play build and use Play In-App Updates instead.

The release workflow is manual-only; publishing a draft does not trigger a
second build. Its guard skips a manual run if that release already has assets, so
custom notes are not overwritten.

Signing secrets live in GitHub Actions. The release certificate SHA-256 is
`0e49d14475cb193e1f0c4b22fccd523c865ad68d43b53fe064da55a98368dbc6`; the
registered OAuth SHA-1 ends in `...DD:D5:9B:E7`. Do not rotate either without a
coordinated auth/release change.

---

## 12. Legal and compliance policy

- Minimum age: **18**. The gate must remain before sign-in.
- The app and site must agree on Google-only sign-in, closed beta, model
  bundling, deletion behaviour, retention and processor list.
- Privacy policy and terms live in `dsyphr.github.io`; keep their dates current
  when behaviour changes.
- DPDP: name the operator, provide a grievance contact, acknowledge grievances
  within 24 hours and aim to resolve within 15 days.
- Account deletion: in-app and web paths must both work and describe the same
  deletion/cascade semantics.
- If a processor is removed (for example, model downloads), remove it from the
  privacy processor table and international-transfer wording.
- Keep the full AI4Bharat IndicTrans2 and ONNX Runtime MIT notices in the app
  assets and on `/licenses/`.
- Do not make legal claims that the code cannot support (for example, E2EE before
  it ships).

---

## 13. Documentation policy

- Source of truth: code, migrations, `README.md`, `CHANGELOG.md`,
  `THIRD_PARTY_NOTICES.md`, `RELEASE_SIGNING.md`, `docs/` and the website legal
  pages.
- Delete scratch/planning documents once their content is captured in a durable
  doc. Do not leave stale checklists, draft placeholders or unrelated one-off
  notes in the repo.
- When a behaviour changes, update all of: README, CHANGELOG, affected docs,
  website copy, privacy/terms if data handling changes, and this file if policy
  changes.
- Do not add a new document if an existing one is the right home.
- Keep the website free of stale feature claims, dead download links and old
  version numbers.

---

## 14. Current future work

These are planned, not shipped. Do not describe them as available.

1. **End-to-end encryption** — target `1.0.99`, launch `1.1.0`. The accepted
   design is in [docs/e2ee.md](docs/e2ee.md): libsignal/AGPL, one device, wipe
   old history, metadata unchanged and selected report excerpts. Implement the
   design before making any E2EE claim.
2. **On-device voice translation** — ASR + TTS, keeping audio and text on the
   phone. No cloud speech API.
3. Play Store listing and AAB submission.
4. Play Integrity-gated signup if abuse appears.
5. Santali (Ol Chiki) transliteration.
6. Date dividers and a full TalkBack/font-scale pass.
7. Screenshot/UI regression tests.
8. Richer full-history search.

When starting one of these, write a short design note first. E2EE and voice
changes are not “just another feature”; they affect the security and privacy
claims in the legal pages and must not be half-shipped.

---

## 15. Definition of done

A change is done only when:

- The behaviour is implemented and tested.
- Formatting, lint, unit tests and CodeQL pass.
- No secrets or personal data are in the diff.
- RLS/guards are updated if data access changed.
- Docs, CHANGELOG, legal pages and licences are consistent.
- The relevant device flow has been exercised, or the lack of device testing is
  stated explicitly.
- Branches are merged and deleted; temporary workflows/accounts are cleaned up.
- The release process (if applicable) produces a verified, signed artifact.

If any of these cannot be met, stop and ask rather than quietly shipping a
partial change.
