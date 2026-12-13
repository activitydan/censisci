import Foundation

/**
 * Trova, in un'immagine in grigi, il quadrilatero dai bordi dritti che sta attorno a un punto: il contorno di un cartello,
 * come fa uno scanner con i bordi di un foglio. Poi ne ricava la forma vera nello spazio.
 *
 * Come cerca: ogni punto in cui l'immagine cambia tono vota per le rette che possono passargli sopra; le rette più
 * votate sono i candidati ai lati. Tra tutte le quaterne di rette che chiudono il punto si tengono quelle con i quattro
 * lati coperti davvero da un bordo. Poi conta dove i bordi finiscono: i lati di un cartello si fermano agli angoli,
 * mentre gli spigoli di un palazzo, o la riga che divide un cartello in due fasce, proseguono oltre. Tra le forme dal
 * bordo netto si sceglie la più grande, contando la metà quelle con un lato che prosegue e un quarto quelle con due:
 * così, di un cartello con la cornice dipinta, si prende il bordo di fuori. Le scritte non fanno rette lunghe.
 *
 * Non usa niente di Android: si prova sul computer.
 */
final class Sagoma {

    /** Direzioni in cui si cercano le rette: una ogni grado e mezzo. */
    private static let ANGOLI = 240
    private static let MAX_RETTE = 64
    private static let MAX_FORME = 800
    /** Una retta più vicina di così al punto non può essere un lato. */
    private static let PIU_VICINA: Float = 5
    /** Quanta parte di un lato deve stare sopra un bordo vero. */
    private static let COPERTO: Float = 0.62
    /** Si sceglie tra le forme nitide almeno tanto, rispetto alla più nitida. */
    private static let NITIDA: Float = 0.3
    /** Quanti capi di lato possono proseguire oltre il loro angolo, al massimo, su otto. */
    private static let APERTI = 2
    private static let COS: UnsafeMutablePointer<Float> = {
        let t = nuovi(ANGOLI, Float(0))
        for i in 0..<ANGOLI { t[i] = Float(cos(2 * Double.pi * Double(i) / Double(ANGOLI))) }
        return t
    }()
    private static let SEN: UnsafeMutablePointer<Float> = {
        let t = nuovi(ANGOLI, Float(0))
        for i in 0..<ANGOLI { t[i] = Float(sin(2 * Double.pi * Double(i) / Double(ANGOLI))) }
        return t
    }()

    // Gli spazi di lavoro sono memoria nuda, tenuta dall'oggetto: la ricerca gira sulle immagini della fotocamera,
    // e i controlli che Swift fa a ogni lettura di un vettore la rallenterebbero. Accanto a ognuno, dove serve, la sua lunghezza
    private var capienza = 0
    private var gx = nuovi(0, Float(0))
    private var gy = nuovi(0, Float(0))
    private var forza = nuovi(0, Float(0))
    private var bordi = 0
    /** Per ogni punto di bordo: dove sta rispetto al punto di partenza, verso dove cambia il tono, quanto è netto. */
    private var bx = nuovi(0, Float(0))
    private var by = nuovi(0, Float(0))
    private var ux = nuovi(0, Float(0))
    private var uy = nuovi(0, Float(0))
    private var bm = nuovi(0, Float(0))
    private var direzione = nuovi(0, Int16(0))
    private var preso = nuovi(0, false)
    private var bxLunghezza = 0
    private let cima = nuovi(ANGOLI, Int32(0))
    private let doveCima = nuovi(ANGOLI, Int32(0))
    private let daRifare = nuovi(ANGOLI, false)
    private var raggi = 0
    private var voti = nuovi(0, Int32(0))
    private var votiLunghezza = 0

    private let nx = nuovi(MAX_RETTE, Float(0))
    private let ny = nuovi(MAX_RETTE, Float(0))
    private let rho = nuovi(MAX_RETTE, Float(0))
    private let votiRetta = nuovi(MAX_RETTE, Int32(0))
    private var rette = 0
    private var celle = 0
    private var forzaCella = nuovi(0, Float(0))
    private var pieneFino = nuovi(0, Int32(0))
    private var forzaFino = nuovi(0, Float(0))
    private var forteFino = nuovi(0, Int32(0))
    private var forzaCellaLunghezza = 0

    private let formaRette = nuovi(MAX_FORME * 4, Int32(0))
    private let formaNitida = nuovi(MAX_FORME, Float(0))
    private let formaArea = nuovi(MAX_FORME, Float(0))
    private let formaAperti = nuovi(MAX_FORME, Int32(0))
    private let a2 = nuovi(2, Float(0))
    private let b2 = nuovi(2, Float(0))
    private let c2 = nuovi(2, Float(0))
    private let d2 = nuovi(2, Float(0))
    /** Dall'ultimo lato guardato: quanto è netto il suo bordo e quanti dei suoi due capi proseguono oltre l'angolo. */
    private var latoNitido: Float = 0
    private var latoAperti = 0
    /** L'immagine e il punto dell'ultima ricerca. */
    private var larga = 0
    private var alta = 0
    private var daX: Float = 0
    private var daY: Float = 0

