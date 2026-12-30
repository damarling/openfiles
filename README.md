# Open Files
A small open source Android file manager (Android 8+). Home shortcuts, search, thumbnails, open, share, copy, move, rename, delete, create folders.

## Build
Push to GitHub. The **Build** workflow produces a debug APK under Actions > run > Artifacts.
Locally: open in Android Studio, or run `gradle assembleDebug` (JDK 17, Gradle 8.9, Android SDK 35).

## Release
1. Create a key once. Back it up and never commit it:
   `keytool -genkeypair -v -keystore release.jks -alias openfiles -keyalg RSA -keysize 4096 -validity 10000`
2. In Settings > Secrets and variables > Actions, add:
   - `KEYSTORE_BASE64`: output of `base64 -w0 release.jks` (macOS: `base64 -i release.jks`)
   - `KEYSTORE_PASSWORD`, `KEY_ALIAS` (`openfiles`), `KEY_PASSWORD` (same as the store password by default)
3. `git tag v0.1.0 && git push origin v0.1.0`

The signed APK appears under Releases.

## Notes
Uses "All files access", which Google Play restricts to certain app types. Internal storage only. MIT licensed.
