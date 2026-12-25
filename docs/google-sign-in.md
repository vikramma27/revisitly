# Switching on "Continue with Google"

Revisitly works without an account. With Google sign-in, one library is the same on the phone and in the browser. It is kept in a hidden folder of each person's own Google Drive, so it costs nothing and nobody else can read it. The button stays hidden until these steps are done once. They take about five minutes, in the Google project that the old version already uses.

1. **Drive:** open https://console.cloud.google.com/apis/library/drive.googleapis.com and press *Enable*.
2. **Browser:** open https://console.cloud.google.com/apis/credentials, choose the existing *Web client*, and add
   - under *Authorised JavaScript origins*: `https://vikramma27.github.io`
   - under *Authorised redirect URIs*: `https://vikramma27.github.io/revisitly/app/signed-in.html`
3. **Android:** on the same page press *Create credentials → OAuth client ID → Android*. Package name: `com.revisitly.app`. SHA-1: the line in `docs/signing-key.txt`.
4. **For everybody:** open https://console.cloud.google.com/auth/audience and press *Publish app*. Only the hidden folder is asked for, which Google does not count as sensitive, so no review is needed.
5. In `web/config.json`, add `"https://vikramma27.github.io"` to `googleOrigins` and a line `"googleAndroid": true`, and push. The button appears in both.
