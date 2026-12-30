#!/bin/sh
# Compile le cœur (sans Android) et lance les tests. Usage : tests/lancer.sh [dossier_sortie]
set -e
ICI=$(cd "$(dirname "$0")/.." && pwd); OUT=${1:-/tmp/pupdj-tests}; CL=$(mktemp -d)
javac -encoding UTF-8 -d "$CL" $(find "$ICI/app/src/main/java/fr/piika/pupdj/coeur" -name '*.java') "$ICI/tests/TestsCoeur.java"
java -Dpupdj.racine="$ICI" -cp "$CL" TestsCoeur "$OUT"
python3 -I "$ICI/tests/verifier_onnx.py" "$OUT"
