# Revisitly

A mobile-first personal learning library built with Expo Router. Save links and learning resources under topics, revisit them later, and prepare the project for Google identity + Google Drive-backed sync.

## Run on Android with Expo Go

```bash
npm install
npx expo start
```

Scan the QR code with Expo Go. This is the recommended development loop. Expo Router supports Android and web from the same project. See the official Expo Router docs: https://docs.expo.dev/versions/latest/sdk/router/

## Run on the web

```bash
npm run web
```

## Deploy the web build to Vercel

Expo documents Vercel as a supported third-party deployment option. This project includes `vercel.json` for a static Expo web export.

```bash
npm run export:web
npx vercel
```

Or connect the Git repository in Vercel and use:

- Build command: `npx expo export --platform web`
- Output directory: `dist`

Reference: https://docs.expo.dev/guides/publishing-websites/

## Google setup

1. Create a Google Cloud project.
2. Enable Google Drive API.
3. Create OAuth credentials for the web and Android clients.
4. Put the web client ID in `.env` as `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID`.
5. Put the Android client ID in `.env` as `EXPO_PUBLIC_GOOGLE_ANDROID_CLIENT_ID`.
6. Configure the correct authorized origins/redirect URIs for your production web URL and Android application.

The intended production storage scope is the narrow Drive application-data scope, not full Drive access. The backend/sync implementation should keep OAuth tokens out of source control and request only the permissions the product actually needs.

## Android release

Expo Go is for development. When the product is ready for distribution, create an Android build using EAS Build or another supported Expo build workflow. The same source remains the product codebase.

## Important

The UI and local data layer in this starter are functional, but Google Drive synchronization is intentionally not faked. Before production, implement OAuth/token exchange and Drive CRUD behind a secure server/API layer, then add deterministic sync/conflict rules.
