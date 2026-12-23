"""On Kaggle, after the teacher test: which listening model hears the words best on clean, noisy and phone audio?

Tilawa v3 (the app's listener, full and lite) against Muno459/zipformer_p-quran (streaming, 73 MB), Muno459/
fastconformer-quran (offline, 219 MB in fp16) and the w2v-bert teacher, on the same recitations as listen_test.py:
letters and words heard wrong on single ayahs, ayah timing in whole passages, and the tashkeel check on each one's
timing. The Zipformer and the FastConformer are under the Quran-Lab No-Profit License (free apps only, which Itqan
is) and their Hugging Face pages ask each user to accept their terms: they are tested only when the HF_TOKEN secret
belongs to an account that has accepted them, and skipped (with a note) otherwise. The reports go to teacher-test-v1
as listen-models-*.txt, with listen-models.json naming the listeners tested; a later run tests again only when a
listener that was skipped can now be fetched.

    GITHUB_TOKEN=... HF_TOKEN=... python listen_kaggle.py --work /tmp/w
"""
import argparse
import json
import os
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "training"))
REL = "https://github.com/HazemMancy/itqan/releases/download/"
RAW = "https://raw.githubusercontent.com/HazemMancy/itqan/resources/tilawa/v3/"
TAG = "teacher-test-v1"
TILAWA = {"full": "411d8e8b2767953c456bb0fe1daa937b7de8631f8e88e8fbed647c3b09c4f6b0",
          "lite": "532f6195f75e4801ce4f99797de891debc5dc6bde27d9cfc4d9a8ab87409533a"}
GATED = {"zipformer": "Muno459/zipformer_p-quran", "fastconformer": "Muno459/fastconformer-quran"}


def pip(*pkgs):
    return subprocess.run([sys.executable, "-m", "pip", "install", "-q", *pkgs]).returncode == 0


def has_pip(vpy):
    return os.path.exists(vpy) and subprocess.run([vpy, "-m", "pip", "--version"], capture_output=True).returncode == 0


def make_venv(venv):
    """A separate Python 3.11 environment for NeMo, made with uv. Kaggle's own Python (3.13 by now) has no ensurepip,
    and NeMo's packages are not ready for it, so uv brings its own Python 3.11 with pip seeded in."""
    vpy = os.path.join(venv, "bin", "python")
    if has_pip(vpy):
        return True
    shutil.rmtree(venv, ignore_errors=True)
    if pip("uv") and subprocess.run([sys.executable, "-m", "uv", "venv", "-q", "--python", "3.11", "--seed", venv],
                                    env=dict(os.environ, UV_CACHE_DIR=venv + "-cache")).returncode == 0 and has_pip(vpy):
        return True
    shutil.rmtree(venv, ignore_errors=True)
    print("could not make a Python 3.11 environment for NeMo")
    return False


def vpip(vpy, *args):
    """Packages into the NeMo environment, with uv (much faster than pip for NeMo's long list)."""
    venv = os.path.dirname(os.path.dirname(vpy))
    return subprocess.run([sys.executable, "-m", "uv", "pip", "install", "-q", "--python", vpy, *args],
                          env=dict(os.environ, UV_CACHE_DIR=venv + "-cache")).returncode == 0


# NeMo 3.0 still uses torch.jit.script, which newer torch removed ("torch.jit has no attribute script"), and it needs
# wrapt without listing it: both are pinned here. Checked: this list installs and imports on Python 3.11.
NEMO_PKGS = ["torch==2.8.0", "torchaudio==2.8.0", "nemo_toolkit[asr]", "wrapt", "onnxruntime", "kaldi-native-fbank",
             "sherpa-onnx", "huggingface_hub", "safetensors", "transformers", "soundfile", "librosa", "numpy"]
VERSION = 2  # listen-models.json from before version 2 had the Zipformer's blank in the wrong place: test again


