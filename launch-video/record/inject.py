"""Sends a wav file to the emulator's microphone through its own gRPC interface, in real time.  inject.py FILE.wav"""
import glob, os, subprocess, sys, time, wave
sys.path.insert(0, "/tmp/pb")
if not os.path.exists("/tmp/pb/emulator_controller_pb2.py"):
    os.makedirs("/tmp/pb", exist_ok=True); d = os.environ["ANDROID_HOME"] + "/emulator/lib"
    subprocess.run([sys.executable, "-m", "grpc_tools.protoc", "-I" + d, "--python_out=/tmp/pb", "--grpc_python_out=/tmp/pb", "emulator_controller.proto"], check=True)
import grpc, emulator_controller_pb2 as pb, emulator_controller_pb2_grpc as rpc
def packets(path):
    w = wave.open(path); rate, n = w.getframerate(), w.getframerate() // 50
    fmt = pb.AudioFormat(samplingRate=rate, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
    t = time.time(); i = 0
    while True:
        d = w.readframes(n)
        if not d: break
        yield pb.AudioPacket(format=fmt, audio=d); i += 1; time.sleep(max(0, t + i / 50 - time.time()))
if __name__ == "__main__":
    if len(sys.argv) > 1: rpc.EmulatorControllerStub(grpc.insecure_channel("localhost:8554")).injectAudio(packets(sys.argv[1]))
