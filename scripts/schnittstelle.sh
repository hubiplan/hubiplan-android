#!/usr/bin/env bash
# Zieht die aufgezeichneten Antworten des Servers nach, gegen die AntwortenTest die Typen der
# App prüft. Quelle ist ein lokaler Klon von hubiplan (Vorgabe: neben diesem Repository).
#
#   scripts/schnittstelle.sh [Pfad zum hubiplan-Klon]
set -euo pipefail

cd "$(dirname "$0")/.."
QUELLE="${1:-../hubiplan}/backend/config"
ZIEL="app/src/test/resources/schnittstelle"
for datei in app_antworten.json app_schnittstelle.json; do
    if [ ! -f "$QUELLE/$datei" ]; then
        echo "Abbruch: $QUELLE/$datei fehlt." >&2
        exit 2
    fi
    cp "$QUELLE/$datei" "$ZIEL/$datei"
done
echo "Nachgezogen: $ZIEL. Danach scripts/test.sh ausführen."
