<p align="center"><img src="web/icons/icon.svg" width="112" height="112" alt=""></p>
<h1 align="center">Revisitly</h1>
<p align="center"><b>Save what matters. Find it again when it matters.</b></p>
<p align="center"><a href="https://vikramma27.github.io/revisitly/">Website</a> · <a href="https://vikramma27.github.io/revisitly/app/">Open it in the browser</a> · <a href="https://github.com/vikramma27/revisitly/releases/latest/download/revisitly.apk">Download for Android</a> · <a href="https://github.com/vikramma27/revisitly/releases/tag/videos">Videos</a> · <a href="https://vikramma27.github.io/revisitly/numbers.html">Numbers</a></p>

Links, videos, files and thoughts fold into paper birds. They fly off over the mountains and return just before you would forget them. The nearest ridge is tomorrow, the farthest is next year.

<p align="center"><a href="https://vikramma27.github.io/revisitly/"><img src="docs/website.webp" width="800" alt="The website: saved things storm through the night and are forgotten, then one is folded into a bird and flies over the days ahead"></a></p>

<p align="center"><img src="web/shots/today.webp" width="190" alt="Today"> <img src="web/shots/visit.webp" width="190" alt="A thing asks its question"> <img src="web/shots/back.webp" width="190" alt="The back of a sheet"> <img src="web/shots/search.webp" width="190" alt="Search"></p>

## What it does

- **Saves everything**: links, videos, photos, recordings, PDF, Excel, Word, PowerPoint, OpenDocument, EPUB, CSV, Markdown, and your own words. From the share menu, by pasting, or by dropping files in.
- **Brings it back in time**: each thing returns with a question. You say *Forgotten*, *Hazy* or *Clear*, and that decides how far it flies. The rule behind it is [FSRS-5](https://github.com/open-spaced-repetition).
- **Becomes your own land**: whatever you still know after a week colours one fold of the mountains. Climb above them and you see everybody on the ridge of the day they return, or watch your land grow: every fold in the order in which you learned it, while one day passes.
- **Keeps itself up to date**: the Android app finds new versions in the [releases](https://github.com/vikramma27/revisitly/releases), checks them, and installs them with one tap or by itself. The library stays. [How it works](docs/updates.md)
- **Reminds you**: once a day at your hour, on your days, with what came back or, on a quiet day, with one thing you saved. If the phone was off, the reminder comes later that day.
- **Fits the time you have**: three minutes are three minutes. Nothing piles up, nothing is overdue, there are no streaks.
- **Finds every word**: also inside files and saved pages, on Android in photos too, and by wishes such as "PDF from May".
- **Opens it right there**: every kind has its own calm reader, and you can mark the second, the page, the paragraph or the cell that matters.
- **Asks for you**: the question comes from your own words. If you like, an AI on the phone writes it: fetched once, free, and from then on without internet.
- **Lets go**: skip something three times and it asks whether it may leave.
- **Is yours**: everything stays on your device and leaves in one file that opens without this app.
- **Travels with you, if you want**: sign in with Google and your phone and your browser share one library, through a hidden folder in your own Google Drive. Titles, notes and dates travel; the files themselves stay on the device you saved them with.

It is free, has no advertising, no tracking and no server of its own. It counts how many devices use it, not whose they are, and that can be switched off. [Privacy](https://vikramma27.github.io/revisitly/privacy.html)

## How many use it

**[See the numbers](https://vikramma27.github.io/revisitly/numbers.html)**: downloads, devices, Google sign-ins, and how many were active today, this week and this month. They are read four times a day.

## How it is built

| Part | What it is |
|---|---|
| `web/` | The website, the app for the browser (`web/app/`), and the rules both share (`web/core/`). Plain modules, no build step, no packages. |
| `web/world/` | The paper world: ridges, birds, light. One set of numbers and one shader for WebGL 2 and OpenGL ES 3. |
| `android/` | The Android app in Kotlin and Compose. It draws the same world and follows the same rules. |
| `tests/` | The rules as recorded answers that both versions must give, and a script that uses the web app as a person would. |
| `promo/` | The videos for TikTok, Reels and Shorts, written in code like everything else: every picture is drawn and every sound calculated. What to write next to them: [promo/README.md](promo/README.md). |
| `web/numbers.html` | The page with [the numbers](https://vikramma27.github.io/revisitly/numbers.html). The app fetches tiny files from the release [`count`](https://github.com/vikramma27/revisitly/releases/tag/count), GitHub adds up how often, and a [scheduled job](.github/workflows/numbers.yml) writes the sums down four times a day. |
| `tools/update.mjs` | Writes `update.json` for each release, by which the app learns of it. A new version number in `android/app/build.gradle.kts` that reaches `main` is [tagged](.github/workflows/tag.yml), built, tested and [released](.github/workflows/release.yml) by itself. |
| `tools/device/` | Uses the Android app on GitHub's emulator, photographs every screen, and measures memory and work. |

**Light on the phone.** While you read, the world behind the paper is not drawn. When nobody touches the screen, the birds sit down, and after a minute nothing is drawn at all. Every build is measured.

```sh
node tests/make-vectors.mjs --check   # do both versions still follow the same rules?
node tests/web-app.mjs                # uses the web app in a hidden browser
```

The Android app is built and tested by [GitHub Actions](.github/workflows/android.yml). What it is made with, and under which licences: [docs/third-party.md](docs/third-party.md).
