import Foundation

/**
 * Tiene un punto fissato attaccato alla superficie vera.
 *
 * Quando si fissa un punto, la sua distanza viene da quello che il telefono stima in quell'istante (un piano, la mappa
 * di profondità): se è sbagliata, il punto sta sulla linea di mira giusta ma più avanti o più indietro dell'oggetto, e
 * appena il telefono si sposta lo si vede scivolare via. Qui la distanza si ricava di nuovo da quello che si vede:
 * si ricorda il pezzetto di immagine attorno al punto e, a ogni spostamento del telefono, si prova per tante distanze
 * lungo la linea di mira dove quel pezzetto dovrebbe cadere nell'immagine nuova. La distanza giusta è quella per cui
 * ci cade davvero. È lo stesso principio dei due occhi: più il telefono si è spostato, più la risposta è precisa.
 *
 * Non usa niente del telefono: solo immagini in grigio e le matrici della fotocamera. Così si prova anche su un computer.
 */
final class Aggancio {

    /** Un'immagine della fotocamera con quello che serve per sapere dove cade in lei un punto dello spazio. */
    final class Foto {

        /** La luce dell'immagine, una riga dopo l'altra. */
        var lumi = [UInt8]()
        var largo = 0
        var alto = 0
        var vista = [Float](repeating: 0, count: 16)
        /** La proiezione senza zoom. */
        var proiezione = [Float](repeating: 0, count: 16)
        var occhio = [Float](repeating: 0, count: 3)
        /** Dove cadono, nelle coordinate del disegno (da -1 a 1), tre punti dell'immagine: (0,0), (largo,0), (0,alto). */
        var carta = [Float](repeating: 0, count: 6)
        var pronta = false

        private var vp = [Float](repeating: 0, count: 16)
        private var e1x: Double = 0
        private var e1y: Double = 0
        private var e2x: Double = 0
        private var e2y: Double = 0
        private var det: Double = 0

        init() {}

        /** Da chiamare dopo aver riempito i campi. Falso se i dati non descrivono una fotocamera. */
        func prepara() -> Bool {
            pronta = false
            if largo < 32 || alto < 32 || lumi.count < largo * alto { return false }
            for c in 0..<4 {
                for r in 0..<4 {
                    var v: Float = 0
                    for k in 0..<4 { v += proiezione[k * 4 + r] * vista[c * 4 + k] }
                    vp[c * 4 + r] = v
                }
            }
            e1x = Double(carta[2] - carta[0])
            e1y = Double(carta[3] - carta[1])
            e2x = Double(carta[4] - carta[0])
            e2y = Double(carta[5] - carta[1])
            det = e1x * e2y - e2x * e1y
            if !(abs(det) > 1e-9) { return false }
            pronta = true
            return true
        }

        func copia(_ da: Foto) {
            let quanti = da.largo * da.alto
            let sorgente = da.lumi
            if lumi.count < quanti { lumi = [UInt8](repeating: 0, count: quanti) }
            if quanti > 0 {
                precondition(sorgente.count >= quanti)
                lumi.withUnsafeMutableBufferPointer { a in
                    sorgente.withUnsafeBufferPointer { d in
                        a.baseAddress!.initialize(from: d.baseAddress!, count: quanti)
                    }
                }
            }
            largo = da.largo
            alto = da.alto
            vista = da.vista
            proiezione = da.proiezione
            occhio = da.occhio
            carta = da.carta
            pronta = da.pronta && prepara()
        }

