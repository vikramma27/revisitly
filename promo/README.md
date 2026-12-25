# Videos to post

Eighteen vertical videos for TikTok, Reels and Shorts (1080 × 1920, 30 pictures a second, sound at the usual loudness), and one wide clip of the front page. They wait on the [Videos page](https://github.com/vikramma27/revisitly/releases/tag/videos). Post them anywhere.

Every one of them is written in code. The files in `films/` say what is to be seen and heard at which second; `stage.js` draws it, one picture after the other; `sound.mjs` calculates every sound. No footage, no stock music, no video editor. `ffmpeg` only packs the pictures into a file. The spoken lines come from Kokoro, a free voice model, and are made on GitHub's machines (`voice/`).

## What to write next to them

Put `vikramma27.github.io/revisitly` into the profile, so that people find it.

| | File | What it is | Words | Tags |
|---|---|---|---|---|
| 1 | `revisitly-01-valley.mp4` | **The valley** · film, narrated | You save things to keep them. Then you never see them again. 🐦 | #productivity #secondbrain #papercraft |
| 2 | `revisitly-02-test.mp4` | **The bird count** · memory test, narrated | Count the red birds. Then tell me where a swift sleeps. 👇 | #memorytest #braintest #didyouknow |
| 3 | `revisitly-03-fold.mp4` | **Fold** · whispered paper sounds | Headphones on. 🎧 | #asmr #origami #satisfying |
| 4 | `revisitly-04-loud.mp4` | **Later is never** · loud and fast | Be honest: how many things are in your “read later”? | #readlater #productivity #relatable |
| 5 | `revisitly-05-zoom.mp4` | **5 4 3 2 1** · one camera move that never stops | Got one minute? Watch to the 1. | #zoom #papercraft #motiondesign |
| 6 | `revisitly-06-demo.mp4` | **That’s the app** · the real app | Bananas are berries. Strawberries are not. My app will ask me tomorrow. 🍌 | #appdemo #study #learnontiktok |
| 7 | `revisitly-07-split.mp4` | **Top and bottom** · split screen | Same links. Same videos. Same notes. Which half are you? | #productivity #secondbrain #beforeandafter |
| 8 | `revisitly-08-rip.mp4` | **Things it will never have** · torn paper | Ads. Streaks. Red numbers. Tracking. A premium plan. Rrrip. | #noads #opensource #indieapp |
| 9 | `revisitly-09-year.mp4` | **One year** · a landscape grows for 365 days | Every colour is one thing you still know. | #memory #learning #timelapse |
| 10 | `revisitly-10-code.mp4` | **There is no picture in this video** · for people who write code | No footage. No pictures. The mountains are math. | #webgl #creativecoding #buildinpublic |
| 11 | `revisitly-11-dough.mp4` | **The bread** · a small story | Record it while you can. ❤️ | #family #bread #storytime |
| 12 | `revisitly-12-link.mp4` | **Hi. I’m a link.** · comedy | POV: you are the link I saved at 2 a.m. | #pov #comedy #animation |
| 13 | `revisitly-13-beat.mp4` | **Sound on** · rhythm made of paper, no speech | Every sound in this is paper. 🔊 | #beat #papercraft #soundon |
| 14 | `revisitly-14-tabs.mp4` | **999** · a pile, then silence, no speech | How many do you have? 👇 | #toomanytabs #relatable #satisfying |
| 15 | `revisitly-15-loop.mp4` | **This video has no end** · perfect loop, no speech | How many times did you watch it? | #loop #satisfying #origami |
| 16 | `revisitly-16-knock.mp4` | **Somebody knocks** · a surprise, no speech | It’s in your phone. 👀 | #waitforit #animation #plottwist |
| 17 | `revisitly-17-quiz.mp4` | **Three questions** · quiz, no speech | Did you get all three? Be honest. 👇 | #quiz #trivia #generalknowledge |
| 18 | `revisitly-18-trailer.mp4` | **Coming back tomorrow** · film trailer, no speech | Rated F, for free. 🍿 | #trailer #parody #animation |
| | `revisitly-front-page.mp4` | The front page from top to bottom, 74 seconds, wide, no sound | | |

TikTok and Instagram ask whether a voice was made by AI. For numbers 1 to 12 the honest answer is yes; both have a switch for it when you post.

## Making them again

```
node promo/look.mjs beat out.jpg     # a sheet of stills
node promo/pack.mjs beat - out       # only the sound
```

Change `render.json` on the branch `promo` and GitHub draws the films named there.
