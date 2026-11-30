# Release signing

The upload keystore is **not in the repository**. On this machine it lives at:

```
/home/fine/keystores/dsyphr-upload.jks
/home/fine/keystores/dsyphr-upload.password
```

Back both files up somewhere safe offline. Losing the upload key means you cannot
update an already-published app unless Google Play App Signing can reset it.

## Backup checklist

Keep the working copy at `/home/fine/keystores/` with permissions `700` for the
directory and `600` for both files. Then create two independent backups:

1. **Password manager** (Bitwarden, 1Password, Proton Pass, etc.):
   - store the keystore password and alias in a secure note;
   - attach the `.jks` file if the plan supports encrypted file attachments.
2. **Encrypted archive**, stored in two places — for example an encrypted cloud
   drive and an offline USB stick:

   ```bash
   cd /home/fine/keystores
   tar -czf - dsyphr-upload.jks dsyphr-upload.password \
     | gpg --symmetric --cipher-algo AES256 \
         -o dsyphr-release-backup.tar.gz.gpg
   ```

   Use a **different** passphrase for the archive and store it in the password
   manager. Verify the backup with:

   ```bash
   gpg -d dsyphr-release-backup.tar.gz.gpg | tar -tzf -
   ```

Do **not**:

- commit the `.jks` or password to git;
- paste them into chat, email, issue trackers or screenshots;
- upload the raw files to an unencrypted cloud drive;
- rely on GitHub Actions secrets as the only backup — GitHub does not let you
  read a secret value back.

The release workflow already has an encrypted copy of the keystore in
`RELEASE_KEYSTORE_BASE64`, but that is for CI, not for restoring your own
working copy.

## Keystore details

| Field | Value |
|---|---|
| Alias | `dsyphr` |
| Key algorithm | RSA 4096 |
| Validity | 10,000 days |
| Certificate subject | `CN=Animesh Pathak, O=Dsyphr, C=IN` |
| Certificate SHA-256 | `0E:49:D1:44:75:CB:19:3E:1F:0C:4B:22:FC:CD:52:3C:86:5A:D6:8D:43:B5:3F:E0:64:DA:55:A9:83:68:DB:C6` |

Inspect it with:

```bash
keytool -list -v \
  -keystore /path/to/dsyphr-upload.jks \
  -alias dsyphr
```

## GitHub secrets

The **Release** workflow reads these repository secrets:

- `RELEASE_KEYSTORE_BASE64` — base64 of the JKS file
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS` — `dsyphr`
- `RELEASE_KEY_PASSWORD`
- `GOOGLE_SERVICES_JSON` — raw or base64 Firebase Android config
- `GOOGLE_WEB_CLIENT_ID` — web OAuth client ID used for native Google sign-in
  (public, but kept in secrets so release builds use the same value)
- `SUPABASE_ACCESS_TOKEN` — not needed for the app build, but already used by
  the migration workflows

Do not put the keystore, passwords or service-account JSON in the repository.

## Local signed build

Do not paste passwords into shell history. Read them from the password file:

```bash
cd /var/home/fine/gitclones/App
export ANDROID_HOME=/home/fine/Android/Sdk
PW="$(cat /home/fine/keystores/dsyphr-upload.password)"

VERSION_CODE=10011 VERSION_NAME=1.0.11 \
GOOGLE_WEB_CLIENT_ID=<web-client-id>.apps.googleusercontent.com \
RELEASE_KEYSTORE_PATH=/home/fine/keystores/dsyphr-upload.jks \
RELEASE_KEYSTORE_PASSWORD="$PW" \
RELEASE_KEY_ALIAS=dsyphr \
RELEASE_KEY_PASSWORD="$PW" \
./gradlew :app:assembleRelease :app:bundleRelease
```

Outputs:

```
app/build/outputs/apk/release/app-release.apk
app/build/outputs/bundle/release/app-release.aab
```

Verify the APK:

```bash
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

The debug and release APKs use different signing keys, so installing release
over debug requires uninstalling the debug build first.

## Version codes

`versionCode` and `versionName` are read from `VERSION_CODE` / `VERSION_NAME`
(environment or `local.properties`). The release workflow derives a stable code
from a tag:

| Tag | versionName | versionCode |
|---|---|---|
| `v0.9.99` | `0.9.99` | `999` |
| `v1.0.0` | `1.0.0` | `10000` |
| `v1.0.1` | `1.0.1` | `10001` |
| `v1.0.10` | `1.0.10` | `10010` |
| `v1.0.11` | `1.0.11` | `10011` |
| `v1.1.0` | `1.1.0` | `10100` |

Manual runs use the supplied `version_code`; the workflow defaults are
`1.0.11` / `10011`. Never reuse a code for a Play upload.

`v1.0.11` is the current closed beta and is published as a signed APK release.
Play Store submission is not part of this release; the AAB is built and retained
for a later public/store release.

## Release workflow

`.github/workflows/release.yml`:

- runs manually from `main`;
- decodes the Firebase config and keystore from secrets;
- builds a signed full APK and AAB, then a slim update APK without model weights;
- verifies all signatures and that the full APK contains the models;
- generates `latest.json` with both artifacts and the changelog notes;
- writes `SHA256SUMS` for the full APK, slim APK and AAB;
- uploads artifacts and creates a GitHub Release.

`latest.json` is the in-app updater’s source of truth. New installs use the full
`Dsyphr.apk`; existing installs use `Dsyphr-update.apk` only when the device
already has the same model version. Both artifacts use the same `versionCode`
and signing key.

Manual runs default to a **draft** release. Tag pushes publish the release. A
tag push is skipped when that release already has assets, so publishing a draft
does not rebuild or overwrite it.

Play Console upload is not part of the v1.0.11 workflow. The signed APK is the
distribution artifact; the AAB is kept for a future Play submission.