    /** I quattro angoli trovati, in ordine lungo il contorno: x e y in punti dell'immagine. */
    var angoli = [Float](repeating: 0, count: 8)
    /** Quanto è netto il bordo più debole dei quattro: toni di grigio per punto. */
    var nitidezza: Float = 0

    init() {}

    deinit {
        gx.deallocate()
        gy.deallocate()
        forza.deallocate()
        bx.deallocate()
        by.deallocate()
        ux.deallocate()
        uy.deallocate()
        bm.deallocate()
        direzione.deallocate()
        preso.deallocate()
        cima.deallocate()
        doveCima.deallocate()
        daRifare.deallocate()
        voti.deallocate()
        nx.deallocate()
        ny.deallocate()
        rho.deallocate()
        votiRetta.deallocate()
        forzaCella.deallocate()
        pieneFino.deallocate()
        forzaFino.deallocate()
        forteFino.deallocate()
        formaRette.deallocate()
        formaNitida.deallocate()
        formaArea.deallocate()
        formaAperti.deallocate()
        a2.deallocate()
        b2.deallocate()
        c2.deallocate()
        d2.deallocate()
    }

    /**
     * - Parameter grigi:  l'immagine, una riga dopo l'altra, un byte per punto
     * - Parameter sx:     il punto attorno a cui cercare
     * - Returns: vero se attorno al punto c'è un quadrilatero: allora gli angoli sono in `angoli`
     */
    func cerca(_ grigi: [UInt8], _ w: Int, _ h: Int, _ sx: Float, _ sy: Float) -> Bool {
        return grigi.withUnsafeBufferPointer { g in cercaIn(g, w, h, sx, sy) }
    }

