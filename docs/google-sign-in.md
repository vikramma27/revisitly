# "Continue with Google"

Revisitly works without an account. With Google sign-in, one library is the same on the phone and in the browser. It is kept in a hidden folder of each person's own Google Drive, so it costs nothing and nobody else can read it.

It is set up since 25 December 2026, in a free Google project of its own (`revisitly-518816`, no billing):

- **Drive:** the *Google Drive API* is enabled.
- **Browser:** the key *Revisitly in the browser* knows the address `https://vikramma27.github.io` and the page Google comes back to, `https://vikramma27.github.io/revisitly/app/signed-in.html`. Its public number is in `web/config.json`. There is no secret in the app: it does not need one.
- **Android:** the key *Revisitly on Android* knows the package `com.revisitly.app` and the SHA-1 in `docs/signing-key.txt`. The app does not have to name it; Google recognises the app by its signature.
- **For everybody:** the sign-in is published. It asks for the name, the address and the hidden folder only, which Google counts as not sensitive, so no review is needed. A logo on Google's page would need one, so there is none.

**If the website moves:** add the new address to the browser key at https://console.cloud.google.com/auth/clients?project=revisitly-518816, and to `googleOrigins` in `web/config.json`.

**If the app gets a new signing key or name:** make a new Android key there.

**To switch it off:** empty `googleOrigins` and remove `googleAndroid` in `web/config.json`. The buttons disappear; every library stays on its device.
