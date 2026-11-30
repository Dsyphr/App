# First-run onboarding

Dsyphr uses a two-step first-run flow before the Google sign-in screen. It is
deliberately quiet: no carousel, no auto-advance and no language picker before
the account exists.

## Flow

```mermaid
flowchart LR
  A[Welcome + value props] --> B[18+ and Terms gate]
  B -->|both checked| C[Google sign-in]
  C --> D[Home]
  A -.->|already onboarded| C
```

The gate is shown once per install. It is stored locally in
`OnboardingPreferences`:

- `version` — onboarding copy version
- `age_confirmed` + `age_confirmed_at`
- `terms_accepted` + `terms_version`
- `completed_at`

If the copy or terms version changes, bump the version and the gate is shown
again. A signed-in user goes straight to Home. Signing out later goes to Login,
not back through onboarding.

## Step 1 — Welcome

**Headline:** “Chat across languages. Read in yours.”

**Body:** “Write in the language you know. Every message arrives in the language
you chose — translated on your phone.”

A compact translation card shows Malayalam → Hindi, with one incoming and one
outgoing bubble. Three value rows follow:

- **On-device translation** — messages are translated on your phone, not a server.
- **Your language, your view** — 21 Indic languages plus English, changeable in Settings.
- **Private by design** — no ads, no analytics, no tracking.

Primary action: **Continue**.

## Step 2 — Before you sign in

**Headline:** “Before you sign in”

**Body:** “Dsyphr is a beta for adults. Please confirm you are 18 or older.”

Two unchecked rows inside one card:

1. **I am 18 or older** / “Dsyphr is not intended for children.”
2. **I accept the Terms and Privacy Policy** / “You must accept both to continue.”

Terms and Privacy links sit below the card. The primary action **Continue to
sign in** remains disabled until both are checked. The next screen is the
Google sign-in screen.

The footer note is explicit: “Google verifies your email address. Dsyphr does
not read your Gmail, contacts or files.”

## Design rules

- Quiet Signal canvas in the selected System/Light/Dark appearance; brand violet
  only for the active step and CTA.
- One primary action per screen; no skip that bypasses the age/terms gate.
- No auto-advance, timers or motion that can hide the age/terms text.
- Checkboxes are full-row toggle targets, not just the 20dp box.
- 18+ copy is visible without scrolling on a 1080×2400 device; the screen still
  scrolls for large font sizes and small screens.
- The translation card is built in Compose, so it scales with the type system.
- Step dots are decorative; the screen reader gets the headings and checkbox
  states instead.

## Accessibility

- Two checkbox rows use `toggleable` with `Role.Checkbox`; the checkbox itself
  has `onCheckedChange = null` to avoid duplicate semantics.
- Terms/Privacy are real buttons with 48dp minimum targets.
- Feature icons are decorative (`contentDescription = null`); the title text
  carries the meaning.
- All copy uses `sp`; the layout scrolls and does not clip at large font scales.
- The disabled **Continue to sign in** state is conveyed by both colour and
  enabled semantics.

## Legal note

This is a **self-declaration** gate for the beta, not age verification. It
records acceptance locally. The public legal pages now name the operator, cover
the DPDP basis, grievance officer, retention and deletion, so those are no
longer onboarding todos. Remaining before a broader launch: server-side consent
records/withdrawal handling and counsel sign-off. Those are tracked separately
from the onboarding UI.

## Screenshots

- `docs/design/demo/onboarding-welcome.png`
- `docs/design/demo/onboarding-age.png`
- `docs/design/demo/onboarding-age-checked.png`
- `docs/design/demo/onboarding-sheet.png`
- `docs/design/demo/onboarding-light.png`
