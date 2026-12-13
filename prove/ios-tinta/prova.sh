#!/bin/sh
# Controlla che Tinta.swift (iOS) dia gli stessi numeri, bit per bit, di Tinta.java (Android): compila i due così
# come sono nell'app, li fa girare sulle stesse immagini finte e confronta le stampe. Poi misura i tempi.
#   ./prova.sh            confronto e tempi
#   ./prova.sh confronto  solo il confronto
#   ./prova.sh tempo      solo i tempi
# Il compilatore di Swift si prende da SWIFTC, se c'è; altrimenti /opt/swift/usr/bin/swiftc o quello nel PATH.
set -e
qui=$(cd "$(dirname "$0")" && pwd)
java_app="$qui/../../android/app/src/main/java/it/rilievo/app"
swift_app="$qui/../../ios/App/App"
swiftc=${SWIFTC:-/opt/swift/usr/bin/swiftc}
[ -x "$swiftc" ] || swiftc=swiftc
che=${1:-tutto}
fuori=$(mktemp -d)
trap 'rm -rf "$fuori"' EXIT

javac -nowarn -d "$fuori/java" "$java_app/Tinta.java" "$qui/ProvaIos.java" 2> "$fuori/javac.err" || { cat "$fuori/javac.err"; exit 1; }
# -O e Swift 5, come il progetto di Xcode
"$swiftc" -O -swift-version 5 -o "$fuori/prova-swift" "$swift_app/Tinta.swift" "$qui/main.swift"

esito=0
if [ "$che" != tempo ]; then
    java -cp "$fuori/java" it.rilievo.app.ProvaIos > "$fuori/java.txt" 2> "$fuori/java.err"
    "$fuori/prova-swift" > "$fuori/swift.txt"
    tail -n 1 "$fuori/java.txt" | sed 's/^/Java:  /'
    tail -n 1 "$fuori/swift.txt" | sed 's/^/Swift: /'
    echo "Righe: $(wc -l < "$fuori/java.txt") Java, $(wc -l < "$fuori/swift.txt") Swift; oggetti trovati: $(grep -c 'trovato=1' "$fuori/java.txt") Java, $(grep -c 'trovato=1' "$fuori/swift.txt") Swift"
    if diff "$fuori/java.txt" "$fuori/swift.txt" > "$fuori/diff.txt"; then
        echo "UGUALI: Tinta.swift e Tinta.java danno gli stessi risultati, bit per bit"
    else
        echo "DIVERSI: $(grep -c '^<' "$fuori/diff.txt") righe non coincidono. Le prime:"
        head -n 6 "$fuori/diff.txt" | cut -c 1-400
        cp "$fuori/java.txt" "$qui/ultima-java.txt"
        cp "$fuori/swift.txt" "$qui/ultima-swift.txt"
        echo "Le due stampe intere sono in $qui/ultima-java.txt e ultima-swift.txt"
        esito=1
    fi
fi
if [ "$che" != confronto ]; then
    "$fuori/prova-swift" tempo
    java -cp "$fuori/java" it.rilievo.app.ProvaIos tempo 2> /dev/null
fi
exit $esito
