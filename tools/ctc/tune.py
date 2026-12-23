#!/usr/bin/env python3
"""How ONNX Runtime should be set up to read fastest on an ARM CPU, with the readings spaced as the
app's are (one every 0.3 s while the reciter speaks: the cores rest in between):
tune.py <model.onnx> <clip.wav>

By utterance length: threads 1 to 4, idle workers sleeping, spinning, or spinning a millisecond at most
(session.intra_op.allow_spinning, spin_duration_us, force_spinning_stop). Each
is read 9 times (the first left out): median and best, the model alone (the features apart). The
text read is compared between set-ups: none may change it.
"""
import statistics, sys, time, wave
import numpy as np
import onnxruntime as ort

model, clip = sys.argv[1], sys.argv[2]
print("onnxruntime", ort.__version__, flush=True)


def slaney():
    lin, step = 200.0 / 3, np.log(6.4) / 27
    mel = lambda hz: 15 + np.log(hz / 1000) / step if hz >= 1000 else hz / lin
    hz = lambda m: 1000 * np.exp(step * (m - 15)) if m >= 15 else m * lin
    top = mel(8000.0)
    edges = [hz(top * i / 81) for i in range(82)]
    out = np.zeros((80, 257))
    for m in range(80):
        area = 2 / (edges[m + 2] - edges[m])
        for k in range(257):
            f = k * 16000 / 512
            out[m, k] = max(0.0, min((f - edges[m]) / (edges[m + 1] - edges[m]), (edges[m + 2] - f) / (edges[m + 2] - edges[m + 1]))) * area
    return out


fb = slaney()
win = np.zeros(512); win[56:456] = 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(400) / 399)


def features(x):
    x = x.astype(np.float64)
    e = np.concatenate([x[:1], x[1:] - 0.97 * x[:-1]])
    length = len(x) // 160
    pad = np.concatenate([np.zeros(256), e, np.zeros(256 + 512)])
    seg = pad[np.arange(length + 1)[:, None] * 160 + np.arange(512)[None, :]]
    mel = np.log((np.abs(np.fft.rfft(seg * win, axis=1)) ** 2) @ fb.T + 2.0 ** -24).T
    v = mel[:, :length]
    mean = v.mean(axis=1, keepdims=True)
    std = np.sqrt(((v - mean) ** 2).sum(axis=1, keepdims=True) / max(1, length - 1)) + 1e-5
    out = (mel - mean) / std
    out[:, length:] = 0
    return out.astype(np.float32), length


with wave.open(clip) as w:
    pcm = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").astype(np.float32) / 32768

LENGTHS = (2, 4, 8, 12, 16, 20)
inputs = {}
for s in LENGTHS:
    f, n = features(np.tile(pcm, int(np.ceil(s * 16000 / len(pcm))))[: s * 16000])
    inputs[s] = {"features": f[None], "lengths": np.array([n], dtype=np.int64)}

reference = {}
rows = []
# Spinning: "0" workers sleep when idle; "1" they spin (ONNX Runtime's default: a fixed count of
# iterations, a time that depends on the core); "1ms": they spin a millisecond at most
# (session.intra_op.spin_duration_us) and stop when the reading returns (session.force_spinning_stop):
# the next reading is a third of a second away. (dynamic_block_base changed nothing, 23 Dec: dropped.)
for threads in (1, 2, 3, 4):
    for spin in ("0", "1", "1ms"):
        if threads == 1 and spin != "0": continue
        so = ort.SessionOptions()
        so.intra_op_num_threads = threads
        so.add_session_config_entry("session.intra_op.allow_spinning", "0" if spin == "0" else "1")
        if spin == "1ms":
            so.add_session_config_entry("session.intra_op.spin_duration_us", "1000")
            so.add_session_config_entry("session.force_spinning_stop", "1")
        t0 = time.perf_counter()
        sess = ort.InferenceSession(model, so, providers=["CPUExecutionProvider"])
        load = 1000 * (time.perf_counter() - t0)
        for rest in (0.25,):
            cells = []
            cpu0 = time.process_time()
            for s in LENGTHS:
                times = []
                for i in range(9):
                    if rest: time.sleep(rest)
                    t = time.perf_counter()
                    lp, ol = sess.run(None, inputs[s])
                    if i: times.append(1000 * (time.perf_counter() - t))
                ids = lp[0, : int(ol[0])].argmax(axis=1).tobytes()
                same = reference.setdefault(s, ids) == ids
                cells.append(f"{statistics.median(times):4.0f}/{min(times):4.0f}{'' if same else ' DIFFERENT'}")
            cpu = time.process_time() - cpu0
            name = f"threads={threads} spin={spin} rest={rest:g}s"
            print(f"{name:34s} load {load:5.0f} ms | " + " | ".join(cells) + f" | cpu {cpu:5.1f} s", flush=True)
        del sess
print("columns: " + ", ".join(f"{s} s" for s in LENGTHS) + " (median/best ms); cpu: the process's processor time over the 54 readings")