    /** La ricerca vera, sull'immagine tenuta ferma in memoria. */
    private func cercaIn(_ grigi: UnsafeBufferPointer<UInt8>, _ w: Int, _ h: Int, _ sx: Float, _ sy: Float) -> Bool {
        let ANGOLI = Sagoma.ANGOLI, MAX_RETTE = Sagoma.MAX_RETTE, MAX_FORME = Sagoma.MAX_FORME
        let COS = Sagoma.COS, SEN = Sagoma.SEN
        if w < 32 || h < 32 || !(sx >= 4 && sy >= 4 && sx < Float(w - 4) && sy < Float(h - 4)) { return false }
        // Come in Java: un'immagine più corta di quanto dichiara è un errore
        precondition(grigi.count >= w * h)
        let grigi = grigi.baseAddress.unsafelyUnwrapped
        prepara(w, h)
        larga = w
        alta = h
        daX = sx
        daY = sy
        let gx = self.gx, gy = self.gy, forza = self.forza
        let raggi = self.raggi, celle = self.celle
        let voti = self.voti
        let nx = self.nx, ny = self.ny, rho = self.rho
        let a2 = self.a2, b2 = self.b2, c2 = self.c2, d2 = self.d2

        // Dove l'immagine cambia tono, e in che direzione
        var somma: Double = 0
        for y in 1..<(h - 1) {
            let r = y * w
            for x in 1..<(w - 1) {
                let k = r + x
                let a = Int32(grigi[k - w - 1])
                let b = Int32(grigi[k - w])
                let c = Int32(grigi[k - w + 1])
                let d = Int32(grigi[k - 1])
                let f = Int32(grigi[k + 1])
                let g = Int32(grigi[k + w - 1])
                let i = Int32(grigi[k + w])
                let l = Int32(grigi[k + w + 1])
                let vx: Float = Float((c - a) + 2 * (f - d) + (l - g)) / 8
                let vy: Float = Float((g - a) + 2 * (i - b) + (l - c)) / 8
                let m: Float = (vx * vx + vy * vy).squareRoot()
                gx[k] = vx
                gy[k] = vy
                forza[k] = m
                somma += Double(m)
            }
        }
        var soglia: Float = piuGrande(5, 1.3 * Float(somma / Double((w - 2) * (h - 2))))
        var tanti = 0
        for _ in 0..<4 {
            tanti = 0
            for y in 1..<(h - 1) {
                var k = y * w + 1
                for _ in 1..<(w - 1) {
                    if forza[k] >= soglia { tanti += 1 }
                    k += 1
                }
            }
            // Troppi punti di bordo: è una trama, non un contorno. Si alza la soglia
            if tanti <= w * h * 3 / 10 { break }
            soglia *= 1.5
        }
        if tanti < 40 || tanti > w * h * 3 / 10 { return false }
        if bxLunghezza < tanti {
            bx.deallocate()
            by.deallocate()
            ux.deallocate()
            uy.deallocate()
            bm.deallocate()
            direzione.deallocate()
            preso.deallocate()
            bx = nuovi(tanti, Float(0))
            by = nuovi(tanti, Float(0))
            ux = nuovi(tanti, Float(0))
            uy = nuovi(tanti, Float(0))
            bm = nuovi(tanti, Float(0))
            direzione = nuovi(tanti, Int16(0))
            preso = nuovi(tanti, false)
            bxLunghezza = tanti
        }
        let bx = self.bx, by = self.by, ux = self.ux, uy = self.uy, bm = self.bm, direzione = self.direzione, preso = self.preso
        var bordi = 0
        for y in 1..<(h - 1) {
            let r = y * w
            for x in 1..<(w - 1) {
                let k = r + x
                let m: Float = forza[k]
                if m < soglia { continue }
                bx[bordi] = Float(x) - sx
                by[bordi] = Float(y) - sy
                ux[bordi] = gx[k] / m
                uy[bordi] = gy[k] / m
                bm[bordi] = m
                let verso = arrotonda(Float(atan2(Double(gy[k]), Double(gx[k])) * Double(ANGOLI) / (2 * Double.pi)))
                direzione[bordi] = Int16(truncatingIfNeeded: (verso % ANGOLI + ANGOLI) % ANGOLI)
                preso[bordi] = false
                bordi += 1
            }
        }
        self.bordi = bordi

        // Ogni punto di bordo vota per le rette che gli passano sopra con la sua direzione, o poco diversa.
        // Il voto pesa quanto è netto il bordo: le righe lunghe ma deboli di un muro non devono togliere il posto
        // ai lati, più corti ma netti, di un cartello
        voti.initialize(repeating: 0, count: ANGOLI * raggi)
        for e in 0..<bordi { vota(e, 1) }

        // Le rette, dalla più votata. Presa una, si tolgono i voti dei suoi punti: altrimenti una retta forte copre
        // con le sue code quella più debole che le corre accanto, come il bordo di un cartello accanto alla cornice dipinta
        let minimo = tronca(Double(Float(max(10, min(w, h) / 20)) * soglia))
        for t in 0..<ANGOLI { cimaDi(t) }
        var rette = 0
        while rette < MAX_RETTE {
            var t = 0
            for i in 1..<ANGOLI where cima[i] > cima[t] { t = i }
            let v = Int(cima[t])
            if v < minimo { break }
            let q = Int(doveCima[t])
            nx[rette] = COS[t]
            ny[rette] = SEN[t]
            rho[rette] = Float(q)
            votiRetta[rette] = Int32(v)
            rette += 1
            let cosT: Float = COS[t], senT: Float = SEN[t], qF = Float(q)
            for e in 0..<bordi {
                if preso[e] { continue }
                let fuori: Float = bx[e] * cosT + by[e] * senT - qF
                if fuori > 2.5 || fuori < -2.5 { continue }
                let verso: Float = ux[e] * cosT + uy[e] * senT
                if verso < 0.97 && verso > -0.97 { continue }
                preso[e] = true
                vota(e, -1)
            }
            // Quel che resta in cima non deve tornare: la stessa retta non si prende due volte
            voti[t * raggi + q] = 0
            daRifare[t] = true
            for i in 0..<ANGOLI {
                if !daRifare[i] { continue }
                daRifare[i] = false
                cimaDi(i)
            }
        }
        self.rette = rette
        if rette < 4 { return false }

        // Per ogni retta, dove è coperta da un bordo vero e quanto è netto lì
        let forzaCella = self.forzaCella, pieneFino = self.pieneFino, forzaFino = self.forzaFino, forteFino = self.forteFino
        forzaCella.initialize(repeating: 0, count: rette * celle)
        for e in 0..<bordi {
            let dx: Float = bx[e]
            let dy: Float = by[e]
            let m: Float = bm[e]
            let vx: Float = ux[e]
            let vy: Float = uy[e]
            for i in 0..<rette {
                let fuori: Float = dx * nx[i] + dy * ny[i] - rho[i]
                if fuori > 1.5 || fuori < -1.5 { continue }
                let verso: Float = vx * nx[i] + vy * ny[i]
                if verso < 0.92 && verso > -0.92 { continue }
                let cella = i * celle + Int((-dx * ny[i] + dy * nx[i]).rounded(.down)) + raggi
                if m > forzaCella[cella] { forzaCella[cella] = m }
            }
        }
        for i in 0..<rette {
            let da = i * celle
            var piene: Int32 = 0
            var tanta: Float = 0
            var forti: Int32 = 0
            for c in 0..<celle {
                let qui: Float = forzaCella[da + c]
                // Un buco di un punto solo non interrompe un bordo
                let piena = qui > 0 || (c > 0 && forzaCella[da + c - 1] > 0) || (c + 1 < celle && forzaCella[da + c + 1] > 0)
                if piena { piene += 1 }
                if qui > 0 {
                    tanta += qui
                    forti += 1
                }
                pieneFino[da + c] = piene
                forzaFino[da + c] = tanta
                forteFino[da + c] = forti
            }
        }

        // Le quaterne di rette che chiudono il punto: a e c una di fronte all'altra, b e d di traverso
        let corto: Float = piuGrande(16, 0.1 * Float(min(w, h)))
        var forme = 0
        for a in 0..<rette {
            for c in (a + 1)..<max(a + 1, rette) {
                if nx[a] * nx[c] + ny[a] * ny[c] > -0.906 { continue }
                for b in 0..<rette {
                    if b == a || b == c { continue }
                    let ab: Float = nx[a] * nx[b] + ny[a] * ny[b]
                    if ab > 0.574 || ab < -0.574 || nx[a] * ny[b] - ny[a] * nx[b] <= 0 { continue }
                    for d in 0..<rette {
                        if d == a || d == b || d == c { continue }
                        let ad: Float = nx[a] * nx[d] + ny[a] * ny[d]
                        if ad > 0.574 || ad < -0.574 || nx[a] * ny[d] - ny[a] * nx[d] >= 0 { continue }
                        if nx[b] * nx[d] + ny[b] * ny[d] > -0.82 { continue }
                        if !incontro(a, b, a2) || !incontro(b, c, b2) || !incontro(c, d, c2) || !incontro(d, a, d2) { continue }
                        if !dentro(a2, c, d) || !dentro(b2, d, a) || !dentro(c2, a, b) || !dentro(d2, b, c) { continue }
                        if !Sagoma.nellImmagine(a2, sx, sy, w, h) || !Sagoma.nellImmagine(b2, sx, sy, w, h) || !Sagoma.nellImmagine(c2, sx, sy, w, h) || !Sagoma.nellImmagine(d2, sx, sy, w, h) { continue }
                        if !copre(a, d2, a2, corto) { continue }
                        var nitida: Float = latoNitido
                        var aperti = latoAperti
                        if !copre(b, a2, b2, corto) { continue }
                        nitida = piuPiccolo(nitida, latoNitido)
                        aperti += latoAperti
                        if !copre(c, b2, c2, corto) { continue }
                        nitida = piuPiccolo(nitida, latoNitido)
                        aperti += latoAperti
                        if !copre(d, c2, d2, corto) { continue }
                        nitida = piuPiccolo(nitida, latoNitido)
                        aperti += latoAperti
                        if aperti > Sagoma.APERTI { continue }
                        let area: Float = 0.5 * abs((a2[0] * b2[1] - b2[0] * a2[1]) + (b2[0] * c2[1] - c2[0] * b2[1]) + (c2[0] * d2[1] - d2[0] * c2[1]) + (d2[0] * a2[1] - a2[0] * d2[1]))
                        if forme < MAX_FORME {
                            formaAperti[forme] = Int32(aperti)
                            formaRette[forme * 4] = Int32(a)
                            formaRette[forme * 4 + 1] = Int32(b)
                            formaRette[forme * 4 + 2] = Int32(c)
                            formaRette[forme * 4 + 3] = Int32(d)
                            formaNitida[forme] = nitida
                            formaArea[forme] = area
                            forme += 1
                        }
                    }
                }
            }
        }
        if forme == 0 { return false }
        var piuNitida: Float = 0
        for i in 0..<forme where formaNitida[i] > piuNitida { piuNitida = formaNitida[i] }
        var scelta = -1
        var meglio: Float = 0
        for i in 0..<forme {
            if formaNitida[i] < Sagoma.NITIDA * piuNitida { continue }
            // Ogni capo che prosegue oltre il suo angolo dimezza il valore della forma
            let vale: Float = formaArea[i] / Float(1 << Int(formaAperti[i]))
            if scelta < 0 || vale > meglio {
                scelta = i
                meglio = vale
            }
        }
        precondition(scelta >= 0)
        let a = Int(formaRette[scelta * 4])
        let b = Int(formaRette[scelta * 4 + 1])
        let c = Int(formaRette[scelta * 4 + 2])
        let d = Int(formaRette[scelta * 4 + 3])
        nitidezza = formaNitida[scelta]

        // Ogni lato si rifà passando in mezzo ai punti del suo bordo: così gli angoli vengono più fini di un punto
        for _ in 0..<2 {
            if !incontro(a, b, a2) || !incontro(b, c, b2) || !incontro(c, d, c2) || !incontro(d, a, d2) { return false }
            affina(a, d2, a2)
            affina(b, a2, b2)
            affina(c, b2, c2)
            affina(d, c2, d2)
        }
        if !incontro(a, b, a2) || !incontro(b, c, b2) || !incontro(c, d, c2) || !incontro(d, a, d2) { return false }
        angoli[0] = a2[0] + sx
        angoli[1] = a2[1] + sy
        angoli[2] = b2[0] + sx
        angoli[3] = b2[1] + sy
        angoli[4] = c2[0] + sx
        angoli[5] = c2[1] + sy
        angoli[6] = d2[0] + sx
        angoli[7] = d2[1] + sy
        for v in angoli where v.isNaN || v.isInfinite { return false }
        return true
    }

