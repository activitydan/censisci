#!/bin/sh
# Compila il riconoscimento così com'è nell'app e misura quanto è preciso il lato trovato su quadrati finti.
set -e
qui=$(cd "$(dirname "$0")" && pwd)
app="$qui/../../android/app/src/main/java/it/rilievo/app"
fuori=$(mktemp -d)
javac -nowarn -d "$fuori" "$app/Tinta.java" "$qui/ProvaLato.java"
java -cp "$fuori" it.rilievo.app.ProvaLato
rm -rf "$fuori"
