"""Agent Jones voice-over (ElevenLabs), from the script in :core.

Voiced lines are the spoken beats of each chapter: `j("id", "en", "zh")` (Jones), `h(...)` (the Harness) and `m(...)` (Mara-7) in
core/.../ChapterOne.kt etc. User messages are typed, not voiced, and answers dropped into the reply are read on screen.
Jones has two voices (a, b) chosen by the player; the Harness has one. Each line is recorded TAKES times, every take is
transcribed back (scribe_v1) and the closest, then shortest, is kept. Build trims the ends, levels to -16 LUFS and
writes app/src/main/assets/vo/<id>_<lang>[_<a|b>].ogg, the names Voice.kt looks up.

  python -I tools/vo/vo.py list
  python -I tools/vo/vo.py record [--lang en|zh] [--only id,id] [--redo]
  python -I tools/vo/vo.py build
  python -I tools/vo/vo.py report

Casting: cast.json. Takes: tools/vo/takes/ (git-ignored). Manifest: manifest.json.
The API key is read at run time (el.py) and never printed or written.
"""
import argparse
import difflib
import json
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path.insert(0, str(HERE))
import el  # noqa: E402

sys.stdout.reconfigure(encoding="utf-8")
CORE = ROOT / "core/src/main/kotlin/com/jamesashley/agentjones/core"
ASSETS = ROOT / "app/src/main/assets/vo"
CAST = HERE / "cast.json"
MANIFEST = HERE / "manifest.json"
# What a line is to sound like, where the script's spelling misleads the voice: {"line_id": {"en": "spoken text"}}.
# Captions keep the script; the voice is sent this, and the transcription check compares against this.
SAY = HERE / "say.json"
TAKES = HERE / "takes"
RATE = 24000
TAKES_PER_LINE = 3
TARGET_LUFS = -16.0
CALL = re.compile(r'\b([jhmba])\(\s*"(\w+)",\s*"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\)', re.S)


def lines():
    """[(id, speaker, en, zh)] for every voiced line, in script order."""
    out = []
    for kt in sorted(CORE.glob("Chapter*.kt")):
        src = kt.read_text(encoding="utf-8")
        src = re.sub(r'"\s*\+\s*\n\s*"', "", src)  # joined string literals
        for who, lid, en, zh in CALL.findall(src):
            out.append((lid, {"j": "jones", "h": "harness", "m": "mara", "b": "bureau", "a": "agency"}[who], en.replace('\\"', '"'), zh.replace('\\"', '"')))
    return out


LEGACY = CORE / "Legacy.kt"
PAIR = re.compile(r'"(\w+)" to "((?:[^"\\]|\\.)*)"')


def legacy():
    """{line id: old English} from Legacy.kt: what Jones's voice b still says until it is re-recorded."""
    if not LEGACY.exists():
        return {}
    return {lid: en.replace('\\"', '"') for lid, en in PAIR.findall(LEGACY.read_text(encoding="utf-8"))}


def jobs(lang_filter=None):
    """(file stem, speaker cast key, lang, text) for every take set to record. Jones's voice b keeps its old English
    for the lines in Legacy.kt, so those takes are not seen as changed."""
    old = legacy()
    for lid, who, en, zh in lines():
        for lang, text in (("en", en), ("zh", zh)):
            if lang_filter and lang != lang_filter:
                continue
            if who == "jones":
                for v in "ab":
                    said = old.get(lid, text) if (v == "b" and lang == "en") else text
                    yield f"{lid}_{lang}_{v}", f"jones_{v}", lang, said
            else:
                yield f"{lid}_{lang}", who, lang, text


# ------------------------------------------------------------------ checking a take

def norm_en(s):
    s = s.lower().replace("’", "'")
    s = re.sub(r"[-—–/]", " ", s)
    return [w.strip("'") for w in re.findall(r"[a-z0-9']+", s) if w.strip("'")]


