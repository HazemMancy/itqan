"""Round 5's starting point: HisnLabs Tajweed v2 (Apache-2.0) turned into Itqan's student, run once on Kaggle.

HisnLabs' model is the same network as Itqan's student (the encoder of tarteel-ai/whisper-base-ar-quran with a CTC
phoneme head over the same 43 symbols), plus a riwaya embedding added to every frame and ten more heads. This script:

  1. downloads its files from Hugging Face at the model's current revision (model.safetensors, config.json,
     modeling.py, README.md and any licence file) and records the revision and each file's SHA-256;
  2. builds Itqan's student from it: the encoder as it is, the phoneme head as the student's head, and the Hafs riwaya
     vector (index 0, the one the app passes) added once into the position table, which is exactly where HisnLabs adds
     it, so the student computes the same thing;
  3. checks that student against our own copy of HisnLabs' int8 file (resources-v1, the one the app downloads) on real
     recitations from the held-out shard: their readings must agree;
  4. uploads the original files unchanged, SOURCE.txt and hisn-init.pt to the prerelease hisn-src-v1.

  python hisn_init.py --work /tmp/w      (GITHUB_TOKEN in the environment)
"""
import argparse
import hashlib
import json
import os
import sys
import urllib.request

import numpy as np
import torch

import distill as D

REPO_ID = "HisnLabs/tajweed-v2"
TAG = "hisn-src-v1"
ONNX_URL = "https://github.com/HazemMancy/itqan/releases/download/resources-v1/tajweed-v2-int8.onnx"
ONNX_SHA256 = "79cca1a2fc7ef81e325a3071a5f26cfec69203ef2c63177549065cdc1022c373"
HELD = "https://github.com/HazemMancy/itqan/releases/download/%s/shard-00199.pt" % D.SYNC_TAG


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    a = ap.parse_args()
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if not token:
        sys.exit("GITHUB_TOKEN is needed to upload")
    from huggingface_hub import HfApi, hf_hub_download
    from safetensors.torch import load_file
    src = os.path.join(a.work, "hisn-src")
    os.makedirs(src, exist_ok=True)
    info = HfApi().model_info(REPO_ID)
    names = [s.rfilename for s in info.siblings]
    want = [n for n in ("model.safetensors", "config.json", "modeling.py", "README.md") if n in names]
    want += [n for n in names if n.upper().startswith(("LICENSE", "NOTICE"))]
    if "model.safetensors" not in want:
        sys.exit("HisnLabs' repository has no model.safetensors at %s" % info.sha)
    files = {}
    for n in want:
        files[n] = hf_hub_download(REPO_ID, n, revision=info.sha, local_dir=src)
        D.log("downloaded", n, os.path.getsize(files[n]), "bytes")

    # The student, from HisnLabs' weights.
    sd = load_file(files["model.safetensors"])
    tv = json.load(open(os.path.join(a.work, "teacher-vocab.json"), encoding="utf-8"))
    model, fe = D.load_student(len(tv["vocab"]))
    new = {k: v.float() for k, v in sd.items() if k.startswith("enc.")}
    new["head.weight"], new["head.bias"] = sd["heads.phonemes.weight"].float(), sd["heads.phonemes.bias"].float()
    new["enc.embed_positions.weight"] = new["enc.embed_positions.weight"] + sd["riwaya.weight"][0].float()[None, :]
    model.load_state_dict(new, strict=True)
    model.eval()

    # The check: the student against the int8 file the app uses, on held-out recitations.
    onnx = os.path.join(a.work, "tajweed-v2-int8.onnx")
    if not os.path.exists(onnx):
        urllib.request.urlretrieve(ONNX_URL, onnx)
    if sha(onnx) != ONNX_SHA256:
        sys.exit("our copy of HisnLabs' int8 file has another SHA-256")
    held = os.path.join(a.work, "held-shard.pt")
    if not os.path.exists(held):
        urllib.request.urlretrieve(HELD, held)
    import onnxruntime as ort
    sess = ort.InferenceSession(onnx, providers=["CPUExecutionProvider"])
    agree = total = 0
    with torch.no_grad():
        for it in torch.load(held)[:40]:
            audio = it["audio"].float().numpy() / 32767
            mel = D.app_mel(fe, audio)[None]
            ours = model(mel)[0].argmax(-1).numpy()
            feeds = {}
            for i in sess.get_inputs():
                feeds[i.name] = mel.numpy() if "float" in i.type else np.zeros(1, np.int64 if "int64" in i.type else np.int32)
            theirs = sess.run(None, feeds)[0][0].argmax(-1)
            n = min(len(ours), len(theirs))
            agree += int((ours[:n] == theirs[:n]).sum())
            total += n
    rate = agree / max(1, total)
    D.log("frames where the student and HisnLabs' int8 file pick the same symbol: %.2f%%" % (100 * rate))
    if rate < 0.97:
        sys.exit("the student built from HisnLabs' weights does not match HisnLabs' own file; nothing uploaded")

    out = os.path.join(a.work, "hisn-init.pt")
    torch.save({"model": model.state_dict(), "step": 0, "from": "%s@%s" % (REPO_ID, info.sha)}, out)
    lines = ["HisnLabs Tajweed v2, copied unchanged from https://huggingface.co/%s at revision %s." % (REPO_ID, info.sha),
             "Licence: Apache-2.0 (as the model card states). Copyright HisnLabs.",
             "hisn-init.pt is Itqan's student built from it (encoder, phoneme head, Hafs riwaya vector folded into the",
             "position table) by training/hisn_init.py; it matched HisnLabs' int8 file on %.2f%% of frames." % (100 * rate),
             ""]
    for n, p in sorted(files.items()):
        lines.append("%s  %s  %d bytes" % (sha(p), n, os.path.getsize(p)))
    lines.append("%s  hisn-init.pt  %d bytes" % (sha(out), os.path.getsize(out)))
    open(os.path.join(a.work, "SOURCE.txt"), "w", encoding="utf-8").write("\n".join(lines) + "\n")

    s = D.Sync(TAG, token)
    try:
        s.rel = s._call("GET", "%s/releases/tags/%s" % (s.api, TAG))
    except Exception:  # noqa: BLE001 - not there yet
        body = {"tag_name": TAG, "target_commitish": "main", "prerelease": True,
                "name": "HisnLabs Tajweed v2 (source copy, Apache-2.0)",
                "body": "HisnLabs Tajweed v2 copied unchanged from Hugging Face (see SOURCE.txt for the revision and "
                        "SHA-256 of each file), under its Apache-2.0 licence, and hisn-init.pt, Itqan's student built "
                        "from it as round 5's starting point. Not an app release."}
        s.rel = s._call("POST", s.api + "/releases", json.dumps(body).encode())
    have = s.assets()
    up = s.rel["upload_url"].split("{")[0]
    for n, p in list(files.items()) + [("SOURCE.txt", os.path.join(a.work, "SOURCE.txt")), ("hisn-init.pt", out)]:
        name = os.path.basename(n)
        if name in have:
            continue
        with open(p, "rb") as f:
            s._call("POST", "%s?name=%s" % (up, name), f.read(), "application/octet-stream")
        D.log("uploaded", name, "to", TAG)
    D.log("done: https://github.com/%s/releases/tag/%s" % (D.REPO, TAG))


if __name__ == "__main__":
    main()
