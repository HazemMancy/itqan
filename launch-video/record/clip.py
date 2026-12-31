"""Puts a text on the emulator's clipboard: clip.py TEXT"""
import sys
from inject import pb, rpc, grpc
rpc.EmulatorControllerStub(grpc.insecure_channel("localhost:8554")).setClipboard(pb.ClipData(text=sys.argv[1]), timeout=10); print("clipboard set")
