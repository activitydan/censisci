import Foundation

/**
 * Riconosce dal colore l'oggetto che sta sotto il mirino: un cartello è fatto di poche tinte piene (il fondo, la
 * cornice, il disegno), chiuse una dentro l'altra, mentre quello che gli sta attorno o non ha una tinta sola o
 * arriva fino al bordo dell'immagine.
 *
 * Come lavora. L'immagine attorno al mirino si divide in zone di tinta unita. Si parte dalla zona sotto il mirino e
 * se ne chiudono i buchi (scritte e disegni). Poi si guarda che cosa le gira attorno: se è una tinta sola, chiusa,
 * e insieme fanno una forma piena, è la cornice (o il fondo, se il mirino stava su una scritta) e si prende anche
 * quella; si ripete finché attorno non c'è più una tinta sola. Quello che resta è l'oggetto: se ne dà il contorno,
 * e si dice se è un quadrilatero, un triangolo o altro (tondo, ottagono, freccia).
 *
 * Si prova a più grandezze, dalla più fine: un cartello lontano occupa pochi punti e va guardato a grandezza piena,
 * uno vicino riempie l'immagine e va guardato rimpicciolito.
 *
 * Solo conti: non usa niente del telefono, così si prova su un computer con fotografie vere.
 *
 * Questa è la copia fedele, riga per riga, di Tinta.java dell'app Android: stessi nomi, stesse costanti, stesso
 * ordine dei conti. I due devono dare gli stessi numeri, bit per bit (si controlla con prove/ios-tinta/prova.sh):
 * chi cambia uno cambi anche l'altro.
 */
final class Tinta {

    /** Lato massimo, in punti, della finestra che si guarda a ogni grandezza. */
    static let LATO = 224
    static let MAX_VERTICI = 40

    static let ALTRA = 0
    static let TRIANGOLO = 3
    static let QUADRILATERO = 4

    /** Due punti vicini fanno parte della stessa zona se la loro tinta non differisce più di così. */
    private static let PIATTO2 = 7 * 7
    /** Un punto entra in una zona se la sua tinta non dista più di così da quella media della zona. */
    private static let SIMILE2 = 24 * 24
    /** Lo stesso, per le strisce sottili fatte dei punti che non stanno in nessuna zona piatta. */
    private static let STRISCIA2 = 18 * 18
    private static let MINIMA = 9
    /** Due zone che si toccano e hanno la stessa tinta entro questo scarto sono una zona sola, spezzata dalla grana. */
    private static let UNISCI2 = 9 * 9
    /** Tratti del contorno che deviano meno di 14 gradi fanno lo stesso lato. */
    private static let COS_TRATTO: Double = 0.970
    private static let TUTTE = 0
    private static let TINTA = 1
    private static let MINIMA_STRISCIA = 8
    /** Quanta parte del giro dell'oggetto deve dare su zone che arrivano al bordo, perché convenga guardare più in grande. */
    private static let ATTORNO: Float = 0.4
    /** Quanta parte del giro deve toccare una tinta, perché sia la cornice dell'oggetto (o il fondo attorno a un disegno). */
    private static let AVVOLGE: Float = 0.55
    /** Lo stesso, quando la cornice è fatta di pezzi di tinte diverse. */
    private static let AVVOLGE_TUTTE: Float = 0.8
    /** Quanto dell'inviluppo convesso deve essere pieno: un cartello è una forma piena, senza rientranze. */
    private static let CONVESSA: Float = 0.9
    /** Aggiungendo un pezzo, la forma non deve farsi meno piena di così. */
    private static let PEGGIO: Float = 0.03
    /** Sotto questa pienezza una forma ha una rientranza: si cerca prima il pezzo che la riempie. */
    private static let SENZA_RIENTRANZE: Float = 0.97
    /** Una cornice, aggiunta a una forma piena, deve lasciarla piena almeno così. */
    private static let PIENA_CON_CORNICE: Float = 0.9
    /** Oltre questo salto di grandezza, ciò che sta attorno si prende solo se dentro ha altri pezzi come questo. */
    private static let SALTO: Float = 12

    private static let NIENTE = 0
    private static let TROVATA = 1
    private static let TOCCA = 2

    // ---- Esito ----

    /** QUADRILATERO, TRIANGOLO o ALTRA. */
    var forma = 0
    /** Contorno convesso dell'oggetto: coppie x, y nell'immagine intera (il punto in alto a sinistra è 0, 0). */
    var vertici = 0
    private(set) var contorno = [Float](repeating: 0, count: Tinta.MAX_VERTICI * 2)
    /** Se è un quadrilatero, i suoi quattro angoli affinati sul bordo vero. */
    private(set) var angoli = [Float](repeating: 0, count: 8)
    /** A quale grandezza è stato trovato: 0 è l'immagine piena, 1 la metà, e così via. */
    var livello = 0
    /** Superficie, in punti dell'immagine intera. */
    var area: Float = 0

    // ---- Finestra della grandezza in esame ----

    private static let N = LATO * LATO
    private var fw = 0
    private var fh = 0
    private var x0 = 0
    private var y0 = 0
    private var passo = 0
    private let ly: UnsafeMutablePointer<Int>
    private let lu: UnsafeMutablePointer<Int>
    private let lv: UnsafeMutablePointer<Int>
    private let copia: UnsafeMutablePointer<Int>
    private let etichetta: UnsafeMutablePointer<Int>
    private let piatto: UnsafeMutablePointer<Bool>
    private let coda: UnsafeMutablePointer<Int>
    /** 1 se il punto è fuori dall'oggetto, raggiunto dal bordo della finestra. */
    private let fuori: UnsafeMutablePointer<UInt8>

    // ---- Zone ----

    private var zone = 0
    /** Quante zone tengono le tabelle qui sotto (in Java: zq.length). */
    private var zPosti = 512
    private var zq: UnsafeMutablePointer<Int>
    private var zy: UnsafeMutablePointer<Int>
    private var zu: UnsafeMutablePointer<Int>
    private var zv: UnsafeMutablePointer<Int>
    private var zBordo: UnsafeMutablePointer<Bool>
    private var zViva: UnsafeMutablePointer<Bool>
    private var membro: UnsafeMutablePointer<Bool>
    private var conta: UnsafeMutablePointer<Int>
    /** Quanto del tocco di ogni zona è con il pezzo più grande dell'oggetto. */
    private var contaG: UnsafeMutablePointer<Int>
    /** Per le prove al computer: racconta i passi. */
    static var DIARIO = false
    /** Quanti millisecondi può durare una ricerca: oltre, ci si ferma alla grandezza a cui si è arrivati. 0 = quanto serve. */
    var limite = 0
    private var dentroZona: UnsafeMutablePointer<Int>
    private var zx0: UnsafeMutablePointer<Int>
    private var zx1: UnsafeMutablePointer<Int>
    private var zy0: UnsafeMutablePointer<Int>
    private var zy1: UnsafeMutablePointer<Int>
    private var vicine: UnsafeMutablePointer<Int>
    private var tocchi: UnsafeMutablePointer<Int>
    private var vicinePosti = 0

    // ---- Immagine, e le sue riduzioni a metà, a un quarto e così via ----

    /** La luce: `iw` punti per riga, una riga ogni `iyRiga` byte. Vale solo durante una ricerca. */
    private var iy: UnsafePointer<UInt8>! = nil
    /** I due colori, a metà grandezza: una riga ogni `icRiga` byte, un punto ogni `icPasso` byte. */
    private var iu: UnsafePointer<UInt8>! = nil
    private var iv: UnsafePointer<UInt8>! = nil
    private var iyRiga = 0
    private var icRiga = 0
    private var icPasso = 1
    private var iw = 0
    private var ih = 0
    private var ry = [UnsafeMutablePointer<UInt8>?](repeating: nil, count: 6)
    private var ru = [UnsafeMutablePointer<UInt8>?](repeating: nil, count: 6)
    private var rv = [UnsafeMutablePointer<UInt8>?](repeating: nil, count: 6)
    private var rPosti = [Int](repeating: 0, count: 6)
    private var ridotte = 0

    // ---- Oggetto ----

    private var oArea = 0
    private var oMinX = 0
    private var oMaxX = 0
    private var oMinY = 0
    private var oMaxY = 0
    private var oTocca = false
    /** Da che parte l'oggetto esce dalla finestra: 1 sinistra, 2 destra, 4 alto, 8 basso. */
    private var oLati = 0
    private var oConvessa: Float = 0
    private var aperta = false
    /** Riquadro di lavoro: fuori da qui è tutto «fuori». */
    private var bx0 = 0
    private var bx1 = 0
    private var by0 = 0
    private var by1 = 0
    private static let CANDIDATE = 24
    private let candidate: UnsafeMutablePointer<Int>
    private let stessa: UnsafeMutablePointer<Bool>
    private var gTutto = 0
    private var gClasse = 0
    private var gClasseChiuso = 0
    private var gChiuso = 0
    /** Attorno all'oggetto ci sono solo zone chiuse: forse è un pezzo di qualcosa di più grande. */
    private var dentro = false
    private var salvato: UnsafeMutablePointer<Bool>
    private var genitore: UnsafeMutablePointer<Int>
    private static let FASCE = 6
    private let fasciaZ: UnsafeMutablePointer<Int>
    private let fasciaTocco: UnsafeMutablePointer<Int>
    private static let OLTRE = 8
    private let oltreZ: UnsafeMutablePointer<Int>
    private let oltreTocco: UnsafeMutablePointer<Int>
    private let tLungo: UnsafeMutablePointer<Float>
    private let tDx: UnsafeMutablePointer<Float>
    private let tDy: UnsafeMutablePointer<Float>
    private let tCx: UnsafeMutablePointer<Float>
    private let tCy: UnsafeMutablePointer<Float>
    private var giroForma: Float = 0
    private let hx: UnsafeMutablePointer<Float>
    private let hy: UnsafeMutablePointer<Float>
    private var hn = 0
    private let px: UnsafeMutablePointer<Float>
    private let py: UnsafeMutablePointer<Float>

    // Esito della grandezza in esame, prima di sapere se è il migliore
    private var eForma = 0
    private var eVertici = 0
    private let eContorno: UnsafeMutablePointer<Float>
    private let eAngoli: UnsafeMutablePointer<Float>
    private var eArea: Float = 0
    private var eMinX: Float = 0
    private var eMaxX: Float = 0
    private var eMinY: Float = 0
    private var eMaxY: Float = 0

    /** Quanti punti si possono ancora aggiungere, pezzo dopo pezzo, per completare una forma in prova. */
    private var scorta = 0

    /** Quanti punti di un altro colore sono entrati a riempire le rientranze, da quando si guarda questa finestra. */
    private var estranei = 0

    private let senza: UnsafeMutablePointer<UInt8>

    // Tabelle di lavoro che in Java nascono a ogni chiamata (new float[...]): qui si fanno una volta sola
    private let qx: UnsafeMutablePointer<Float>
    private let qy: UnsafeMutablePointer<Float>
    private let quattro: UnsafeMutablePointer<Float>
    private let preso: UnsafeMutablePointer<Bool>
    private let scelti: UnsafeMutablePointer<Int>
    /** Per `assegna`: chi, sy, su, sv, quanti, sei posti ciascuno. */
    private let vicino: UnsafeMutablePointer<Int>
    /** Per `affina`: rette (12), prima (3), dopo (3), forze (13), nuovi (8), poi sx, sy, sw (64 ciascuno). */
    private let fino: UnsafeMutablePointer<Float>

    private static func nuovi<T>(_ n: Int, _ valore: T) -> UnsafeMutablePointer<T> {
        let p = UnsafeMutablePointer<T>.allocate(capacity: n)
        p.initialize(repeating: valore, count: n)
        return p
    }

    init() {
        let n = Tinta.N
        ly = Tinta.nuovi(n, 0)
        lu = Tinta.nuovi(n, 0)
        lv = Tinta.nuovi(n, 0)
        copia = Tinta.nuovi(n, 0)
        etichetta = Tinta.nuovi(n, 0)
        piatto = Tinta.nuovi(n, false)
        coda = Tinta.nuovi(n, 0)
        fuori = Tinta.nuovi(n, 0)
        senza = Tinta.nuovi(n, 0)
        zq = Tinta.nuovi(512, 0)
        zy = Tinta.nuovi(512, 0)
        zu = Tinta.nuovi(512, 0)
        zv = Tinta.nuovi(512, 0)
        zBordo = Tinta.nuovi(512, false)
        zViva = Tinta.nuovi(512, false)
        membro = Tinta.nuovi(512, false)
        conta = Tinta.nuovi(512, 0)
        contaG = Tinta.nuovi(512, 0)
        dentroZona = Tinta.nuovi(512, 0)
        zx0 = Tinta.nuovi(512, 0)
        zx1 = Tinta.nuovi(512, 0)
        zy0 = Tinta.nuovi(512, 0)
        zy1 = Tinta.nuovi(512, 0)
        salvato = Tinta.nuovi(512, false)
        genitore = Tinta.nuovi(512, 0)
        vicine = Tinta.nuovi(1, 0)
        tocchi = Tinta.nuovi(1, 0)
        candidate = Tinta.nuovi(Tinta.CANDIDATE, 0)
        stessa = Tinta.nuovi(Tinta.CANDIDATE, false)
        fasciaZ = Tinta.nuovi(Tinta.FASCE, 0)
        fasciaTocco = Tinta.nuovi(Tinta.FASCE, 0)
        oltreZ = Tinta.nuovi(Tinta.OLTRE, 0)
        oltreTocco = Tinta.nuovi(Tinta.OLTRE, 0)
        let giro = Tinta.LATO * 2 + 8
        tLungo = Tinta.nuovi(giro, 0)
        tDx = Tinta.nuovi(giro, 0)
        tDy = Tinta.nuovi(giro, 0)
        tCx = Tinta.nuovi(giro, 0)
        tCy = Tinta.nuovi(giro, 0)
        hx = Tinta.nuovi(giro, 0)
        hy = Tinta.nuovi(giro, 0)
        px = Tinta.nuovi(giro, 0)
        py = Tinta.nuovi(giro, 0)
        qx = Tinta.nuovi(giro, 0)
        qy = Tinta.nuovi(giro, 0)
        preso = Tinta.nuovi(giro, false)
        scelti = Tinta.nuovi(8, 0)
        quattro = Tinta.nuovi(8, 0)
        eContorno = Tinta.nuovi(Tinta.MAX_VERTICI * 2, 0)
        eAngoli = Tinta.nuovi(8, 0)
        vicino = Tinta.nuovi(30, 0)
        fino = Tinta.nuovi(12 + 3 + 3 + 13 + 8 + 64 * 3, 0)
    }

