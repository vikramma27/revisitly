# Google Sign-In + Drive Setup

## Debug / Expo Go certificate fingerprint

A debug keystore is included at `android/debug.keystore`
(password: `android`, alias: `androiddebugkey` — standard Android debug credentials).

Use these when creating the **Android OAuth client ID** in Google Cloud Console
(Application type: Android):

- Package name: `com.revisitly.app`
- SHA-1: `7B:B1:2A:28:3A:35:E1:74:7C:D8:26:A8:3D:D2:E3:8E:DC:47:18:23`
- SHA-256: `BF:F0:37:D8:DF:A4:14:AE:C6:57:99:9A:DD:9D:B1:94:06:DE:56:0C:97:62:C0:5B:F2:F4:DD:EC:92:63:54:DA`

Regenerate or view with:

```bash
keytool -list -v -keystore android/debug.keystore -storepass android -alias androiddebugkey
```

For the production Android build (EAS), also register the release keystore's
SHA-1 on the same Android client ID (`eas credentials` prints it).

## Expo Go testing

While running in Expo Go, the app automatically routes the OAuth redirect
through Expo's auth proxy (`useProxy: true`) and uses the **Web** client ID.
Add the proxy redirect URI shown in the app's Settings screen to the Web
client's "Authorized redirect URIs". The Android client ID (with the SHA-1
above) is used in dev-client/production builds via the `revisitly://` scheme.

## Credentials you need

- Google Cloud project ID
- Web OAuth client ID
- Android OAuth client ID
- Android package name: `com.revisitly.app`
- Android signing certificate fingerprint for the release build
- Production web origin/domain

## APIs

Enable Google Drive API in Google Cloud.

## Principle

Use Google for identity and the user's Google Drive application-data area for Revisitly's durable user-owned data. Avoid requesting full Drive access.

## Production warning

Do not put a Google client secret in Expo client code. Public client IDs are not secrets; confidential token exchange and refresh handling belong on a secure server where required by the chosen OAuth flow.