def gated(repo, work, hf):
    """The model's folder, or None (with the reason printed) when it can't be fetched."""
    from huggingface_hub import snapshot_download
    allow = ["*.int8.onnx", "phoneme_units.json", "quran_text2phoneme.json", "LICENSE*", "README.md"] if "zipformer" in repo \
        else ["nemo/*.nemo", "LICENSE*", "README.md", "tokenizer.model", "model_config.yaml"]
    try:
        return snapshot_download(repo, local_dir=os.path.join(work, repo.split("/")[1]), token=hf or None, allow_patterns=allow)
    except Exception as e:  # noqa: BLE001 - gated without access, or no token
        print("%s: not fetched (%s: %s)" % (repo, type(e).__name__, str(e)[:200].replace(hf, "***") if hf else str(e)[:200]))
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    a = ap.parse_args()
    import hashlib
    import distill as D
    token = os.environ["GITHUB_TOKEN"].strip()
    hf = os.environ.get("HF_TOKEN", "").strip()
    os.makedirs(a.work, exist_ok=True)
    sync = D.Sync(TAG, token)
    sync.rel = sync._call("GET", "%s/releases/tags/%s" % (sync.api, TAG))  # made by the teacher test
    have = sync.assets()
    done = []
    full = {"tilawa-full", "tilawa-lite", "zipformer", "fastconformer"}
    if "listen-models.json" in have:
        D._get(have["listen-models.json"]["browser_download_url"], os.path.join(a.work, "done.json"))
        meta = json.load(open(os.path.join(a.work, "done.json"), encoding="utf-8"))
        done = meta.get("listeners", []) if meta.get("version", 1) >= VERSION else []
        if full <= set(done) or not hf:
            print("listening test already done with", done)
            return
    pip("kaldi-native-fbank", "sherpa-onnx")
    specs = []
    for tier, sha in TILAWA.items():
        d = os.path.join(a.work, "tilawa-" + tier)
        os.makedirs(d, exist_ok=True)
        base = RAW + "models/tilawa-v3-%s-c16-l256-int8/1/" % tier
        D._get(base + "model.onnx", os.path.join(d, "model.onnx"))
        D._get(base + "manifest.json", os.path.join(d, "manifest.json"))
        if hashlib.sha256(open(os.path.join(d, "model.onnx"), "rb").read()).hexdigest() != sha:
            sys.exit("Tilawa %s does not match its SHA-256" % tier)
        specs.append("tilawa-%s=%s:%s" % (tier, os.path.join(d, "model.onnx"), os.path.join(d, "manifest.json")))
    z = gated(GATED["zipformer"], a.work, hf)
    if z:
        specs.append("zipformer=" + z)
    # The FastConformer runs with NeMo, which pins its own torch and transformers: the whole listening test then runs in
    # a separate Python environment, so the training after it keeps the packages it was tested with.
    py = sys.executable
    f = gated(GATED["fastconformer"], a.work, hf)
    nemo = f and next((os.path.join(dp, x) for dp, _, fs in os.walk(f) for x in fs if x.endswith(".nemo")), None)
    if f and not nemo:
        print("fastconformer: fetched, but no .nemo file in", f, sorted(os.path.relpath(os.path.join(dp, x), f) for dp, _, fs in os.walk(f) for x in fs)[:20])
    if nemo:
        venv = os.path.join(a.work, "nemo-venv")
        vpy = os.path.join(venv, "bin", "python")
        ok = make_venv(venv)
        ok = ok and vpip(vpy, *NEMO_PKGS)
        ok = ok and subprocess.run([vpy, "-c", "from nemo.collections.asr.models import ASRModel; import onnxruntime, sherpa_onnx, "
                                    "kaldi_native_fbank, transformers, torchaudio"]).returncode == 0
        if ok:
            py = vpy
            specs.append("fastconformer=" + nemo)
        else:
            print("NeMo could not be installed: the FastConformer is left out")
    tt = os.path.join(a.work, "..", "teacher-test", "teacher-test.json")
    if os.path.exists(tt):
        d = json.load(open(tt, encoding="utf-8"))
        if d.get("features"):
            import teacher_w2vbert as W
            folder, _ = W.fetch(os.path.join(a.work, ".."), d["revision"])
            specs.append("w2vbert=%s:%s" % (folder, d["features"]))
    names = [s.split("=", 1)[0] for s in specs]
    if done and set(names) <= set(done):
        print("listening test already done with", done)
        return
    missing = [k for k in GATED if k not in names]  # not fetched, or (FastConformer) NeMo not installed
    if missing:
        print("\n>>> لم أستطع تنزيل %s: اقبل شروطهما في Hugging Face وأضف HF_TOKEN في Secrets ليُختبرا في الجلسة القادمة.\n"
              % " و ".join(missing))
    D._get(REL + "resources-v1/tajweed-v2-int8.onnx", os.path.join(a.work, "hisn.onnx"))
    D._get(REL + "student-v3/student-int8.onnx", os.path.join(a.work, "v3.onnx"))
    D._get(REL + "distill-work-v2/teacher-vocab.json", os.path.join(a.work, "teacher-vocab.json"))
    D._get(RAW + "reference/ref-v3.json", os.path.join(a.work, "ref-v3.json"))
    quran = os.path.join(ROOT, "app", "src", "main", "assets", "quran", "quran-uthmani.txt")
    reports = []
    for v in ("clean", "noise", "phone"):
        rep = os.path.join(a.work, "listen-models-%s.txt" % v)
        args = [py, os.path.join(HERE, "listen_test.py"), "--variant", v, "--ref", os.path.join(a.work, "ref-v3.json"),
                "--quran", quran, "--vocab", os.path.join(a.work, "teacher-vocab.json"),
                "--app", "app-hisn=" + os.path.join(a.work, "hisn.onnx"), "--app", "app-v3=" + os.path.join(a.work, "v3.onnx"),
                "--work", os.path.join(a.work, "w-" + v), "--threads", "4", "--out", rep]
        for s in specs:
            args += ["--listener", s]
        if subprocess.run(args).returncode == 0 and os.path.exists(rep):
            reports.append(rep)
    meta = os.path.join(a.work, "listen-models.json")
    json.dump({"version": VERSION, "listeners": names, "skipped": missing}, open(meta, "w"), indent=1)
    up = sync.rel["upload_url"].split("{")[0]
    have = sync.assets()
    for path in reports + [meta]:
        name = os.path.basename(path)
        if name in have:
            sync._call("DELETE", "%s/releases/assets/%d" % (sync.api, have[name]["id"]))
        with open(path, "rb") as fh:
            sync._call("POST", "%s?name=%s" % (up, name), fh.read(), "application/octet-stream")
    shutil.rmtree(os.path.join(a.work, "nemo-venv"), ignore_errors=True)  # about 10 GB: give the disk back to training
    shutil.rmtree(os.path.join(a.work, "nemo-venv-cache"), ignore_errors=True)
    print("listening test done with", names, "skipped", missing)


if __name__ == "__main__":
    main()