        /** Dove cade nell'immagine un punto dello spazio. Falso se sta dietro alla fotocamera. */
        func nellImmagine(_ x: Double, _ y: Double, _ z: Double, _ fuori: inout [Double]) -> Bool {
            let cx: Double = Double(vp[0]) * x + Double(vp[4]) * y + Double(vp[8]) * z + Double(vp[12])
            let cy: Double = Double(vp[1]) * x + Double(vp[5]) * y + Double(vp[9]) * z + Double(vp[13])
            let cw: Double = Double(vp[3]) * x + Double(vp[7]) * y + Double(vp[11]) * z + Double(vp[15])
            if !(cw > 0.02) { return false }
            let nx: Double = cx / cw - Double(carta[0])
            let ny: Double = cy / cw - Double(carta[1])
            fuori[0] = (nx * e2y - e2x * ny) / det * Double(largo)
            fuori[1] = (e1x * ny - nx * e1y) / det * Double(alto)
            return true
        }

        /** La linea di mira di un punto dell'immagine. */
        func raggio(_ u: Double, _ v: Double, _ fuori: inout [Float]) -> Bool {
            let a: Double = u / Double(largo)
            let b: Double = v / Double(alto)
            let nx: Double = Double(carta[0]) + a * e1x + b * e2x
            let ny: Double = Double(carta[1]) + a * e1y + b * e2y
            return Mira.direzione(vista, proiezione, Float(nx + 1.0), Float(1.0 - ny), 2, 2, &fuori)
        }

        /** La luce in un punto qualunque dell'immagine, sfumata tra i quattro punti vicini. Negativa se è fuori. */
        func luce(_ u: Double, _ v: Double) -> Double {
            let largo = self.largo, alto = self.alto
            return lumi.withUnsafeBufferPointer { l -> Double in
                // Come in Java: leggere fuori dall'immagine ricordata è un errore, non un valore a caso
                if largo > 1 && alto > 1 { precondition(l.count >= largo * alto) }
                return Aggancio.luce(l.baseAddress, largo, Double(largo - 1), Double(alto - 1), u, v)
            }
        }
    }

    /** La luce in un punto di un'immagine larga `largo`: `ultimaX` e `ultimaY` sono larghezza e altezza meno uno. */
    @inline(__always)
    fileprivate static func luce(_ lumi: UnsafePointer<UInt8>?, _ largo: Int, _ ultimaX: Double, _ ultimaY: Double, _ u: Double, _ v: Double) -> Double {
        let x: Double = u - 0.5
        let y: Double = v - 0.5
        if !(x >= 0.0 && y >= 0.0 && x < ultimaX && y < ultimaY) { return -1.0 }
        let lumi = lumi.unsafelyUnwrapped
        let i = Int(x)
        let j = Int(y)
        let fx: Double = x - Double(i)
        let fy: Double = y - Double(j)
        let k = j &* largo &+ i
        let a = Double(lumi[k])
        let b = Double(lumi[k &+ 1])
        let c = Double(lumi[k &+ largo])
        let d = Double(lumi[k &+ largo &+ 1])
        return (a + (b - a) * fx) * (1.0 - fy) + (c + (d - c) * fx) * fy
    }

    /** Il pezzetto di immagine ricordato: un quadrato di LATO punti per lato. */
    private static let MEZZO = 8
    private static let LATO = MEZZO * 2 + 1
    /** Le distanze provate, da un quarto a due volte e mezzo quella di partenza, a passi uguali in proporzione (un punto e mezzo per cento). */
    private static let PASSI = 151
    private static let LOG_MINIMO: Double = log(0.25)
    private static let LOG_PASSO: Double = (log(2.5) - LOG_MINIMO) / Double(PASSI - 1)
    /** Dopo tante immagini utili la risposta non cambia più: il punto è a posto. */
    private static let MASSIMO = 36

    private var modello = [Double](repeating: 0, count: LATO * LATO)
    private var occhio0 = [Float](repeating: 0, count: 3)
    private var mira0 = [Float](repeating: 0, count: 3)
    private var avanti0 = [Float](repeating: 0, count: 3)
    /** Le linee di mira dei quattro angoli del pezzetto, e quanto ciascuna va in avanti. */
    private var angoli = [Float](repeating: 0, count: 12)
    private var angoliAvanti = [Double](repeating: 0, count: 4)
    private var mira0Avanti: Double = 0
    private var distanza0: Float = 0
    /** Quanti punti dell'immagine vale un punto del pezzetto: le immagini più ricche si leggono a passi più larghi. */
    private var passo = 1

