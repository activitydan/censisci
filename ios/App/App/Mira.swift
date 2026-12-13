import Foundation

/**
 * Conti del mirino che non dipendono dal telefono: la linea di mira di un punto dello schermo
 * e il cerchio disteso sulla superficie che gli sta sotto.
 */
final class Mira {

    private init() {
    }

    /**
     * Direzione, nello spazio, della linea che parte dal telefono e passa per il punto dello schermo (x, y).
     * È l'inverso esatto del conto che porta un punto dello spazio sullo schermo: un punto preso su questa linea
     * torna a cadere su (x, y). Il punto che il telefono restituisce quando gli si chiede cosa c'è sotto (x, y),
     * invece, può cadere qualche pixel più in là.
     *
     * - Parameter vista:      matrice di vista, 16 valori per colonne
     * - Parameter proiezione: matrice di proiezione in prospettiva, 16 valori per colonne
     * - Parameter fuori:      tre valori: la direzione, lunga uno
     * - Returns: falso se le matrici non sono quelle di una fotocamera in prospettiva
     */
    static func direzione(_ vista: [Float], _ proiezione: [Float], _ x: Float, _ y: Float, _ larghezza: Float, _ altezza: Float, _ fuori: inout [Float]) -> Bool {
        if !(larghezza > 0) || !(altezza > 0) { return false }
        // Una proiezione in prospettiva non sposta l'occhio: questi tre valori sono zero
        if abs(proiezione[12]) > 1e-6 || abs(proiezione[13]) > 1e-6 || abs(proiezione[15]) > 1e-6 { return false }
        let nx: Double = 2.0 * Double(x) / Double(larghezza) - 1.0
        let ny: Double = 1.0 - 2.0 * Double(y) / Double(altezza)

        // Davanti alla fotocamera la linea è (a, b, -1): a e b sono le due incognite di due equazioni
        let m00 = Double(proiezione[0]) - nx * Double(proiezione[3])
        let m01 = Double(proiezione[4]) - nx * Double(proiezione[7])
        let m10 = Double(proiezione[1]) - ny * Double(proiezione[3])
        let m11 = Double(proiezione[5]) - ny * Double(proiezione[7])
        let t0 = Double(proiezione[8]) - nx * Double(proiezione[11])
        let t1 = Double(proiezione[9]) - ny * Double(proiezione[11])
        let det = m00 * m11 - m01 * m10
        if !(abs(det) > 1e-9) { return false }
        let a = (t0 * m11 - m01 * t1) / det
        let b = (m00 * t1 - t0 * m10) / det
        // La linea deve andare in avanti: sul punto a distanza uno il quarto valore dev'essere positivo
        if !(Double(proiezione[3]) * a + Double(proiezione[7]) * b - Double(proiezione[11]) > 0.0) { return false }

        // Dalla fotocamera al mondo: la rotazione della vista, al contrario
        let dx = Double(vista[0]) * a + Double(vista[1]) * b - Double(vista[2])
        let dy = Double(vista[4]) * a + Double(vista[5]) * b - Double(vista[6])
        let dz = Double(vista[8]) * a + Double(vista[9]) * b - Double(vista[10])
        let lunga = (dx * dx + dy * dy + dz * dz).squareRoot()
        if !(lunga > 1e-9) { return false }
        fuori[0] = Float(dx / lunga)
        fuori[1] = Float(dy / lunga)
        fuori[2] = Float(dz / lunga)
        return !fuori[0].isNaN && !fuori[1].isNaN && !fuori[2].isNaN
    }

    /**
     * Distanza, lungo la linea di mira, del punto in cui la linea incontra la superficie trovata dal telefono.
     * La superficie è quella che passa per il punto restituito dal telefono, con la sua normale; se la normale
     * non è affidabile (superficie vista di taglio, o stima della profondità), si tiene la distanza del punto.
     *
     * - Parameter versoPunto: dal telefono al punto restituito, tre valori
     * - Parameter normale:    normale della superficie in quel punto
     * - Parameter mira:       direzione della linea di mira, lunga uno
     * - Parameter piano:      vero se la superficie è un piano riconosciuto: allora la normale è buona
     * - Returns: la distanza, oppure un valore non positivo se la linea non va verso il punto
     */
    static func distanza(_ versoPunto: [Float], _ normale: [Float], _ mira: [Float], _ piano: Bool) -> Float {
        let lungo: Float = versoPunto[0] * mira[0] + versoPunto[1] * mira[1] + versoPunto[2] * mira[2]
        if !(lungo > 0) { return lungo }
        let incidenza: Float = mira[0] * normale[0] + mira[1] * normale[1] + mira[2] * normale[2]
        let sulPiano: Float = (versoPunto[0] * normale[0] + versoPunto[1] * normale[1] + versoPunto[2] * normale[2]) / incidenza
        let scarto: Float = abs(sulPiano - lungo)
        if piano {
            // Su un piano vale l'incontro esatto, salvo di taglio, dove un niente lo porta lontanissimo
            if abs(incidenza) > 0.05 && sulPiano > 0 && scarto <= piuGrande(0.05, 0.25 * lungo) { return sulPiano }
        } else if abs(incidenza) >= 0.3 && sulPiano > 0 && scarto <= piuGrande(0.01, 0.03 * lungo) {
            return sulPiano
        }
        return lungo
    }

