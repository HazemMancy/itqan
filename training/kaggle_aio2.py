"""Kaggle: itqan-aio run 2, one session of about 7 hours: real people's recordings are prepared (training/aio_real.py, once),
then the training goes on from run 1 (training/aio_exp2.py). See training/README.md."""
import os
import shutil
import subprocess
import sys

BRANCH, CODE = "claude/itqan-aio-exp2", "/tmp/itqan-aio2"


def main():
    print(">>> itqan-aio: التدريب الثاني، النسخة 2 (علامات متراجعة، تسجيلات ناس حقيقية وأنواع غلط أكتر، حفص فقط)", flush=True)
    print(">>> itqan-aio run 2, version 2 (checked labels, real people's recordings, more kinds of mistakes, Hafs)", flush=True)
    if subprocess.run(["nvidia-smi"], capture_output=True).returncode != 0:
        sys.exit(">>> لا يوجد GPU. من Settings ثم Accelerator اختر GPU T4 x2 وشغّل من جديد.")
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if not tok:
        sys.exit(">>> لم أجد GITHUB_TOKEN. من Add-ons ثم Secrets علّم عليه لهذا الدفتر وشغّل من جديد.")
    if there("aio-run2", "aio-run2-report.txt"):
        sys.exit(">>> التدريب الثاني خلص ونتيجته في الريبو. وقفت عشان ما تتمسحش. استخدم خلية التدريب الثالث.")
    shutil.rmtree(CODE, ignore_errors=True)
    subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", BRANCH, "https://github.com/HazemMancy/itqan", CODE], check=True)
    subprocess.run([sys.executable, "-m", "pip", "install", "-q", "transformers>=4.46", "safetensors", "onnx", "onnxruntime",
                    "librosa", "pyarrow", "soundfile", "huggingface_hub"], check=True)
    py = lambda f, *a: subprocess.run([sys.executable, os.path.join(CODE, "training", f)] + list(a)).returncode
    if not there("real-work-v1", "SOURCES.txt"):
        if py("aio_real.py", "--work", "/tmp/aio-real") or not there("real-work-v1", "SOURCES.txt"):
            sys.exit(">>> تجهيز التسجيلات الحقيقية ما كملش، ووقفت قبل التدريب عشان ما نضيعش الجلسة. ابعت السجل.")
        shutil.rmtree("/tmp/aio-real", ignore_errors=True)
    if py("aio_exp2.py", "--work", "/tmp/aio-work2", "--hours", "5"):
        sys.exit(">>> التدريب وقف بخطأ. ابعت آخر سطور السجل.")


def there(tag, name):
    import urllib.request
    try:
        with urllib.request.urlopen(urllib.request.Request(
                "https://github.com/HazemMancy/itqan/releases/download/%s/%s" % (tag, name), method="HEAD"), timeout=60) as r:
            return r.status == 200
    except Exception:  # noqa: BLE001 - not there
        return False


if __name__ == "__main__":
    main()