    private var somma = [Double](repeating: 0, count: PASSI)
    private var pesi = [Double](repeating: 0, count: PASSI)
    private var media = [Double](repeating: 0, count: PASSI)
    private var voti = [Double](repeating: 0, count: PASSI)
    private var ultimoOcchio = [Float](repeating: 0, count: 3)
    private var viste = 0
    /** Di quanti punti dell'immagine, al massimo, il telefono spostandosi ha fatto scorrere il punto. */
    private var scorrimento: Double = 0
    // In Swift un campo e un metodo non possono avere lo stesso nome: i tre campi che in Java si chiamano
    // avviato, certa e distanza qui hanno un trattino davanti
    private var _avviato = false
    private var _certa = false
    private var _distanza: Float = 0

    private var uv = [Double](repeating: 0, count: 2)
    private var uv2 = [Double](repeating: 0, count: 2)
    private var quattro = [Double](repeating: 0, count: 8)
    private var tre = [Float](repeating: 0, count: 3)

    init() {}

    /**
     * Ricorda il punto p (tre valori, nello spazio) così come si vede nell'immagine.
     * Falso se lì l'immagine non ha niente a cui aggrapparsi (una tinta unita), o il punto è troppo vicino al bordo.
     */
    func avvia(_ f: Foto?, _ p: [Float]) -> Bool {
        let MEZZO = Aggancio.MEZZO, LATO = Aggancio.LATO
        _avviato = false
        _certa = false
        viste = 0
        scorrimento = 0.0
        for k in 0..<Aggancio.PASSI {
            somma[k] = 0.0
            pesi[k] = 0.0
        }
        guard let f = f, f.pronta else { return false }
        if !f.nellImmagine(Double(p[0]), Double(p[1]), Double(p[2]), &uv) { return false }
        let u0: Double = uv[0]
        let v0: Double = uv[1]
        passo = max(1, arrotonda(Float(max(f.largo, f.alto)) / 640))
        let mezzo = Double(MEZZO * passo)
        if !(u0 - mezzo >= 1.0 && v0 - mezzo >= 1.0 && u0 + mezzo < Double(f.largo - 1) && v0 + mezzo < Double(f.alto - 1)) { return false }

        var s: Double = 0.0
        var k = 0
        for j in 0..<LATO {
            for i in 0..<LATO {
                let l = f.luce(u0 + Double((i - MEZZO) * passo), v0 + Double((j - MEZZO) * passo))
                if l < 0.0 { return false }
                modello[k] = l
                s += l
                k += 1
            }
        }
        let m: Double = s / Double(modello.count)
        var q: Double = 0.0
        for k in 0..<modello.count {
            modello[k] -= m
            q += modello[k] * modello[k]
        }
        // Una tinta unita si ritrova uguale dappertutto: non dice niente
        if !((q / Double(modello.count)).squareRoot() >= 4.0) { return false }
        let norma: Double = q.squareRoot()
        for k in 0..<modello.count { modello[k] /= norma }

        occhio0[0] = f.occhio[0]
        occhio0[1] = f.occhio[1]
        occhio0[2] = f.occhio[2]
        let dx = Double(p[0] - occhio0[0])
        let dy = Double(p[1] - occhio0[1])
        let dz = Double(p[2] - occhio0[2])
        let d: Double = (dx * dx + dy * dy + dz * dz).squareRoot()
        if !(d > 0.02) { return false }
        mira0[0] = Float(dx / d)
        mira0[1] = Float(dy / d)
        mira0[2] = Float(dz / d)
        avanti0[0] = -f.vista[2]
        avanti0[1] = -f.vista[6]
        avanti0[2] = -f.vista[10]
        mira0Avanti = Double(mira0[0] * avanti0[0] + mira0[1] * avanti0[1] + mira0[2] * avanti0[2])
        if !(mira0Avanti > 0.2) { return false }
        for a in 0..<4 {
            let du: Double = (a % 2 == 0 ? -mezzo : mezzo)
            let dv: Double = (a < 2 ? -mezzo : mezzo)
            if !f.raggio(u0 + du, v0 + dv, &tre) { return false }
            angoli[a * 3] = tre[0]
            angoli[a * 3 + 1] = tre[1]
            angoli[a * 3 + 2] = tre[2]
            angoliAvanti[a] = Double(tre[0] * avanti0[0] + tre[1] * avanti0[1] + tre[2] * avanti0[2])
            if !(angoliAvanti[a] > 0.2) { return false }
        }
        distanza0 = Float(d)
        _distanza = distanza0
        ultimoOcchio[0] = occhio0[0]
        ultimoOcchio[1] = occhio0[1]
        ultimoOcchio[2] = occhio0[2]
        _avviato = true
        return true
    }

