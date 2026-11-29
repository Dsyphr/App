# Dsyphr demo screenshots

Marketing screenshots for the repo and website, captured on a 1080x2400 device
and cropped to remove the status bar and system insets.

| File | Screen |
|---|---|
| `home.png` | Home with six conversations |
| `chat.png` | Malayalam contact, translated into Hindi |
| `chat-tamil.png` | Tamil contact, translated into Hindi |
| `languages.png` | Searchable 21-language picker |
| `settings.png` | Account, preferences, legal and danger zone |
| `add-contact.png` | Add a contact by username |
| `login.png` | Google sign-in |
| `onboarding-welcome.png` | First-run welcome and value props |
| `onboarding-age.png` | 18+ and Terms gate, unchecked |
| `onboarding-age-checked.png` | Gate with both confirmations |
| `onboarding-sheet.png` | Onboarding at a glance |
| `onboarding-light.png` | First-run welcome in light mode |
| `contact-sheet.png` | All screens at a glance |

## Demo data

The screenshots use these seeded profiles:

| Profile | Writes in |
|---|---|
| `aarav.sharma` | Hindi (viewer) |
| `priya.nair` | Malayalam |
| `rohan.das` | Bengali |
| `meera.iyer` | Tamil |
| `ananya.rao` | Kannada |
| `kabir.singh` | Punjabi |
| `diya.menon` | Malayalam |

Aarav's profile language is Hindi, so incoming messages are translated into
Hindi on-device and his replies are written in Hindi as well. The profiles were
screenshot fixtures and were removed before the closed beta. 1.0 sign-in is
Google-only; credentials are not published.

## Capturing

1. Sign in as the demo viewer.
2. Capture the screen with `adb exec-out screencap -p`.
3. Crop the status bar (`120px` at 1080x2400) and keep the app canvas.

Screens use the Quiet Signal dark theme from `ui/theme`.