    private func prepara(_ w: Int, _ h: Int) {
        let ANGOLI = Sagoma.ANGOLI, MAX_RETTE = Sagoma.MAX_RETTE
        let punti = w * h
        if punti > capienza {
            capienza = punti
            gx.deallocate()
            gy.deallocate()
            forza.deallocate()
            gx = nuovi(punti, Float(0))
            gy = nuovi(punti, Float(0))
            forza = nuovi(punti, Float(0))
        }
        raggi = tronca((Double(w) * Double(w) + Double(h) * Double(h)).squareRoot().rounded(.up)) + 2
        celle = 2 * raggi + 1
        if votiLunghezza < ANGOLI * raggi {
            voti.deallocate()
            voti = nuovi(ANGOLI * raggi, Int32(0))
            votiLunghezza = ANGOLI * raggi
        }
        if forzaCellaLunghezza < MAX_RETTE * celle {
            forzaCella.deallocate()
            pieneFino.deallocate()
            forzaFino.deallocate()
            forteFino.deallocate()
            forzaCella = nuovi(MAX_RETTE * celle, Float(0))
            pieneFino = nuovi(MAX_RETTE * celle, Int32(0))
            forzaFino = nuovi(MAX_RETTE * celle, Float(0))
            forteFino = nuovi(MAX_RETTE * celle, Int32(0))
            forzaCellaLunghezza = MAX_RETTE * celle
        }
    }

