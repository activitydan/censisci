import Foundation

/**
 * La superficie di un oggetto ricavata da tutti i punti che gli stanno sopra, e le sue misure.
 * Il mirino da solo guarda un punto: se cade su una scritta lucida, su un riflesso o sul bordo, la distanza letta lì
 * è sbagliata, e con lei tutte le misure. Qui si prendono tutti i punti dentro la sagoma dell'oggetto, si scartano
 * quelli che non stanno con gli altri e si cerca il piano che passa in mezzo a quelli rimasti.
 */
final class Piano {

    private init() {}

    /** Quanti punti servono, come minimo, per fidarsi del piano. */
    static let MINIMO = 10

    /** Non c'è niente di cui fidarsi: i punti sono pochi o stanno a distanze troppo diverse. */
    static let NIENTE = 0
    /** Si sa solo quanto è lontano l'oggetto: il piano si prende in piedi, di fronte a chi guarda. */
    static let DISTANZA = 1
    /** Si sa quanto è lontano e come è girato di lato; lo si prende in piedi, come sta quasi sempre un cartello. */
    static let IN_PIEDI = 2
    /** Si conosce tutto il piano, com'è girato e com'è inclinato. */
    static let PIENO = 3

    /** Quanto può sbagliare l'inclinazione ricavata dai punti perché la si usi: circa quattro gradi. */
    private static let DUBBIO: Float = 0.07

