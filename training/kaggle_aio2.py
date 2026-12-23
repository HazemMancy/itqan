"""Kaggle: itqan-aio experiment 1 (training/aio_exp1.py), one session of at most about 6 hours. See training/README.md."""
import os
import shutil
import subprocess
import sys

BRANCH, CODE = "claude/itqan-aio-exp2", "/tmp/itqan-aio2"


def main():
    print(">>> itqan-aio: التشغيل التاني (تدريب أهدى يكمّل على نتيجة الأول، حفص فقط)", flush=True)
    print(">>> itqan-aio experiment 1, run 2 (gentler training, Hafs)", flush=True)
    if subprocess.run(["nvidia-smi"], capture_output=True).returncode != 0:
        sys.exit(">>> لا يوجد GPU. من Settings ثم Accelerator اختر GPU T4 x2 وشغّل من جديد.")
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if not tok:
        sys.exit(">>> لم أجد GITHUB_TOKEN. من Add-ons ثم Secrets علّم عليه لهذا الدفتر وشغّل من جديد.")
    shutil.rmtree(CODE, ignore_errors=True)
    subprocess.run(["git", "clone", "-q", "--depth", "1", "-b", BRANCH, "https://github.com/HazemMancy/itqan", CODE], check=True)
    subprocess.run([sys.executable, "-m", "pip", "install", "-q", "transformers>=4.46", "safetensors", "onnx", "onnxruntime",
                    "librosa"], check=True)
    r = subprocess.run([sys.executable, os.path.join(CODE, "training", "aio_exp1.py"), "--work", "/tmp/aio-work2", "--hours", "5",
                        "--start", "aio-exp1", "--lr", "1e-5", "--tag", "aio-exp1b"])
    if r.returncode:
        sys.exit(">>> التجربة وقفت بخطأ. ابعت آخر سطور السجل.")


if __name__ == "__main__":
    main()