    func avviato() -> Bool {
        return _avviato
    }

    /** Vero quando il telefono si è spostato abbastanza da dire con sicurezza quanto è lontano il punto. */
    func certa() -> Bool {
        return _certa
    }

    /** Vero quando non c'è più niente da imparare: le immagini nuove non si guardano più. */
    func finito() -> Bool {
        return !_avviato || viste >= Aggancio.MASSIMO
    }

    /** La distanza del punto dal posto in cui era il telefono quando lo si è fissato. Vale solo se certa() è vera. */
    func distanza() -> Float {
        return _distanza
    }

    /** Di quanto la distanza trovata è più grande (o più piccola) di quella con cui il punto era stato fissato. */
    func rapporto() -> Float {
        return _distanza / distanza0
    }

    /** Dov'era il telefono quando il punto è stato fissato. */
    func occhio(_ fuori: inout [Float]) {
        fuori[0] = occhio0[0]
        fuori[1] = occhio0[1]
        fuori[2] = occhio0[2]
    }

    /** Dove sta il punto nello spazio, alla distanza trovata. */
    func punto(_ fuori: inout [Float]) {
        fuori[0] = occhio0[0] + mira0[0] * _distanza
        fuori[1] = occhio0[1] + mira0[1] * _distanza
        fuori[2] = occhio0[2] + mira0[2] * _distanza
    }

    private func centro(_ f: Foto, _ d: Double, _ fuori: inout [Double]) -> Bool {
        return f.nellImmagine(Double(occhio0[0]) + Double(mira0[0]) * d, Double(occhio0[1]) + Double(mira0[1]) * d, Double(occhio0[2]) + Double(mira0[2]) * d, &fuori)
    }