    /** Il punto di bordo dà (segno 1) o ritira (segno -1) il suo voto alle rette che gli passano sopra. */
    @inline(__always)
    private func vota(_ e: Int, _ segno: Int32) {
        let ANGOLI = Sagoma.ANGOLI
        let COS = Sagoma.COS, SEN = Sagoma.SEN
        let peso: Int32 = segno * (bm[e] >= 64 ? 64 : Int32(bm[e]))
        let base = Int(direzione[e])
        let x: Float = bx[e], y: Float = by[e]
        for s in -4...4 {
            var t = base + s
            if t < 0 { t += ANGOLI }
            else if t >= ANGOLI { t -= ANGOLI }
            var r: Float = x * COS[t] + y * SEN[t]
            if r < 0 {
                // La stessa retta, guardata dal punto: la normale va dal punto verso la retta
                r = -r
                t = t >= ANGOLI / 2 ? t - ANGOLI / 2 : t + ANGOLI / 2
            }
            let q = Int(r + 0.5)
            if r >= Sagoma.PIU_VICINA && q < raggi {
                voti[t * raggi + q] &+= peso
                if segno < 0 { daRifare[t] = true }
            }
        }
    }

    /** La retta più votata tra quelle di una direzione. */
    private func cimaDi(_ t: Int) {
        let voti = self.voti + t * raggi
        var meglio: Int32 = 0
        var dove = 0
        for q in 0..<raggi {
            if voti[q] > meglio {
                meglio = voti[q]
                dove = q
            }
        }
        cima[t] = meglio
        doveCima[t] = Int32(dove)
    }

    /** Dove si incontrano due rette, contato dal punto di partenza. */
    @inline(__always)
    private func incontro(_ i: Int, _ j: Int, _ fuori: UnsafeMutablePointer<Float>) -> Bool {
        let det: Float = nx[i] * ny[j] - ny[i] * nx[j]
        if det < 0.2 && det > -0.2 { return false }
        fuori[0] = (rho[i] * ny[j] - rho[j] * ny[i]) / det
        fuori[1] = (nx[i] * rho[j] - nx[j] * rho[i]) / det
        return true
    }

    /** L'angolo sta dalla parte del punto di partenza rispetto alle altre due rette. */
    @inline(__always)
    private func dentro(_ p: UnsafeMutablePointer<Float>, _ i: Int, _ j: Int) -> Bool {
        return p[0] * nx[i] + p[1] * ny[i] < rho[i] - 1 && p[0] * nx[j] + p[1] * ny[j] < rho[j] - 1
    }

    @inline(__always)
    private static func nellImmagine(_ p: UnsafeMutablePointer<Float>, _ sx: Float, _ sy: Float, _ w: Int, _ h: Int) -> Bool {
        let x: Float = p[0] + sx
        let y: Float = p[1] + sy
        return x >= 2 && y >= 2 && x <= Float(w) - 3 && y <= Float(h) - 3
    }