    /**
     * Punti di un cerchio disteso su una superficie: centro, normale e raggio.
     *
     * - Parameter fuori: tre valori per ogni punto
     */
    static func cerchio(_ centro: [Float], _ normale: [Float], _ raggio: Float, _ lati: Int, _ fuori: inout [Float]) {
        // Due direzioni sulla superficie, ad angolo retto tra loro e con la normale
        let ax: Float = abs(normale[1]) < 0.9 ? 0 : 1
        let ay: Float = abs(normale[1]) < 0.9 ? 1 : 0
        let zero: Float = 0
        var ux: Float = normale[1] * zero - normale[2] * ay
        var uy: Float = normale[2] * ax - normale[0] * zero
        var uz: Float = normale[0] * ay - normale[1] * ax
        let lunga: Float = (ux * ux + uy * uy + uz * uz).squareRoot()
        ux /= lunga
        uy /= lunga
        uz /= lunga
        let vx: Float = normale[1] * uz - normale[2] * uy
        let vy: Float = normale[2] * ux - normale[0] * uz
        let vz: Float = normale[0] * uy - normale[1] * ux
        var i = 0
        while i < lati {
            let angolo: Double = Double.pi * 2 * Double(i) / Double(lati)
            let c = Float(Double(raggio) * cos(angolo))
            let s = Float(Double(raggio) * sin(angolo))
            fuori[i * 3] = centro[0] + ux * c + vx * s
            fuori[i * 3 + 1] = centro[1] + uy * c + vy * s
            fuori[i * 3 + 2] = centro[2] + uz * c + vz * s
            i += 1
        }
    }

    /** Sposta i punti (coppie x, y) in modo che il loro centro cada su (cx, cy). */
    static func centra(_ punti: inout [Float], _ cx: Float, _ cy: Float) {
        let quanti = punti.count / 2
        if quanti == 0 { return }
        var mx: Float = 0
        var my: Float = 0
        for i in 0..<quanti {
            mx += punti[i * 2]
            my += punti[i * 2 + 1]
        }
        let dx: Float = cx - mx / Float(quanti)
        let dy: Float = cy - my / Float(quanti)
        for i in 0..<quanti {
            punti[i * 2] += dx
            punti[i * 2 + 1] += dy
        }
    }

    /**
     * Normale della superficie sotto il mirino, addolcita nel tempo. Quella che dà il telefono trema da un fotogramma
     * all'altro, soprattutto con poca luce, e ogni tanto ne arriva una del tutto storta: disegnato con quella,
     * il cerchio del mirino si schiaccia e si raddrizza di continuo.
     */
    final class Liscio {

        /** Millisecondi in cui la normale mostrata recupera circa due terzi della distanza da quella nuova. */
        private static let TEMPO: Double = 140.0
        /** Dopo una pausa così lunga non c'è più niente da addolcire: si riparte dalla normale nuova. */
        private static let PAUSA: Int64 = 400
        /** Coseno di 25 gradi: oltre, la normale nuova è un salto. */
        private static let SALTO: Float = 0.906
        /** Un salto vale solo se dura: un fotogramma storto, o due, non contano. */
        private static let CONFERME = 3

        var n = [Float](repeating: 0, count: 3)
        private var pronto = false
        private var quando: Int64 = 0
        private var salti = 0

        func azzera() {
            pronto = false
            salti = 0
        }

        func passa(_ nuova: [Float], _ adesso: Int64) {
            var nx: Float = nuova[0]
            var ny: Float = nuova[1]
            var nz: Float = nuova[2]
            if nx.isNaN || ny.isNaN || nz.isNaN { return }
            if !pronto || adesso &- quando > Liscio.PAUSA || adesso < quando {
                n[0] = nx
                n[1] = ny
                n[2] = nz
                pronto = true
                salti = 0
                quando = adesso
                return
            }
            var accordo: Float = n[0] * nx + n[1] * ny + n[2] * nz
            // Il cerchio è lo stesso da una parte e dall'altra della superficie
            if accordo < 0 {
                nx = -nx
                ny = -ny
                nz = -nz
                accordo = -accordo
            }
            let peso = Float(1.0 - exp(Double(0 &- (adesso &- quando)) / Liscio.TEMPO))
            quando = adesso
            if accordo < Liscio.SALTO {
                if salti < Liscio.CONFERME { salti += 1 }
                if salti < Liscio.CONFERME { return }
            } else {
                salti = 0
            }
            let x: Float = n[0] + (nx - n[0]) * peso
            let y: Float = n[1] + (ny - n[1]) * peso
            let z: Float = n[2] + (nz - n[2]) * peso
            let lunga: Float = (x * x + y * y + z * z).squareRoot()
            if !(lunga > 1e-4) { return }
            n[0] = x / lunga
            n[1] = y / lunga
            n[2] = z / lunga
        }
    }
}

/** Il più grande dei due, come `Math.max` di Java: un non numero vince sempre, zero batte meno zero. */
@inline(__always)
fileprivate func piuGrande(_ a: Float, _ b: Float) -> Float {
    if a != a { return a }
    if a == 0 && b == 0 && a.sign == .minus { return b }
    return a >= b ? a : b
}