    deinit {
        ly.deallocate()
        lu.deallocate()
        lv.deallocate()
        copia.deallocate()
        etichetta.deallocate()
        piatto.deallocate()
        coda.deallocate()
        fuori.deallocate()
        senza.deallocate()
        zq.deallocate()
        zy.deallocate()
        zu.deallocate()
        zv.deallocate()
        zBordo.deallocate()
        zViva.deallocate()
        membro.deallocate()
        conta.deallocate()
        contaG.deallocate()
        dentroZona.deallocate()
        zx0.deallocate()
        zx1.deallocate()
        zy0.deallocate()
        zy1.deallocate()
        salvato.deallocate()
        genitore.deallocate()
        vicine.deallocate()
        tocchi.deallocate()
        candidate.deallocate()
        stessa.deallocate()
        fasciaZ.deallocate()
        fasciaTocco.deallocate()
        oltreZ.deallocate()
        oltreTocco.deallocate()
        tLungo.deallocate()
        tDx.deallocate()
        tDy.deallocate()
        tCx.deallocate()
        tCy.deallocate()
        hx.deallocate()
        hy.deallocate()
        px.deallocate()
        py.deallocate()
        qx.deallocate()
        qy.deallocate()
        preso.deallocate()
        scelti.deallocate()
        quattro.deallocate()
        eContorno.deallocate()
        eAngoli.deallocate()
        vicino.deallocate()
        fino.deallocate()
        for l in 0..<6 {
            ry[l]?.deallocate()
            ru[l]?.deallocate()
            rv[l]?.deallocate()
        }
    }

    // ---- I conti di Java, rifatti uguali ----

    /** Il `(int)` di Java su un float: tronca verso lo zero, un valore che non è un numero dà 0, fuori misura si ferma al limite. */
    @inline(__always)
    private static func intero(_ f: Float) -> Int {
        if f != f { return 0 }
        if f >= 2147483648.0 { return 2147483647 }
        if f <= -2147483648.0 { return -2147483648 }
        return Int(f)
    }

    /** `Math.round(float)` di Java: l'intero più vicino, le metà verso l'alto. */
    @inline(__always)
    private static func arrotonda(_ f: Float) -> Int {
        if f != f { return 0 }
        let giu = f.rounded(.down)
        return intero(f - giu >= 0.5 ? giu + 1 : giu)
    }

    /** `Math.max(float, float)` di Java. */
    @inline(__always)
    private static func maxF(_ a: Float, _ b: Float) -> Float {
        if a != a { return a }
        if a == 0 && b == 0 && a.sign == .minus { return b }
        return a >= b ? a : b
    }

    /** `Math.min(float, float)` di Java. */
    @inline(__always)
    private static func minF(_ a: Float, _ b: Float) -> Float {
        if a != a { return a }
        if a == 0 && b == 0 && b.sign == .minus { return b }
        return a <= b ? a : b
    }

    /** `Math.hypot` di Java con due float, come lo usa Tinta.java. */
    @inline(__always)
    private static func ipotenusa(_ a: Float, _ b: Float) -> Double {
        return ContiJava.hypot(Double(a), Double(b))
    }

    /** `Arrays.fill(tabella, da, a, valore)`. */
    @inline(__always)
    private static func riempiDi<T>(_ tabella: UnsafeMutablePointer<T>, _ da: Int, _ a: Int, _ valore: T) {
        var i = da
        while i < a {
            tabella[i] = valore
            i += 1
        }
    }

    /** `System.arraycopy(da, 0, a, 0, quanti)`. */
    @inline(__always)
    private static func copiaDi<T>(_ da: UnsafeMutablePointer<T>, _ a: UnsafeMutablePointer<T>, _ quanti: Int) {
        var i = 0
        while i < quanti {
            a[i] = da[i]
            i += 1
        }
    }

    /** Gli interi da `a` a `b` compresi; nessuno se `b` è minore di `a`, come un `for` di Java. */
    @inline(__always)
    private static func fra(_ a: Int, _ b: Int) -> Range<Int> {
        return a <= b ? a..<(b + 1) : 0..<0
    }

    /** `System.nanoTime()`. */
    @inline(__always)
    private static func adesso() -> Int64 {
        return Int64(truncatingIfNeeded: DispatchTime.now().uptimeNanoseconds)
    }

    // ---- Ricerca ----

    /**
     * Cerca l'oggetto attorno al punto (sx, sy) di un'immagine a colori data come la dà una fotocamera: la luce a
     * grandezza piena, i due colori a metà grandezza (larghi e alti la metà, arrotondata in su).
     *
     * Come in Java: tre tabelle di byte senza vuoti tra una riga e l'altra.
     */
    func cerca(_ y: [UInt8], _ u: [UInt8], _ v: [UInt8], _ w: Int, _ h: Int, _ sx: Float, _ sy: Float) -> Bool {
        if w < 32 || h < 32 { return false }
        let cw = (w + 1) / 2
        let ch = (h + 1) / 2
        precondition(y.count >= w * h && u.count >= cw * ch && v.count >= cw * ch, "Tinta.cerca: immagine più corta di quanto dicono le misure")
        return y.withUnsafeBufferPointer { py in
            u.withUnsafeBufferPointer { pu in
                v.withUnsafeBufferPointer { pv in
                    cerca(y: py.baseAddress!, rigaY: w, u: pu.baseAddress!, v: pv.baseAddress!, rigaUV: cw, passoUV: 1, w: w, h: h, sx: sx, sy: sy)
                }
            }
        }
    }

    /**
     * Lo stesso, sull'immagine così com'è nella memoria della fotocamera, senza copiarla. `y` è la luce: `w` punti
     * per riga, una riga ogni `rigaY` byte. `u` e `v` sono i due colori a metà grandezza ((w + 1) / 2 per
     * (h + 1) / 2 punti): una riga ogni `rigaUV` byte, un punto ogni `passoUV` byte. Per l'immagine di ARKit
     * (due piani, il secondo con Cb e Cr alternati): `u` è l'inizio del secondo piano, `v` è `u + 1`, `passoUV` è 2.
     * La memoria deve restare ferma solo per la durata della chiamata.
     */
    func cerca(y: UnsafePointer<UInt8>, rigaY: Int, u: UnsafePointer<UInt8>, v: UnsafePointer<UInt8>, rigaUV: Int, passoUV: Int, w: Int, h: Int, sx: Float, sy: Float) -> Bool {
        if w < 32 || h < 32 || !(sx >= 2) || !(sy >= 2) || !(sx < Float(w) - 2) || !(sy < Float(h) - 2) { return false }
        iy = y
        iu = u
        iv = v
        iyRiga = rigaY
        icRiga = rigaUV
        icPasso = passoUV
        iw = w
        ih = h
        ridotte = 0
        defer {
            iy = nil
            iu = nil
            iv = nil
        }
        var trovato = false
        var minX: Float = 0, maxX: Float = 0, minY: Float = 0, maxY: Float = 0
        var aVuoto = 0
        let scade: Int64 = limite > 0 ? Tinta.adesso() + Int64(limite) * 1000000 : 0
        for l in 0..<6 {
            let p = 1 << l
            if (w >> l) < 24 || (h >> l) < 24 { break }
            if scade != 0 && l > 0 && Tinta.adesso() > scade { break }
            var esito = guarda(sx, sy, sx, sy, l)
            if esito == Tinta.TOCCA {
                // L'oggetto esce dalla finestra da una parte: la si sposta di quanto basta a farcelo stare, se ci
                // sta. A una grandezza più grossa i bordi sottili si perdono, e conviene guardarlo qui
                let sinistra = (oLati & 1) != 0, destra = (oLati & 2) != 0, alto = (oLati & 4) != 0, basso = (oLati & 8) != 0
                var dx: Float = 0, dy: Float = 0
                if sinistra != destra { dx = Float(sinistra ? -(fw - 5 - bx1) : bx0 - 4) }
                if alto != basso { dy = Float(alto ? -(fh - 5 - by1) : by0 - 4) }
                let possibile = !(sinistra && destra) && !(alto && basso) && (sinistra == destra || (sinistra ? dx < 0 : dx > 0)) && (alto == basso || (alto ? dy < 0 : dy > 0))
                if possibile { esito = guarda(sx, sy, Float(x0) + Float(fw * p) / 2 + dx * Float(p), Float(y0) + Float(fh * p) / 2 + dy * Float(p), l) }
            }
            if esito == Tinta.TROVATA {
                var prendi = !trovato
                // A una grandezza più grossa si prende solo un oggetto più grande che contiene quello di prima
                if trovato && eArea >= 1.5 * area && eMinX <= minX + Float(p) && eMaxX >= maxX - Float(p) && eMinY <= minY + Float(p) && eMaxY >= maxY - Float(p) {
                    prendi = true
                    // Enormemente più grande va bene solo se il mirino era su una lettera di una scritta (dentro
                    // ci sono le altre lettere). Altrimenti è lo sfondo attorno a un cartello lontano
                    if eArea > 16 * area {
                        let piccola = max(1, Tinta.arrotonda(area / Float(p * p)))
                        prendi = fratelliFuori(piccola, (minX - Float(x0)) / Float(p), (maxX - Float(x0)) / Float(p), (minY - Float(y0)) / Float(p), (maxY - Float(y0)) / Float(p)) >= 2
                    }
                }
                if prendi {
                    trovato = true
                    tieni(l)
                    minX = eMinX
                    maxX = eMaxX
                    minY = eMinY
                    maxY = eMaxY
                    aVuoto = 0
                } else {
                    aVuoto += 1
                }
                // Se attorno non c'è niente che arrivi al bordo della finestra, più grande di così non c'è niente
                if !aperta && !dentro { break }
            } else if trovato {
                aVuoto += 1
            }
            // Più in grande l'oggetto trovato diventa piccolo e i cartelli vicini si confondono tra loro: dopo due
            // grandezze che non hanno dato niente di più grande ci si ferma
            if trovato && aVuoto >= 2 { break }
            // Tutta l'immagine è già stata guardata
            if fw * p >= w - p && fh * p >= h - p { break }
        }
        if !trovato || livello == 0 { return trovato }
        if scade != 0 && Tinta.adesso() > scade { return true }
        // Trovato a una grandezza grossa perché il mirino non era al centro: se a una più fine l'oggetto sta nella
        // finestra messa attorno a lui, lo si riguarda lì, dove i bordi sono più precisi
        let lato = Tinta.maxF(maxX - minX, maxY - minY)
        var fine = 0
        while fine < livello && Float(Tinta.LATO << fine) < 1.25 * lato { fine += 1 }
        if fine < livello {
            let esito = guarda(sx, sy, (minX + maxX) / 2, (minY + maxY) / 2, fine)
            let scarto = 0.12 * lato + Float(1 << livello)
            if esito == Tinta.TROVATA && abs(eMinX - minX) <= scarto && abs(eMaxX - maxX) <= scarto && abs(eMinY - minY) <= scarto && abs(eMaxY - maxY) <= scarto { tieni(fine) }
        }
        return true
    }

    private func tieni(_ l: Int) {
        forma = eForma
        vertici = eVertici
        for i in 0..<(eVertici * 2) { contorno[i] = eContorno[i] }
        for i in 0..<8 { angoli[i] = eAngoli[i] }
        area = eArea
        livello = l
    }

    /**
     * Per le prove: guarda una sola grandezza e copia le zone trovate (una per punto della finestra) e l'oggetto
     * (1 dove c'è). In `misure` mette larghezza e altezza della finestra, la sua origine e il passo.
     */
    func spia(_ y: [UInt8], _ u: [UInt8], _ v: [UInt8], _ w: Int, _ h: Int, _ sx: Float, _ sy: Float, _ l: Int, _ zoneFuori: inout [Int], _ oggetto: inout [UInt8], _ misure: inout [Int]) -> Int {
        let cw = (w + 1) / 2
        let ch = (h + 1) / 2
        precondition(w > 0 && h > 0 && y.count >= w * h && u.count >= cw * ch && v.count >= cw * ch, "Tinta.spia: immagine più corta di quanto dicono le misure")
        return y.withUnsafeBufferPointer { py in
            u.withUnsafeBufferPointer { pu in
                v.withUnsafeBufferPointer { pv in
                    spia(y: py.baseAddress!, rigaY: w, u: pu.baseAddress!, v: pv.baseAddress!, rigaUV: cw, passoUV: 1, w: w, h: h, sx: sx, sy: sy, l: l, zoneFuori: &zoneFuori, oggetto: &oggetto, misure: &misure)
                }
            }
        }
    }

