# Vidéos promo Flipus

Trois films verticaux 1080 x 1920, 30 images par seconde, en français (`-fr`) et en néerlandais (`-nl`) :
`v1` une recherche, `v2` ta marge, `v3` l'acompte. Les fichiers ici sont des copies allégées pour la mise en ligne.

Tout est produit par le code de `source/` (images en canvas, musique et sons en Python), sans élément sous licence payante.
Les textes sont dans `TX` au début de `films.js`. Les voitures et les prix sont des exemples inventés : garder la mention.

Pour refaire une vidéo, placer dans le dossier parent de `source/` : `fonts/` (copie de `source/fonts`), `logo.png`
(`flipus_logo_light.png` de l'appli), `card-fr.png` et `card-nl.png` (captures `2-annonces` du Play Store), puis, depuis `source/` :

    node cues.js
    python3 synth.py v1 ../v1.json ../v1.raw.wav
    ffmpeg -i ../v1.raw.wav -af loudnorm=I=-14:TP=-1.5:LRA=9 -ar 48000 ../v1.wav
    node render.js v1 fr ../v1-fr.mp4