    /**
     * Quanto del lato, tra i suoi due angoli, sta sopra un bordo vero. Lascia in latoNitido quanto è netto quel bordo
     * e in latoAperti quanti dei suoi due capi proseguono oltre l'angolo. Gli estremi non si contano: lì il bordo gira.
     */
    private func copre(_ i: Int, _ da: UnsafeMutablePointer<Float>, _ a: UnsafeMutablePointer<Float>, _ corto: Float) -> Bool {
        let t1: Float = -da[0] * ny[i] + da[1] * nx[i]
        let t2: Float = -a[0] * ny[i] + a[1] * nx[i]
        let inizio: Float = piuPiccolo(t1, t2)
        let fine: Float = piuGrande(t1, t2)
        let lungo: Float = fine - inizio
        if lungo < corto { return false }
        let margine: Float = piuGrande(2, 0.06 * lungo)
        let c1 = pavimento(inizio + margine) + raggi
        let c2 = pavimento(fine - margine) + raggi
        if c1 < 1 || c2 >= celle || c2 <= c1 { return false }
        let base = i * celle
        let quante = c2 - c1 + 1
        let piene = Int(pieneFino[base + c2] - pieneFino[base + c1 - 1])
        if Float(piene) < Sagoma.COPERTO * Float(quante) { return false }
        let forti = Int(forteFino[base + c2] - forteFino[base + c1 - 1])
        latoNitido = forti > 0 ? (forzaFino[base + c2] - forzaFino[base + c1 - 1]) / Float(forti) : 0
        // Il bordo deve arrivare fino agli angoli: un lato che si ferma prima è una retta presa a prestito da altro
        let capo = arrotonda(piuGrande(4, 0.1 * lungo))
        let k1 = pavimento(inizio) + raggi + 2
        let k2 = pavimento(fine) + raggi - 2
        if k1 < 1 || k2 >= celle || k2 - capo < 0 { return false }
        // Come in Java: oltre la fine dello spazio di lavoro non si legge
        precondition(base + k1 + capo - 1 < forzaCellaLunghezza)
        if Float(pieneFino[base + k1 + capo - 1] - pieneFino[base + k1 - 1]) < 0.5 * Float(capo) { return false }
        if Float(pieneFino[base + k2] - pieneFino[base + k2 - capo]) < 0.5 * Float(capo) { return false }
        // Oltre ciascun angolo, per un tratto: se il bordo c'è ancora, netto almeno la metà del lato, il lato non finisce lì
        let oltre = arrotonda(piuGrande(6, 0.12 * lungo))
        latoAperti = 0
        // Il tratto di retta che sta dentro l'immagine: fuori non si può sapere
        var tDa: Float = -1e9
        var tA: Float = 1e9
        let x0: Float = daX + nx[i] * rho[i]
        let y0: Float = daY + ny[i] * rho[i]
        if abs(ny[i]) > 1e-4 {
            let u: Float = (x0 - 1) / ny[i]
            let v: Float = (x0 - (Float(larga) - 2)) / ny[i]
            tDa = piuGrande(tDa, piuPiccolo(u, v))
            tA = piuPiccolo(tA, piuGrande(u, v))
        }
        if abs(nx[i]) > 1e-4 {
            let u: Float = (1 - y0) / nx[i]
            let v: Float = (Float(alta) - 2 - y0) / nx[i]
            tDa = piuGrande(tDa, piuPiccolo(u, v))
            tA = piuPiccolo(tA, piuGrande(u, v))
        }
        if prosegue(base, max(tronca(Double(tDa.rounded(.up))), pavimento(inizio) - 2 - oltre) + raggi, pavimento(inizio) - 3 + raggi) { latoAperti += 1 }
        if prosegue(base, pavimento(fine) + 3 + raggi, min(pavimento(tA), pavimento(fine) + 2 + oltre) + raggi) { latoAperti += 1 }
        return true
    }

    /** Il bordo c'è ancora, dalla cella `da` alla cella `a` di una retta: coperto, e netto almeno la metà del lato appena guardato. */
    private func prosegue(_ base: Int, _ da: Int, _ a: Int) -> Bool {
        if da < 1 || a >= celle || a - da + 1 < 4 { return false }
        let quante = a - da + 1
        if Float(pieneFino[base + a] - pieneFino[base + da - 1]) < 0.6 * Float(quante) { return false }
        let forti = Int(forteFino[base + a] - forteFino[base + da - 1])
        return forti > 0 && (forzaFino[base + a] - forzaFino[base + da - 1]) / Float(forti) >= 0.5 * latoNitido
    }

    /** Rifà la retta i facendola passare in mezzo ai punti di bordo che le stanno sopra, tra i due angoli. */
    private func affina(_ i: Int, _ da: UnsafeMutablePointer<Float>, _ a: UnsafeMutablePointer<Float>) {
        let bx = self.bx, by = self.by, ux = self.ux, uy = self.uy, bm = self.bm
        let nxi: Float = nx[i], nyi: Float = ny[i], rhoi: Float = rho[i]
        let t1: Float = -da[0] * nyi + da[1] * nxi
        let t2: Float = -a[0] * nyi + a[1] * nxi
        var inizio: Float = piuPiccolo(t1, t2)
        var fine: Float = piuGrande(t1, t2)
        let margine: Float = piuGrande(2, 0.06 * (fine - inizio))
        inizio += margine
        fine -= margine
        var peso: Double = 0
        var mx: Double = 0
        var my: Double = 0
        var xx: Double = 0
        var xy: Double = 0
        var yy: Double = 0
        var quanti = 0
        for e in 0..<bordi {
            let dx: Float = bx[e]
            let dy: Float = by[e]
            let fuori: Float = dx * nxi + dy * nyi - rhoi
            if fuori > 2 || fuori < -2 { continue }
            let t: Float = -dx * nyi + dy * nxi
            if t < inizio || t > fine { continue }
            let m: Float = bm[e]
            let verso: Float = ux[e] * nxi + uy[e] * nyi
            if verso < 0.9 && verso > -0.9 { continue }
            peso += Double(m)
            mx += Double(m * dx)
            my += Double(m * dy)
            xx += Double(m * dx * dx)
            xy += Double(m * dx * dy)
            yy += Double(m * dy * dy)
            quanti += 1
        }
        if quanti < 8 || !(peso > 0) { return }
        mx /= peso
        my /= peso
        xx = xx / peso - mx * mx
        xy = xy / peso - mx * my
        yy = yy / peso - my * my
        // La direzione lungo cui i punti sono più sparsi è quella della retta
        let giro: Double = 0.5 * atan2(2 * xy, xx - yy)
        var px = Float(-sin(giro))
        var py = Float(cos(giro))
        // Non deve girare di molto: se lo fa, i punti non erano quelli di un bordo solo
        var come: Float = px * nxi + py * nyi
        if come < 0 {
            px = -px
            py = -py
            come = -come
        }
        if come < 0.985 { return }
        let r = Float(mx * Double(px) + my * Double(py))
        if !(r >= Sagoma.PIU_VICINA) { return }
        nx[i] = px
        ny[i] = py
        rho[i] = r
    }

