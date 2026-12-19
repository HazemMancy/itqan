"""Round 5's first step on Kaggle: is uabbas79/quran-phoneme-w2v-bert a better teacher than Quran Muaalem?

Both full-size teachers (Quran Muaalem in float32, as training/distill.py runs it, and w2v-bert) are put through the same
144-clip test as the app's models (eval.py: 24 ayahs by 6 reciters from cdn.islamic.network, clean, with noise, and as a
phone hears them), with HisnLabs and our v3 model alongside for reference. The same run times the ayahs of whole
passages with w2v-bert as a listener (listen_test.py), to see whether a stronger listener changes the harakat check. w2v-bert becomes round 5's teacher only if, on
all three, it confirms at least as many correct words as Quran Muaalem ("right"), catches planted haraka changes nearly as
well (at most 1 point fewer), and confirms more in total. The reports and teacher-test.json go to the prerelease
teacher-test-v1; a later run reads the decision from there instead of testing again.

    GITHUB_TOKEN=... python teacher_test.py --work /tmp/w
"""
import argparse
import json
import os
import re
import subprocess
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "training"))
REPO = "https://github.com/HazemMancy/itqan/releases/download/"
TAG = "teacher-test-v1"
VARIANTS = ("clean", "noise", "phone")
ROW = re.compile(r"^(\S+)\s+\d+ MB \| false\s+([\d.]+)% \| right\s+([\d.]+)% \| caught\s+([\d.]+)%")


def scores(path):
    out, on = {}, False
    for line in open(path, encoding="utf-8"):
        if line.startswith("SUMMARY"):
            on = True
            continue
        m = ROW.match(line) if on else None
        if m:
            out[m.group(1)] = {"false": float(m.group(2)), "right": float(m.group(3)), "caught": float(m.group(4))}
    return out