    /**
     * Guarda un'immagine nuova. Conta solo se da quando si è guardata l'ultima il telefono si è spostato.
     *
     * - Returns: vero se da questa immagine la distanza del punto è cambiata, o è diventata certa
     */
    func guarda(_ f: Foto?) -> Bool {
        let PASSI = Aggancio.PASSI
        guard !finito(), let f = f, f.pronta else { return false }
        // Di quanto scorre il punto nell'immagine se è più vicino o più lontano di quanto si crede: se non scorre,
        // il telefono è ancora dov'era e l'immagine non insegna niente
        if !centro(f, Double(distanza0) * 0.7, &uv) || !centro(f, Double(distanza0) * 1.4, &uv2) { return false }
        let scorre: Double = Aggancio.ipotenusa(uv[0] - uv2[0], uv[1] - uv2[1])
        if !(scorre >= 5.0 * Double(passo)) { return false }
        let mosso: Double = (Aggancio.quadrato(Double(f.occhio[0] - ultimoOcchio[0])) + Aggancio.quadrato(Double(f.occhio[1] - ultimoOcchio[1])) + Aggancio.quadrato(Double(f.occhio[2] - ultimoOcchio[2]))).squareRoot()
        if viste > 0 && mosso < 0.01 * Double(distanza0) { return false }

        var migliore: Double = -1.0
        var validi = 0
        let largo = f.largo, alto = f.alto
        let d0 = Double(distanza0), logMinimo = Aggancio.LOG_MINIMO, logPasso = Aggancio.LOG_PASSO
        // I campi si toccano una volta sola, fuori dal giro: dentro si lavora su memoria nuda, senza controlli a ogni punto
        f.lumi.withUnsafeBufferPointer { lumi in
            // Come in Java: un'immagine più corta di quanto dichiara è un errore
            if largo > 1 && alto > 1 { precondition(lumi.count >= largo * alto) }
            modello.withUnsafeBufferPointer { modello in
                voti.withUnsafeMutableBufferPointer { voti in
                    for k in 0..<PASSI {
                        let d: Double = d0 * exp(logMinimo + Double(k) * logPasso)
                        let v = accordo(f, d, lumi.baseAddress, largo, alto, modello.baseAddress.unsafelyUnwrapped)
                        voti[k] = v
                        if v > -1.5 {
                            validi += 1
                            if v > migliore { migliore = v }
                        }
                    }
                }
            }
        }
        // Un'immagine in cui il pezzetto non si ritrova a nessuna distanza (coperto, mosso, fuori quadro) non conta
        if validi < PASSI / 3 || migliore < 0.35 { return false }
        var peso: Double = piuPiccolo(scorre / (14.0 * Double(passo)), 3.0)
        peso *= peso
        for k in 0..<PASSI {
            if voti[k] > -1.5 {
                somma[k] += peso * voti[k]
                pesi[k] += peso
            }
        }
        viste += 1
        if scorre > scorrimento { scorrimento = scorre }
        ultimoOcchio[0] = f.occhio[0]
        ultimoOcchio[1] = f.occhio[1]
        ultimoOcchio[2] = f.occhio[2]
        return stima()
    }

    @inline(__always)
    private static func quadrato(_ v: Double) -> Double {
        return v * v
    }

    /**
     * La lunghezza del vettore (x, y), con gli stessi conti di `Math.hypot` di Java, operazione per operazione.
     * Quella della libreria di sistema può dare un risultato diverso nell'ultima cifra, e da lì la differenza passerebbe
     * nel peso di ogni immagine: così invece Android e iOS fanno lo stesso identico conto.
     * È l'algoritmo di fdlibm (e_hypot.c), che è quello che Java usa.
     */
    static func ipotenusa(_ x: Double, _ y: Double) -> Double {
        var a: Double = abs(x)
        var b: Double = abs(y)
        if !a.isFinite || !b.isFinite {
            if a == Double.infinity || b == Double.infinity { return Double.infinity }
            return a + b
        }
        if b > a {
            let tmp = a
            a = b
            b = tmp
        }
        // La metà alta dei bit di a e di b: serve a confrontarne la grandezza e a spezzarli in due parti
        var ha = Int32(truncatingIfNeeded: a.bitPattern >> 32)
        var hb = Int32(truncatingIfNeeded: b.bitPattern >> 32)
        if ha &- hb > 0x3c00000 { return a + b }  // x / y > 2**60
        var k = 0
        if a > 0x1.00000ffffffffp500 {
            // a > 2**500: si scalano a e b di 2**-600
            ha = ha &- 0x25800000
            hb = hb &- 0x25800000
            a = a * 0x1.0p-600
            b = b * 0x1.0p-600
            k += 600
        }
        var t1: Double, t2: Double
        if b < 0x1.0p-500 {
            if b < Double.leastNormalMagnitude {
                // b piccolissimo o zero
                if b == 0.0 { return a }
                t1 = 0x1.0p1022
                b *= t1
                a *= t1
                k -= 1022
            } else {
                // si scalano a e b di 2**600
                ha = ha &+ 0x25800000
                hb = hb &+ 0x25800000
                a = a * 0x1.0p600
                b = b * 0x1.0p600
                k -= 600
            }
        }
        // a e b di grandezza media
        var w: Double = a - b
        if w > b {
            t1 = Double(bitPattern: UInt64(UInt32(bitPattern: ha)) << 32)
            t2 = a - t1
            w = (t1 * t1 - (b * (-b) - t2 * (a + t1))).squareRoot()
        } else {
            a = a + a
            let y1 = Double(bitPattern: UInt64(UInt32(bitPattern: hb)) << 32)
            let y2: Double = b - y1
            t1 = Double(bitPattern: UInt64(UInt32(bitPattern: ha &+ 0x00100000)) << 32)
            t2 = a - t1
            w = (t1 * y1 - (w * (-w) - (t1 * y2 + t2 * b))).squareRoot()
        }
        if k != 0 {
            return Double(sign: .plus, exponent: k, significand: 1.0) * w
        }
        return w
    }

