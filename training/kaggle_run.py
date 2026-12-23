"""Training on Kaggle: one run of the notebook in training/kaggle.ipynb.

Round 5 (now) starts from HisnLabs Tajweed v2 (Apache-2.0), the model the app used from 1.9.0, instead of from our own
round 3 or 4. HisnLabs' model is the same size and shape as ours and learned from real learners' recordings. Round 5
also fixes how the teacher's readings line up with the student's frames (distill.app_target): rounds 2 to 4 squeezed
them into the first half of the time.

1. Teacher test (first run only, about an hour): Quran Muaalem against uabbas79/quran-phoneme-w2v-bert (MIT) on the
   144-clip test (tools/student/teacher_test.py). Then the listening models (Tilawa, Zipformer, FastConformer and
   w2v-bert) on the same recitations (tools/student/listen_kaggle.py; the Zipformer and the FastConformer only with the
   HF_TOKEN secret of a Hugging Face account that accepted their terms). The reports go to the prerelease teacher-test-v1.
2. If w2v-bert won: its readings of the 50,000 recitations of distill-work-v2 go to distill-work-v5, one shard at a time
   (training/teacher_w2vbert.py relabel), and our copy of its files to w2vbert-src-v1. Otherwise the Quran Muaalem
   readings in distill-work-v2 are used as they are.
3. The student made from HisnLabs' files (first time: training/hisn_init.py, kept in hisn-src-v1) goes on learning from
   the winning teacher, with round 4's phone and noise audio, half of the clips through a phone. The checkpoint kept is
   the one with the best held-out score with clean, harder and phone weighted alike, and the first score is HisnLabs'
   own, so the round can only hand on a model that does better on that check. Checkpoints go to distill-work-v3
   (Quran Muaalem) or distill-work-v7 (w2v-bert).

Each run downloads what earlier runs finished, goes on, and stops by itself after 11 hours, before Kaggle's 12-hour
limit. Run the notebook again (Save Version) until it says it is done. The model goes to the prerelease student-src-v5.

The GitHub token comes from Kaggle's Secrets (Add-ons > Secrets, label GITHUB_TOKEN), never from the notebook's text.
"""
import os
import shutil
import json
import subprocess
import sys
import time
import urllib.request

REPO_URL = "https://github.com/HazemMancy/itqan"
SYNC_TAG = os.environ.get("ITQAN_SYNC_TAG", "")          # default: distill-work-v3, or distill-work-v7 with w2v-bert
SHARDS_FROM = os.environ.get("ITQAN_SHARDS_FROM", "")    # default: distill-work-v2, or distill-work-v5 with w2v-bert
TEACHER = os.environ.get("ITQAN_TEACHER", "test")        # test (the teacher test decides), muaalem or w2vbert
CLIPS = int(os.environ.get("ITQAN_CLIPS", "50000"))
STEPS = int(os.environ.get("ITQAN_STEPS", "24000"))
PHASE_START = int(os.environ.get("ITQAN_PHASE_START", "0"))
LR = os.environ.get("ITQAN_LR", "3e-6")
WARMUP = os.environ.get("ITQAN_WARMUP", "1000")
# Round 5b: the teacher's reading as a CTC target only. Round 5's frame-by-frame KL copied the teacher's 40 ms timing onto
# a 20 ms student and took HisnLabs from 13.6 to 59 (held-out, lower is better) in 100 steps of a CPU check; CTC alone kept
# it at 13.6 there. The best held-out checkpoint is still the one exported, so the round can only hand on something better.
KD = os.environ.get("ITQAN_KD", "ctc")
CTC_WEIGHT = os.environ.get("ITQAN_CTC_WEIGHT", "1")
LISTEN = os.environ.get("ITQAN_LISTEN", "0") == "1"      # the listening comparison: done (Tilawa stays), off by default
HEAD_LR_MULT = os.environ.get("ITQAN_HEAD_LR_MULT", "1")   # HisnLabs' head is already trained: no faster head
EVAL_EVERY = os.environ.get("ITQAN_EVAL_EVERY", "500")
PHONE_P = os.environ.get("ITQAN_PHONE_P", "0.5")
SCORE = os.environ.get("ITQAN_SCORE_WEIGHTS", "1,1,1")
INIT = os.environ.get("ITQAN_INIT", REPO_URL + "/releases/download/hisn-src-v1/hisn-init.pt")
PUBLISH_TAG = os.environ.get("ITQAN_PUBLISH_TAG", "student-src-v6")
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