def decide(res):
    """True when w2v-bert beats Quran Muaalem by the rule in this file's description."""
    try:
        w = [res[v]["w2vbert"] for v in VARIANTS]
        m = [res[v]["muaalemfp"] for v in VARIANTS]
    except KeyError:
        return False
    return (all(a["right"] >= b["right"] and a["caught"] >= b["caught"] - 1.0 for a, b in zip(w, m))
            and sum(a["right"] for a in w) > sum(b["right"] for b in m))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    a = ap.parse_args()
    import distill as D
    import teacher_w2vbert as W
    token = os.environ["GITHUB_TOKEN"].strip()
    os.makedirs(a.work, exist_ok=True)
    out_json = os.path.join(a.work, "teacher-test.json")
    sync = D.Sync(TAG, token)
    try:
        sync.rel = sync._call("GET", "%s/releases/tags/%s" % (sync.api, TAG))
        have = sync.assets()
    except Exception:  # noqa: BLE001 - not made yet
        have = {}
    if "teacher-test.json" in have:
        D._get(have["teacher-test.json"]["browser_download_url"], out_json)
        d = json.load(open(out_json, encoding="utf-8"))
        print("teacher test already done: winner", d["winner"])
        return
    # The models
    muaalem = D.fetch_teacher(os.path.join(a.work, "muaalem"))
    folder, rev = W.fetch(a.work)
    D._get(REPO + "distill-work-v2/teacher-vocab.json", os.path.join(a.work, "teacher-vocab.json"))
    D._get(REPO + "resources-v1/tajweed-v2-int8.onnx", os.path.join(a.work, "hisn.onnx"))
    D._get(REPO + "student-v3/student-int8.onnx", os.path.join(a.work, "v3.onnx"))
    D._get("https://raw.githubusercontent.com/HazemMancy/itqan/resources/tilawa/v3/reference/ref-v3.json",
           os.path.join(a.work, "ref-v3.json"))
    voc = json.load(open(os.path.join(a.work, "teacher-vocab.json"), encoding="utf-8"))
    # Which input features make w2v-bert read like Quran Muaalem, on 40 recitations of the held-out shard
    import torch
    guard = os.path.join(a.work, "shard-00199.pt")
    D._get(REPO + "distill-work-v2/shard-00199.pt", guard)
    items = torch.load(guard)[:40]
    way, diff = W.pick_way(folder, voc["vocab"], items, "cuda" if torch.cuda.is_available() else "cpu")
    os.remove(guard)
    res, reports = {}, []
    if way is not None:
        quran = os.path.join(ROOT, "app", "src", "main", "assets", "quran", "quran-uthmani.txt")
        for v in VARIANTS:
            clips = os.path.join(a.work, "clips-" + v)
            subprocess.run([sys.executable, os.path.join(HERE, "fetch.py"), "--quran", quran, "--variant", v, "--out", clips],
                           check=True)
            rep = os.path.join(a.work, "teacher-test-%s.txt" % v)
            subprocess.run([sys.executable, os.path.join(HERE, "eval.py"), "--title", v + ":",
                            "--models", "muaalemfp=" + muaalem, "w2vbert=%s:%s" % (folder, way),
                            "app-hisn=" + os.path.join(a.work, "hisn.onnx"), "app-v3=" + os.path.join(a.work, "v3.onnx"),
                            "--vocab", os.path.join(a.work, "teacher-vocab.json"), "--quran", quran,
                            "--clips", clips, "--list", os.path.join(clips, "list.txt"), "--threads", "4", "--out", rep],
                           check=True)
            res[v] = scores(rep)
            reports.append(rep)
            # The listening test with w2v-bert as the listener (Tilawa's part runs on GitHub: listen-test.yml)
            lrep = os.path.join(a.work, "listen-test-w2vbert-%s.txt" % v)
            got = subprocess.run([sys.executable, os.path.join(HERE, "listen_test.py"), "--variant", v,
                                  "--ref", os.path.join(a.work, "ref-v3.json"), "--quran", quran,
                                  "--vocab", os.path.join(a.work, "teacher-vocab.json"),
                                  "--app", "app-hisn=" + os.path.join(a.work, "hisn.onnx"),
                                  "--app", "app-v3=" + os.path.join(a.work, "v3.onnx"),
                                  "--listener", "w2vbert=%s:%s" % (folder, way), "--work", os.path.join(a.work, "listen-" + v),
                                  "--out", lrep])
            if got.returncode == 0 and os.path.exists(lrep):
                reports.append(lrep)
            else:
                print("the listening test with w2v-bert failed on", v, "(the teacher test goes on)")
    win = decide(res)
    d = {"winner": "w2vbert" if win else "muaalem", "revision": rev, "features": way,
         "features_disagreement_with_muaalem": round(diff, 4), "scores": res,
         "rule": "w2v-bert right >= Muaalem right on clean, noise and phone, caught at most 1 point lower on each, "
                 "and right higher in total"}
    json.dump(d, open(out_json, "w", encoding="utf-8"), indent=1)
    print(json.dumps(d, indent=1))
    try:
        sync.rel = sync._call("GET", "%s/releases/tags/%s" % (sync.api, TAG))
    except Exception:  # noqa: BLE001 - not made yet
        body = {"tag_name": TAG, "target_commitish": "main", "prerelease": True,
                "name": "Round 5 teacher test",
                "body": "Quran Muaalem against uabbas79/quran-phoneme-w2v-bert on the 144-clip test "
                        "(tools/student/teacher_test.py). Not an app release."}
        sync.rel = sync._call("POST", sync.api + "/releases", json.dumps(body).encode())
    up = sync.rel["upload_url"].split("{")[0]
    have = sync.assets()
    for path in reports + [out_json]:
        if os.path.basename(path) in have:  # left from a run cut off before the decision went up
            sync._call("DELETE", "%s/releases/assets/%d" % (sync.api, have[os.path.basename(path)]["id"]))  # the decision last: its presence means the test is complete
        with open(path, "rb") as f:
            sync._call("POST", "%s?name=%s" % (up, os.path.basename(path)), f.read(), "application/octet-stream")
    print("teacher test done: winner", d["winner"])


if __name__ == "__main__":
    main()