    /**
     * Il piano che passa in mezzo ai punti, dopo aver scartato quelli che ne stanno lontani.
     * L'inclinazione ricavata dai punti vale solo se l'oggetto è largo rispetto a quanto trema la profondità: di un
     * cartello stretto e lontano si conosce bene la distanza, non come è girato. Per questo la risposta dice fin dove
     * ci si può fidare.
     *
     * - Parameter punti:    i punti nello spazio: x, y, z uno dopo l'altro
     * - Parameter quanti:   quanti sono
     * - Parameter occhio:   da dove si guarda: la normale esce rivolta lì
     * - Parameter centro:   esce un punto del piano, in mezzo ai punti buoni
     * - Parameter normale:  esce la normale, lunga uno
     * - Parameter lavoro:   spazio di lavoro, lungo almeno quanto i punti
     * - Returns: `NIENTE`, `DISTANZA`, `IN_PIEDI` oppure `PIENO`
     */
    static func adatta(_ punti: [Float], _ quanti: Int, _ occhio: [Float], _ centro: inout [Float], _ normale: inout [Float], _ lavoro: inout [Float]) -> Int {
        if quanti < MINIMO { return NIENTE }
        var vicino = [Bool](repeating: false, count: quanti)
        var buono = [Bool](repeating: false, count: quanti)
        // Per cominciare si tengono i punti che stanno alla distanza di mezzo e quelli che le si attaccano senza
        // salti: lo sfondo visto oltre il bordo sta più in là di un salto netto, e farebbe girare il piano di taglio.
        // Non si taglia a una distanza fissa, perché un cartello visto di sbieco ha un capo ben più lontano dell'altro
        for i in 0..<quanti { lavoro[i] = lunga(punti[i * 3] - occhio[0], punti[i * 3 + 1] - occhio[1], punti[i * 3 + 2] - occhio[2]) }
        var ordinati = [Float](lavoro[0..<quanti])
        ordinati.sort(by: inOrdine)
        var da = quanti / 2, a = quanti / 2
        while da > 0 && ordinati[da] - ordinati[da - 1] <= piuGrande(0.07 * ordinati[da], 0.08) { da -= 1 }
        while a < quanti - 1 && ordinati[a + 1] - ordinati[a] <= piuGrande(0.07 * ordinati[a], 0.08) { a += 1 }
        let minima: Float = ordinati[da], massima: Float = ordinati[a]
        var vicini = 0
        var mx: Double = 0, my: Double = 0, mz: Double = 0
        for i in 0..<quanti {
            vicino[i] = lavoro[i] >= minima && lavoro[i] <= massima
            buono[i] = vicino[i]
            if !vicino[i] { continue }
            vicini += 1
            mx += Double(punti[i * 3])
            my += Double(punti[i * 3 + 1])
            mz += Double(punti[i * 3 + 2])
        }
        // Se nemmeno metà dei punti sta alla stessa distanza, lì dentro non c'è un oggetto solo
        if vicini < MINIMO || vicini * 2 < quanti { return NIENTE }
        let mezzo: [Float] = [Float(mx / Double(vicini)), Float(my / Double(vicini)), Float(mz / Double(vicini))]
        let lontano: Float = lunga(mezzo[0] - occhio[0], mezzo[1] - occhio[1], mezzo[2] - occhio[2])
        if !(lontano > 0.05) { return NIENTE }
        let mira: [Float] = [(mezzo[0] - occhio[0]) / lontano, (mezzo[1] - occhio[1]) / lontano, (mezzo[2] - occhio[2]) / lontano]

        var buoni = vicini
        var piano = true
        var pieno = false
        var pn = [Float](repeating: 0, count: 3), pc = [Float](repeating: 0, count: 3)
        var giro = 0
        while giro < 3 && piano {
            piano = minimiQuadrati(punti, quanti, buono, &centro, &normale)
            if !piano { break }
            // Quanto dista ogni punto dal piano; la distanza di mezzo dice quanto trema la profondità
            var n = 0
            for i in 0..<quanti {
                if buono[i] {
                    lavoro[n] = abs(Piano.scarto(punti, i, centro, normale))
                    n += 1
                }
            }
            lavoro[0..<n].sort(by: inOrdine)
            // Fuori chi sta oltre tre volte la distanza di mezzo, ma mai chi sta entro quattro millesimi della distanza
            let soglia: Float = piuGrande(3 * lavoro[n / 2], 0.004 * lontano)
            let prima = buoni
            buoni = 0
            for i in 0..<quanti {
                buono[i] = vicino[i] && abs(Piano.scarto(punti, i, centro, normale)) <= soglia
                if buono[i] { buoni += 1 }
            }
            if buoni < MINIMO { piano = false }
            else if buoni == prima { break }
            giro += 1
        }
        if piano { piano = minimiQuadrati(punti, quanti, buono, &centro, &normale) }
        if piano {
            // Quanto tremano i punti attorno al piano, e quanto sono sparsi di lato e in altezza
            var rx: Float = normale[2], ry: Float = 0, rz: Float = -normale[0]
            var l: Float = lunga(rx, ry, rz)
            if l < 0.2 {
                rx = 1
                ry = 0
                rz = 0
                let d: Float = normale[0]
                rx -= d * normale[0]
                ry -= d * normale[1]
                rz -= d * normale[2]
                l = lunga(rx, ry, rz)
            }
            rx /= l
            ry /= l
            rz /= l
            let ux: Float = normale[1] * rz - normale[2] * ry
            let uy: Float = normale[2] * rx - normale[0] * rz
            let uz: Float = normale[0] * ry - normale[1] * rx
            var trema: Double = 0, largo: Double = 0, alto: Double = 0
            for i in 0..<quanti {
                if !buono[i] { continue }
                let x: Float = punti[i * 3] - centro[0], y: Float = punti[i * 3 + 1] - centro[1], z: Float = punti[i * 3 + 2] - centro[2]
                let s: Float = x * normale[0] + y * normale[1] + z * normale[2]
                let r: Float = x * rx + y * ry + z * rz
                let u: Float = x * ux + y * uy + z * uz
                trema += Double(s * s)
                largo += Double(r * r)
                alto += Double(u * u)
            }
            let t = Float((trema / Double(buoni)).squareRoot())
            let stretto = Float((piuPiccolo(largo, alto) / Double(buoni)).squareRoot())
            var verso: Float = -(mira[0] * normale[0] + mira[1] * normale[1] + mira[2] * normale[2])
            if verso < 0 {
                normale[0] = -normale[0]
                normale[1] = -normale[1]
                normale[2] = -normale[2]
                verso = -verso
            }
            // Vale tutto il piano se trema poco, non è visto di taglio e l'oggetto è abbastanza largo nei due versi
            pieno = t <= piuGrande(0.01, 0.04 * lontano) && verso >= 0.2 && stretto > 1e-4 && t / (3 * stretto) < DUBBIO
            // Un cartello sta quasi sempre in piedi: il piano inclinato si prende solo se lo è di oltre quindici gradi
            if pieno && abs(normale[1]) > 0.26 && t / (3 * stretto) < DUBBIO / 2 { return PIENO }
            if pieno {
                pn[0] = normale[0]
                pn[1] = normale[1]
                pn[2] = normale[2]
                pc[0] = centro[0]
                pc[1] = centro[1]
                pc[2] = centro[2]
            }
        }

        // Il piano in piedi: si guarda solo come i punti buoni si dispongono visti dall'alto
        if !piano { buono = vicino }
        var cx: Double = 0, cy: Double = 0, cz: Double = 0
        var n = 0
        for i in 0..<quanti {
            if !buono[i] { continue }
            cx += Double(punti[i * 3])
            cy += Double(punti[i * 3 + 1])
            cz += Double(punti[i * 3 + 2])
            n += 1
        }
        cx /= Double(n)
        cy /= Double(n)
        cz /= Double(n)
        var xx: Double = 0, xz: Double = 0, zz: Double = 0
        for i in 0..<quanti {
            if !buono[i] { continue }
            let x: Double = Double(punti[i * 3]) - cx, z: Double = Double(punti[i * 3 + 2]) - cz
            xx += x * x
            xz += x * z
            zz += z * z
        }
        centro[0] = Float(cx)
        centro[1] = Float(cy)
        centro[2] = Float(cz)
        // La direzione in cui i punti sono più sparsi è la traccia del piano per terra; la normale le sta di traverso
        let meta: Double = (xx + zz) / 2, scarto: Double = ((xx - zz) * (xx - zz) / 4 + xz * xz).squareRoot()
        let grande: Double = meta + scarto, piccolo: Double = piuGrande(0, meta - scarto)
        if grande > 1e-12 {
            let angolo: Double = 0.5 * atan2(2 * xz, xx - zz)
            var nx = Float(-sin(angolo)), nz = Float(cos(angolo))
            let t = Float((piccolo / Double(n)).squareRoot())
            let sparso = Float((grande / Double(n)).squareRoot())
            var verso: Float = -(mira[0] * nx + mira[2] * nz)
            if verso < 0 {
                nx = -nx
                nz = -nz
                verso = -verso
            }
            if t <= piuGrande(0.01, 0.04 * lontano) && verso >= 0.2 && t / (3 * sparso) < DUBBIO {
                normale[0] = nx
                normale[1] = 0
                normale[2] = nz
                return IN_PIEDI
            }
        }
        if pieno {
            normale[0] = pn[0]
            normale[1] = pn[1]
            normale[2] = pn[2]
            centro[0] = pc[0]
            centro[1] = pc[1]
            centro[2] = pc[2]
            return PIENO
        }
        inPiedi(mira, &normale)
        return DISTANZA
    }