    /**
     * Quanto il pezzetto ricordato somiglia a quello che si vede nell'immagine nuova se il punto è a distanza d:
     * da -1 a 1. Meno due se a quella distanza il pezzetto esce dall'immagine.
     */
    private func accordo(_ f: Foto, _ d: Double, _ lumi: UnsafePointer<UInt8>?, _ largo: Int, _ alto: Int, _ modello: UnsafePointer<Double>) -> Double {
        let LATO = Aggancio.LATO
        // Il pezzetto si suppone piatto e rivolto al telefono com'era quando il punto è stato fissato
        let fondo: Double = d * mira0Avanti
        for a in 0..<4 {
            let t: Double = fondo / angoliAvanti[a]
            if !f.nellImmagine(Double(occhio0[0]) + Double(angoli[a * 3]) * t, Double(occhio0[1]) + Double(angoli[a * 3 + 1]) * t, Double(occhio0[2]) + Double(angoli[a * 3 + 2]) * t, &uv) { return -2.0 }
            quattro[a * 2] = uv[0]
            quattro[a * 2 + 1] = uv[1]
        }
        let q0 = quattro[0], q1 = quattro[1], q2 = quattro[2], q3 = quattro[3]
        let q4 = quattro[4], q5 = quattro[5], q6 = quattro[6], q7 = quattro[7]
        let ultimaX = Double(largo - 1), ultimaY = Double(alto - 1)
        var s: Double = 0.0
        var ss: Double = 0.0
        var sm: Double = 0.0
        let ultimo = Double(LATO - 1)
        var k = 0
        for j in 0..<LATO {
            let b: Double = Double(j) / ultimo
            let sx: Double = q0 + (q4 - q0) * b
            let sy: Double = q1 + (q5 - q1) * b
            let ex: Double = q2 + (q6 - q2) * b
            let ey: Double = q3 + (q7 - q3) * b
            for i in 0..<LATO {
                let a: Double = Double(i) / ultimo
                let l: Double = Aggancio.luce(lumi, largo, ultimaX, ultimaY, sx + (ex - sx) * a, sy + (ey - sy) * a)
                if l < 0.0 { return -2.0 }
                s += l
                ss += l * l
                sm += l * modello[k]
                k &+= 1
            }
        }
        let n = LATO * LATO
        let varianza: Double = ss - s * s / Double(n)
        if !(varianza > Double(n) * 4.0) { return 0.0 }
        // Il modello ha già media zero e lunghezza uno
        return sm / varianza.squareRoot()
    }