    /** Lo stesso, sull'immagine così com'è nella memoria della fotocamera (si veda `cerca`). */
    func spia(y: UnsafePointer<UInt8>, rigaY: Int, u: UnsafePointer<UInt8>, v: UnsafePointer<UInt8>, rigaUV: Int, passoUV: Int, w: Int, h: Int, sx: Float, sy: Float, l: Int, zoneFuori: inout [Int], oggetto: inout [UInt8], misure: inout [Int]) -> Int {
        iy = y
        iu = u
        iv = v
        iyRiga = rigaY
        icRiga = rigaUV
        icPasso = passoUV
        iw = w
        ih = h
        ridotte = 0
        defer {
            iy = nil
            iu = nil
            iv = nil
        }
        let esito = guarda(sx, sy, sx, sy, l)
        let n = fw * fh
        for k in 0..<n { zoneFuori[k] = etichetta[k] }
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                oggetto[k] = esito != Tinta.TOCCA && zone > 0 && !eFuori(i, j) ? 1 : 0
            }
        }
        misure[0] = fw
        misure[1] = fh
        misure[2] = x0
        misure[3] = y0
        misure[4] = passo
        return esito
    }

    // ---- Una grandezza ----

    /** Guarda attorno al mirino (sx, sy) a una grandezza, con la finestra messa attorno al punto (cx, cy). */
    private func guarda(_ sx: Float, _ sy: Float, _ cx: Float, _ cy: Float, _ l: Int) -> Int {
        finestra(cx, cy, l)
        let semeX = Tinta.intero((sx - Float(x0)) / Float(passo))
        let semeY = Tinta.intero((sy - Float(y0)) / Float(passo))
        if semeX < 1 || semeY < 1 || semeX >= fw - 1 || semeY >= fh - 1 { return Tinta.NIENTE }
        dividi()
        if zone == 0 { return Tinta.NIENTE }
        let seme = etichetta[semeY * fw + semeX]
        if seme < 0 { return Tinta.NIENTE }

        Tinta.riempiDi(membro, 0, zone, false)
        membro[seme] = true
        aperta = false
        estranei = 0
        riempi()
        if Tinta.DIARIO && oTocca { print(" livello \(l): la zona del mirino tocca il bordo \(oLati)") }
        if oTocca { return Tinta.TOCCA }
        for giro in 0..<24 {
            let quante = attorno()
            if quante == 0 { break }
            // Prima i pezzi che riempiono una rientranza: una scritta che arriva al bordo, la barra di un divieto,
            // un pezzo dello stesso cartello che la luce ha reso di un'altra tinta
            if Tinta.DIARIO { print(" giro \(giro): piena \(oConvessa) area \(oArea) \(oMaxX - oMinX + 1)x\(oMaxY - oMinY + 1) attorno \(gTutto) chiuso \(gChiuso) tinta \(gClasse)/\(gClasseChiuso) candidate \(quante)") }
            if oConvessa < Tinta.SENZA_RIENTRANZE && rientranze(quante, Int(Int32.max), false) { continue }
            let piena = oConvessa
            let eraPiena = piena >= Tinta.CONVESSA
            // Una forma piena si allarga solo a ciò che la lascia piena; una che non lo è, a ciò che la migliora
            let soglia = eraPiena ? Tinta.maxF(Tinta.PIENA_CON_CORNICE, piena - Tinta.PEGGIO) : piena + 0.004
            // Tutti i pezzi chiusi attorno, se insieme fanno il giro: il mirino sta dentro qualcosa
            if Float(gChiuso) >= Tinta.AVVOLGE_TUTTE * Float(gTutto) && prova(quante, Tinta.TUTTE, eraPiena ? soglia : piena - 0.02, eraPiena, !eraPiena) { continue }
            // La sola tinta che fa più di metà giro: è la cornice. Il palo e le foglie non fanno il giro
            if Float(gClasseChiuso) >= Tinta.AVVOLGE * Float(gTutto) && prova(quante, Tinta.TINTA, soglia, eraPiena, true) { continue }
            // Un cartello a fasce: oltre una fascia di un altro colore ce n'è un'altra del colore di questa
            if fasce(quante, soglia, eraPiena) { continue }
            break
        }
        // Com'è il giro dell'oggetto finito: dice se conviene guardare più in grande
        _ = attorno()
        dentro = gTutto > 0 && Float(gChiuso) >= Tinta.AVVOLGE_TUTTE * Float(gTutto)
        if Tinta.DIARIO { print(" livello \(l) finestra \(fw)x\(fh) zone \(zone): piena \(oConvessa) area \(oArea) \(oMaxX - oMinX + 1)x\(oMaxY - oMinY + 1) valido \(valido()) aperta \(aperta) dentro \(dentro)") }
        if !valido() { return Tinta.NIENTE }
        descrivi()
        return Tinta.TROVATA
    }

    /**
     * Guarda che cosa gira attorno all'oggetto. Mette in `candidate` le zone chiuse (che non arrivano al bordo della
     * finestra) che lo toccano, da quella che lo tocca di più, e in `stessa` se hanno la tinta di ciò che lo tocca
     * di più in assoluto. Conta il giro: tutto, quello della tinta che tocca di più, quello delle zone chiuse.
     */
    private func attorno() -> Int {
        let conta = self.conta, contaG = self.contaG, etichetta = self.etichetta, fuori = self.fuori
        let fw = self.fw, fh = self.fh
        Tinta.riempiDi(conta, 0, zone, 0)
        Tinta.riempiDi(contaG, 0, zone, 0)
        let grande = maggiore()
        var gTutto = 0
        for j in Tinta.fra(oMinY, oMaxY) {
            for i in Tinta.fra(oMinX, oMaxX) {
                let k = j * fw + i
                if fuori[k] != 0 { continue }
                let g = etichetta[k] == grande ? 1 : 0
                if i > 0 && eFuori(i - 1, j) {
                    conta[etichetta[k - 1]] += 1
                    contaG[etichetta[k - 1]] += g
                    gTutto += 1
                }
                if i < fw - 1 && eFuori(i + 1, j) {
                    conta[etichetta[k + 1]] += 1
                    contaG[etichetta[k + 1]] += g
                    gTutto += 1
                }
                if j > 0 && eFuori(i, j - 1) {
                    conta[etichetta[k - fw]] += 1
                    contaG[etichetta[k - fw]] += g
                    gTutto += 1
                }
                if j < fh - 1 && eFuori(i, j + 1) {
                    conta[etichetta[k + fw]] += 1
                    contaG[etichetta[k + fw]] += g
                    gTutto += 1
                }
            }
        }
        self.gTutto = gTutto
        var prima = -1
        for z in 0..<zone where conta[z] > 0 && (prima < 0 || conta[z] > conta[prima]) { prima = z }
        gClasse = 0
        gClasseChiuso = 0
        gChiuso = 0
        var alBordo = 0
        var quante = 0
        for z in 0..<zone {
            if conta[z] == 0 { continue }
            let uguale = famiglia(z, prima)
            if uguale { gClasse += conta[z] }
            if zBordo[z] {
                alBordo += conta[z]
                continue
            }
            gChiuso += conta[z]
            if uguale { gClasseChiuso += conta[z] }
            // In ordine, da quella che tocca di più
            var posto: Int
            if quante < Tinta.CANDIDATE {
                posto = quante
                quante += 1
            } else {
                posto = Tinta.CANDIDATE - 1
                if conta[candidate[posto]] >= conta[z] { continue }
            }
            while posto > 0 && conta[candidate[posto - 1]] < conta[z] {
                candidate[posto] = candidate[posto - 1]
                stessa[posto] = stessa[posto - 1]
                posto -= 1
            }
            candidate[posto] = z
            stessa[posto] = uguale
        }
        aperta = gTutto > 0 && (Float(alBordo) >= Tinta.ATTORNO * Float(gTutto) || (Float(gClasse) >= Tinta.AVVOLGE * Float(gTutto) && Float(gClasseChiuso) < Tinta.AVVOLGE * Float(gTutto)))
        return quante
    }

    /**
     * Prova ad aggiungere, uno alla volta, i pezzi che riempiono una rientranza: quelli che rendono la forma più
     * piena. Un pezzo che non c'entra la rende meno piena, e resta fuori.
     */
    private func rientranze(_ quante: Int, _ pezzoMassimo: Int, _ contata: Bool) -> Bool {
        var piena = oConvessa
        var presa = false
        let prove = min(quante, 10)
        let grande = maggiore()
        for i in 0..<prove {
            let z = candidate[i]
            if membro[z] || zq[z] > pezzoMassimo || (contata && zq[z] > scorta) { continue }
            // Un pezzo di un altro colore che riempie una rientranza è una scritta o un disegno: piccolo. I pezzi
            // grandi di un altro colore sono lo sfondo che sta tra due cartelli vicini
            let estraneo = grande >= 0 && !famiglia(z, grande)
            // (non vale per ciò che gira attorno a più di metà dell'oggetto: quello è il fondo su cui sta un disegno)
            if estraneo && conta[z] * 20 < gTutto * 11 && (zq[z] * 5 > oArea || (estranei + zq[z]) * 10 > oArea * 3) { continue }
            membro[z] = true
            riempi()
            if !oTocca && oConvessa >= piena + 0.004 {
                piena = oConvessa
                presa = true
                if contata { scorta -= zq[z] }
                if estraneo { estranei += zq[z] }
            } else {
                membro[z] = false
            }
        }
        riempi()
        return presa
    }

    /**
     * Prova ad aggiungere i pezzi che girano attorno: tutti, o solo quelli della tinta che gira di più. Li tiene se
     * la forma resta piena almeno quanto la soglia.
     */
    private func prova(_ quante: Int, _ modo: Int, _ soglia: Float, _ eraPiena: Bool, _ completa: Bool) -> Bool {
        let validoPrima = eraPiena && valido()
        let areaPrima = oArea
        let grande = maggiore()
        Tinta.copiaDi(membro, salvato, zone)
        var prima = -1
        for i in 0..<quante {
            if modo == Tinta.TINTA && !stessa[i] { continue }
            membro[candidate[i]] = true
            if prima < 0 { prima = candidate[i] }
        }
        if prima < 0 { return false }
        if Tinta.DIARIO { print("  prova \(modo == Tinta.TUTTE ? "tutte" : "tinta") piena \(oConvessa) soglia \(soglia) area \(oArea)") }
        return decidi(soglia, validoPrima, areaPrima, grande, prima, completa)
    }

    /**
     * Dopo un'aggiunta di prova: lascia che la forma si completi (i pezzi che ne riempiono le rientranze) e decide
     * se tenerla. Se no, rimette tutto com'era.
     */
    private func decidi(_ soglia: Float, _ validoPrima: Bool, _ areaPrima: Int, _ grande: Int, _ prima: Int, _ completa: Bool) -> Bool {
        riempi()
        if Tinta.DIARIO { print("    aggiunta: tocca \(oTocca) piena \(oConvessa) area \(oArea)") }
        // I pezzi che completano la forma sono piccoli: se per farla tornare piena serve aggiungerne di grandi,
        // l'aggiunta era sbagliata (per esempio il cartello accanto)
        // (un pezzo piccolo può però chiudere un anello, e allora ciò che l'anello racchiude entra da sé)
        scorta = oArea * 3 / 10
        var r = 0
        while completa && r < 4 && !oTocca && oConvessa < Tinta.SENZA_RIENTRANZE {
            let q = attorno()
            if q == 0 || !rientranze(q, max(12, oArea * 3 / 20), true) { break }
            r += 1
        }
        var bene = !oTocca && oConvessa >= soglia
        // Un salto grande va bene se è la stessa tinta (il mirino era nel buco di una lettera) o se dentro ci sono
        // altri pezzi come quello di prima (le altre lettere della scritta). Altrimenti l'oggetto era già intero,
        // e questo è ciò su cui è montato: una porta, un pannello
        if bene && validoPrima && Float(oArea) > Tinta.SALTO * Float(areaPrima) {
            let uguale = grande >= 0 && Tinta.dista(zy[grande], zu[grande], zv[grande], zy[prima], zu[prima], zv[prima]) <= Tinta.SIMILE2
            if !uguale && fratelli(areaPrima) < 2 { bene = false }
        }
        if Tinta.DIARIO { print("    \(bene ? "tenuta" : "scartata"): tocca \(oTocca) piena \(oConvessa) area \(oArea)") }
        if bene { return true }
        Tinta.copiaDi(salvato, membro, zone)
        riempi()
        _ = attorno()
        return false
    }

    /**
     * Un cartello diviso in fasce: il senso vietato visto da lontano (rosso, barra bianca, rosso), le frecce a
     * strisce, una scritta grande che taglia il fondo in due. Si prende un pezzo vicino dello stesso colore, oppure
     * una fascia di un altro colore insieme al pezzo dello stesso colore che le sta oltre, se la forma resta piena.
     */
    private func fasce(_ quante: Int, _ soglia: Float, _ eraPiena: Bool) -> Bool {
        let validoPrima = eraPiena && valido()
        let areaPrima = oArea
        let grande = maggiore()
        if grande < 0 || areaPrima < 40 { return false }
        var quanteFasce = 0
        var i = 0
        while i < quante && quanteFasce < Tinta.FASCE {
            let z = candidate[i]
            i += 1
            // La fascia tocca il fondo stesso dell'oggetto. Se tocca la sua cornice, l'oggetto è già intero e
            // quello accanto è un altro cartello
            if contaG[z] * 2 < conta[z] { continue }
            fasciaZ[quanteFasce] = z
            fasciaTocco[quanteFasce] = conta[z]
            quanteFasce += 1
        }
        let n = quanteFasce
        let giro = gTutto
        for i in 0..<n {
            let z = fasciaZ[i]
            if fasciaTocco[i] * 12 < giro { continue }
            if famiglia(z, grande) {
                // Due pezzi dello stesso cartello si toccano per un lungo tratto; due cartelli vicini dello stesso
                // colore per poco
                if zq[z] * 10 < areaPrima || fasciaTocco[i] * 20 < giro * 3 { continue }
                Tinta.copiaDi(membro, salvato, zone)
                membro[z] = true
                if Tinta.DIARIO { print("  fascia dello stesso colore") }
                if decidi(soglia, validoPrima, areaPrima, grande, z, true) { return true }
                continue
            }
            // Che cosa c'è oltre questa fascia
            var oltre = 0
            for j in Tinta.fra(zy0[z], zy1[z]) {
                for x in Tinta.fra(zx0[z], zx1[z]) {
                    let k = j * fw + x
                    if etichetta[k] != z { continue }
                    for d in 0..<4 {
                        let q: Int
                        if d == 0 {
                            if x == 0 { continue }
                            q = k - 1
                        } else if d == 1 {
                            if x == fw - 1 { continue }
                            q = k + 1
                        } else if d == 2 {
                            if j == 0 { continue }
                            q = k - fw
                        } else {
                            if j == fh - 1 { continue }
                            q = k + fw
                        }
                        let altra = etichetta[q]
                        if altra == z || membro[altra] || zBordo[altra] || zq[altra] * 10 < areaPrima || !famiglia(altra, grande) { continue }
                        var t = 0
                        while t < oltre && oltreZ[t] != altra { t += 1 }
                        if t == oltre {
                            if oltre == Tinta.OLTRE { continue }
                            oltreZ[oltre] = altra
                            oltreTocco[oltre] = 0
                            oltre += 1
                        }
                        oltreTocco[t] += 1
                    }
                }
            }
            for _ in 0..<2 {
                var scelta = -1
                for t in 0..<oltre where oltreTocco[t] >= 3 && (scelta < 0 || oltreTocco[t] > oltreTocco[scelta]) { scelta = t }
                if scelta < 0 { break }
                oltreTocco[scelta] = 0
                Tinta.copiaDi(membro, salvato, zone)
                membro[z] = true
                membro[oltreZ[scelta]] = true
                if Tinta.DIARIO { print("  fascia con il pezzo oltre") }
                if decidi(soglia, validoPrima, areaPrima, grande, z, true) { return true }
            }
        }
        return false
    }

    /** Due zone sono della stessa famiglia di tinta: stesso colore, anche se una è in ombra e l'altra al sole. */
    @inline(__always)
    private func famiglia(_ a: Int, _ b: Int) -> Bool {
        let dy = zy[a] - zy[b]
        let du = zu[a] - zu[b]
        let dv = zv[a] - zv[b]
        return dy * dy / 4 + du * du + dv * dv <= Tinta.SIMILE2
    }

    /** La zona più grande tra quelle che fanno l'oggetto. */
    private func maggiore() -> Int {
        var scelta = -1
        for z in 0..<zone where membro[z] && (scelta < 0 || zq[z] > zq[scelta]) { scelta = z }
        return scelta
    }

    /** L'oggetto è una forma piena, né troppo piccola né un filo. */
    private func valido() -> Bool {
        let larga = oMaxX - oMinX + 1
        let alta = oMaxY - oMinY + 1
        if oTocca || oArea < 110 || larga < 12 || alta < 12 { return false }
        if larga > 8 * alta || alta > 8 * larga { return false }
        return oConvessa >= Tinta.CONVESSA
    }

    /** Quante altre zone, grandi almeno un po', stanno dentro l'oggetto senza farne parte: le altre lettere di una scritta. */
    private func fratelli(_ areaPrima: Int) -> Int {
        Tinta.riempiDi(dentroZona, 0, zone, 0)
        for j in Tinta.fra(oMinY, oMaxY) {
            for i in Tinta.fra(oMinX, oMaxX) {
                let k = j * fw + i
                if fuori[k] == 0 && !membro[etichetta[k]] { dentroZona[etichetta[k]] += 1 }
            }
        }
        let soglia = max(8, areaPrima / 10)
        var quanti = 0
        for z in 0..<zone where dentroZona[z] >= soglia { quanti += 1 }
        return quanti
    }

    /** Come sopra, ma conta solo i pezzi grandi all'incirca come l'oggetto di prima e che stanno fuori dal suo riquadro. */
    private func fratelliFuori(_ areaPrima: Int, _ ax0: Float, _ ax1: Float, _ ay0: Float, _ ay1: Float) -> Int {
        Tinta.riempiDi(dentroZona, 0, zone, 0)
        for j in Tinta.fra(oMinY, oMaxY) {
            for i in Tinta.fra(oMinX, oMaxX) {
                let k = j * fw + i
                if fuori[k] == 0 && !membro[etichetta[k]] { dentroZona[etichetta[k]] += 1 }
            }
        }
        let soglia = max(6, areaPrima / 10)
        var quanti = 0
        for z in 0..<zone {
            if dentroZona[z] < soglia || dentroZona[z] > areaPrima * 10 { continue }
            let mx = Float(zx0[z] + zx1[z] + 1) / 2
            let my = Float(zy0[z] + zy1[z] + 1) / 2
            if mx >= ax0 && mx <= ax1 && my >= ay0 && my <= ay1 { continue }
            quanti += 1
        }
        return quanti
    }

    // ---- Finestra ----

    /** Prepara le riduzioni dell'immagine fino alla grandezza chiesta: ognuna è la media, a quattro a quattro, di quella prima. */
    private func riduci(_ fino: Int) {
        while ridotte < fino {
            let l = ridotte + 1
            let lw = iw >> l
            let lh = ih >> l
            let n = lw * lh
            if ry[l] == nil || rPosti[l] < n {
                ry[l]?.deallocate()
                ru[l]?.deallocate()
                rv[l]?.deallocate()
                ry[l] = Tinta.nuovi(max(n, 1), 0)
                ru[l] = Tinta.nuovi(max(n, 1), 0)
                rv[l] = Tinta.nuovi(max(n, 1), 0)
                rPosti[l] = n
            }
            let daY: UnsafePointer<UInt8> = l == 1 ? iy! : UnsafePointer(ry[l - 1]!)
            let daW = l == 1 ? iyRiga : iw >> (l - 1)
            let aY = ry[l]!
            let aU = ru[l]!
            let aV = rv[l]!
            for j in 0..<lh {
                let su = (j * 2) * daW
                let giu = su + daW
                for i in 0..<lw {
                    let k = j * lw + i
                    let a = i * 2
                    aY[k] = UInt8(truncatingIfNeeded: (Int(daY[su + a]) + Int(daY[su + a + 1]) + Int(daY[giu + a]) + Int(daY[giu + a + 1]) + 2) >> 2)
                }
            }
            if l == 1 {
                // I colori arrivano già a metà grandezza
                let iu = self.iu!, iv = self.iv!
                let riga = icRiga, salto = icPasso
                for j in 0..<lh {
                    for i in 0..<lw {
                        aU[j * lw + i] = iu[j * riga + i * salto]
                        aV[j * lw + i] = iv[j * riga + i * salto]
                    }
                }
            } else {
                let cw = iw >> (l - 1)
                let daU = ru[l - 1]!
                let daV = rv[l - 1]!
                for j in 0..<lh {
                    let su = (j * 2) * cw
                    let giu = su + cw
                    for i in 0..<lw {
                        let k = j * lw + i
                        let a = i * 2
                        aU[k] = UInt8(truncatingIfNeeded: (Int(daU[su + a]) + Int(daU[su + a + 1]) + Int(daU[giu + a]) + Int(daU[giu + a + 1]) + 2) >> 2)
                        aV[k] = UInt8(truncatingIfNeeded: (Int(daV[su + a]) + Int(daV[su + a + 1]) + Int(daV[giu + a]) + Int(daV[giu + a + 1]) + 2) >> 2)
                    }
                }
            }
            ridotte = l
        }
    }

    /** Copia la finestra della grandezza `l` attorno al punto (cx, cy) dell'immagine intera. */
    private func finestra(_ cx: Float, _ cy: Float, _ l: Int) {
        passo = 1 << l
        let lw = iw >> l
        let lh = ih >> l
        let fw = min(Tinta.LATO, lw)
        let fh = min(Tinta.LATO, lh)
        self.fw = fw
        self.fh = fh
        var ox = max(0, min(lw - fw, Tinta.arrotonda(cx / Float(passo) - Float(fw) / 2)))
        var oy = max(0, min(lh - fh, Tinta.arrotonda(cy / Float(passo) - Float(fh) / 2)))
        if l == 0 {
            ox &= ~1
            oy &= ~1
        }
        x0 = ox * passo
        y0 = oy * passo
        let ly = self.ly, lu = self.lu, lv = self.lv
        if l == 0 {
            let iy = self.iy!, iu = self.iu!, iv = self.iv!
            let copia = self.copia
            let cw = (iw + 1) / 2
            let ch = (ih + 1) / 2
            let salto = icPasso
            for j in 0..<fh {
                let riga = (oy + j) * iyRiga + ox
                let rigaC = min(ch - 1, (oy + j) >> 1) * icRiga
                for i in 0..<fw {
                    let k = j * fw + i
                    copia[k] = Int(iy[riga + i])
                    let c = rigaC + min(cw - 1, (ox + i) >> 1) * salto
                    lu[k] = Int(iu[c])
                    lv[k] = Int(iv[c])
                }
            }
            // A grandezza piena la luce porta la grana del sensore: una media su nove punti la spiana
            for j in 0..<fh {
                let su = max(0, j - 1) * fw
                let qui = j * fw
                let giu = min(fh - 1, j + 1) * fw
                for i in 0..<fw {
                    let a = max(0, i - 1)
                    let b = min(fw - 1, i + 1)
                    ly[qui + i] = (copia[su + a] + copia[su + i] + copia[su + b] + copia[qui + a] + copia[qui + i] + copia[qui + b] + copia[giu + a] + copia[giu + i] + copia[giu + b] + 4) / 9
                }
            }
            return
        }
        riduci(l)
        let daY = ry[l]!
        let daU = ru[l]!
        let daV = rv[l]!
        for j in 0..<fh {
            let riga = (oy + j) * lw + ox
            for i in 0..<fw {
                let k = j * fw + i
                ly[k] = Int(daY[riga + i])
                lu[k] = Int(daU[riga + i])
                lv[k] = Int(daV[riga + i])
            }
        }
    }

    /** Distanza tra due tinte, al quadrato. La luce pesa meno del colore: un'ombra non cambia la tinta di un cartello. */
    @inline(__always)
    private static func dista(_ y1: Int, _ u1: Int, _ v1: Int, _ y2: Int, _ u2: Int, _ v2: Int) -> Int {
        let dy = y1 - y2
        let du = u1 - u2
        let dv = v1 - v2
        return dy * dy * 3 / 5 + du * du + dv * dv
    }

    // ---- Zone di tinta unita ----

    /** `Arrays.copyOf(tabella, n)`. */
    private static func allunga<T>(_ tabella: inout UnsafeMutablePointer<T>, _ quanti: Int, _ n: Int, _ valore: T) {
        let nuova = UnsafeMutablePointer<T>.allocate(capacity: n)
        nuova.initialize(repeating: valore, count: n)
        for i in 0..<quanti { nuova[i] = tabella[i] }
        tabella.deallocate()
        tabella = nuova
    }

    private func spazio(_ quante: Int) {
        if quante <= zPosti { return }
        let n = max(quante, zPosti * 2)
        let c = zPosti
        Tinta.allunga(&zq, c, n, 0)
        Tinta.allunga(&zy, c, n, 0)
        Tinta.allunga(&zu, c, n, 0)
        Tinta.allunga(&zv, c, n, 0)
        Tinta.allunga(&zBordo, c, n, false)
        Tinta.allunga(&zViva, c, n, false)
        Tinta.allunga(&membro, c, n, false)
        Tinta.allunga(&conta, c, n, 0)
        Tinta.allunga(&contaG, c, n, 0)
        Tinta.allunga(&dentroZona, c, n, 0)
        Tinta.allunga(&zx0, c, n, 0)
        Tinta.allunga(&zx1, c, n, 0)
        Tinta.allunga(&zy0, c, n, 0)
        Tinta.allunga(&zy1, c, n, 0)
        Tinta.allunga(&salvato, c, n, false)
        Tinta.allunga(&genitore, c, n, 0)
        zPosti = n
    }

    /** Divide la finestra in zone: ogni punto finisce in una. */
    private func dividi() {
        let fw = self.fw, fh = self.fh
        let ly = self.ly, lu = self.lu, lv = self.lv, piatto = self.piatto, etichetta = self.etichetta
        let n = fw * fh
        // Un punto è «piatto» se i quattro vicini hanno la sua tinta: i bordi tra due tinte non lo sono
        Tinta.riempiDi(piatto, 0, n, true)
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                if i < fw - 1 && Tinta.dista(ly[k], lu[k], lv[k], ly[k + 1], lu[k + 1], lv[k + 1]) > Tinta.PIATTO2 {
                    piatto[k] = false
                    piatto[k + 1] = false
                }
                if j < fh - 1 && Tinta.dista(ly[k], lu[k], lv[k], ly[k + fw], lu[k + fw], lv[k + fw]) > Tinta.PIATTO2 {
                    piatto[k] = false
                    piatto[k + fw] = false
                }
            }
        }
        for k in 0..<n { etichetta[k] = piatto[k] ? -1 : -2 }
        self.zone = 0
        // Le zone piatte: crescono da un punto finché la tinta resta quella
        for k in 0..<n {
            if etichetta[k] != -1 { continue }
            cresci(k, self.zone, -1, Tinta.SIMILE2, Tinta.MINIMA)
        }
        let piatte = self.zone
        // I punti rimasti fuori si raggruppano anche loro per tinta: sono le strisce sottili, cioè le cornici strette
        // viste da lontano, oppure le sfumature tra una zona e l'altra
        for k in 0..<n {
            if etichetta[k] != -2 { continue }
            cresci(k, self.zone, -2, Tinta.STRISCIA2, Tinta.MINIMA_STRISCIA)
        }
        // Una striscia che ha la tinta di mezzo tra due cose che tocca è una sfumatura, non una cornice: si scioglie
        if self.zone > piatte { sciogli(piatte) }
        assegna()
        unisci()
        // Le zone, rifatte con tutti i punti
        let zone = self.zone
        let zq = self.zq, zy = self.zy, zu = self.zu, zv = self.zv, zBordo = self.zBordo
        let zx0 = self.zx0, zx1 = self.zx1, zy0 = self.zy0, zy1 = self.zy1
        Tinta.riempiDi(zq, 0, zone, 0)
        Tinta.riempiDi(zy, 0, zone, 0)
        Tinta.riempiDi(zu, 0, zone, 0)
        Tinta.riempiDi(zv, 0, zone, 0)
        Tinta.riempiDi(zBordo, 0, zone, false)
        Tinta.riempiDi(zx0, 0, zone, fw)
        Tinta.riempiDi(zx1, 0, zone, -1)
        Tinta.riempiDi(zy0, 0, zone, fh)
        Tinta.riempiDi(zy1, 0, zone, -1)
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                let z = etichetta[k]
                if z < 0 { continue }
                zq[z] += 1
                zy[z] += ly[k]
                zu[z] += lu[k]
                zv[z] += lv[k]
                if i == 0 || j == 0 || i == fw - 1 || j == fh - 1 { zBordo[z] = true }
                if i < zx0[z] { zx0[z] = i }
                if i > zx1[z] { zx1[z] = i }
                if j < zy0[z] { zy0[z] = j }
                if j > zy1[z] { zy1[z] = j }
            }
        }
        for z in 0..<zone {
            if zq[z] == 0 { continue }
            zy[z] /= zq[z]
            zu[z] /= zq[z]
            zv[z] /= zq[z]
        }
    }

    /**
     * Fa crescere una zona dal punto dato, tra i punti che hanno l'etichetta `libero`. Se resta più piccola del
     * minimo i suoi punti tornano «avanzi» (-3) e la zona non nasce.
     */
    private func cresci(_ da: Int, _ z: Int, _ libero: Int, _ soglia: Int, _ minimo: Int) {
        spazio(z + 1)
        let fw = self.fw, fh = self.fh
        let ly = self.ly, lu = self.lu, lv = self.lv, etichetta = self.etichetta, coda = self.coda
        var testa = 0
        var fine = 0
        coda[fine] = da
        fine += 1
        etichetta[da] = z
        var sy = ly[da]
        var su = lu[da]
        var sv = lv[da]
        var quanti = 1
        while testa < fine {
            let k = coda[testa]
            testa += 1
            let i = k % fw
            let j = k / fw
            let my = sy / quanti
            let mu = su / quanti
            let mv = sv / quanti
            for d in 0..<4 {
                let q: Int
                if d == 0 {
                    if i == 0 { continue }
                    q = k - 1
                } else if d == 1 {
                    if i == fw - 1 { continue }
                    q = k + 1
                } else if d == 2 {
                    if j == 0 { continue }
                    q = k - fw
                } else {
                    if j == fh - 1 { continue }
                    q = k + fw
                }
                if etichetta[q] != libero { continue }
                if Tinta.dista(ly[q], lu[q], lv[q], my, mu, mv) > soglia { continue }
                etichetta[q] = z
                coda[fine] = q
                fine += 1
                sy += ly[q]
                su += lu[q]
                sv += lv[q]
                quanti += 1
            }
        }
        if quanti < minimo {
            for t in 0..<fine { etichetta[coda[t]] = -3 }
            return
        }
        zq[z] = quanti
        zy[z] = sy / quanti
        zu[z] = su / quanti
        zv[z] = sv / quanti
        zViva[z] = true
        zone = z + 1
    }

    /** Scioglie le strisce (zone da `piatte` in su) che sono la sfumatura tra due cose vicine. */
    private func sciogli(_ piatte: Int) {
        let fw = self.fw, fh = self.fh
        let etichetta = self.etichetta
        let strisce = zone - piatte
        // Per ogni striscia, le zone che tocca di più: fino a sei
        if vicinePosti < strisce * 6 {
            vicine.deallocate()
            tocchi.deallocate()
            vicine = Tinta.nuovi(strisce * 6, 0)
            tocchi = Tinta.nuovi(strisce * 6, 0)
            vicinePosti = strisce * 6
        }
        let vicine = self.vicine, tocchi = self.tocchi
        Tinta.riempiDi(vicine, 0, strisce * 6, -1)
        Tinta.riempiDi(tocchi, 0, strisce * 6, 0)
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                let z = etichetta[k]
                if z < piatte { continue }
                let base = (z - piatte) * 6
                for d in 0..<4 {
                    let q: Int
                    if d == 0 {
                        if i == 0 { continue }
                        q = k - 1
                    } else if d == 1 {
                        if i == fw - 1 { continue }
                        q = k + 1
                    } else if d == 2 {
                        if j == 0 { continue }
                        q = k - fw
                    } else {
                        if j == fh - 1 { continue }
                        q = k + fw
                    }
                    let altra = etichetta[q]
                    if altra < 0 || altra == z { continue }
                    var posto = -1
                    for t in 0..<6 {
                        if vicine[base + t] == altra {
                            posto = t
                            break
                        }
                        if vicine[base + t] < 0 && posto < 0 { posto = t }
                    }
                    if posto < 0 { continue }
                    vicine[base + posto] = altra
                    tocchi[base + posto] += 1
                }
            }
        }
        for s in 0..<strisce {
            let z = piatte + s
            let base = s * 6
            var sfumatura = false
            var una = -1
            var quanteVicine = 0
            var a = 0
            while a < 6 && !sfumatura {
                defer { a += 1 }
                let za = vicine[base + a]
                if za < 0 || tocchi[base + a] < 2 { continue }
                quanteVicine += 1
                una = za
                let da = Double(Tinta.dista(zy[z], zu[z], zv[z], zy[za], zu[za], zv[za])).squareRoot()
                for b in (a + 1)..<6 {
                    let zb = vicine[base + b]
                    if zb < 0 || tocchi[base + b] < 2 { continue }
                    let db = Double(Tinta.dista(zy[z], zu[z], zv[z], zy[zb], zu[zb], zv[zb])).squareRoot()
                    let ab = Double(Tinta.dista(zy[za], zu[za], zv[za], zy[zb], zu[zb], zv[zb])).squareRoot()
                    if ab >= 20 && da + db <= 1.25 * ab {
                        sfumatura = true
                        break
                    }
                }
            }
            // Con una sola vicina: se ha quasi la sua tinta ne è il bordo sfumato
            if !sfumatura && quanteVicine == 1 && Tinta.dista(zy[z], zu[z], zv[z], zy[una], zu[una], zv[una]) <= Tinta.SIMILE2 { sfumatura = true }
            zViva[z] = !sfumatura
        }
        let n = fw * fh
        for k in 0..<n {
            let z = etichetta[k]
            if z >= piatte && !zViva[z] { etichetta[k] = -3 }
        }
    }

    @inline(__always)
    private static func radice(_ genitore: UnsafeMutablePointer<Int>, _ da: Int) -> Int {
        var z = da
        while genitore[z] != z {
            genitore[z] = genitore[genitore[z]]
            z = genitore[z]
        }
        return z
    }

    /**
     * Unisce le zone che si toccano e hanno la stessa tinta: erano una zona sola, spezzata da una riga di grana.
     * Due zone con una tinta anche poco diversa restano divise: tra loro c'è un bordo vero, per quanto debole.
     */
    private func unisci() {
        let fw = self.fw, fh = self.fh
        let etichetta = self.etichetta, genitore = self.genitore
        let zq = self.zq, zy = self.zy, zu = self.zu, zv = self.zv
        for z in 0..<zone {
            genitore[z] = z
            // Da medie a somme, per poterle unire
            zy[z] *= zq[z]
            zu[z] *= zq[z]
            zv[z] *= zq[z]
        }
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                let a = etichetta[k]
                if a < 0 { continue }
                for d in 0..<2 {
                    if d == 0 ? i == fw - 1 : j == fh - 1 { continue }
                    let b = etichetta[d == 0 ? k + 1 : k + fw]
                    if b < 0 || b == a { continue }
                    let ra = Tinta.radice(genitore, a)
                    let rb = Tinta.radice(genitore, b)
                    if ra == rb || zq[ra] == 0 || zq[rb] == 0 { continue }
                    if Tinta.dista(zy[ra] / zq[ra], zu[ra] / zq[ra], zv[ra] / zq[ra], zy[rb] / zq[rb], zu[rb] / zq[rb], zv[rb] / zq[rb]) > Tinta.UNISCI2 { continue }
                    genitore[rb] = ra
                    zq[ra] += zq[rb]
                    zy[ra] += zy[rb]
                    zu[ra] += zu[rb]
                    zv[ra] += zv[rb]
                }
            }
        }
        let n = fw * fh
        for k in 0..<n where etichetta[k] >= 0 { etichetta[k] = Tinta.radice(genitore, etichetta[k]) }
    }

    /** Dà una zona a ogni punto che non ne ha: quella, tra le vicine, che ha la tinta più simile alla sua. */
    private func assegna() {
        let fw = self.fw, fh = self.fh
        let ly = self.ly, lu = self.lu, lv = self.lv, etichetta = self.etichetta, copia = self.copia, coda = self.coda
        let zy = self.zy, zu = self.zu, zv = self.zv
        let n = fw * fh
        Tinta.copiaDi(etichetta, copia, n)
        let chi = vicino
        let sy = vicino + 6
        let su = vicino + 12
        let sv = vicino + 18
        let quanti = vicino + 24
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                if copia[k] >= 0 { continue }
                var trovate = 0
                let j0 = max(0, j - 3)
                let j1 = min(fh - 1, j + 3)
                let i0 = max(0, i - 3)
                let i1 = min(fw - 1, i + 3)
                for b in j0...j1 {
                    for a in i0...i1 {
                        let q = b * fw + a
                        let z = copia[q]
                        if z < 0 { continue }
                        var t = 0
                        while t < trovate && chi[t] != z { t += 1 }
                        if t == trovate {
                            if trovate == 6 { continue }
                            chi[t] = z
                            sy[t] = 0
                            su[t] = 0
                            sv[t] = 0
                            quanti[t] = 0
                            trovate += 1
                        }
                        sy[t] += ly[q]
                        su[t] += lu[q]
                        sv[t] += lv[q]
                        quanti[t] += 1
                    }
                }
                var meglio = -1
                var vicina = Int(Int32.max)
                for t in 0..<trovate {
                    let d = Tinta.dista(ly[k], lu[k], lv[k], sy[t] / quanti[t], su[t] / quanti[t], sv[t] / quanti[t])
                    if d < vicina {
                        vicina = d
                        meglio = chi[t]
                    }
                }
                if meglio >= 0 { etichetta[k] = meglio }
            }
        }
        // Quelli che non avevano nessuna zona entro tre punti: a strati, da quelle che toccano
        var fine = 0
        for j in 0..<fh {
            for i in 0..<fw {
                let k = j * fw + i
                if etichetta[k] >= 0 { continue }
                if (i > 0 && etichetta[k - 1] >= 0) || (i < fw - 1 && etichetta[k + 1] >= 0) || (j > 0 && etichetta[k - fw] >= 0) || (j < fh - 1 && etichetta[k + fw] >= 0) {
                    coda[fine] = k
                    fine += 1
                    etichetta[k] = -4
                }
            }
        }
        var testa = 0
        while testa < fine {
            let k = coda[testa]
            testa += 1
            let i = k % fw
            let j = k / fw
            var meglio = -1
            var vicina = Int(Int32.max)
            for d in 0..<4 {
                let q: Int
                if d == 0 {
                    if i == 0 { continue }
                    q = k - 1
                } else if d == 1 {
                    if i == fw - 1 { continue }
                    q = k + 1
                } else if d == 2 {
                    if j == 0 { continue }
                    q = k - fw
                } else {
                    if j == fh - 1 { continue }
                    q = k + fw
                }
                let z = etichetta[q]
                if z == -4 { continue }
                if z < 0 {
                    etichetta[q] = -4
                    coda[fine] = q
                    fine += 1
                    continue
                }
                let dd = Tinta.dista(ly[k], lu[k], lv[k], zy[z], zu[z], zv[z])
                if dd < vicina {
                    vicina = dd
                    meglio = z
                }
            }
            etichetta[k] = meglio
        }
    }

    // ---- Oggetto ----

    /** Vero se il punto non fa parte dell'oggetto. */
    @inline(__always)
    private func eFuori(_ i: Int, _ j: Int) -> Bool {
        return i < bx0 || i > bx1 || j < by0 || j > by1 || fuori[j * fw + i] != 0
    }

    /**
     * L'oggetto è fatto delle zone che ne fanno parte più tutto quello che racchiude. Qui si segna ciò che sta
     * fuori, partendo dal bordo del riquadro che contiene quelle zone, e si misura l'oggetto.
     */
    private func riempi() {
        let fw = self.fw, fh = self.fh
        let fuori = self.fuori, coda = self.coda, etichetta = self.etichetta, membro = self.membro
        var bx0 = fw
        var bx1 = -1
        var by0 = fh
        var by1 = -1
        for z in 0..<zone {
            if !membro[z] || zq[z] == 0 { continue }
            if zx0[z] < bx0 { bx0 = zx0[z] }
            if zx1[z] > bx1 { bx1 = zx1[z] }
            if zy0[z] < by0 { by0 = zy0[z] }
            if zy1[z] > by1 { by1 = zy1[z] }
        }
        self.bx0 = bx0
        self.bx1 = bx1
        self.by0 = by0
        self.by1 = by1
        self.oArea = 0
        oConvessa = 0
        oTocca = false
        oLati = 0
        if bx1 < 0 { return }
        if bx0 == 0 { oLati |= 1 }
        if bx1 == fw - 1 { oLati |= 2 }
        if by0 == 0 { oLati |= 4 }
        if by1 == fh - 1 { oLati |= 8 }
        if oLati != 0 {
            oTocca = true
            return
        }
        bx0 -= 1
        bx1 += 1
        by0 -= 1
        by1 += 1
        self.bx0 = bx0
        self.bx1 = bx1
        self.by0 = by0
        self.by1 = by1
        for j in by0...by1 { Tinta.riempiDi(fuori, j * fw + bx0, j * fw + bx1 + 1, 0) }
        var fine = 0
        // Il giro del riquadro è tutto fuori: le zone dell'oggetto stanno un punto più dentro
        for i in bx0...bx1 {
            fuori[by0 * fw + i] = 1
            coda[fine] = by0 * fw + i
            fine += 1
            fuori[by1 * fw + i] = 1
            coda[fine] = by1 * fw + i
            fine += 1
        }
        for j in Tinta.fra(by0 + 1, by1 - 1) {
            fuori[j * fw + bx0] = 1
            coda[fine] = j * fw + bx0
            fine += 1
            fuori[j * fw + bx1] = 1
            coda[fine] = j * fw + bx1
            fine += 1
        }
        var testa = 0
        while testa < fine {
            let k = coda[testa]
            testa += 1
            let i = k % fw
            let j = k / fw
            if i > bx0 { fine = Tinta.esci(k - 1, fine, fuori, etichetta, membro, coda) }
            if i < bx1 { fine = Tinta.esci(k + 1, fine, fuori, etichetta, membro, coda) }
            if j > by0 { fine = Tinta.esci(k - fw, fine, fuori, etichetta, membro, coda) }
            if j < by1 { fine = Tinta.esci(k + fw, fine, fuori, etichetta, membro, coda) }
        }
        var oArea = 0
        var oMinX = fw
        var oMaxX = -1
        var oMinY = fh
        var oMaxY = -1
        for j in by0...by1 {
            for i in bx0...bx1 {
                let k = j * fw + i
                if fuori[k] != 0 { continue }
                oArea += 1
                if i < oMinX { oMinX = i }
                if i > oMaxX { oMaxX = i }
                if j < oMinY { oMinY = j }
                if j > oMaxY { oMaxY = j }
            }
        }
        self.oArea = oArea
        self.oMinX = oMinX
        self.oMaxX = oMaxX
        self.oMinY = oMinY
        self.oMaxY = oMaxY
        if oArea == 0 { return }
        inviluppo(fuori)
        var area: Double = 0
        var giro: Double = 0
        for i in 0..<hn {
            let j = (i + 1) % hn
            area += Double(hx[i] * hy[j] - hx[j] * hy[i])
            giro += Tinta.ipotenusa(hx[j] - hx[i], hy[j] - hy[i])
        }
        area = abs(area) / 2
        // L'inviluppo passa per i centri dei punti: quello vero sta mezzo punto più in fuori
        oConvessa = Float(Double(oArea) / (area + giro * 0.5 + 0.785))
    }

    @inline(__always)
    private static func esci(_ k: Int, _ fine: Int, _ fuori: UnsafeMutablePointer<UInt8>, _ etichetta: UnsafeMutablePointer<Int>, _ membro: UnsafeMutablePointer<Bool>, _ coda: UnsafeMutablePointer<Int>) -> Int {
        if fuori[k] != 0 { return fine }
        let z = etichetta[k]
        if z >= 0 && membro[z] { return fine }
        fuori[k] = 1
        coda[fine] = k
        return fine + 1
    }

    /** Inviluppo convesso dell'oggetto, dai centri dei suoi punti: in hx, hy, percorso in un solo verso. */
    private func inviluppo(_ fuori: UnsafeMutablePointer<UInt8>) {
        let fw = self.fw
        let px = self.px, py = self.py, hx = self.hx, hy = self.hy
        // Di ogni riga bastano il primo e l'ultimo punto
        var quanti = 0
        for j in Tinta.fra(oMinY, oMaxY) {
            var primo = -1
            var ultimo = -1
            for i in Tinta.fra(oMinX, oMaxX) {
                let k = j * fw + i
                if fuori[k] != 0 { continue }
                if primo < 0 { primo = i }
                ultimo = i
            }
            if primo < 0 { continue }
            px[quanti] = Float(primo) + 0.5
            py[quanti] = Float(j) + 0.5
            quanti += 1
            if ultimo != primo {
                px[quanti] = Float(ultimo) + 0.5
                py[quanti] = Float(j) + 0.5
                quanti += 1
            }
        }
        // I punti sono già in ordine di riga e poi di colonna: catena monotona
        var hn = 0
        for i in 0..<quanti {
            while hn >= 2 && Tinta.giro(hx[hn - 2], hy[hn - 2], hx[hn - 1], hy[hn - 1], px[i], py[i]) <= 0 { hn -= 1 }
            hx[hn] = px[i]
            hy[hn] = py[i]
            hn += 1
        }
        let sotto = hn + 1
        var i = quanti - 2
        while i >= 0 {
            while hn >= sotto && Tinta.giro(hx[hn - 2], hy[hn - 2], hx[hn - 1], hy[hn - 1], px[i], py[i]) <= 0 { hn -= 1 }
            hx[hn] = px[i]
            hy[hn] = py[i]
            hn += 1
            i -= 1
        }
        if hn > 1 { hn -= 1 }
        self.hn = hn
    }

    /**
     * L'oggetto senza le sporgenze sottili: un pezzo di palo o una staffa che ha la stessa tinta del bordo. Si
     * toglie tutto ciò che è più stretto di un decimo del suo lato corto. Gli angoli vivi si smussano appena: i
     * lati si ricavano poi dai tratti dritti, e gli angoli tornano dove le rette si incontrano.
     */
    private func pulita() -> UnsafeMutablePointer<UInt8> {
        let fw = self.fw
        let fuori = self.fuori, senza = self.senza, copia = self.copia, coda = self.coda
        let oMinX = self.oMinX, oMaxX = self.oMaxX, oMinY = self.oMinY, oMaxY = self.oMaxY
        let larga = oMaxX - oMinX + 1
        let alta = oMaxY - oMinY + 1
        let r = Tinta.arrotonda(0.05 * Float(min(larga, alta)))
        if r < 1 { return fuori }
        let lato = 2 * r + 1
        // Quattro passate: si restringe (in riga, poi in colonna) e si riallarga
        for j in Tinta.fra(oMinY, oMaxY) {
            let riga = j * fw
            var fila = 0
            for i in Tinta.fra(oMinX, oMaxX) {
                fila = fuori[riga + i] == 0 ? fila + 1 : 0
                copia[riga + i] = 0
                if fila >= lato { copia[riga + i - r] = 1 }
            }
        }
        for i in Tinta.fra(oMinX, oMaxX) {
            var fila = 0
            for j in Tinta.fra(oMinY, oMaxY) {
                fila = copia[j * fw + i] != 0 ? fila + 1 : 0
                coda[j * fw + i] = 0
                if fila >= lato { coda[(j - r) * fw + i] = 1 }
            }
        }
        var rimasti = 0
        for j in Tinta.fra(oMinY, oMaxY) {
            let riga = j * fw
            var fino = -1
            for i in Tinta.fra(oMinX, oMaxX) { copia[riga + i] = 0 }
            for i in Tinta.fra(oMinX, oMaxX) {
                if coda[riga + i] == 0 { continue }
                let da = max(max(oMinX, i - r), fino + 1)
                let a = min(oMaxX, i + r)
                for x in Tinta.fra(da, a) { copia[riga + x] = 1 }
                fino = a
            }
        }
        for i in Tinta.fra(oMinX, oMaxX) {
            var fino = -1
            for j in Tinta.fra(oMinY, oMaxY) { senza[j * fw + i] = 1 }
            for j in Tinta.fra(oMinY, oMaxY) {
                if copia[j * fw + i] == 0 { continue }
                let da = max(max(oMinY, j - r), fino + 1)
                let a = min(oMaxY, j + r)
                for y in Tinta.fra(da, a) {
                    // Solo dove l'oggetto c'era: riallargando non si esce dalla sua sagoma
                    if fuori[y * fw + i] == 0 {
                        senza[y * fw + i] = 0
                        rimasti += 1
                    }
                }
                fino = a
            }
        }
        if rimasti * 10 < oArea * 6 { return fuori }
        return senza
    }

    @inline(__always)
    private static func giro(_ ax: Float, _ ay: Float, _ bx: Float, _ by: Float, _ cx: Float, _ cy: Float) -> Float {
        return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
    }

    private static func area(_ x: UnsafeMutablePointer<Float>, _ y: UnsafeMutablePointer<Float>, _ n: Int) -> Double {
        var a: Double = 0
        for i in 0..<n {
            let j = (i + 1) % n
            a += Double(x[i]) * Double(y[j]) - Double(x[j]) * Double(y[i])
        }
        return a / 2
    }

    // ---- Forma ----

    /** Dall'oggetto trovato ricava contorno e forma, nelle coordinate dell'immagine intera. */
    private func descrivi() {
        let hx = self.hx, hy = self.hy, px = self.px, py = self.py
        let maschera = pulita()
        inviluppo(maschera)
        let n = hn
        // Verso unico, e mezzo punto più in fuori: dai centri dei punti al loro bordo
        if Tinta.area(hx, hy, n) < 0 {
            for i in 0..<(n / 2) {
                var t = hx[i]
                hx[i] = hx[n - 1 - i]
                hx[n - 1 - i] = t
                t = hy[i]
                hy[i] = hy[n - 1 - i]
                hy[n - 1 - i] = t
            }
        }
        for i in 0..<n {
            let a = (i + n - 1) % n
            let b = (i + 1) % n
            // Normali dei due lati che si incontrano nel vertice, verso fuori (il giro è antiorario con y in su,
            // cioè con l'area positiva: fuori sta a destra di chi lo percorre)
            let n1x = hy[i] - hy[a], n1y = -(hx[i] - hx[a])
            let n2x = hy[b] - hy[i], n2y = -(hx[b] - hx[i])
            let l1 = Float(Tinta.ipotenusa(n1x, n1y))
            let l2 = Float(Tinta.ipotenusa(n2x, n2y))
            let mx = (l1 > 0 ? n1x / l1 : 0) + (l2 > 0 ? n2x / l2 : 0)
            let my = (l1 > 0 ? n1y / l1 : 0) + (l2 > 0 ? n2y / l2 : 0)
            let lm = Float(Tinta.ipotenusa(mx, my))
            px[i] = hx[i] + (lm > 0 ? mx / lm * 0.5 : 0)
            py[i] = hy[i] + (lm > 0 ? my / lm * 0.5 : 0)
        }
        let piena = Tinta.area(px, py, n)
        eArea = Float(piena * Double(passo) * Double(passo))
        var pMinX = Float.greatestFiniteMagnitude, pMaxX = -Float.greatestFiniteMagnitude, pMinY = Float.greatestFiniteMagnitude, pMaxY = -Float.greatestFiniteMagnitude
        for i in 0..<n {
            pMinX = Tinta.minF(pMinX, px[i])
            pMaxX = Tinta.maxF(pMaxX, px[i])
            pMinY = Tinta.minF(pMinY, py[i])
            pMaxY = Tinta.maxF(pMaxY, py[i])
        }
        eMinX = Float(x0) + pMinX * Float(passo)
        eMaxX = Float(x0) + pMaxX * Float(passo)
        eMinY = Float(y0) + pMinY * Float(passo)
        eMaxY = Float(y0) + pMaxY * Float(passo)

        // I lati: i tratti del contorno che vanno nella stessa direzione. Un rettangolo ne ha quattro lunghi (più
        // gli angoli tondi, corti), un triangolo tre, un tondo tanti corti
        let qx = self.qx
        let qy = self.qy
        var m: Int
        eForma = Tinta.ALTRA
        let quanti = tratti(n)
        let quattro = self.quattro
        Tinta.riempiDi(quattro, 0, 8, 0)
        if quanti >= 4 && poligono(4, quanti, quattro, 0.78, 0.07, piena, 1.12) {
            var corto = Float.greatestFiniteMagnitude
            var lungo: Float = 0
            for i in 0..<4 {
                let j = (i + 1) % 4
                let lato = Float(Tinta.ipotenusa(quattro[j * 2] - quattro[i * 2], quattro[j * 2 + 1] - quattro[i * 2 + 1]))
                corto = Tinta.minF(corto, lato)
                lungo = Tinta.maxF(lungo, lato)
            }
            if corto >= 0.2 * lungo {
                affina(quattro)
                eForma = Tinta.QUADRILATERO
                eVertici = 4
                for i in 0..<4 {
                    eAngoli[i * 2] = Float(x0) + quattro[i * 2] * Float(passo)
                    eAngoli[i * 2 + 1] = Float(y0) + quattro[i * 2 + 1] * Float(passo)
                    eContorno[i * 2] = eAngoli[i * 2]
                    eContorno[i * 2 + 1] = eAngoli[i * 2 + 1]
                }
                return
            }
        }
        if quanti >= 3 && poligono(3, quanti, quattro, 0.7, 0.15, piena, 1.25) {
            eForma = Tinta.TRIANGOLO
            eVertici = 3
            for i in 0..<3 {
                eContorno[i * 2] = Float(x0) + quattro[i * 2] * Float(passo)
                eContorno[i * 2 + 1] = Float(y0) + quattro[i * 2 + 1] * Float(passo)
            }
            return
        }
        // Altra forma: il contorno si sfoltisce togliendo i vertici che contano meno
        Tinta.copiaDi(px, qx, n)
        Tinta.copiaDi(py, qy, n)
        m = n
        while m > 8 {
            var meno = -1
            var poco = Double.greatestFiniteMagnitude
            for i in 0..<m {
                let a = (i + m - 1) % m
                let b = (i + 1) % m
                let t = Double(abs(Tinta.giro(qx[a], qy[a], qx[i], qy[i], qx[b], qy[b])) / 2)
                if t < poco {
                    poco = t
                    meno = i
                }
            }
            if m <= Tinta.MAX_VERTICI && poco > 0.004 * piena { break }
            // (in Java, se nessun vertice conta meno di un altro — conti che non sono numeri — qui si esce con un errore)
            if meno < 0 {
                m = min(m, Tinta.MAX_VERTICI)
                break
            }
            for i in meno..<(m - 1) {
                qx[i] = qx[i + 1]
                qy[i] = qy[i + 1]
            }
            m -= 1
        }
        eVertici = m
        for i in 0..<m {
            eContorno[i * 2] = Float(x0) + qx[i] * Float(passo)
            eContorno[i * 2 + 1] = Float(y0) + qy[i] * Float(passo)
        }
    }

    /** Divide il contorno (in px, py) in tratti che vanno nella stessa direzione. Dice quanti sono. */
    private func tratti(_ n: Int) -> Int {
        let px = self.px, py = self.py
        // Si parte dalla svolta più netta, per non spezzare un lato in due
        var inizio = 0
        var massima: Float = -1
        for i in 0..<n {
            let a = (i + n - 1) % n
            let b = (i + 1) % n
            let ux = px[i] - px[a], uy = py[i] - py[a], vx = px[b] - px[i], vy = py[b] - py[i]
            let lu = Float(Tinta.ipotenusa(ux, uy))
            let lv = Float(Tinta.ipotenusa(vx, vy))
            if lu < 1e-3 || lv < 1e-3 { continue }
            let seno = abs(ux * vy - uy * vx) / (lu * lv)
            let svolta = ux * vx + uy * vy < 0 ? 2 - seno : seno
            if svolta > massima {
                massima = svolta
                inizio = i
            }
        }
        var quanti = 0
        var sx: Double = 0, sy: Double = 0, cx: Double = 0, cy: Double = 0, lungo: Double = 0
        giroForma = 0
        for passi in 0..<n {
            let i = (inizio + passi) % n
            let j = (i + 1) % n
            let ex = px[j] - px[i], ey = py[j] - py[i]
            let l = Float(Tinta.ipotenusa(ex, ey))
            if l < 1e-3 { continue }
            giroForma += l
            if lungo > 0 {
                let ls = ContiJava.hypot(sx, sy)
                if (sx * Double(ex) + sy * Double(ey)) / (ls * Double(l)) < Tinta.COS_TRATTO {
                    tLungo[quanti] = Float(lungo)
                    tDx[quanti] = Float(sx / ls)
                    tDy[quanti] = Float(sy / ls)
                    tCx[quanti] = Float(cx / lungo)
                    tCy[quanti] = Float(cy / lungo)
                    quanti += 1
                    sx = 0
                    sy = 0
                    cx = 0
                    cy = 0
                    lungo = 0
                }
            }
            sx += Double(ex)
            sy += Double(ey)
            cx += Double(px[i] + px[j]) * 0.5 * Double(l)
            cy += Double(py[i] + py[j]) * 0.5 * Double(l)
            lungo += Double(l)
        }
        if lungo > 0 {
            let ls = ContiJava.hypot(sx, sy)
            tLungo[quanti] = Float(lungo)
            tDx[quanti] = Float(sx / ls)
            tDy[quanti] = Float(sy / ls)
            tCx[quanti] = Float(cx / lungo)
            tCy[quanti] = Float(cy / lungo)
            quanti += 1
        }
        return quanti
    }

    /**
     * Il poligono fatto dai tratti più lunghi del contorno: i suoi angoli sono dove le loro rette si incontrano.
     * Vale se quei tratti fanno quasi tutto il giro e il poligono non è molto più grande della forma.
     */
    private func poligono(_ lati: Int, _ quanti: Int, _ fuoriAngoli: UnsafeMutablePointer<Float>, _ copertura: Float, _ minimo: Float, _ piena: Double, _ largo: Double) -> Bool {
        let preso = self.preso, scelti = self.scelti
        Tinta.riempiDi(preso, 0, quanti, false)
        var somma: Float = 0
        var corto = Float.greatestFiniteMagnitude
        for _ in 0..<lati {
            var m = -1
            for t in 0..<quanti where !preso[t] && (m < 0 || tLungo[t] > tLungo[m]) { m = t }
            preso[m] = true
            somma += tLungo[m]
            corto = Tinta.minF(corto, tLungo[m])
        }
        if somma < copertura * giroForma || corto < minimo * giroForma { return false }
        // Con tre lati, il quarto tratto deve essere corto: altrimenti è un quadrilatero mancato, non un triangolo
        var k = 0
        for t in 0..<quanti where preso[t] {
            scelti[k] = t
            k += 1
        }
        for s in 0..<lati {
            let a = scelti[s]
            let b = scelti[(s + 1) % lati]
            let det = Double(tDx[a] * tDy[b] - tDy[a] * tDx[b])
            if abs(det) < 0.08 { return false }
            let t = Double((tCx[b] - tCx[a]) * tDy[b] - (tCy[b] - tCy[a]) * tDx[b]) / det
            fuoriAngoli[s * 2] = Float(Double(tCx[a]) + Double(tDx[a]) * t)
            fuoriAngoli[s * 2 + 1] = Float(Double(tCy[a]) + Double(tDy[a]) * t)
        }
        // Superficie, e che sia convesso
        var doppia: Double = 0
        var verso = 0
        for s in 0..<lati {
            let b = (s + 1) % lati
            let c = (s + 2) % lati
            doppia += Double(fuoriAngoli[s * 2]) * Double(fuoriAngoli[b * 2 + 1]) - Double(fuoriAngoli[b * 2]) * Double(fuoriAngoli[s * 2 + 1])
            let g = Tinta.giro(fuoriAngoli[s * 2], fuoriAngoli[s * 2 + 1], fuoriAngoli[b * 2], fuoriAngoli[b * 2 + 1], fuoriAngoli[c * 2], fuoriAngoli[c * 2 + 1])
            let segno = g > 0 ? 1 : g < 0 ? -1 : 0
            if segno == 0 || (verso != 0 && segno != verso) { return false }
            verso = segno
        }
        let superficie = abs(doppia) / 2
        return superficie >= 0.96 * piena && superficie <= largo * piena
    }

    /** Tinta in un punto qualunque della finestra, tra i quattro punti vicini. */
    @inline(__always)
    private func tinta(_ x: Float, _ y: Float, _ fuoriTinta: UnsafeMutablePointer<Float>) {
        let fx = Tinta.maxF(0, Tinta.minF(Float(fw) - 1.001, x - 0.5))
        let fy = Tinta.maxF(0, Tinta.minF(Float(fh) - 1.001, y - 0.5))
        let i = Tinta.intero(fx)
        let j = Tinta.intero(fy)
        let a = fx - Float(i)
        let b = fy - Float(j)
        let k = j * fw + i
        let w00 = (1 - a) * (1 - b), w10 = a * (1 - b), w01 = (1 - a) * b, w11 = a * b
        fuoriTinta[0] = Float(ly[k]) * w00 + Float(ly[k + 1]) * w10 + Float(ly[k + fw]) * w01 + Float(ly[k + fw + 1]) * w11
        fuoriTinta[1] = Float(lu[k]) * w00 + Float(lu[k + 1]) * w10 + Float(lu[k + fw]) * w01 + Float(lu[k + fw + 1]) * w11
        fuoriTinta[2] = Float(lv[k]) * w00 + Float(lv[k + 1]) * w10 + Float(lv[k + fw]) * w01 + Float(lv[k + fw + 1]) * w11
    }

    /**
     * Porta i quattro lati di un quadrilatero sul bordo vero: lungo ogni lato si cerca, di traverso, dove la tinta
     * cambia di più, e per quei punti si fa passare la retta. Gli angoli sono dove le rette si incontrano.
     */
    private func affina(_ q: UnsafeMutablePointer<Float>) {
        let rette = fino
        let prima = fino + 12
        let dopo = fino + 15
        let forze = fino + 18
        let nuovi = fino + 31
        let sx = fino + 39
        let sy = fino + 39 + 64
        let sw = fino + 39 + 128
        for lato in 0..<4 {
            let a = lato
            let b = (lato + 1) % 4
            let ax = q[a * 2], ay = q[a * 2 + 1], bx = q[b * 2], by = q[b * 2 + 1]
            let dx = bx - ax, dy = by - ay
            let lunga = Float(Tinta.ipotenusa(dx, dy))
            let tx = dx / lunga, ty = dy / lunga
            let nx = ty, ny = -tx
            let campioni = max(6, min(64, Tinta.intero(lunga * 0.8)))
            var buoni = 0
            for c in 0..<campioni {
                // Solo la parte di mezzo: gli angoli dei cartelli sono tondi
                let lungo = lunga * (0.12 + 0.76 * (Float(c) + 0.5) / Float(campioni))
                let cx = ax + tx * lungo, cy = ay + ty * lungo
                var meglio: Float = 0
                var dove: Float = 0
                for s in 0..<13 {
                    let o = Float(s - 6) * 0.5
                    tinta(cx + nx * (o - 1), cy + ny * (o - 1), prima)
                    tinta(cx + nx * (o + 1), cy + ny * (o + 1), dopo)
                    let d0 = prima[0] - dopo[0], d1 = prima[1] - dopo[1], d2 = prima[2] - dopo[2]
                    forze[s] = d0 * d0 * 0.6 + d1 * d1 + d2 * d2
                    if forze[s] > meglio {
                        meglio = forze[s]
                        dove = Float(s)
                    }
                }
                if meglio < 100 { continue }
                let s = Tinta.intero(dove)
                var o = Float(s - 6) * 0.5
                if s > 0 && s < 12 {
                    let prima1 = forze[s - 1], dopo1 = forze[s + 1]
                    let curva = prima1 - 2 * meglio + dopo1
                    if curva < 0 { o += 0.5 * 0.5 * (prima1 - dopo1) / curva }
                }
                sx[buoni] = cx + nx * o
                sy[buoni] = cy + ny * o
                sw[buoni] = 1
                buoni += 1
            }
            // Retta di partenza: quella del lato
            var rnx = nx, rny = ny, rc = nx * ax + ny * ay
            if buoni >= 6 {
                for _ in 0..<3 {
                    var mx: Double = 0, my: Double = 0, tot: Double = 0
                    for i in 0..<buoni {
                        mx += Double(sx[i] * sw[i])
                        my += Double(sy[i] * sw[i])
                        tot += Double(sw[i])
                    }
                    if tot < 4 { break }
                    mx /= tot
                    my /= tot
                    var xx: Double = 0, xy: Double = 0, yy: Double = 0
                    for i in 0..<buoni {
                        let ex = Double(sx[i]) - mx, ey = Double(sy[i]) - my
                        xx += ex * ex * Double(sw[i])
                        xy += ex * ey * Double(sw[i])
                        yy += ey * ey * Double(sw[i])
                    }
                    // Direzione della retta: l'asse lungo dei punti
                    let angolo = 0.5 * ContiJava.atan2(2 * xy, xx - yy)
                    let ux = Float(ContiJava.cos(angolo)), uy = Float(ContiJava.sin(angolo))
                    var vx = uy, vy = -ux
                    // Non deve girarsi troppo rispetto al lato
                    if abs(vx * nx + vy * ny) < 0.94 { break }
                    if vx * nx + vy * ny < 0 {
                        vx = -vx
                        vy = -vy
                    }
                    rnx = vx
                    rny = vy
                    rc = Float(Double(vx) * mx + Double(vy) * my)
                    // I punti lontani dalla retta contano meno al giro dopo
                    for i in 0..<buoni {
                        let scarto = abs(rnx * sx[i] + rny * sy[i] - rc)
                        sw[i] = scarto > 1.5 ? 0 : scarto > 0.75 ? 0.5 : 1
                    }
                }
            }
            rette[lato * 3] = rnx
            rette[lato * 3 + 1] = rny
            rette[lato * 3 + 2] = rc
        }
        // L'angolo i sta tra il lato i-1 e il lato i
        for i in 0..<4 {
            let a = (i + 3) % 4
            let a1 = rette[a * 3], b1 = rette[a * 3 + 1], c1 = rette[a * 3 + 2]
            let a2 = rette[i * 3], b2 = rette[i * 3 + 1], c2 = rette[i * 3 + 2]
            let det = a1 * b2 - a2 * b1
            if abs(det) < 1e-4 { return }
            let x = (c1 * b2 - c2 * b1) / det
            let y = (a1 * c2 - a2 * c1) / det
            // Un angolo che scappa lontano da dov'era è un errore: si lascia tutto com'era
            if Tinta.ipotenusa(x - q[i * 2], y - q[i * 2 + 1]) > 4.0 { return }
            nuovi[i * 2] = x
            nuovi[i * 2 + 1] = y
        }
        Tinta.copiaDi(nuovi, q, 8)
    }
}

