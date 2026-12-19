"""Training on Kaggle: one run of the notebook in training/kaggle.ipynb.

Round 5 (now): starts from HisnLabs Tajweed v2 (Apache-2.0), the model the app used from 1.9.0, instead of from our
own round 3 or 4. HisnLabs' model is the same size and shape as ours and learned from real learners' recordings; here it
goes on learning from the full Quran Muaalem teacher on the 50,000 recitations that rounds 3 and 4 labelled (read from
the prerelease distill-work-v2, not labelled again), with round 4's phone and noise audio, half of the clips through a
phone. The checkpoint kept is the one with the best held-out score with clean, harder and phone weighted alike (round 4
weighted the phone twice and lost on noise), and the first score is HisnLabs' own, so the round can only hand on a
model that does better on that check.

The first run of round 5 fetches HisnLabs' files from Hugging Face once (training/hisn_init.py), checks the student made
from them against our copy of HisnLabs' int8 file, and keeps both in the prerelease hisn-src-v1. Each run then
downloads what earlier runs finished, goes on, uploads the checkpoint to distill-work-v3 as it goes, and stops by itself
after 11 hours, before Kaggle's 12-hour limit. Run the notebook again (Save Version) until it says it is done. The
model goes to the prerelease student-src-v5.

The GitHub token comes from Kaggle's Secrets (Add-ons > Secrets, label GITHUB_TOKEN), never from the notebook's text.
"""
import os
import shutil
import subprocess
import sys
import urllib.request

REPO_URL = "https://github.com/HazemMancy/itqan"
SYNC_TAG = os.environ.get("ITQAN_SYNC_TAG", "distill-work-v3")
SHARDS_FROM = os.environ.get("ITQAN_SHARDS_FROM", "distill-work-v2")
CLIPS = int(os.environ.get("ITQAN_CLIPS", "50000"))
STEPS = int(os.environ.get("ITQAN_STEPS", "24000"))
PHASE_START = int(os.environ.get("ITQAN_PHASE_START", "0"))
LR = os.environ.get("ITQAN_LR", "5e-5")
WARMUP = os.environ.get("ITQAN_WARMUP", "500")
EVAL_EVERY = os.environ.get("ITQAN_EVAL_EVERY", "1000")
PHONE_P = os.environ.get("ITQAN_PHONE_P", "0.5")
SCORE = os.environ.get("ITQAN_SCORE_WEIGHTS", "1,1,1")
INIT = os.environ.get("ITQAN_INIT", REPO_URL + "/releases/download/hisn-src-v1/hisn-init.pt")
PUBLISH_TAG = os.environ.get("ITQAN_PUBLISH_TAG", "student-src-v5")
HOURS = float(os.environ.get("ITQAN_HOURS", "11"))
BASE = "/tmp/itqan-kaggle"
WORK = os.path.join(BASE, "work")
CODE = os.path.join(BASE, "code")


def exists(url):
    """True when a release file answers at this address."""
    try:
        req = urllib.request.Request(url, method="HEAD")
        with urllib.request.urlopen(req, timeout=60) as r:
            return r.status == 200
    except Exception:  # noqa: BLE001 - not there (or not reachable)
        return False


def say(ar, en):
    print("\n>>> " + ar + "\n>>> " + en + "\n", flush=True)


def token():
    t = os.environ.get("GITHUB_TOKEN", "")
    if t.strip():
        return t.strip()
    try:
        from kaggle_secrets import UserSecretsClient
        t = UserSecretsClient().get_secret("GITHUB_TOKEN")
    except Exception as e:  # noqa: BLE001 - explained to the reader below
        t = ""
        print("secret error:", e)
    if not t or not t.strip():
        say("لم أجد الرمز. من القائمة Add-ons ثم Secrets أضف سرّاً اسمه GITHUB_TOKEN وفعّله لهذا الدفتر، ثم شغّل من جديد.",
            "No GITHUB_TOKEN secret: add it in Add-ons > Secrets and attach it to this notebook, then run again.")
        sys.exit(1)
    return t.strip()


