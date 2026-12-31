# How the Android app updates itself

The app is not in a store. It gets new versions straight from the [releases](https://github.com/vikramma27/revisitly/releases) of this repository.

## For the person who uses it

You find everything under **You, Updates**.

| Choice | What happens |
|---|---|
| Look for updates by itself (on at first) | Once a day the app looks for a new version, and says so once. |
| Install them by itself (off at first) | It fetches new versions and installs them while the app is closed. Android 12 or newer needs no further question; Android 10 and 11 ask each time. |
| Over mobile data too (off at first) | Otherwise it fetches by itself only over Wi-Fi. |
| Look now, Update now | The same by hand, at once. |
| Install this version again | Repairs the app. The library stays. |

The first time, Android asks whether Revisitly may install apps. It uses that only for itself. Versions up to 2.2.0 cannot do any of this yet: from there, 2.3.0 is installed once by hand.

**What stays:** the library, files, kept pages, reminders and settings. Just before an update the app also makes a second copy of the library, and uses it if the first cannot be read afterwards. Whoever removes the app is offered by Android to keep its data; then everything is there after installing it again.

## What is checked

1. `update.json` of the newest release says version, size and checksum. Anything unexpected in it is refused.
2. The file must have exactly that size and that SHA-256 checksum.
3. It must be this app, the version it claims to be, and signed with the same key.
4. Android compares the signature again before it installs.

If the connection breaks off, the download goes on where it stopped.

## How a new version is released

1. Raise `versionCode` and `versionName` in `android/app/build.gradle.kts`, and write `docs/releases/vX.Y.Z.md`. Its points are shown in the app as “What is new”.
2. Push to `main`.
3. [tag.yml](../.github/workflows/tag.yml) sets the tag. [release.yml](../.github/workflows/release.yml) builds and signs the app, puts it over the version before, tries it out on GitHub's phones, and publishes only if everything is right.
4. The app on people's phones finds it within a day.

`update-package.bin` in a release is the same file as `revisitly.apk`. The app fetches it under that name so that updates are not counted as new downloads.