/**
 * Le funzioni di `java.lang.Math` che Tinta.java usa e che non sono fissate bit per bit dalla norma dei numeri in
 * virgola mobile: ipotenusa, arcotangente, seno, coseno. Sono rifatte qui come le fa Java (fdlibm, la stessa
 * libreria da cui vengono quelle di Android), così il risultato non dipende da quelle del sistema, che su Linux e
 * su iOS possono differire nell'ultima cifra.
 */
enum ContiJava {

    @inline(__always)
    private static func alta(_ x: Double) -> Int32 {
        return Int32(truncatingIfNeeded: x.bitPattern >> 32)
    }

    @inline(__always)
    private static func bassa(_ x: Double) -> Int32 {
        return Int32(truncatingIfNeeded: x.bitPattern)
    }

    /** Il numero che ha `alta` come metà alta e zero come metà bassa. */
    @inline(__always)
    private static func conAlta(_ alta: Int32) -> Double {
        return Double(bitPattern: UInt64(UInt32(bitPattern: alta)) << 32)
    }

    /** `Math.hypot` (FdLibm.Hypot). */
    static func hypot(_ x: Double, _ y: Double) -> Double {
        var a = abs(x)
        var b = abs(y)
        if !a.isFinite || !b.isFinite {
            if a == Double.infinity || b == Double.infinity { return Double.infinity }
            return a + b
        }
        if b > a {
            let tmp = a
            a = b
            b = tmp
        }
        var ha = alta(a)
        var hb = alta(b)
        if (ha &- hb) > 0x3c00000 { return a + b }
        var k = 0
        if a > 0x1.00000ffffffffp500 {
            ha = ha &- 0x25800000
            hb = hb &- 0x25800000
            a = a * 0x1.0p-600
            b = b * 0x1.0p-600
            k += 600
        }
        var t1: Double, t2: Double
        if b < 0x1.0p-500 {
            if b < Double.leastNormalMagnitude {
                if b == 0.0 { return a }
                t1 = 0x1.0p1022
                b *= t1
                a *= t1
                k -= 1022
            } else {
                ha = ha &+ 0x25800000
                hb = hb &+ 0x25800000
                a = a * 0x1.0p+600
                b = b * 0x1.0p+600
                k -= 600
            }
        }
        var w = a - b
        if w > b {
            t1 = conAlta(ha)
            t2 = a - t1
            w = (t1 * t1 - (b * (-b) - t2 * (a + t1))).squareRoot()
        } else {
            a = a + a
            let y1 = conAlta(hb)
            let y2 = b - y1
            t1 = conAlta(ha &+ 0x00100000)
            t2 = a - t1
            w = (t1 * y1 - (w * (-w) - (t1 * y2 + t2 * b))).squareRoot()
        }
        if k != 0 {
            return Double(sign: .plus, exponent: k, significand: 1.0) * w
        }
        return w
    }