    // ---- Dalla forma sull'immagine alla forma nello spazio ----

    /**
     * Un rettangolo visto di sbieco si riconosce da solo: dalle linee di mira dei suoi quattro angoli si ricava come
     * sta nello spazio, a meno della grandezza, chiedendo soltanto che i lati opposti siano uguali e paralleli.
     *
     * - Parameter raggi: le linee di mira dei quattro angoli, in ordine lungo il contorno, lunghe uno: 12 valori
     * - Parameter fuori: i quattro angoli contati dal telefono, col primo a distanza uno: 12 valori
     * - Returns: falso se le linee di mira non chiudono una forma del genere
     */
    static func parallelogramma(_ raggi: [Float], _ fuori: inout [Float]) -> Bool {
        // t1·r1 − t2·r2 + t3·r3 = r0
        let a11 = Double(raggi[3]), a12 = Double(-raggi[6]), a13 = Double(raggi[9])
        let a21 = Double(raggi[4]), a22 = Double(-raggi[7]), a23 = Double(raggi[10])
        let a31 = Double(raggi[5]), a32 = Double(-raggi[8]), a33 = Double(raggi[11])
        let b1 = Double(raggi[0]), b2 = Double(raggi[1]), b3 = Double(raggi[2])
        let det: Double = a11 * (a22 * a33 - a23 * a32) - a12 * (a21 * a33 - a23 * a31) + a13 * (a21 * a32 - a22 * a31)
        if !(abs(det) > 1e-9) { return false }
        let t1: Double = (b1 * (a22 * a33 - a23 * a32) - a12 * (b2 * a33 - a23 * b3) + a13 * (b2 * a32 - a22 * b3)) / det
        let t2: Double = (a11 * (b2 * a33 - a23 * b3) - b1 * (a21 * a33 - a23 * a31) + a13 * (a21 * b3 - b2 * a31)) / det
        let t3: Double = (a11 * (a22 * b3 - b2 * a32) - a12 * (a21 * b3 - b2 * a31) + b1 * (a21 * a32 - a22 * a31)) / det
        if !(t1 > 0.2 && t1 < 5 && t2 > 0.2 && t2 < 5 && t3 > 0.2 && t3 < 5) { return false }
        for k in 0..<3 {
            fuori[k] = raggi[k]
            fuori[3 + k] = Float(t1 * Double(raggi[3 + k]))
            fuori[6 + k] = Float(t2 * Double(raggi[6 + k]))
            fuori[9 + k] = Float(t3 * Double(raggi[9 + k]))
        }
        return true
    }

    /**
     * Porta la forma alla grandezza vera: la linea di mira del mirino, che sta dentro la forma, la incontra a una distanza nota.
     *
     * - Parameter punti:    i quattro angoli contati dal telefono: 12 valori, cambiati sul posto
     * - Parameter normale:  esce la normale della forma, rivolta al telefono
     */
    static func scala(_ punti: inout [Float], _ mira: [Float], _ distanza: Float, _ normale: inout [Float]) -> Bool {
        let ux: Float = punti[3] - punti[0], uy: Float = punti[4] - punti[1], uz: Float = punti[5] - punti[2]
        let vx: Float = punti[9] - punti[0], vy: Float = punti[10] - punti[1], vz: Float = punti[11] - punti[2]
        var nx: Float = uy * vz - uz * vy, ny: Float = uz * vx - ux * vz, nz: Float = ux * vy - uy * vx
        let lunga: Float = (nx * nx + ny * ny + nz * nz).squareRoot()
        if !(lunga > 1e-9) { return false }
        nx /= lunga
        ny /= lunga
        nz /= lunga
        let incidenza: Float = nx * mira[0] + ny * mira[1] + nz * mira[2]
        if incidenza > -0.15 && incidenza < 0.15 { return false }
        let adesso: Float = (nx * punti[0] + ny * punti[1] + nz * punti[2]) / incidenza
        if !(adesso > 1e-6) || !(distanza > 0) { return false }
        let k: Float = distanza / adesso
        for i in 0..<12 { punti[i] *= k }
        if incidenza > 0 {
            nx = -nx
            ny = -ny
            nz = -nz
        }
        normale[0] = nx
        normale[1] = ny
        normale[2] = nz
        return true
    }

