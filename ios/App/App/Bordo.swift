import Foundation

/**
 * Capisce su quale superficie sta un punto guardando la profondità tutto attorno, non solo sotto il punto.
 *
 * Ai bordi di un oggetto la profondità che dà il telefono è sfumata: tra il cartello e quello che gli sta dietro
 * c'è una fascia di valori di mezzo, e un punto messo lì non sta né sull'uno né sull'altro. Chi misura un oggetto,
 * però, i punti li mette proprio sui bordi. Qui si cerca, in una griglia di nodi attorno al punto, la superficie
 * più vicina al telefono: se è piana, ben rappresentata e arriva fino al punto, e il punto cade nella fascia sfumata,
 * il punto va portato su quella superficie, prolungata fin lì. Un punto che sta pulito su un'altra superficie
 * (il muro dietro, appena oltre il bordo) resta dov'è.
 *
 * I conti si fanno sull'inverso della profondità: per una superficie piana cambia in modo regolare da un nodo
 * all'altro, anche quando è vista molto di sbieco. Così un pavimento che si allontana non viene preso per un bordo.
 *
 * Non usa niente di Android: si prova sul computer.
 */
final class Bordo {

    /** Nodi per lato della griglia letta attorno al punto. Il punto è il nodo di mezzo. */
    static let LATO = 11
    static let NODI = LATO * LATO
    private static let MEZZO = LATO / 2

    /** Il punto non ha attorno una superficie leggibile. */
    static let NIENTE = 0
    /** Il punto sta già sulla superficie trovata: di quella si può usare l'orientamento. */
    static let SOPRA = 1
    /** Il punto è nella fascia sfumata o appena fuori: va portato sulla superficie trovata. */
    static let ACCANTO = 2

    /** Scarto, in proporzione, entro cui un nodo appartiene alla superficie. */
    private static let STESSA: Float = 0.04
    /** Di quanto il punto dev'essere più lontano della superficie perché lo si sposti: in proporzione e in metri. */
    private static let STACCO: Float = 0.06
    private static let STACCO_METRI: Float = 0.05
    /** La superficie deve avere almeno tanti nodi. */
    private static let MINIMO = 12
    /** Una superficie con tanti nodi, un quinto della griglia, è una superficie vera: un punto che ci sta sopra non è su un bordo. */
    private static let PARECCHI = NODI / 5
    /** Perché se ne usi l'orientamento ne servono di più: metà della griglia. */
    private static let TANTI = NODI / 2
    /** La superficie deve arrivare almeno a tanti nodi dal punto. */
    private static let VICINANZA = 3
    /** Freno sulla pendenza quando i nodi stanno quasi in fila: da una fila sola la pendenza di traverso non si ricava. */
    private static let FRENO: Float = 0.02

    private var ordinati = [Float](repeating: 0, count: NODI)
    private var dentro = [Bool](repeating: false, count: NODI)
    /** Quanti nodi ha la superficie trovata dall'ultima chiamata. */
    var nodi = 0

    init() {}

    /**
     * - Parameter inversi: NODI valori per righe: l'inverso della profondità (1/metri) nei nodi; 0 dove non si sa
     * - Parameter centro:  l'inverso della profondità del punto; 0 se lì non c'è niente, o è troppo lontano
     * - Parameter piano:   esce la superficie: a, b, c con inverso(i, j) = a·i + b·j + c, dove i e j sono colonne e righe contate dal centro
     * - Returns: NIENTE, SOPRA o ACCANTO
     */
    func guarda(_ inversi: [Float], _ centro: Float, _ piano: inout [Float]) -> Int {
        let LATO = Bordo.LATO, NODI = Bordo.NODI, MEZZO = Bordo.MEZZO, MINIMO = Bordo.MINIMO, TANTI = Bordo.TANTI
        let STESSA = Bordo.STESSA
        nodi = 0
        // Prima la superficie su cui sta il punto: si parte dai nodi che hanno la sua stessa profondità
        if centro > 0 {
            var semi = 0
            for k in 0..<NODI {
                dentro[k] = inversi[k] > 0 && abs(inversi[k] - centro) <= STESSA * centro
                if dentro[k] { semi += 1 }
            }
            if semi >= 6 && cresci(inversi, &piano) && nodi >= Bordo.PARECCHI && abs(centro - piano[2]) <= STESSA * piano[2] {
                return nodi >= TANTI ? Bordo.SOPRA : Bordo.NIENTE
            }
        }
        // Il punto non sta pulito su niente: si cerca la superficie più vicina al telefono.
        // Si parte da pochi nodi, i più vicini (l'inverso più grande): pochi, perché tra loro non finiscano quelli sfumati
        var validi = 0
        for k in 0..<NODI where inversi[k] > 0 {
            ordinati[validi] = inversi[k]
            validi += 1
        }
        if validi < MINIMO { return Bordo.NIENTE }
        ordinati[0..<validi].sort(by: inOrdine)
        let soglia: Float = ordinati[validi - max(MINIMO, validi / 10)]
        var semi = 0
        for k in 0..<NODI {
            dentro[k] = inversi[k] > 0 && inversi[k] >= soglia && semi < MINIMO * 2
            if dentro[k] { semi += 1 }
        }
        if !cresci(inversi, &piano) || nodi < MINIMO { return Bordo.NIENTE }
        let qui: Float = piano[2]

        if centro > 0 && abs(centro - qui) <= STESSA * qui { return nodi >= TANTI ? Bordo.SOPRA : Bordo.NIENTE }
        // Se il punto le sta davanti, o dietro di poco, si lascia dov'è
        let uno: Float = 1
        if centro >= qui * (uno - Bordo.STACCO) { return Bordo.NIENTE }
        if centro > 0 && uno / centro - uno / qui < Bordo.STACCO_METRI { return Bordo.NIENTE }
        // La superficie deve arrivare fino al punto, o quasi
        var vicino = LATO
        for k in 0..<NODI {
            if !dentro[k] { continue }
            let lontano = max(abs(k % LATO - MEZZO), abs(k / LATO - MEZZO))
            if lontano < vicino { vicino = lontano }
        }
        return vicino <= Bordo.VICINANZA ? Bordo.ACCANTO : Bordo.NIENTE
    }