    private static let atanhi: (Double, Double, Double, Double) = (
        0x1.dac670561bb4fp-2,
        0x1.921fb54442d18p-1,
        0x1.f730bd281f69bp-1,
        0x1.921fb54442d18p0
    )
    private static let atanlo: (Double, Double, Double, Double) = (
        0x1.a2b7f222f65e2p-56,
        0x1.1a62633145c07p-55,
        0x1.007887af0cbbdp-56,
        0x1.1a62633145c07p-54
    )

    /** `StrictMath.atan` (FdLibm.Atan). */
    static func atan(_ x0: Double) -> Double {
        let aT0 = 0x1.555555555550dp-2
        let aT1 = -0x1.999999998ebc4p-3
        let aT2 = 0x1.24924920083ffp-3
        let aT3 = -0x1.c71c6fe231671p-4
        let aT4 = 0x1.745cdc54c206ep-4
        let aT5 = -0x1.3b0f2af749a6dp-4
        let aT6 = 0x1.10d66a0d03d51p-4
        let aT7 = -0x1.dde2d52defd9ap-5
        let aT8 = 0x1.97b4b24760debp-5
        let aT9 = -0x1.2b4442c6a6c2fp-5
        let aT10 = 0x1.0ad3ae322da11p-6
        var x = x0
        let hx = alta(x)
        let ix = hx & 0x7fffffff
        var id: Int
        if ix >= 0x44100000 {
            if ix > 0x7ff00000 || (ix == 0x7ff00000 && bassa(x) != 0) { return x + x }
            if hx > 0 {
                return atanhi.3 + atanlo.3
            } else {
                return -atanhi.3 - atanlo.3
            }
        }
        if ix < 0x3fdc0000 {
            if ix < 0x3e200000 {
                if 1.0e+300 + x > 1.0 { return x }
            }
            id = -1
        } else {
            x = abs(x)
            if ix < 0x3ff30000 {
                if ix < 0x3fe60000 {
                    id = 0
                    x = (2.0 * x - 1.0) / (2.0 + x)
                } else {
                    id = 1
                    x = (x - 1.0) / (x + 1.0)
                }
            } else {
                if ix < 0x40038000 {
                    id = 2
                    x = (x - 1.5) / (1.0 + 1.5 * x)
                } else {
                    id = 3
                    x = -1.0 / x
                }
            }
        }
        var z = x * x
        let w = z * z
        let s1 = z * (aT0 + w * (aT2 + w * (aT4 + w * (aT6 + w * (aT8 + w * aT10)))))
        let s2 = w * (aT1 + w * (aT3 + w * (aT5 + w * (aT7 + w * aT9))))
        if id < 0 {
            return x - x * (s1 + s2)
        } else {
            let hi: Double, lo: Double
            switch id {
            case 0: hi = atanhi.0; lo = atanlo.0
            case 1: hi = atanhi.1; lo = atanlo.1
            case 2: hi = atanhi.2; lo = atanlo.2
            default: hi = atanhi.3; lo = atanlo.3
            }
            z = hi - ((x * (s1 + s2) - lo) - x)
            return hx < 0 ? -z : z
        }
    }

