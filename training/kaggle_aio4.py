"""Kaggle: itqan-aio run 4: one model that listens as it goes (training/aio4.py). If the session ends early, the same cell goes on.
import os
import shutil
import subprocess
import sys

BRANCH, CODE = "claude/itqan-aio4", "/tmp/itqan-aio4"


def main():
    print(">>> itqan-aio: التدريب الرابع، النسخة 1 (موديل واحد بيسمع أول بأول، حفص فقط)", flush=True)
    print(">>> itqan-aio run 4, version 1 (one streaming model, Hafs)", flush=True)
    if subprocess.run(["nvidia-smi"], capture_output=True).returncode != 0:
        sys.exit(">>> لا يوجد GPU. من Settings ثم Accelerator اختر GPU T4 x2 وشغّل من جديد.")
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if not tok:
        sys.exit(">>> لم أجد GITHUB_TOKEN. من Add-ons ثم Secrets علّم عليه لهذا الدفتر وشغّل من جديد.")
    if there("aio-run4", "aio-run4-report.txt"):
        sys.exit(">>> التدريب الرابع خلص قبل كده ونتيجته في الريبو. وقفت عشان ما تتمسحش.")
    shutil.rmtree(CODE, ignore_errors=True)
    subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", BRANCH, "https://github.com/HazemMancy/itqan", CODE], check=True)
    subprocess.run([sys.executable, "-m", "pip", "install", "-q", "transformers>=4.46", "safetensors", "onnx", "onnxruntime",
                    "librosa", "openpyxl", "pyarrow", "soundfile", "huggingface_hub", "av"], check=True)
    py = lambda f, *a: subprocess.run([sys.executable, os.path.join(CODE, "training", f)] + list(a)).returncode
    r = subprocess.run([sys.executable, os.path.join(CODE, "training", "aio4.py"), "--work", "/tmp/aio-work4", "--hours", "8"]).returncode
    if r:
        sys.exit(">>> التدريب وقف. ابعت آخر سطور السجل. لو شغّلت نفس الخلية تاني هيكمّل من آخر حفظ.")


def there(tag, name):
    import urllib.request
    try:
        with urllib.request.urlopen(urllib.request.Request(
                "https://github.com/HazemMancy/itqan/releases/download/%s/%s" % (tag, name), method="GET"), timeout=60) as r:
            return r.status == 200
    except Exception:  # noqa: BLE001 - not there
        return False


if __name__ == "__main__":
    main()
