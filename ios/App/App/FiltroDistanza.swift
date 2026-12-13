import Foundation

/**
 * Toglie il tremolio alla distanza letta dalla mappa di profondità.
 * Tiene gli ultimi valori e restituisce quello di mezzo: un fotogramma sbagliato non sposta il punto,
 * mentre un cambio vero (il mirino è passato su un altro oggetto) viene seguito dopo tre fotogrammi.
 * Non usa niente di Android: si prova sul computer.
 */
final class FiltroDistanza {

    private var valori: [Float]
    private var ordinati: [Float]
    private var quanti = 0
    private var prossimo = 0
    private var salti = 0

    init(_ capienza: Int) {
        valori = [Float](repeating: 0, count: capienza)
        ordinati = [Float](repeating: 0, count: capienza)
    }

    func azzera() {
        quanti = 0
        prossimo = 0
        salti = 0
    }

    /** Scarto oltre il quale un valore non appartiene più alla stessa superficie: 3% della distanza, almeno 1,5 cm. */
    static func tolleranza(_ distanza: Float) -> Float {
        return FiltroDistanza.piuGrande(0.015, 0.03 * distanza)
    }

    /** Aggiunge la distanza appena letta, in metri, e restituisce quella da usare. */
    func passa(_ distanza: Float) -> Float {
        if quanti == 0 {
            metti(distanza)
            return distanza
        }
        let mezzo = mediana()
        if abs(distanza - mezzo) > FiltroDistanza.tolleranza(mezzo) {
            salti += 1
            if salti >= 3 {
                azzera()
                metti(distanza)
                return distanza
            }
            return mezzo
        }
        salti = 0
        metti(distanza)
        return mediana()
    }

    private func metti(_ distanza: Float) {
        valori[prossimo] = distanza
        prossimo = (prossimo + 1) % valori.count
        if quanti < valori.count { quanti += 1 }
    }

    private func mediana() -> Float {
        let n = quanti
        for i in 0..<n { ordinati[i] = valori[i] }
        ordinati.withUnsafeMutableBufferPointer { o in
            // Pochi valori: si mettono in fila uno alla volta, nell'ordine di Java (meno zero prima di zero, i non numeri in fondo)
            var i = 1
            while i < n {
                let v = o[i]
                var j = i - 1
                while j >= 0 && FiltroDistanza.inOrdine(v, o[j]) {
                    o[j + 1] = o[j]
                    j -= 1
                }
                o[j + 1] = v
                i += 1
            }
        }
        return (n & 1) == 1 ? ordinati[n / 2] : (ordinati[n / 2 - 1] + ordinati[n / 2]) / 2
    }

    /** Vero se a viene prima di b nell'ordine in cui Java mette in fila i numeri. */
    @inline(__always)
    private static func inOrdine(_ a: Float, _ b: Float) -> Bool {
        if a < b { return true }
        if a > b { return false }
        let x = a != a ? Int32(0x7fc00000) : Int32(bitPattern: a.bitPattern)
        let y = b != b ? Int32(0x7fc00000) : Int32(bitPattern: b.bitPattern)
        return x < y
    }

    /** Il più grande dei due, come `Math.max` di Java: un non numero vince sempre, zero batte meno zero. */
    @inline(__always)
    private static func piuGrande(_ a: Float, _ b: Float) -> Float {
        if a != a { return a }
        if a == 0 && b == 0 && a.sign == .minus { return b }
        return a >= b ? a : b
    }
}
