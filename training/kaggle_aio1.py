"""Kaggle: itqan-aio experiment 1 (training/aio_exp1.py), one session of at most about 6 hours. See training/README.md."""
import os
import shutil
import subprocess
import sys

BRANCH, CODE = "claude/itqan-aio-exp1", "/tmp/itqan-aio1"


def main():
    print(">>> itqan-aio: التجربة 1، النسخة 3 (التنبيه الفوري وسماع تغيير الحركات، حفص فقط)", flush=True)
    print(">>> itqan-aio experiment 1, version 3 (instant alerts, changed harakat, Hafs)", flush=True)
    if subprocess.run(["nvidia-smi"], capture_output=True).returncode != 0:
        sys.exit(">>> لا يوجد GPU. من Settings ثم Accelerator اختر GPU T4 x2 وشغّل من جديد.")
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if not tok:
        sys.exit(">>> لم أجد GITHUB_TOKEN. من Add-ons ثم Secrets علّم عليه لهذا الدفتر وشغّل من جديد.")
    shutil.rmtree(CODE, ignore_errors=True)
    subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", BRANCH, "https://github.com/HazemMancy/itqan", CODE], check=True)
    subprocess.run([sys.executable, "-m", "pip", "install", "-q", "transformers>=4.46", "safetensors", "onnx", "onnxruntime",
                    "librosa"], check=True)
    r = subprocess.run([sys.executable, os.path.join(CODE, "training", "aio_exp1.py"), "--work", "/tmp/aio-work", "--hours", "5"])
    if r.returncode:
        sys.exit(">>> التجربة وقفت بخطأ. ابعت آخر سطور السجل.")


if __name__ == "__main__":
    main()
