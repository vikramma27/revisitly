"""Listens to the finished videos as somebody would who holds a phone: can the words be understood through the music and the paper?
python listen.py lines.json FOLDER"""
import json, re, sys, glob, subprocess, difflib
import numpy as np
from faster_whisper import WhisperModel

lines = json.load(open(sys.argv[1], encoding="utf-8")); ear = WhisperModel("small.en", device="cpu", compute_type="int8"); bad = 0
FIGURES = {"three hundred and sixty five": "365", "four hundred": "400", "nine hundred": "900", "one hundred": "100", "thirty": "30", "day one": "day 1"}  # the ear writes figures
def plain(s):
    s = re.sub(r"[^a-z0-9 ]", "", s.lower().replace("’", "").replace("-", " "))
    for word, figure in FIGURES.items(): s = s.replace(word, figure)
    return s.split()
for path in sorted(glob.glob(sys.argv[2] + "/revisitly-[0-9]*.mp4")):
    film = re.search(r"-\d+-(\w+)\.mp4", path)[1]
    if film not in lines: continue
    pcm = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", "16000", "-f", "s16le", "-"], stdout=subprocess.PIPE, check=True).stdout; a = np.frombuffer(pcm, "<i2").astype(np.float32) / 32768
    heard = " ".join(p.text.strip() for p in ear.transcribe(a, language="en", beam_size=5, condition_on_previous_text=False)[0]); told = " ".join(lines[film]["lines"]); same = difflib.SequenceMatcher(None, plain(told), plain(heard), autojunk=False).ratio(); bad += same < .85
    print(f"{'ok    ' if same >= .85 else 'LISTEN'} {film} {same:.0%}\n   told:  {told}\n   heard: {heard}", flush=True)
print(f"{bad} to listen to again")