    private static func scarto(_ punti: [Float], _ i: Int, _ centro: [Float], _ normale: [Float]) -> Float {
        return (punti[i * 3] - centro[0]) * normale[0] + (punti[i * 3 + 1] - centro[1]) * normale[1] + (punti[i * 3 + 2] - centro[2]) * normale[2]
    }

    private static func lunga(_ x: Float, _ y: Float, _ z: Float) -> Float {
        return (x * x + y * y + z * z).squareRoot()
    }

    /** Il piano ai minimi quadrati tra i punti buoni. Falso se i punti stanno in fila o tutti nello stesso posto. */
    private static func minimiQuadrati(_ punti: [Float], _ quanti: Int, _ buono: [Bool], _ centro: inout [Float], _ normale: inout [Float]) -> Bool {
        var cx: Double = 0, cy: Double = 0, cz: Double = 0
        var n = 0
        for i in 0..<quanti {
            if !buono[i] { continue }
            cx += Double(punti[i * 3])
            cy += Double(punti[i * 3 + 1])
            cz += Double(punti[i * 3 + 2])
            n += 1
        }
        if n < 3 { return false }
        cx /= Double(n)
        cy /= Double(n)
        cz /= Double(n)
        var xx: Double = 0, xy: Double = 0, xz: Double = 0, yy: Double = 0, yz: Double = 0, zz: Double = 0
        for i in 0..<quanti {
            if !buono[i] { continue }
            let x: Double = Double(punti[i * 3]) - cx
            let y: Double = Double(punti[i * 3 + 1]) - cy
            let z: Double = Double(punti[i * 3 + 2]) - cz
            xx += x * x
            xy += x * y
            xz += x * z
            yy += y * y
            yz += y * z
            zz += z * z
        }
        // Per ogni asse, il piano che meglio spiega quella coordinata con le altre due: si pesa ognuno con quanto è
        // ben determinato, e si sommano. È il modo che non richiede di sapere prima com'è girato il piano
        var nx: Double = 0, ny: Double = 0, nz: Double = 0
        let dx: Double = yy * zz - yz * yz
        let dy: Double = xx * zz - xz * xz
        let dz: Double = xx * yy - xy * xy
        let massimo: Double = piuGrande(dx, piuGrande(dy, dz))
        if !(massimo > 1e-18) { return false }
        let ax: Double = dx, ay: Double = xz * yz - xy * zz, az: Double = xy * yz - xz * yy
        let bx: Double = xz * yz - xy * zz, by: Double = dy, bz: Double = xy * xz - yz * xx
        let gx: Double = xy * yz - xz * yy, gy: Double = xy * xz - yz * xx, gz: Double = dz
        // I tre vettori puntano nella stessa direzione, a meno del verso: si allineano a quello più sicuro
        let rx: Double, ry: Double, rz: Double
        if dx >= dy && dx >= dz {
            rx = ax
            ry = ay
            rz = az
        } else if dy >= dz {
            rx = bx
            ry = by
            rz = bz
        } else {
            rx = gx
            ry = gy
            rz = gz
        }
        let tre: [(Double, Double, Double, Double)] = [(ax, ay, az, dx), (bx, by, bz, dy), (gx, gy, gz, dz)]
        for v in tre {
            let l: Double = (v.0 * v.0 + v.1 * v.1 + v.2 * v.2).squareRoot()
            if !(l > 0) { continue }
            let segno: Double = v.0 * rx + v.1 * ry + v.2 * rz < 0 ? -1 : 1
            let peso: Double = v.3 * v.3 * segno / l
            nx += v.0 * peso
            ny += v.1 * peso
            nz += v.2 * peso
        }
        let l: Double = (nx * nx + ny * ny + nz * nz).squareRoot()
        if !(l > 0) { return false }
        centro[0] = Float(cx)
        centro[1] = Float(cy)
        centro[2] = Float(cz)
        normale[0] = Float(nx / l)
        normale[1] = Float(ny / l)
        normale[2] = Float(nz / l)
        return true
    }

