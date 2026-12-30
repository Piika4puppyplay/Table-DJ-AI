# Table DJ (APK Android) — avec IA qui apprend

Appli Android perso de Piika, réécrite de zéro (rien repris de l'ancienne table).
Java sans AndroidX, aucune permission Internet, aucune permission de stockage.

## Modules (jamais de monolithe)
- `coeur/dsp` : filtres et effets (égaliseur 3 et 10 bandes, filtre DJ, écho, phaser, flanger, tonalité, limiteur, stéréo).
- `coeur/platine` : piste, platine, table de mixage 4 voies, enchaîneur automatique, launchpad, enregistreur WAV.
- `coeur/analyse` : tempo (BPM + 1er temps), tonalité (Camelot), mélodie (YIN), MIDI.
- `coeur/ia` : IA mélodie (réseau de neurones, apprentissage sur le téléphone), mémoire de mix, export/import ONNX, amorçage théorique, synthé, corpus, pilote créatif, juge des enchaînements, remake de mélodie (`Remake`), compositeur du LABO (`Compositeur` + `RenduMorceau`, sons 100 % synthétiques).
- `coeur/lumiere` : oreille de la table (grosse caisse, drops), chef lumière (RGB, strobo plafonné à 8 flashs/s, fumée), réglages.
- `coeur/langue` : langues ajoutées par fichier `.puplang`.
- `appli` : tout ce qui touche Android (son, fichiers, écrans). Le cœur ne dépend pas d'Android → portable sous PuppyOS.

## Tests
`sh tests/lancer.sh` : tests du cœur + vérification des modèles ONNX par ONNX Runtime (`pip install onnx onnxruntime numpy`).
`python3 -I tests/textes.py` : régénère le modèle de langue à traduire.

## Construction
GitHub Actions (`.github/workflows/table-dj.yml`) à chaque envoi sur la branche `table-dj`.
Signature : secrets `TABLE_DJ_KEYSTORE_B64`, `TABLE_DJ_KEYSTORE_PASS`, `TABLE_DJ_KEY_ALIAS`, `TABLE_DJ_KEY_PASS`.
Sans eux, l'APK est signé en debug (il faut désinstaller l'ancien avant chaque nouvelle version).

## Pré-apprentissage
`app/src/main/assets/melodie-preapprise.onnx` est produit par `tests/PreApprentissage.java`
(3 millions d'exemples de mélodies générées par règles de théorie musicale, ~2 min) :
`javac -d /tmp/c $(find app/src/main/java/fr/piika/pupdj/coeur -name '*.java') tests/PreApprentissage.java && java -cp /tmp/c PreApprentissage app/src/main/assets`
