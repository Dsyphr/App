# Dsyphr demo screenshots

Marketing screenshots for the repo and website, captured on a 1080x2400 device
and cropped to remove the status bar and system insets.

| File | Screen |
|---|---|
| `home.png` | Home with six conversations and Hindi previews |
| `chat.png` | Native Malayalam chat translated into Hindi, with View original |
| `chat-tamil.png` | Native Tamil chat translated into Hindi |
| `chat-romanized.png` | Romanized Tamil chat with the “may be less accurate” caveat |
| `languages.png` | Searchable 21-language picker |
| `settings.png` | Account, preferences, updates and diagnostics |
| `settings-legal.png` | Privacy/safety, legal and danger zone |
| `add-contact.png` | Add a contact by username |
| `login.png` | Google sign-in |
| `onboarding-welcome.png` | First-run welcome and value props |
| `onboarding-age.png` | 18+ and Terms gate, unchecked |
| `onboarding-age-checked.png` | Gate with both confirmations |
| `onboarding-sheet.png` | Onboarding at a glance |
| `onboarding-light.png` | First-run welcome in light mode |
| `contact-sheet.png` | Updated screens at a glance |

## Demo build

The Home, chat, settings and add-contact captures use the **`demo` build type**
(`app/src/demo/`). It bypasses Supabase auth and serves seeded local data from
`DemoData.kt`; it never ships in debug or release. The build is signed with the
upload key and uses the same package/version, so it can be installed over a
release build without losing the models already on the phone.

```bash
RELEASE_KEYSTORE_PATH=/path/to/upload.jks \
RELEASE_KEY_ALIAS=dsyphr \
RELEASE_KEYSTORE_PASSWORD="$(cat /path/to/upload.password)" \
RELEASE_KEY_PASSWORD="$(cat /path/to/upload.password)" \
./gradlew :app:assembleDemo -PbundleModels=true \
  -Pit2ModelsDir=/path/to/models

adb install -r app/build/outputs/apk/demo/app-demo.apk
```

The demo viewer is `aarav.sharma` (Hindi). Contacts write Malayalam, Tamil,
Bengali, Kannada and Punjabi. `priya.nair` and `meera.iyer` use native scripts;
`diya.menon` writes romanized Tamil so the category caveat and View original
action are visible. All names, emails and messages are synthetic; no production
account or conversation is used.

## Capturing

1. Set the device to dark mode and launch the demo build.
2. Wait for the first Home translation batch to finish.
3. Capture with `adb exec-out screencap -p`.
4. Crop the status bar (`120px` at 1080x2400) and keep the app canvas:

   ```bash
   magick capture.png -crop 1080x2280+0+120 +repage home.png
   ```

5. Rebuild the contact sheet from the updated files:

   ```bash
   magick montage home.png chat.png chat-tamil.png chat-romanized.png \
     settings.png settings-legal.png languages.png add-contact.png \
     -tile 4x2 -geometry 290x612+10+10 -background '#0b0710' contact-sheet.png
   ```

Screens use the Quiet Signal dark theme from `ui/theme`.
