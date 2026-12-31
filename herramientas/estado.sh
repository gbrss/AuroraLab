#!/bin/sh
# Cómo terminó la prueba de un cambio, en una línea por trabajo. De lo que falló, solo los errores.
# Uso: herramientas/estado.sh [commit]
C=${1:-$(git rev-parse HEAD)}; R=repos/gbrss/AuroraLab
gh api "$R/commits/$C/check-runs" --jq '.check_runs[]|[.id,.name,.conclusion//.status]|@tsv' | while IFS="$(printf '\t')" read -r id nombre fin; do
    echo "$nombre: $fin"
    [ "$fin" = failure ] && gh api "$R/actions/jobs/$id/logs" 2>/dev/null | cut -c29-420 | grep -E "^ ?e: |FALLA|FAILED|Exception|at cl\.kad|[Ee]rror:" | sort -u | head -20
done