def main():
    gpu = subprocess.run(["nvidia-smi", "--query-gpu=name,memory.total", "--format=csv,noheader"],
                         capture_output=True, text=True)
    if gpu.returncode != 0 or not gpu.stdout.strip():
        say("لا يوجد كرت شاشة. من Settings ثم Accelerator اختر GPU T4 x2، ثم شغّل من جديد.",
            "No GPU: pick Settings > Accelerator > GPU T4 x2 and run again.")
        sys.exit(1)
    print("GPU:", gpu.stdout.strip())
    tok = token()
    os.makedirs(WORK, exist_ok=True)
    print("free disk: %.0f GB" % (shutil.disk_usage(BASE).free / 1e9))
    shutil.rmtree(CODE, ignore_errors=True)
    try:
        subprocess.run(["git", "clone", "-q", "--depth", "1", REPO_URL, CODE], check=True)
    except subprocess.CalledProcessError:
        say("لم أستطع تنزيل الكود. من Settings فعّل Internet (يحتاج توثيق الهاتف في حسابك على Kaggle)، ثم شغّل من جديد.",
            "Could not reach GitHub: turn on Settings > Internet (needs a phone-verified account) and run again.")
        sys.exit(1)
    subprocess.run([sys.executable, "-m", "pip", "uninstall", "-q", "-y", "gcsfs"], check=False)
    subprocess.run([sys.executable, "-m", "pip", "install", "-q", "transformers>=4.46", "datasets>=2.19,<4",
                    "safetensors", "onnx", "onnxruntime", "huggingface_hub", "soundfile", "librosa"], check=True)
    if not shutil.which("ffmpeg"):  # the phone codecs need it; without it training goes on without them
        subprocess.run("apt-get -qq update && apt-get -qq install -y ffmpeg", shell=True, check=False)
    enc = subprocess.run(["ffmpeg", "-hide_banner", "-encoders"], capture_output=True, text=True).stdout \
        if shutil.which("ffmpeg") else ""
    print("ffmpeg codecs:", ", ".join(c for c in ("libopus", "libopencore_amrnb", "libgsm", "libmp3lame", "aac")
                                       if " %s " % c in enc) or "none")
    env = dict(os.environ, GITHUB_TOKEN=tok)
    train = os.path.join(CODE, "training")
    if INIT.startswith("https://") and not exists(INIT):
        say("أول مرة في الجولة الخامسة: أنزّل ملفات HisnLabs من Hugging Face وأحوّلها لنموذجنا وأتأكد منها.",
            "First run of round 5: fetching HisnLabs' files from Hugging Face, building our student from them, checking it.")
        urllib.request.urlretrieve(REPO_URL + "/releases/download/%s/teacher-vocab.json" % SHARDS_FROM,
                                   os.path.join(WORK, "teacher-vocab.json"))
        made = subprocess.run([sys.executable, "hisn_init.py", "--work", WORK], cwd=train, env=env)
        if made.returncode != 0:
            say("لم يكتمل تجهيز نقطة البداية (انظر الرسائل أعلاه). أرسل لي آخر الرسائل.",
                "Round 5's starting point could not be made (see above).")
            sys.exit(made.returncode)
    run = subprocess.run([sys.executable, "distill.py", "all", "--work", WORK, "--clips", str(CLIPS), "--steps", str(STEPS),
                          "--sync", SYNC_TAG, "--shards-from", SHARDS_FROM, "--init", INIT,
                          "--stop-after", str(HOURS), "--phase-start", str(PHASE_START),
                          "--lr", LR, "--warmup", WARMUP, "--eval-every", EVAL_EVERY, "--phone-p", PHONE_P,
                          "--score-weights", SCORE, "--recipe", "round 5: started from HisnLabs Tajweed v2 (Apache-2.0)"],
                         cwd=train, env=env)
    if run.returncode != 0:
        say("توقف التدريب بخطأ (انظر الرسائل أعلاه). ما تمّ محفوظ في المستودع؛ أرسل لي آخر الرسائل.",
            "Training stopped with an error (see above). What was done is saved in the repository.")
        sys.exit(run.returncode)
    if not os.path.exists(os.path.join(WORK, "export", "student-int8.onnx")):
        say("انتهت هذه الجلسة وحُفظ التقدّم في المستودع. شغّل الدفتر مرة أخرى (Save Version) ليكمل من حيث توقف.",
            "This session is over and the progress is saved. Run the notebook again (Save Version) to go on.")
        return
    subprocess.run([sys.executable, "distill.py", "publish", "--work", WORK, "--publish-tag", PUBLISH_TAG], cwd=train, env=env, check=True)
    say("انتهى التدريب ورُفع النموذج إلى %s. أخبرني لأقارنه بالنموذج الحالي." % PUBLISH_TAG,
        "Training is done and the model is in %s." % PUBLISH_TAG)


if __name__ == "__main__":
    main()
