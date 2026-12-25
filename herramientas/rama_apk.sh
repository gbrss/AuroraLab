#!/bin/sh
# Deja el APK de una versión publicada y su version.json en la rama "apk".
# De ahí lo toman kadmiel.cl/descargar/auroralab-android y la página de AuroraLab.
set -e
V=${1:-$(gh release list --limit 1 --json tagName --jq '.[0].tagName')}
D=$(mktemp -d)
gh release download "$V" --pattern '*.apk' --output "$D/AuroraLab.apk"
gh release view "$V" --json tagName,publishedAt,body --jq '{version: (.tagName | ltrimstr("v")), fecha: .publishedAt[0:10], notas: .body}' > "$D/version.json"
cd "$D"
git init -q -b apk
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add .
git commit -qm "AuroraLab $V"
git push -qf "https://x-access-token:$GH_TOKEN@github.com/$GITHUB_REPOSITORY.git" apk