    /**
     * Quanto la forma è un rettangolo: lo scarto dall'angolo retto, in gradi, tra due lati vicini.
     * Per un parallelogramma basta guardarne uno.
     */
    static func storta(_ punti: [Float]) -> Float {
        let ux: Float = punti[3] - punti[0], uy: Float = punti[4] - punti[1], uz: Float = punti[5] - punti[2]
        let vx: Float = punti[9] - punti[0], vy: Float = punti[10] - punti[1], vz: Float = punti[11] - punti[2]
        let lu: Float = (ux * ux + uy * uy + uz * uz).squareRoot()
        let lv: Float = (vx * vx + vy * vy + vz * vz).squareRoot()
        if !(lu > 1e-6 && lv > 1e-6) { return 90 }
        let coseno: Float = (ux * vx + uy * vy + uz * vz) / (lu * lv)
        // Da radianti a gradi con lo stesso numero che usa Java: 180 diviso pi greco
        return Float(abs(asin(Double(piuGrande(-1, piuPiccolo(1, coseno)))) * 57.29577951308232))
    }

    /**
     * Mette gli angoli nell'ordine in cui li vede chi guarda: in basso a sinistra, in basso a destra, in alto a destra,
     * in alto a sinistra. La larghezza è il lato che sullo schermo appare più orizzontale.
     *
     * - Parameter punti:  i quattro angoli lungo il contorno: 12 valori
     * - Parameter destra: verso destra per chi guarda lo schermo, nello stesso spazio dei punti
     * - Parameter alto:   verso l'alto per chi guarda lo schermo
     * - Parameter fuori:  i quattro angoli nell'ordine detto: 12 valori
     */
    static func ordina(_ punti: [Float], _ destra: [Float], _ alto: [Float], _ fuori: inout [Float]) {
        let ux: Float = punti[3] - punti[0], uy: Float = punti[4] - punti[1], uz: Float = punti[5] - punti[2]
        let vx: Float = punti[9] - punti[0], vy: Float = punti[10] - punti[1], vz: Float = punti[11] - punti[2]
        let lu: Float = (ux * ux + uy * uy + uz * uz).squareRoot()
        let lv: Float = (vx * vx + vy * vy + vz * vz).squareRoot()
        let uDestra: Float = (ux * destra[0] + uy * destra[1] + uz * destra[2]) / lu
        let vDestra: Float = (vx * destra[0] + vy * destra[1] + vz * destra[2]) / lv
        // Il lato largo è u o v; l'altro è quello alto
        let largoU = abs(uDestra) >= abs(vDestra)
        var lx: Float = largoU ? ux : vx, ly: Float = largoU ? uy : vy, lz: Float = largoU ? uz : vz
        var hx: Float = largoU ? vx : ux, hy: Float = largoU ? vy : uy, hz: Float = largoU ? vz : uz
        if lx * destra[0] + ly * destra[1] + lz * destra[2] < 0 {
            lx = -lx
            ly = -ly
            lz = -lz
        }
        if hx * alto[0] + hy * alto[1] + hz * alto[2] < 0 {
            hx = -hx
            hy = -hy
            hz = -hz
        }
        let cx: Float = (punti[0] + punti[3] + punti[6] + punti[9]) / 4
        let cy: Float = (punti[1] + punti[4] + punti[7] + punti[10]) / 4
        let cz: Float = (punti[2] + punti[5] + punti[8] + punti[11]) / 4
        for i in 0..<4 {
            let px: Float = punti[i * 3] - cx, py: Float = punti[i * 3 + 1] - cy, pz: Float = punti[i * 3 + 2] - cz
            let aDestra = px * lx + py * ly + pz * lz > 0
            let inAlto = px * hx + py * hy + pz * hz > 0
            let dove = inAlto ? (aDestra ? 2 : 3) : (aDestra ? 1 : 0)
            fuori[dove * 3] = punti[i * 3]
            fuori[dove * 3 + 1] = punti[i * 3 + 1]
            fuori[dove * 3 + 2] = punti[i * 3 + 2]
        }
    }
}

/** Uno spazio di lavoro nuovo, tutto di valori uguali: come un vettore appena creato in Java. */
fileprivate func nuovi<T>(_ quanti: Int, _ valore: T) -> UnsafeMutablePointer<T> {
    let n = max(quanti, 1)
    let p = UnsafeMutablePointer<T>.allocate(capacity: n)
    p.initialize(repeating: valore, count: n)
    return p
}

/** Il più grande dei due, come `Math.max` di Java: un non numero vince sempre, zero batte meno zero. */
@inline(__always)
fileprivate func piuGrande(_ a: Float, _ b: Float) -> Float {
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

/** La parte intera, come `(int)` di Java: zero per un non numero, ferma ai limiti dei 32 bit. */
@inline(__always)
fileprivate func tronca(_ v: Double) -> Int {
    if v != v { return 0 }
    if v >= 2147483647.0 { return 2147483647 }
    if v <= -2147483648.0 { return -2147483648 }
    return Int(v)
}

/** L'intero subito sotto, come `(int) Math.floor` di Java. */
@inline(__always)
fileprivate func pavimento(_ v: Float) -> Int {
    return tronca(Double(v).rounded(.down))
}

/** L'intero più vicino, col mezzo verso l'alto, come `Math.round` di Java: zero per un non numero, fermo ai limiti dei 32 bit. */
@inline(__always)
fileprivate func arrotonda(_ v: Float) -> Int {
    return tronca((Double(v) + 0.5).rounded(.down))
}