ZH_SAME = {"她": "他", "它": "他", "地": "的", "得": "的", "哪": "那", "嘛": "吗"}


def norm_zh(s):
    from pypinyin import lazy_pinyin
    chars = [ZH_SAME.get(c, c) for c in s if re.match(r"[一-鿿A-Za-z0-9]", c)]
    return lazy_pinyin("".join(chars))


def score(lang, script, heard):
    a, b = (norm_en(script), norm_en(heard)) if lang == "en" else (norm_zh(script), norm_zh(heard))
    sm = difflib.SequenceMatcher(a=a, b=b, autojunk=False)
    diffs = [f"{' '.join(a[i1:i2]) or '-'} -> {' '.join(b[j1:j2]) or '-'}"
             for op, i1, i2, j1, j2 in sm.get_opcodes() if op != "equal" and "".join(a[i1:i2]) != "".join(b[j1:j2])]
    return sm.ratio(), diffs


# ------------------------------------------------------------------ audio

def ff(*args, **kw):
    p = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-loglevel", "error", "-y", *args], capture_output=True, **kw)
    if p.returncode:
        sys.exit(p.stderr.decode(errors="replace") if isinstance(p.stderr, bytes) else p.stderr)


def seconds(path):
    r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(path)],
                       capture_output=True, text=True)
    return float(r.stdout.strip())


def load(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


def save(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=1), encoding="utf-8")


# ------------------------------------------------------------------ commands

def cmd_list(_a):
    n = 0
    for stem, who, lang, text in jobs():
        n += len(text)
        print(f"{stem:28} {who:8} {text}")
    print(f"{n} characters per take set; x{TAKES_PER_LINE} takes")


def cmd_record(a):
    cast = load(CAST, None)
    man = load(MANIFEST, {})
    say = load(SAY, {})
    only = set(a.only.split(",")) if a.only else None
    TAKES.mkdir(exist_ok=True)
    for stem, who, lang, text in jobs(a.lang):
        lid = stem.rsplit("_", 2 if who.startswith("jones") else 1)[0]
        if only and lid not in only and stem not in only:
            continue
        # Voice b still saying an old line (Legacy.kt) keeps its old spoken override, under "en_b".
        key = "en_b" if who == "jones_b" and lang == "en" and "en_b" in say.get(lid, {}) else lang
        spoken = say.get(lid, {}).get(key, text)
        if stem in man and man[stem].get("text") == text and man[stem].get("said", text) == spoken and not a.redo:
            continue
        c = cast[who][lang]
        rows = []
        for n in range(TAKES_PER_LINE):
            seed = 701 + n
            body = {"text": spoken, "model_id": c["model"], "voice_settings": c["settings"], "seed": seed}
            pcm = el.call("POST", f"/v1/text-to-speech/{c['voice_id']}", params={"output_format": f"pcm_{RATE}"},
                          json=body).content
            wav = TAKES / f"{stem}_{n}.wav"
            ff("-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-", str(wav), input=pcm)
            heard = el.stt(wav, lang).get("text", "")
            sc, diffs = score(lang, spoken, heard)
            rows.append({"take": wav.name, "seed": seed, "score": round(sc, 3), "seconds": round(len(pcm) / 2 / RATE, 2),
                         "heard": heard, "diffs": diffs})
            print(f"{stem} take {n}: {sc:.3f} {rows[-1]['seconds']}s | {heard}" + (f"  DIFF {diffs}" if diffs else ""))
        top = max(r["score"] for r in rows)
        best = min((r for r in rows if r["score"] >= top - 0.01), key=lambda r: r["seconds"])
        man[stem] = {"text": text, **({"said": spoken} if spoken != text else {}), "voice": c["voice_name"], "model": c["model"], "chosen": best["take"], "takes": rows}
        save(MANIFEST, man)


