"""Round 2 training on Kaggle: one run of the notebook in training/kaggle.ipynb.

Each run downloads what earlier runs finished from the prerelease distill-work-v2 of the repository, goes on
(teacher labels, then training, then export), uploads each new shard and the checkpoint as it goes, and stops by
itself after 11 hours, before Kaggle's 12-hour limit. Run the notebook again (Save Version) until it says it is done;
the last run uploads the model to the prerelease student-src-v2.

The GitHub token comes from Kaggle's Secrets (Add-ons > Secrets, label GITHUB_TOKEN), never from the notebook's text.
"""
import os
import shutil
import subprocess
import sys

REPO_URL = "https://github.com/HazemMancy/itqan"
SYNC_TAG = "distill-work-v2"
CLIPS = int(os.environ.get("ITQAN_CLIPS", "30000"))
STEPS = int(os.environ.get("ITQAN_STEPS", "24000"))
HOURS = float(os.environ.get("ITQAN_HOURS", "11"))
BASE = "/tmp/itqan-kaggle"
WORK = os.path.join(BASE, "work")
CODE = os.path.join(BASE, "code")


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
    env = dict(os.environ, GITHUB_TOKEN=tok)
    train = os.path.join(CODE, "training")
    run = subprocess.run([sys.executable, "distill.py", "all", "--work", WORK, "--clips", str(CLIPS), "--steps", str(STEPS),
                          "--sync", SYNC_TAG, "--stop-after", str(HOURS)], cwd=train, env=env)
    if run.returncode != 0:
        say("توقف التدريب بخطأ (انظر الرسائل أعلاه). ما تمّ محفوظ في المستودع؛ أرسل لي آخر الرسائل.",
            "Training stopped with an error (see above). What was done is saved in the repository.")
        sys.exit(run.returncode)
    if not os.path.exists(os.path.join(WORK, "export", "student-int8.onnx")):
        say("انتهت هذه الجلسة وحُفظ التقدّم في المستودع. شغّل الدفتر مرة أخرى (Save Version) ليكمل من حيث توقف.",
            "This session is over and the progress is saved. Run the notebook again (Save Version) to go on.")
        return
    subprocess.run([sys.executable, "distill.py", "publish", "--work", WORK], cwd=train, env=env, check=True)
    say("انتهى التدريب ورُفع النموذج إلى student-src-v2. أخبرني لأقارنه بالنموذج الحالي.",
        "Training is done and the model is in student-src-v2.")


if __name__ == "__main__":
    main()