    /**
     * Dai nodi segnati in `dentro` ricava la superficie, poi la allarga a tutti i nodi che le stanno sopra e la ricalcola,
     * finché non cambia più. Lascia in `dentro` i nodi della superficie e in `nodi` quanti sono.
     */
    private func cresci(_ inversi: [Float], _ piano: inout [Float]) -> Bool {
        let LATO = Bordo.LATO, NODI = Bordo.NODI, MEZZO = Bordo.MEZZO
        nodi = 0
        if !adatta(inversi, &piano) { return false }
        var prima = -1
        for _ in 0..<8 {
            var quanti = 0
            for k in 0..<NODI {
                let atteso: Float = piano[0] * Float(k % LATO - MEZZO) + piano[1] * Float(k / LATO - MEZZO) + piano[2]
                dentro[k] = inversi[k] > 0 && atteso > 0 && abs(inversi[k] - atteso) <= Bordo.STESSA * atteso
                if dentro[k] { quanti += 1 }
            }
            if quanti < 3 || !adatta(inversi, &piano) { return false }
            nodi = quanti
            if quanti == prima { break }
            prima = quanti
        }
        return piano[2] > 0 && !piano[0].isNaN && !piano[1].isNaN
    }

    /** La superficie che passa meglio per i nodi segnati in `dentro`. */
    private func adatta(_ inversi: [Float], _ piano: inout [Float]) -> Bool {
        let LATO = Bordo.LATO, NODI = Bordo.NODI, MEZZO = Bordo.MEZZO
        var n = 0
        var mi: Double = 0
        var mj: Double = 0
        var mw: Double = 0
        for k in 0..<NODI {
            if !dentro[k] { continue }
            n += 1
            mi += Double(k % LATO - MEZZO)
            mj += Double(k / LATO - MEZZO)
            mw += Double(inversi[k])
        }
        if n < 3 { return false }
        mi /= Double(n)
        mj /= Double(n)
        mw /= Double(n)
        var sii: Double = 0
        var sij: Double = 0
        var sjj: Double = 0
        var siw: Double = 0
        var sjw: Double = 0
        for k in 0..<NODI {
            if !dentro[k] { continue }
            let i: Double = Double(k % LATO - MEZZO) - mi
            let j: Double = Double(k / LATO - MEZZO) - mj
            let w: Double = Double(inversi[k]) - mw
            sii += i * i
            sij += i * j
            sjj += j * j
            siw += i * w
            sjw += j * w
        }
        sii += Double(Bordo.FRENO * Float(n))
        sjj += Double(Bordo.FRENO * Float(n))
        let det = sii * sjj - sij * sij
        if !(det > 1e-9) { return false }
        let a = (siw * sjj - sjw * sij) / det
        let b = (sjw * sii - siw * sij) / det
        piano[0] = Float(a)
        piano[1] = Float(b)
        piano[2] = Float(mw - a * mi - b * mj)
        return true
    }