    /** Rifà la stima dalle immagini guardate fin qui. Vero se è cambiata. */
    private func stima() -> Bool {
        let PASSI = Aggancio.PASSI
        var massimo: Double = 0.0
        for k in 0..<PASSI where pesi[k] > massimo { massimo = pesi[k] }
        if !(massimo > 0.0) { return false }
        var cima = -1
        var quanti = 0
        for k in 0..<PASSI {
            if pesi[k] >= 0.6 * massimo {
                media[k] = somma[k] / pesi[k]
                voti[quanti] = media[k]
                quanti += 1
                if cima < 0 || media[k] > media[cima] { cima = k }
            } else {
                media[k] = -2.0
            }
        }
        if cima < 0 || quanti < PASSI / 3 { return false }
        // Sul bordo di un oggetto mezzo pezzetto è l'oggetto e mezzo è quello che gli sta dietro, e l'accordo ha due cime:
        // chi mira al bordo di un oggetto vuole l'oggetto, cioè la cima più vicina
        let largo = tronca((log(1.1) / Aggancio.LOG_PASSO).rounded(.up))
        var k = 1
        while k < cima - largo {
            if media[k] > -1.5 && media[k] >= media[cima] - 0.05 && media[k] >= media[k - 1] && media[k] >= media[k + 1] {
                cima = k
                break
            }
            k += 1
        }
        voti[0..<quanti].sort(by: inOrdine)
        let mediana: Double = voti[quanti / 2]
        // Si crede alla cima se è netta, non sta in fondo all'intervallo provato e il telefono si è spostato abbastanza
        let netta = media[cima] >= 0.5 && media[cima] - mediana >= 0.12 && cima >= 2 && cima <= PASSI - 3
            && media[cima - 1] > -1.5 && media[cima + 1] > -1.5 && scorrimento >= 14.0 * Double(passo)
        if !netta { return false }
        // Tra un passo e l'altro: la cima della parabola che passa per i tre voti
        let a: Double = media[cima - 1]
        let b: Double = media[cima]
        let c: Double = media[cima + 1]
        let curva: Double = a - 2.0 * b + c
        var fine: Double = curva < -1e-9 ? 0.5 * (a - c) / curva : 0.0
        fine = piuGrande(-0.5, piuPiccolo(0.5, fine))
        let nuova = Float(Double(distanza0) * exp(Aggancio.LOG_MINIMO + (Double(cima) + fine) * Aggancio.LOG_PASSO))
        let cambia = !_certa || abs(nuova - _distanza) > 0.004 * _distanza
        _certa = true
        if cambia { _distanza = nuova }
        return cambia
    }
}

/** Il più piccolo dei due, come `Math.min` di Java: un non numero vince sempre, meno zero batte zero. */
@inline(__always)
fileprivate func piuPiccolo(_ a: Double, _ b: Double) -> Double {
    if a != a { return a }
    if a == 0 && b == 0 && b.sign == .minus { return b }
    return a <= b ? a : b
}

/** Vero se a viene prima di b nell'ordine in cui Java mette in fila i numeri: meno zero prima di zero, i non numeri in fondo. */
@inline(__always)
fileprivate func inOrdine(_ a: Double, _ b: Double) -> Bool {
    if a < b { return true }
    if a > b { return false }
    let x = a != a ? Int64(0x7ff8000000000000) : Int64(bitPattern: a.bitPattern)
    let y = b != b ? Int64(0x7ff8000000000000) : Int64(bitPattern: b.bitPattern)
    return x < y
}

/** L'intero più vicino, col mezzo verso l'alto, come `Math.round` di Java: zero per un non numero, fermo ai limiti dei 32 bit. */
fileprivate func arrotonda(_ v: Float) -> Int {
    return tronca((Double(v) + 0.5).rounded(.down))
}

/** La parte intera, come `(int)` di Java: zero per un non numero, ferma ai limiti dei 32 bit. */
@inline(__always)
fileprivate func tronca(_ v: Double) -> Int {
    if v != v { return 0 }
    if v >= 2147483647.0 { return 2147483647 }
    if v <= -2147483648.0 { return -2147483648 }
    return Int(v)
}

/** Il più grande dei due, come `Math.max` di Java: un non numero vince sempre, zero batte meno zero. */
@inline(__always)
fileprivate func piuGrande(_ a: Double, _ b: Double) -> Double {
    if a != a { return a }
    if a == 0 && b == 0 && a.sign == .minus { return b }
    return a >= b ? a : b
}