    /**
     * Dove la linea che parte dall'occhio incontra il piano.
     *
     * - Parameter raggi:   le direzioni, lunghe uno: tre valori ognuna
     * - Parameter quale:   quale direzione
     * - Parameter fuori:   esce il punto, contato dall'occhio
     * - Returns: falso se la linea non lo incontra davanti, o lo sfiora di taglio
     */
    static func incontra(_ raggi: [Float], _ quale: Int, _ occhio: [Float], _ centro: [Float], _ normale: [Float], _ fuori: inout [Float], _ dove: Int) -> Bool {
        let quota: Float = (centro[0] - occhio[0]) * normale[0] + (centro[1] - occhio[1]) * normale[1] + (centro[2] - occhio[2]) * normale[2]
        let verso: Float = raggi[quale * 3] * normale[0] + raggi[quale * 3 + 1] * normale[1] + raggi[quale * 3 + 2] * normale[2]
        if !(abs(verso) > 0.12) { return false }
        let t: Float = quota / verso
        if !(t > 0.02 && t < 80) { return false }
        fuori[dove] = raggi[quale * 3] * t
        fuori[dove + 1] = raggi[quale * 3 + 1] * t
        fuori[dove + 2] = raggi[quale * 3 + 2] * t
        return true
    }

    /**
     * Un piano in piedi, rivolto a chi guarda, che passa per un punto: è come sta di solito un cartello lontano,
     * quando non si riesce a leggerne l'inclinazione.
     *
     * - Parameter mira:     direzione in cui si guarda il punto, lunga uno
     * - Parameter normale:  esce la normale
     */
    static func inPiedi(_ mira: [Float], _ normale: inout [Float]) {
        let l: Float = (mira[0] * mira[0] + mira[2] * mira[2]).squareRoot()
        if l > 0.3 {
            normale[0] = -mira[0] / l
            normale[1] = 0
            normale[2] = -mira[2] / l
        } else {
            // Si guarda quasi dritto in su o in giù: il piano si prende di fronte
            normale[0] = -mira[0]
            normale[1] = -mira[1]
            normale[2] = -mira[2]
        }
    }

