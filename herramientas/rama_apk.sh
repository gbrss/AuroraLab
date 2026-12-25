#!/bin/sh
# Deja el APK de una versión publicada y su version.json en la rama "apk".
# De ahí lo toman kadmiel.cl/descargar/auroralab-android, la página de AuroraLab
# y la propia app cuando busca actualizaciones.
set -e
R=$(pwd)
V=${1:-$(gh release list --limit 1 --json tagName --jq '.[0].tagName')}
D=$(mktemp -d)
gh release download "$V" --pattern '*.apk' --output "$D/AuroraLab.apk"
gh release download "$V" --pattern SHA256SUMS.txt --output "$D/sumas"
gh release view "$V" --json tagName,publishedAt,body,assets > "$D/v"
jq --rawfile sumas "$D/sumas" --slurpfile resumen "$R/docs/resumen.json" '
  .tagName as $v
  | ($sumas | split("\n") | map(select(length > 0) | split("  ") | {(.[1] | ltrimstr("*")): .[0]}) | add) as $h
  | (.assets | map({(.name): .size}) | add) as $b
  | {android: "Android.apk", msi: "Windows.msi", zip: "Windows.zip", deb: "Linux.deb", tar: "Linux.tar.gz"} as $p
  | {version: ($v | ltrimstr("v")), fecha: .publishedAt[0:10], notas: .body, resumen: $resumen[0],
     archivos: ($p | map_values("AuroraLab-" + .) | map_values({
       url: ("https://github.com/gbrss/AuroraLab/releases/download/" + $v + "/" + .), sha256: $h[.], bytes: $b[.]}))}
' "$D/v" > "$D/version.json"
rm "$D/v" "$D/sumas"
jq -e '[.archivos[] | .sha256, .bytes] | all' "$D/version.json" > /dev/null
# La misma copia va junto a los archivos de la versión, por si la rama no responde.
gh release upload "$V" "$D/version.json" --clobber
cd "$D"
git init -q -b apk
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add .
git commit -qm "AuroraLab $V"
git push -qf "https://x-access-token:$GH_TOKEN@github.com/$GITHUB_REPOSITORY.git" apk
