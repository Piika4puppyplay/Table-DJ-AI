"""Fabrique le modèle de langue (tous les textes affichés) à partir du code.
Usage : python3 -I tests/textes.py  → app/src/main/assets/modele-langue.puplang"""
import os, re, sys
ici = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = os.path.join(ici, "app/src/main/java")
vus = []
motif = re.compile(r'L\.t\("((?:[^"\\]|\\.)*)"\)')
for d, _, fichiers in os.walk(src):
    for f in sorted(fichiers):
        if f.endswith(".java"):
            for m in motif.finditer(open(os.path.join(d, f), encoding="utf-8").read()):
                t = m.group(1).replace('\\"', '"')
                if t not in vus: vus.append(t)
# Messages d'erreur du cœur traduits via L.t(refus)
for t in ["Un enchaînement est déjà en cours.", "Choisis deux platines différentes.", "Tempo encore inconnu (analyse en cours ?)."]:
    if t not in vus: vus.append(t)
out = os.path.join(ici, "app/src/main/assets"); os.makedirs(out, exist_ok=True)
with open(os.path.join(out, "modele-langue.puplang"), "w", encoding="utf-8") as o:
    o.write("# nom: Ma langue\n# Table DJ : modèle de traduction. Remplace la partie DROITE de chaque « = ».\n")
    o.write("# Garde la partie gauche telle quelle. Une ligne non traduite reste en français.\n\n")
    for t in vus: o.write(f"{t} = {t}\n")
print(len(vus), "textes")
