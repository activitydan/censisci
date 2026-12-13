#!/bin/sh
# Compila Aggancio e Mira così come stanno nell'app e lancia la prova sulla scena finta.
set -e
qui=$(cd "$(dirname "$0")" && pwd)
app="$qui/../../android/app/src/main/java/it/rilievo/app"
fuori=$(mktemp -d)
javac -nowarn -d "$fuori" "$app/Aggancio.java" "$app/Mira.java" "$qui/ProvaAggancio.java"
java -cp "$fuori" it.rilievo.app.ProvaAggancio
rm -rf "$fuori"