    /**
     * Com'è girata la superficie trovata da `guarda`, nello spazio.
     *
     * - Parameter piano:  la superficie, come esce da `guarda`
     * - Parameter mira:   linea di mira del punto, lunga uno
     * - Parameter destra: linea di mira del nodo due colonne più a destra
     * - Parameter sotto:  linea di mira del nodo due righe più sotto
     * - Parameter avanti: verso dove guarda la fotocamera, lungo uno: la profondità è misurata lungo questa direzione
     * - Parameter fuori:  esce la normale, lunga uno, rivolta verso il telefono
     * - Returns: falso se non si ricava
     */
    static func normale(_ piano: [Float], _ mira: [Float], _ destra: [Float], _ sotto: [Float], _ avanti: [Float], _ fuori: inout [Float]) -> Bool {
        let uno: Float = 1
        let due: Float = 2
        let w0: Float = piano[2]
        let w1: Float = piano[2] + due * piano[0]
        let w2: Float = piano[2] + due * piano[1]
        if !(w0 > 0) || !(w1 > 0) || !(w2 > 0) { return false }
        let c0: Float = mira[0] * avanti[0] + mira[1] * avanti[1] + mira[2] * avanti[2]
        let c1: Float = destra[0] * avanti[0] + destra[1] * avanti[1] + destra[2] * avanti[2]
        let c2: Float = sotto[0] * avanti[0] + sotto[1] * avanti[1] + sotto[2] * avanti[2]
        if !(c0 > 0.2) || !(c1 > 0.2) || !(c2 > 0.2) { return false }
        // Tre punti della superficie, contati dal telefono
        let d0: Float = uno / (w0 * c0)
        let d1: Float = uno / (w1 * c1)
        let d2: Float = uno / (w2 * c2)
        let ux: Float = destra[0] * d1 - mira[0] * d0
        let uy: Float = destra[1] * d1 - mira[1] * d0
        let uz: Float = destra[2] * d1 - mira[2] * d0
        let vx: Float = sotto[0] * d2 - mira[0] * d0
        let vy: Float = sotto[1] * d2 - mira[1] * d0
        let vz: Float = sotto[2] * d2 - mira[2] * d0
        let nx: Float = uy * vz - uz * vy
        let ny: Float = uz * vx - ux * vz
        let nz: Float = ux * vy - uy * vx
        var lunga: Float = (nx * nx + ny * ny + nz * nz).squareRoot()
        if !(lunga > 1e-9) { return false }
        // Verso il telefono: contro la linea di mira
        if nx * mira[0] + ny * mira[1] + nz * mira[2] > 0 { lunga = -lunga }
        fuori[0] = nx / lunga
        fuori[1] = ny / lunga
        fuori[2] = nz / lunga
        return !fuori[0].isNaN && !fuori[1].isNaN && !fuori[2].isNaN
    }

    /**
     * Rotazione che porta l'asse Y sulla normale data: è l'orientamento di una superficie, come lo scrive il telefono.
     *
     * - Parameter normale: lunga uno
     * - Parameter fuori:   escono x, y, z, w
     */
    static func quaternione(_ normale: [Float], _ fuori: inout [Float]) {
        let w: Float = 1 + normale[1]
        if !(w > 1e-5) {
            // La normale guarda in giù: mezzo giro attorno all'asse X
            fuori[0] = 1
            fuori[1] = 0
            fuori[2] = 0
            fuori[3] = 0
            return
        }
        let x: Float = normale[2]
        let z: Float = -normale[0]
        let lungo: Float = (x * x + z * z + w * w).squareRoot()
        fuori[0] = x / lungo
        fuori[1] = 0
        fuori[2] = z / lungo
        fuori[3] = w / lungo
    }

    /** Distanza lungo la linea di mira di un punto che ha quell'inverso di profondità. */
    static func distanza(_ inverso: Float, _ mira: [Float], _ avanti: [Float]) -> Float {
        let coseno: Float = mira[0] * avanti[0] + mira[1] * avanti[1] + mira[2] * avanti[2]
        if !(inverso > 0) || !(coseno > 0.2) { return 0 }
        return 1 / (inverso * coseno)
    }

    /** L'inverso della profondità di un punto a quella distanza lungo la linea di mira. */
    static func inverso(_ distanza: Float, _ mira: [Float], _ avanti: [Float]) -> Float {
        let coseno: Float = mira[0] * avanti[0] + mira[1] * avanti[1] + mira[2] * avanti[2]
        if !(distanza > 0) || !(coseno > 0.2) { return 0 }
        return 1 / (distanza * coseno)
    }
}

/** Vero se a viene prima di b nell'ordine in cui Java mette in fila i numeri: meno zero prima di zero, i non numeri in fondo. */
@inline(__always)
fileprivate func inOrdine(_ a: Float, _ b: Float) -> Bool {
    if a < b { return true }
    if a > b { return false }
    let x = a != a ? Int32(0x7fc00000) : Int32(bitPattern: a.bitPattern)
    let y = b != b ? Int32(0x7fc00000) : Int32(bitPattern: b.bitPattern)
    return x < y
}