def secret(name):
    """A Kaggle secret, or "" when it isn't there."""
    t = os.environ.get(name, "").strip()
    if t:
        return t
    try:
        from kaggle_secrets import UserSecretsClient
        return (UserSecretsClient().get_secret(name) or "").strip()
    except Exception:  # noqa: BLE001 - not added
        return ""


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


def hf_status():
    """Reads the HF_TOKEN secret once and puts it in the environment, so every step that reaches Hugging Face (the
    teacher, the recitations, the listening models) uses it. Says whether it was found and what it can open; the token
    itself is never printed."""
    hf = secret("HF_TOKEN")
    if not hf:
        say("لم أجد سرّ HF_TOKEN. من Add-ons ثم Secrets علّم على HF_TOKEN لهذا الدفتر (التدريب يكمل بدونه، لكن نموذجي "
            "Zipformer وFastConformer لن يُختبرا).",
            "No HF_TOKEN secret: tick it under Add-ons > Secrets (training goes on without it, the two gated listeners are skipped).")
        return
    os.environ["HF_TOKEN"] = hf
    try:
        from huggingface_hub import HfApi
        api = HfApi(token=hf)
        api.whoami()
        ok = []
        if not hasattr(api, "auth_check"):
            print("HF_TOKEN found and valid", flush=True)
            return
        for repo in ("Muno459/zipformer_p-quran", "Muno459/fastconformer-quran"):
            try:
                api.auth_check(repo)
                ok.append(repo.split("/")[1] + ": yes")
            except Exception:  # noqa: BLE001 - terms not accepted, or no access
                ok.append(repo.split("/")[1] + ": NO (accept its terms on Hugging Face)")
        print("HF_TOKEN found and valid;", "; ".join(ok), flush=True)
    except Exception as e:  # noqa: BLE001 - old huggingface_hub, or the token was revoked
        print("HF_TOKEN found, but Hugging Face did not accept it (%s): make a new one and put it in the secret"
              % type(e).__name__, flush=True)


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
    hf_status()
    if not shutil.which("ffmpeg"):  # the phone codecs need it; without it training goes on without them
        subprocess.run("apt-get -qq update && apt-get -qq install -y ffmpeg", shell=True, check=False)
    enc = subprocess.run(["ffmpeg", "-hide_banner", "-encoders"], capture_output=True, text=True).stdout \
        if shutil.which("ffmpeg") else ""
    print("ffmpeg codecs:", ", ".join(c for c in ("libopus", "libopencore_amrnb", "libgsm", "libmp3lame", "aac")
                                       if " %s " % c in enc) or "none")
    env = dict(os.environ, GITHUB_TOKEN=tok)
    train = os.path.join(CODE, "training")
    started = time.time()
    teacher = TEACHER
    if teacher == "test":
        say("أختبر أولاً نموذج w2v-bert مقابل المعلّم الحالي على المقاطع الـ144 (أول مرة فقط، حوالي ساعة).",
            "First: w2v-bert against Quran Muaalem on the 144 clips (first run only, about an hour).")
        tt = subprocess.run([sys.executable, os.path.join(CODE, "tools", "student", "teacher_test.py"),
                             "--work", os.path.join(WORK, "teacher-test")], cwd=train, env=env)
        if tt.returncode != 0:
            say("لم يكتمل اختبار المعلّم (انظر الرسائل أعلاه). أرسل لي آخر الرسائل.",
                "The teacher test did not finish (see above).")
            sys.exit(tt.returncode)
        teacher = json.load(open(os.path.join(WORK, "teacher-test", "teacher-test.json"), encoding="utf-8"))["winner"]
    # Which listening model hears the words best (Tilawa, Zipformer, FastConformer, w2v-bert): once, about an hour.
    # The Zipformer and the FastConformer need the HF_TOKEN secret of an account that accepted their terms.
    hf = os.environ.get("HF_TOKEN", "")
    lk = None
    if LISTEN:
        say("أقارن نماذج السماع (تلاوة وZipformer وFastConformer وw2v-bert) على نفس المقاطع (مرة واحدة، حوالي ساعة).",
            "Comparing the listening models on the same clips (once, about an hour).")
        lk = subprocess.run([sys.executable, os.path.join(CODE, "tools", "student", "listen_kaggle.py"),
                             "--work", os.path.join(WORK, "listen")], cwd=train, env=dict(env, HF_TOKEN=hf))
        if lk.returncode != 0:
            print("the listening comparison stopped with an error (training goes on)")
    shards_from = SHARDS_FROM or ("distill-work-v5" if teacher == "w2vbert" else "distill-work-v2")
    # distill-work-v6 held the first try (lr 5e-5, head x10, warm-up 500), which took HisnLabs' held-out score from 10.8
    # to 26.4 by step 1000; v7 starts again from HisnLabs with the gentler recipe above.
    sync_tag = SYNC_TAG or ("distill-work-v8" if teacher == "w2vbert" else "distill-work-v3")  # v7: round 5
    say("المعلّم في هذه الجولة: %s." % ("w2v-bert" if teacher == "w2vbert" else "Quran Muaalem"),
        "Round 5's teacher: %s (recitations from %s, checkpoints in %s)." % (teacher, shards_from, sync_tag))
    if teacher == "w2vbert":
        os.makedirs(os.path.join(WORK, "w2v"), exist_ok=True)
        if not os.path.exists(os.path.join(WORK, "w2v", "teacher-test.json")):
            shutil.copy(os.path.join(WORK, "teacher-test", "teacher-test.json"), os.path.join(WORK, "w2v", "teacher-test.json"))
        left = max(0.5, HOURS - (time.time() - started) / 3600)
        rl = subprocess.run([sys.executable, "teacher_w2vbert.py", "relabel", "--work", os.path.join(WORK, "w2v"),
                             "--src-tag", "distill-work-v2", "--dst-tag", shards_from, "--hours", "%.2f" % left],
                            cwd=train, env=env)
        if rl.returncode == 3:
            say("انتهت هذه الجلسة أثناء تجهيز المقاطع بالمعلّم الجديد، وحُفظ ما تمّ. شغّل الدفتر مرة أخرى (Save Version).",
                "This session ended while relabelling; what was done is saved. Run the notebook again (Save Version).")
            return
        if rl.returncode != 0:
            say("توقف تجهيز المقاطع بالمعلّم الجديد بخطأ (انظر الرسائل أعلاه). أرسل لي آخر الرسائل.",
                "Relabelling stopped with an error (see above).")
            sys.exit(rl.returncode)
    if INIT.startswith("https://") and not exists(INIT):
        say("أول مرة في الجولة الخامسة: أنزّل ملفات HisnLabs من Hugging Face وأحوّلها لنموذجنا وأتأكد منها.",
            "First run of round 5: fetching HisnLabs' files from Hugging Face, building our student from them, checking it.")
        urllib.request.urlretrieve(REPO_URL + "/releases/download/%s/teacher-vocab.json" % shards_from,
                                   os.path.join(WORK, "teacher-vocab.json"))
        made = subprocess.run([sys.executable, "hisn_init.py", "--work", WORK], cwd=train, env=env)
        if made.returncode != 0:
            say("لم يكتمل تجهيز نقطة البداية (انظر الرسائل أعلاه). أرسل لي آخر الرسائل.",
                "Round 5's starting point could not be made (see above).")
            sys.exit(made.returncode)
    run = subprocess.run([sys.executable, "distill.py", "all", "--work", WORK, "--clips", str(CLIPS), "--steps", str(STEPS),
                          "--sync", sync_tag, "--shards-from", shards_from, "--init", INIT,
                          "--stop-after", "%.2f" % max(0.5, HOURS - (time.time() - started) / 3600),
                          "--phase-start", str(PHASE_START),
                          "--lr", LR, "--warmup", WARMUP, "--kd", KD, "--ctc-weight", CTC_WEIGHT, "--head-lr-mult", HEAD_LR_MULT, "--eval-every", EVAL_EVERY, "--phone-p", PHONE_P,
                          "--score-weights", SCORE, "--recipe", "round 5b (CTC on the teacher's reading): started from HisnLabs Tajweed v2 (Apache-2.0), teacher %s, teacher frames "
                          "stretched to the student's 20 ms" % ("uabbas79/quran-phoneme-w2v-bert" if teacher == "w2vbert"
                                                                 else "Quran Muaalem")],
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