    /**
     * Il rettangolo, disteso sul piano, che racchiude l'oggetto: la sua larghezza è presa in orizzontale e l'altezza
     * in verticale, come le misurerebbe un metro. Per un tondo sono due diametri, per un triangolo base e altezza.
     *
     * - Parameter punti:    i punti del contorno sul piano: x, y, z uno dopo l'altro
     * - Parameter quanti:   quanti sono
     * - Parameter normale:  la normale del piano
     * - Parameter destra:   verso destra per chi guarda lo schermo
     * - Parameter alto:     verso l'alto per chi guarda lo schermo
     * - Parameter fuori:    escono i quattro angoli: in basso a sinistra, in basso a destra, in alto a destra, in alto a sinistra
     * - Returns: falso se i punti non bastano
     */
    static func riquadro(_ punti: [Float], _ quanti: Int, _ normale: [Float], _ destra: [Float], _ alto: [Float], _ fuori: inout [Float]) -> Bool {
        if quanti < 3 { return false }
        // L'orizzontale del piano: perpendicolare alla verticale del mondo e alla normale
        var rx: Float = normale[2]
        var ry: Float = 0
        var rz: Float = -normale[0]
        var l: Float = (rx * rx + rz * rz).squareRoot()
        if l < 0.25 {
            // Piano quasi disteso per terra: non ha una verticale, e si prende la destra di chi guarda
            let d: Float = destra[0] * normale[0] + destra[1] * normale[1] + destra[2] * normale[2]
            rx = destra[0] - d * normale[0]
            ry = destra[1] - d * normale[1]
            rz = destra[2] - d * normale[2]
            l = (rx * rx + ry * ry + rz * rz).squareRoot()
            if !(l > 1e-4) { return false }
        }
        rx /= l
        ry /= l
        rz /= l
        if rx * destra[0] + ry * destra[1] + rz * destra[2] < 0 {
            rx = -rx
            ry = -ry
            rz = -rz
        }
        var ux: Float = normale[1] * rz - normale[2] * ry
        var uy: Float = normale[2] * rx - normale[0] * rz
        var uz: Float = normale[0] * ry - normale[1] * rx
        if ux * alto[0] + uy * alto[1] + uz * alto[2] < 0 {
            ux = -ux
            uy = -uy
            uz = -uz
        }
        var r0: Float = Float.greatestFiniteMagnitude, r1: Float = -Float.greatestFiniteMagnitude, u0: Float = Float.greatestFiniteMagnitude, u1: Float = -Float.greatestFiniteMagnitude
        for i in 0..<quanti {
            let x: Float = punti[i * 3] - punti[0]
            let y: Float = punti[i * 3 + 1] - punti[1]
            let z: Float = punti[i * 3 + 2] - punti[2]
            let r: Float = x * rx + y * ry + z * rz
            let u: Float = x * ux + y * uy + z * uz
            r0 = piuPiccolo(r0, r)
            r1 = piuGrande(r1, r)
            u0 = piuPiccolo(u0, u)
            u1 = piuGrande(u1, u)
        }
        let rr: [Float] = [r0, r1, r1, r0]
        let uu: [Float] = [u0, u0, u1, u1]
        for i in 0..<4 {
            fuori[i * 3] = punti[0] + rr[i] * rx + uu[i] * ux
            fuori[i * 3 + 1] = punti[1] + rr[i] * ry + uu[i] * uy
            fuori[i * 3 + 2] = punti[2] + rr[i] * rz + uu[i] * uz
        }
        return true
    }

    /** Vero se il punto (x, y) sta dentro il poligono dato come coppie x, y. */
    static func dentro(_ poligono: [Float], _ quanti: Int, _ x: Float, _ y: Float) -> Bool {
        var si = false
        var i = 0, j = quanti - 1
        while i < quanti {
            let xi: Float = poligono[i * 2], yi: Float = poligono[i * 2 + 1]
            let xj: Float = poligono[j * 2], yj: Float = poligono[j * 2 + 1]
            if (yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi { si = !si }
            j = i
            i += 1
        }
        return si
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

/** Il più grande dei due, come `Math.max` di Java: un non numero vince sempre, zero batte meno zero. */
@inline(__always)
fileprivate func piuGrande(_ a: Float, _ b: Float) -> Float {
    if a != a { return a }
    if a == 0 && b == 0 && a.sign == .minus { return b }
    return a >= b ? a : b
}

@inline(__always)
fileprivate func piuGrande(_ a: Double, _ b: Double) -> Double {
    if a != a { return a }
    if a == 0 && b == 0 && a.sign == .minus { return b }
    return a >= b ? a : b
}

/** Il più piccolo dei due, come `Math.min` di Java: un non numero vince sempre, meno zero batte zero. */
@inline(__always)
fileprivate func piuPiccolo(_ a: Float, _ b: Float) -> Float {
    if a != a { return a }
    if a == 0 && b == 0 && b.sign == .minus { return b }
    return a <= b ? a : b
}

@inline(__always)
fileprivate func piuPiccolo(_ a: Double, _ b: Double) -> Double {
    if a != a { return a }
    if a == 0 && b == 0 && b.sign == .minus { return b }
    return a <= b ? a : b
}
