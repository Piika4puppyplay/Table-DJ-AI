"""Vérifie avec ONNX Runtime (outil standard) que les modèles exportés par la Table DJ
se chargent et donnent les mêmes résultats que l'appli."""
import sys, numpy as np, onnx, onnxruntime as ort
d = sys.argv[1]
for nom in ("melodie.onnx", "memoire_mix.onnx", "launchpad.onnx", "compositrice.onnx"):
    onnx.checker.check_model(onnx.load(f"{d}/{nom}"), full_check=True)
    print("OK    modèle valide selon onnx.checker :", nom)
s = ort.InferenceSession(f"{d}/melodie.onnx")
lignes = open(f"{d}/reference.txt").read().split("\n")
ctx = [int(x) for x in lignes[0].split()]; ref = np.array([float(x) for x in lignes[1].split()], dtype=np.float32)
x = np.zeros((1, 800), dtype=np.float32)
for p, j in enumerate(ctx): x[0, p * 50 + j] = 1
out = s.run(None, {"contexte": x})[0][0]
ecart = float(np.abs(out - ref).max())
print(("OK    " if ecart < 1e-5 else "ÉCHEC ") + f"ONNX Runtime = appli (écart max {ecart:.2e})")
m = {p.key: p.value for p in onnx.load(f"{d}/melodie.onnx").metadata_props}
print("      métadonnées :", m.get("jetons"))
s2 = ort.InferenceSession(f"{d}/memoire_mix.onnx")
l2 = open(f"{d}/reference_mix.txt").read().split("\n")
xx = np.array([[float(v) for v in l2[0].strip("[]").split(",")]], dtype=np.float32)
n = float(s2.run(None, {"caracteristiques": xx})[0][0][0])
print(("OK    " if abs(n - float(l2[1])) < 1e-5 else "ÉCHEC ") + f"mémoire de mix : ONNX Runtime {n:.5f} = appli {float(l2[1]):.5f}")
s3 = ort.InferenceSession(f"{d}/launchpad.onnx")
x = np.zeros((2, 16), dtype=np.float32); x[0, 4] = 1; x[1, 5] = 1
o = s3.run(None, {"pas": x})[0]
print(("OK    " if o[0, 0] > 0.9 and o[1, 0] < 1e-6 else "ÉCHEC ") + f"launchpad : ONNX Runtime donne pad1@pas5={o[0,0]:.2f}, pad1@pas6={o[1,0]:.2f}")

s4 = ort.InferenceSession(f"{d}/compositrice.onnx")
l4 = open(f"{d}/compositrice_ref.txt").read().split("\n")
n4 = s4.get_inputs()[0].shape[1]; x4 = np.zeros((1, n4), dtype=np.float32); x4[0, int(l4[0])] = 1
r4 = np.array([float(v) for v in l4[1].split()], dtype=np.float32); o4 = s4.run(None, {s4.get_inputs()[0].name: x4})[0].reshape(-1)
e4 = float(np.max(np.abs(o4 - r4)))
print(("OK    " if e4 < 1e-5 else "ÉCHEC ") + f"compositrice : ONNX Runtime = appli pour le style house (écart max {e4:.2e})")