    /** `Math.atan2` (FdLibm.Atan2). */
    static func atan2(_ y: Double, _ x: Double) -> Double {
        let tiny = 1.0e-300
        let pi_o_4 = 0x1.921fb54442d18p-1
        let pi_o_2 = 0x1.921fb54442d18p0
        let pi_lo = 0x1.1a62633145c07p-53
        let PI = 0x1.921fb54442d18p1
        let hx = alta(x)
        let ix = hx & 0x7fffffff
        let lx = bassa(x)
        let hy = alta(y)
        let iy = hy & 0x7fffffff
        let ly = bassa(y)
        if x.isNaN || y.isNaN { return x + y }
        if ((hx &- 0x3ff00000) | lx) == 0 { return atan(y) }
        let m = ((hy >> 31) & 1) | ((hx >> 30) & 2)
        if (iy | ly) == 0 {
            switch m {
            case 0, 1: return y
            case 2: return PI + tiny
            default: return -PI - tiny
            }
        }
        if (ix | lx) == 0 {
            return hy < 0 ? -pi_o_2 - tiny : pi_o_2 + tiny
        }
        if ix == 0x7ff00000 {
            if iy == 0x7ff00000 {
                switch m {
                case 0: return pi_o_4 + tiny
                case 1: return -pi_o_4 - tiny
                case 2: return 3.0 * pi_o_4 + tiny
                default: return -3.0 * pi_o_4 - tiny
                }
            } else {
                switch m {
                case 0: return 0.0
                case 1: return -0.0
                case 2: return PI + tiny
                default: return -PI - tiny
                }
            }
        }
        if iy == 0x7ff00000 {
            return hy < 0 ? -pi_o_2 - tiny : pi_o_2 + tiny
        }
        let k = (iy - ix) >> 20
        var z: Double
        if k > 60 {
            z = pi_o_2 + 0.5 * pi_lo
        } else if hx < 0 && k < -60 {
            z = 0.0
        } else {
            z = atan(abs(y / x))
        }
        switch m {
        case 0: return z
        case 1: return -z
        case 2: return PI - (z - pi_lo)
        default: return (z - pi_lo) - PI
        }
    }

