"""Keeps what the emulator plays (the app's own alerts), 48 kHz mono, until stopped. Real time: gaps are filled with silence.  listen.py OUT.pcm"""
import sys, time, runpy, signal
sys.argv, out = sys.argv[:1], sys.argv[1]
runpy.run_path(__file__.replace("listen.py", "inject.py"))
import grpc, emulator_controller_pb2 as pb, emulator_controller_pb2_grpc as rpc
signal.signal(signal.SIGTERM, lambda *a: sys.exit(0))
f = open(out, "wb"); t = time.time(); n = 0
try:
    for p in rpc.EmulatorControllerStub(grpc.insecure_channel("localhost:8554")).streamAudio(pb.AudioFormat(samplingRate=48000, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)):
        want = int((time.time() - t) * 48000) * 2 - len(p.audio)
        if want - n > 9600: f.write(b"\0" * (want - n)); n = want
        f.write(p.audio); n += len(p.audio); f.flush()
finally: f.close()
