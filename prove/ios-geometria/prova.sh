#!/bin/sh
# Prova che le classi di geometria portate in Swift (ios/App/App) fanno gli stessi conti di quelle Java dell'app Android.
# Compila le une e le altre così come stanno, dà loro gli stessi ingressi e confronta le uscite, scritte con i bit esatti
# di ogni numero: devono essere uguali riga per riga. Poi misura i tempi della versione Swift.
#
#   ./prova.sh            tutte le classi, poi i tempi
#   ./prova.sh Sagoma     una classe sola (Ritaglio, Formato, FiltroDistanza, Mira, Bordo, Piano, Sagoma, Aggancio)
#   ./prova.sh tempo      solo i tempi
#
# Il compilatore Swift si cerca in $SWIFTC, poi in /opt/swift/usr/bin, poi nel PATH.
set -e
qui=$(cd "$(dirname "$0")" && pwd)
app="$qui/../../android/app/src/main/java/it/rilievo/app"
ios="$qui/../../ios/App/App"
classi="Sagoma Piano Aggancio Bordo Mira FiltroDistanza Formato Ritaglio"
quale=${1:-tutto}

swiftc=${SWIFTC:-}
if [ -z "$swiftc" ]; then
    if [ -x /opt/swift/usr/bin/swiftc ]; then swiftc=/opt/swift/usr/bin/swiftc; else swiftc=swiftc; fi
fi

fuori=$(mktemp -d)
trap 'rm -rf "$fuori"' EXIT

java_sorgenti=""
swift_sorgenti=""
for c in $classi; do
    java_sorgenti="$java_sorgenti $app/$c.java"
    swift_sorgenti="$swift_sorgenti $ios/$c.swift"
done

# Come nel progetto Xcode: Swift 5, ottimizzato
"$swiftc" -O -swift-version 5 -o "$fuori/prova" "$qui/main.swift" $swift_sorgenti

if [ "$quale" != tempo ]; then
    javac -nowarn -d "$fuori/java" $java_sorgenti "$qui/ProvaGeometria.java" 2>&1 | grep -v '^Picked up' || true
    java -cp "$fuori/java" it.rilievo.app.ProvaGeometria "$quale" 2>/dev/null > "$fuori/java.txt"
    "$fuori/prova" "$quale" > "$fuori/swift.txt"

    echo "Casi provati (righe di uscita confrontate), per classe:"
    for c in $classi; do
        n=$(grep -c "^$c\." "$fuori/java.txt" || true)
        [ "$n" -gt 0 ] && printf '  %-16s %5d\n' "$c" "$n"
    done
    printf '  %-16s %5d\n' "in tutto" "$(wc -l < "$fuori/java.txt")"

    if [ ! -s "$fuori/java.txt" ]; then
        echo "ERRORE: nessuna uscita (classe sconosciuta: $quale?)"
        exit 2
    fi
    if diff "$fuori/java.txt" "$fuori/swift.txt" > "$fuori/diff.txt"; then
        echo "Java e Swift danno le stesse uscite, bit per bit."
    else
        echo "DIVERSI: $(grep -c '^<' "$fuori/diff.txt") righe non coincidono. Le prime:"
        head -20 "$fuori/diff.txt"
        cp "$fuori/java.txt" "$qui/ultima-java.txt"
        cp "$fuori/swift.txt" "$qui/ultima-swift.txt"
        echo "Le due uscite intere sono in ultima-java.txt e ultima-swift.txt"
        exit 1
    fi
fi

if [ "$quale" = tutto ] || [ "$quale" = tempo ]; then
    echo "Tempi della versione Swift (-O):"
    "$fuori/prova" tempo | sed 's/^/  /'
fi