    @inline(__always)
    private static func kernelSin(_ x: Double, _ y: Double, _ iy: Int) -> Double {
        let S1 = -0x1.5555555555549p-3
        let S2 = 0x1.111111110f8a6p-7
        let S3 = -0x1.a01a019c161d5p-13
        let S4 = 0x1.71de357b1fe7dp-19
        let S5 = -0x1.ae5e68a2b9cebp-26
        let S6 = 0x1.5d93a5acfd57cp-33
        let ix = alta(x) & 0x7fffffff
        if ix < 0x3e400000 { return x }
        let z = x * x
        let v = z * x
        let r = S2 + z * (S3 + z * (S4 + z * (S5 + z * S6)))
        if iy == 0 {
            return x + v * (S1 + z * r)
        } else {
            return x - ((z * (0.5 * y - v * r) - y) - v * S1)
        }
    }

    @inline(__always)
    private static func kernelCos(_ x: Double, _ y: Double) -> Double {
        let C1 = 0x1.555555555554cp-5
        let C2 = -0x1.6c16c16c15177p-10
        let C3 = 0x1.a01a019cb159p-16
        let C4 = -0x1.27e4f809c52adp-22
        let C5 = 0x1.1ee9ebdb4b1c4p-29
        let C6 = -0x1.8fae9be8838d4p-37
        let ix = alta(x) & 0x7fffffff
        if ix < 0x3e400000 { return 1.0 }
        let z = x * x
        let r = z * (C1 + z * (C2 + z * (C3 + z * (C4 + z * (C5 + z * C6)))))
        if ix < 0x3FD33333 {
            return 1.0 - (0.5 * z - (z * r - x * y))
        } else {
            let qx: Double
            if ix > 0x3fe90000 {
                qx = 0.28125
            } else {
                qx = conAlta(ix - 0x00200000)
            }
            let hz = 0.5 * z - qx
            let a = 1.0 - qx
            return a - (hz - (z * r - x * y))
        }
    }