def cmd_build(a):
    man = load(MANIFEST, {})
    # Lines cut from the script: drop them from the manifest and the app.
    live = {stem for stem, *_ in jobs()}
    gone = [stem for stem in man if stem not in live]
    for stem in gone:
        del man[stem]
        (ASSETS / f"{stem}.ogg").unlink(missing_ok=True)
    if gone:
        print("pruned", len(gone), gone)
        save(MANIFEST, man)
    ASSETS.mkdir(parents=True, exist_ok=True)
    trim = ("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.08,areverse,"
            "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.15,areverse")
    # Vorbis writes a random stream serial into every file, so re-encoding an unchanged take still changes its bytes,
    # and git stored the whole voice folder again on every commit (found 15 December). Only a file older than its
    # chosen take (or missing) is encoded; --force does them all (after changing the trim or loudness).
    built = 0
    for stem, m in sorted(man.items()):
        src = TAKES / m["chosen"]
        out = ASSETS / f"{stem}.ogg"
        if not a.force and out.exists() and out.stat().st_mtime >= src.stat().st_mtime:
            continue
        built += 1
        ff("-i", str(src), "-af", f"{trim},loudnorm=I={TARGET_LUFS}:TP=-1.5:LRA=11,aresample=24000",
           "-ac", "1", "-c:a", "libvorbis", "-q:a", "4", str(out))
        print(f"{out.name:32} {seconds(out):5.2f}s  {m['text'][:60]}")
    print(f"built {built} of {len(man)}")
    write_levels()
    stale = {p.stem for p in ASSETS.glob("*.ogg")} - set(man)
    for s in sorted(stale):
        print(f"not in manifest (left alone): {s}.ogg")


LEVEL_HZ = 30


def write_levels():
    """assets/vo/levels.json: each file's loudness, LEVEL_HZ values a second, 0-99 (its own loudest = 99), so a
    speaker can pulse with the words (the Harness does)."""
    import numpy as np
    out = {}
    for ogg in sorted(ASSETS.glob("*.ogg")):
        p = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(ogg), "-f", "s16le", "-ac", "1", "-ar", "24000", "-"],
                           capture_output=True)
        y = np.frombuffer(p.stdout, dtype=np.int16).astype(np.float32) / 32768
        hop = 24000 // LEVEL_HZ
        frames = len(y) // hop
        rms = np.sqrt(np.mean(y[: frames * hop].reshape(frames, hop) ** 2, axis=1)) if frames else np.zeros(0)
        top = np.percentile(rms, 98) if frames else 1
        out[ogg.stem] = [int(min(99, 99 * v / max(top, 1e-6))) for v in rms]
    (ASSETS / "levels.json").write_text(json.dumps({"hz": LEVEL_HZ, "levels": out}, separators=(",", ":")), encoding="utf-8")
    print(f"levels.json: {len(out)} files")


def cmd_report(_a):
    man = load(MANIFEST, {})
    missing = [stem for stem, *_ in jobs() if stem not in man]
    bad = []
    for stem, m in sorted(man.items()):
        best = next(r for r in m["takes"] if r["take"] == m["chosen"])
        flag = "" if not best["diffs"] else f"  DIFF {best['diffs']}"
        if best["diffs"]:
            bad.append(stem)
        print(f"{stem:28} {best['score']:.3f} {best['seconds']:5.2f}s{flag}")
    print(f"{len(man)} recorded, {len(missing)} missing {missing[:8]}, {len(bad)} with differences {bad}")


def main():
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("list")
    r = sub.add_parser("record")
    r.add_argument("--lang", choices=["en", "zh"])
    r.add_argument("--only")
    r.add_argument("--redo", action="store_true")
    b = sub.add_parser("build")
    b.add_argument("--force", action="store_true", help="encode every line again, not only changed takes")
    sub.add_parser("report")
    a = p.parse_args()
    {"list": cmd_list, "record": cmd_record, "build": cmd_build, "report": cmd_report}[a.cmd](a)


if __name__ == "__main__":
    main()
