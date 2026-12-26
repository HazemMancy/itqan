"""Kaggle: itqan-aio run 4: one model that listens as it goes (training/aio4.py). If the session ends early, the same cell goes on."""
import os
import shutil
import subprocess
import sys

BRANCH, CODE = "claude/itqan-aio4", "/tmp/itqan-aio4"


def main():
    print(">>> itqan-aio: التدريب الرابع، النسخة 1 (موديل واحد بيسمع أول بأول، حفص فقط)", flush=True)
    print(">>> itqan-aio run 4, version 1 (one streaming model, Hafs)", flush=True)
    if not shutil.which("nvidia-smi") or subprocess.run(["nvidia-smi"], capture_output=True).returncode != 0:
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
    r = subprocess.run([sys.executable, os.path.join(CODE, "training", "aio4.py"), "--work", "/tmp/aio-work4", "--hours", "8"]).returncode
    if r:
        sys.exit(">>> التدريب وقف. ابعت آخر سطور السجل. لو شغّلت نفس الخلية تاني هيكمّل من آخر حفظ.")


def there(tag, name):
    """Whether the file is in the release. Only "not found" means no; any other answer is asked again, then stops the cell."""
    import time
    import urllib.error
    import urllib.request
    for _ in range(5):
        try:
            with urllib.request.urlopen("https://github.com/HazemMancy/itqan/releases/download/%s/%s" % (tag, name), timeout=60) as r:
                return r.status == 200
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return False
        except Exception:  # noqa: BLE001 - tried again
            pass
        time.sleep(15)
    sys.exit(">>> مش عارف أوصل للريبو دلوقتي. شغّل الخلية تاني بعد شوية.")


if __name__ == "__main__":
    main()