    private static let npio2_hw: [Int32] = [
        0x3FF921FB, 0x400921FB, 0x4012D97C, 0x401921FB, 0x401F6A7A, 0x4022D97C,
        0x4025FDBB, 0x402921FB, 0x402C463A, 0x402F6A7A, 0x4031475C, 0x4032D97C,
        0x40346B9C, 0x4035FDBB, 0x40378FDB, 0x403921FB, 0x403AB41B, 0x403C463A,
        0x403DD85A, 0x403F6A7A, 0x40407E4C, 0x4041475C, 0x4042106C, 0x4042D97C,
        0x4043A28C, 0x40446B9C, 0x404534AC, 0x4045FDBB, 0x4046C6CB, 0x40478FDB,
        0x404858EB, 0x404921FB,
    ]

    /**
     * La riduzione dell'angolo di fdlibm (__ieee754_rem_pio2), per gli angoli fino a 2^19 * pi / 2: Tinta ne usa
     * solo tra -pi / 2 e pi / 2. Dà il quadrante e, in `y0` e `y1`, il resto.
     */
    private static func remPio2(_ x: Double, _ y0: inout Double, _ y1: inout Double) -> Int {
        let invpio2 = 0x1.45f306dc9c883p-1
        let pio2_1 = 0x1.921fb544p0
        let pio2_1t = 0x1.0b4611a626331p-34
        let pio2_2 = 0x1.0b4611a6p-34
        let pio2_2t = 0x1.3198a2e037073p-69
        let pio2_3 = 0x1.3198a2ep-69
        let pio2_3t = 0x1.b839a252049c1p-104
        let hx = alta(x)
        let ix = hx & 0x7fffffff
        if ix <= 0x3fe921fb {
            y0 = x
            y1 = 0
            return 0
        }
        if ix < 0x4002d97c {
            if hx > 0 {
                var z = x - pio2_1
                if ix != 0x3ff921fb {
                    y0 = z - pio2_1t
                    y1 = (z - y0) - pio2_1t
                } else {
                    z -= pio2_2
                    y0 = z - pio2_2t
                    y1 = (z - y0) - pio2_2t
                }
                return 1
            } else {
                var z = x + pio2_1
                if ix != 0x3ff921fb {
                    y0 = z + pio2_1t
                    y1 = (z - y0) + pio2_1t
                } else {
                    z += pio2_2
                    y0 = z + pio2_2t
                    y1 = (z - y0) + pio2_2t
                }
                return -1
            }
        }
        // Angoli medi
        var t = abs(x)
        let n = Int(t * invpio2 + 0.5)
        let fn = Double(n)
        var r = t - fn * pio2_1
        var w = fn * pio2_1t
        if n < 32 && ix != npio2_hw[n - 1] {
            y0 = r - w
        } else {
            let j = Int(ix >> 20)
            y0 = r - w
            var i = j - Int((alta(y0) >> 20) & 0x7ff)
            if i > 16 {
                t = r
                w = fn * pio2_2
                r = t - w
                w = fn * pio2_2t - ((t - r) - w)
                y0 = r - w
                i = j - Int((alta(y0) >> 20) & 0x7ff)
                if i > 49 {
                    t = r
                    w = fn * pio2_3
                    r = t - w
                    w = fn * pio2_3t - ((t - r) - w)
                    y0 = r - w
                }
            }
        }
        y1 = (r - y0) - w
        if hx < 0 {
            y0 = -y0
            y1 = -y1
            return -n
        }
        return n
    }

    /** `StrictMath.sin` (FdLibm.Sin), per angoli fino a 2^19 * pi / 2 in valore assoluto; oltre, quello del sistema. */
    static func sin(_ x: Double) -> Double {
        let ix = alta(x) & 0x7fffffff
        if ix <= 0x3fe921fb { return kernelSin(x, 0.0, 0) }
        if ix >= 0x7ff00000 { return x - x }
        if ix > 0x413921fb { return Foundation.sin(x) }
        var y0 = 0.0, y1 = 0.0
        let n = remPio2(x, &y0, &y1)
        switch n & 3 {
        case 0: return kernelSin(y0, y1, 1)
        case 1: return kernelCos(y0, y1)
        case 2: return -kernelSin(y0, y1, 1)
        default: return -kernelCos(y0, y1)
        }
    }

    /** `StrictMath.cos` (FdLibm.Cos), per angoli fino a 2^19 * pi / 2 in valore assoluto; oltre, quello del sistema. */
    static func cos(_ x: Double) -> Double {
        let ix = alta(x) & 0x7fffffff
        if ix <= 0x3fe921fb { return kernelCos(x, 0.0) }
        if ix >= 0x7ff00000 { return x - x }
        if ix > 0x413921fb { return Foundation.cos(x) }
        var y0 = 0.0, y1 = 0.0
        let n = remPio2(x, &y0, &y1)
        switch n & 3 {
        case 0: return kernelCos(y0, y1)
        case 1: return -kernelSin(y0, y1, 1)
        case 2: return -kernelCos(y0, y1)
        default: return kernelSin(y0, y1, 1)
        }
    }
}
