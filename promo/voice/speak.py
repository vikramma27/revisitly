"""Speaks the lines of the films with a free voice model (Kokoro 82M, Apache 2.0) and listens to them again (Whisper, MIT): so it is known whether each word can be understood, and when it is said.
python speak.py lines.json OUT kokoro.onnx voices.bin"""
import json, re, sys, wave, os
import numpy as np
from kokoro_onnx import Kokoro
from faster_whisper import WhisperModel

films, out, model, voices = json.load(open(sys.argv[1], encoding="utf-8")), sys.argv[2], sys.argv[3], sys.argv[4]
os.makedirs(out, exist_ok=True); say = Kokoro(model, voices); ear = WhisperModel("small.en", device="cpu", compute_type="int8"); told = {}
plain = lambda s: re.sub(r"[^a-z0-9 ]", "", s.lower().replace("-", " ")).split()
for film, f in films.items():
    told[film] = []
    for k, text in enumerate(f["lines"]):
        a, rate = say.create(text, voice=f["voice"], speed=f["speed"], lang="en-gb" if f["voice"][0] == "b" else "en-us"); a = np.asarray(a, dtype=np.float32)
        loud = np.where(np.abs(a) > .012)[0]; a = a[max(0, loud[0] - int(.03 * rate)):loud[-1] + int(.12 * rate)]; a = a / np.abs(a).max() * .89; n = int(.008 * rate); a[:n] *= np.linspace(0, 1, n); a[-n:] *= np.linspace(1, 0, n)
        path = f"{out}/{film}-{k}.wav"
        with wave.open(path, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes((a * 32767).astype("<i2").tobytes())
        parts, _ = ear.transcribe(np.interp(np.arange(0, len(a), rate / 16000), np.arange(len(a)), np.convolve(a, np.ones(2) / 2, "same")).astype(np.float32), word_timestamps=True, language="en", beam_size=5); words = [[w.word.strip(), round(float(w.start), 3), round(float(w.end), 3)] for p in parts for w in p.words]
        heard = " ".join(w[0] for w in words); same = plain(heard) == plain(text); told[film].append({"text": text, "secs": round(len(a) / rate, 3), "words": words, "same": same}); print("ok   " if same else "LISTEN", film, k, f"{len(a) / rate:.2f}s", "|", text, "" if same else f"| heard: {heard}", flush=True)
json.dump(told, open(f"{out}/words.json", "w", encoding="utf-8"), indent=1)
