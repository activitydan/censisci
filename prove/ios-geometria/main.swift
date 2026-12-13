import Foundation

/**
 * Prova che le classi di geometria portate in Swift per iOS fanno gli stessi conti di quelle Java, bit per bit.
 * Questo programma è la copia, riga per riga, di ProvaGeometria.java: dà gli stessi ingressi (da un generatore di numeri
 * scritto uguale nelle due lingue) a ogni metodo, e scrive ogni risultato con i suoi bit esatti.
 * Si lancia con prova.sh. Con la parola `tempo` misura invece quanto ci mettono Aggancio.guarda e Sagoma.cerca.
 */

// ---- Numeri a caso uguali nelle due lingue ----

var seme: UInt64 = 0

func semina(_ s: Int64) {
    seme = UInt64(bitPattern: s)
}

func prossimo24() -> Int {
    seme = seme &* 6364136223846793005 &+ 1442695040888963407
    return Int(seme >> 40)
}

/** Da 0 a 1 escluso. */
func u() -> Float {
    return Float(prossimo24()) / 16777216
}

func tra(_ a: Float, _ b: Float) -> Float {
    let t = u()
    return a + (b - a) * t
}

func intero(_ n: Int) -> Int {
    return prossimo24() % n
}

// ---- Scrittura ----

var uscita = [UInt8]()
let CIFRE = Array("0123456789abcdef".utf8)

func esa(_ valore: UInt64, _ cifre: Int) -> String {
    var v = valore
    var c = [UInt8](repeating: 0, count: cifre)
    var i = cifre - 1
    while i >= 0 {
        c[i] = CIFRE[Int(v & 15)]
        v >>= 4
        i -= 1
    }
    return String(decoding: c, as: UTF8.self)
}

func f(_ v: Float) -> String {
    return v.isNaN ? "NaN" : esa(UInt64(v.bitPattern), 8)
}

func d(_ v: Double) -> String {
    return v.isNaN ? "NaN" : esa(v.bitPattern, 16)
}

func ff(_ a: [Float]) -> String {
    var s = ""
    for i in 0..<a.count {
        if i > 0 { s += "," }
        s += f(a[i])
    }
    return s
}

func dd(_ a: [Double]) -> String {
    var s = ""
    for i in 0..<a.count {
        if i > 0 { s += "," }
        s += d(a[i])
    }
    return s
}

func b(_ v: Bool) -> String {
    return v ? "true" : "false"
}

func riga(_ s: String) {
    uscita.append(contentsOf: s.utf8)
    uscita.append(10)
    if uscita.count > 1 << 16 { svuota() }
}

func svuota() {
    FileHandle.standardOutput.write(Data(uscita))
    uscita.removeAll(keepingCapacity: true)
}

// ---- Dentro gli oggetti ----
// Non basta che escano gli stessi risultati: si confronta anche quello che ogni oggetto tiene per sé tra una chiamata
// e l'altra (i voti, le rette, le somme), letto in Java con la riflessione e qui con Mirror. Di ogni vettore si scrive un'impronta.

func campo<T>(_ o: Any, _ nome: String) -> T {
    for c in Mirror(reflecting: o).children where c.label == nome {
        guard let v = c.value as? T else { fatalError("il campo \(nome) è \(type(of: c.value)), non \(T.self)") }
        return v
    }
    fatalError("manca il campo \(nome)")
}

func campoInt(_ o: Any, _ nome: String) -> Int {
    return campo(o, nome)
}

/** L'impronta di n valori, ognuno dato coi suoi bit: i non numeri contano tutti uguali. */
func imp(_ n: Int, _ bit: (Int) -> UInt64) -> String {
    var hh: UInt64 = 0xcbf29ce484222325
    for i in 0..<n { hh = (hh ^ bit(i)) &* 0x100000001b3 }
    return esa(hh, 16)
}

func bitDi(_ x: Float) -> UInt64 { return x.isNaN ? 0x7fc00000 : UInt64(x.bitPattern) }
func bitDi(_ x: Double) -> UInt64 { return x.isNaN ? 0x7ff8000000000000 : x.bitPattern }
func bitDi(_ x: Int32) -> UInt64 { return UInt64(UInt32(bitPattern: x)) }
func bitDi(_ x: Int16) -> UInt64 { return UInt64(UInt16(bitPattern: x)) }
func bitDi(_ x: Bool) -> UInt64 { return x ? 1 : 0 }

func impF(_ o: Any, _ nome: String, _ n: Int) -> String { let a: [Float] = campo(o, nome); return imp(n) { bitDi(a[$0]) } }
func impD(_ o: Any, _ nome: String, _ n: Int) -> String { let a: [Double] = campo(o, nome); return imp(n) { bitDi(a[$0]) } }
func impB(_ o: Any, _ nome: String, _ n: Int) -> String { let a: [Bool] = campo(o, nome); return imp(n) { bitDi(a[$0]) } }
// Gli spazi di lavoro di Sagoma sono memoria nuda
func impPF(_ o: Any, _ nome: String, _ n: Int) -> String { let a: UnsafeMutablePointer<Float> = campo(o, nome); return imp(n) { bitDi(a[$0]) } }
func impPI(_ o: Any, _ nome: String, _ n: Int) -> String { let a: UnsafeMutablePointer<Int32> = campo(o, nome); return imp(n) { bitDi(a[$0]) } }
func impPS(_ o: Any, _ nome: String, _ n: Int) -> String { let a: UnsafeMutablePointer<Int16> = campo(o, nome); return imp(n) { bitDi(a[$0]) } }
func impPB(_ o: Any, _ nome: String, _ n: Int) -> String { let a: UnsafeMutablePointer<Bool> = campo(o, nome); return imp(n) { bitDi(a[$0]) } }

func dentroFiltro(_ x: FiltroDistanza) -> String {
    let valori: [Float] = campo(x, "valori")
    let n = valori.count
    return "\(campoInt(x, "quanti")) \(campoInt(x, "prossimo")) \(campoInt(x, "salti")) \(impF(x, "valori", n)) \(impF(x, "ordinati", n))"
}

func dentroLiscio(_ x: Mira.Liscio) -> String {
    let pronto: Bool = campo(x, "pronto")
    let quando: Int64 = campo(x, "quando")
    return "\(b(pronto)) \(quando) \(campoInt(x, "salti"))"
}

func dentroBordo(_ x: Bordo) -> String {
    return "\(impF(x, "ordinati", Bordo.NODI)) \(impB(x, "dentro", Bordo.NODI))"
}

func dentroFoto(_ x: Aggancio.Foto) -> String {
    let e1x: Double = campo(x, "e1x"), e1y: Double = campo(x, "e1y"), e2x: Double = campo(x, "e2x"), e2y: Double = campo(x, "e2y"), det: Double = campo(x, "det")
    return "\(impF(x, "vp", 16)) \(d(e1x)) \(d(e1y)) \(d(e2x)) \(d(e2y)) \(d(det))"
}

func dentroAggancio(_ x: Aggancio) -> String {
    let scorrimento: Double = campo(x, "scorrimento"), mira0Avanti: Double = campo(x, "mira0Avanti")
    let distanza0: Float = campo(x, "distanza0")
    return "\(campoInt(x, "viste")) \(campoInt(x, "passo")) \(d(scorrimento)) \(d(mira0Avanti)) \(f(distanza0))"
        + " \(impD(x, "modello", 289)) \(impF(x, "occhio0", 3)) \(impF(x, "mira0", 3)) \(impF(x, "avanti0", 3)) \(impF(x, "angoli", 12))"
        + " \(impD(x, "angoliAvanti", 4)) \(impD(x, "somma", 151)) \(impD(x, "pesi", 151)) \(impD(x, "media", 151)) \(impD(x, "voti", 151))"
        + " \(impF(x, "ultimoOcchio", 3))"
}

func dentroSagoma(_ x: Sagoma) -> String {
    let bordi = campoInt(x, "bordi"), raggi = campoInt(x, "raggi"), rette = campoInt(x, "rette"), celle = campoInt(x, "celle")
    let punti = campoInt(x, "larga") * campoInt(x, "alta")
    let latoNitido: Float = campo(x, "latoNitido"), daX: Float = campo(x, "daX"), daY: Float = campo(x, "daY")
    return "\(campoInt(x, "capienza")) \(bordi) \(raggi) \(rette) \(celle) \(f(latoNitido)) \(campoInt(x, "latoAperti"))"
        + " \(campoInt(x, "larga")) \(campoInt(x, "alta")) \(f(daX)) \(f(daY))"
        + " \(impPF(x, "gx", punti)) \(impPF(x, "gy", punti)) \(impPF(x, "forza", punti))"
        + " \(impPF(x, "bx", bordi)) \(impPF(x, "by", bordi)) \(impPF(x, "ux", bordi)) \(impPF(x, "uy", bordi)) \(impPF(x, "bm", bordi))"
        + " \(impPS(x, "direzione", bordi)) \(impPB(x, "preso", bordi))"
        + " \(impPI(x, "cima", 240)) \(impPI(x, "doveCima", 240)) \(impPB(x, "daRifare", 240)) \(impPI(x, "voti", 240 * raggi))"
        + " \(impPF(x, "nx", rette)) \(impPF(x, "ny", rette)) \(impPF(x, "rho", rette)) \(impPI(x, "votiRetta", rette))"
        + " \(impPF(x, "forzaCella", rette * celle)) \(impPI(x, "pieneFino", rette * celle)) \(impPF(x, "forzaFino", rette * celle)) \(impPI(x, "forteFino", rette * celle))"
        + " \(impPF(x, "a2", 2)) \(impPF(x, "b2", 2)) \(impPF(x, "c2", 2)) \(impPF(x, "d2", 2))"
}

let SPECIALI: [Float] = [0, -0.0, 1, -1, Float.nan, Float.infinity, -Float.infinity, 1e-30, 3.4e38, 0.5]

func pieno(_ n: Int, _ v: Float) -> [Float] {
    return [Float](repeating: v, count: n)
}

func radice(_ v: Float) -> Float {
    return Float(Double(v).squareRoot())
}

/** Un vettore lungo uno, a caso. */
func versore() -> [Float] {
    var x = tra(-1, 1)
    let y = tra(-1, 1)
    let z = tra(-1, 1)
    var l = radice(x * x + y * y + z * z)
    if !(l > 0.001) {
        x = 1
        l = radice(x * x + y * y + z * z)
    }
    return [x / l, y / l, z / l]
}

/** Una fotocamera a caso: vista e proiezione per colonne, e dove sta. */
func camera(_ vista: inout [Float], _ pro: inout [Float], _ occhio: inout [Float]) {
    var qx = tra(-1, 1)
    var qy = tra(-1, 1)
    var qz = tra(-1, 1)
    var qw = tra(-1, 1)
    var l = radice(qx * qx + qy * qy + qz * qz + qw * qw)
    if !(l > 0.01) {
        qw = 1
        l = radice(qx * qx + qy * qy + qz * qz + qw * qw)
    }
    qx /= l
    qy /= l
    qz /= l
    qw /= l
    let r00: Float = 1 - 2 * (qy * qy + qz * qz)
    let r01: Float = 2 * (qx * qy - qz * qw)
    let r02: Float = 2 * (qx * qz + qy * qw)
    let r10: Float = 2 * (qx * qy + qz * qw)
    let r11: Float = 1 - 2 * (qx * qx + qz * qz)
    let r12: Float = 2 * (qy * qz - qx * qw)
    let r20: Float = 2 * (qx * qz - qy * qw)
    let r21: Float = 2 * (qy * qz + qx * qw)
    let r22: Float = 1 - 2 * (qx * qx + qy * qy)
    let px = tra(-3, 3)
    let py = tra(-3, 3)
    let pz = tra(-3, 3)
    for i in 0..<16 {
        vista[i] = 0
        pro[i] = 0
    }
    vista[0] = r00
    vista[4] = r01
    vista[8] = r02
    vista[1] = r10
    vista[5] = r11
    vista[9] = r12
    vista[2] = r20
    vista[6] = r21
    vista[10] = r22
    vista[12] = -(r00 * px + r01 * py + r02 * pz)
    vista[13] = -(r10 * px + r11 * py + r12 * pz)
    vista[14] = -(r20 * px + r21 * py + r22 * pz)
    vista[15] = 1
    pro[0] = tra(0.8, 3)
    pro[5] = tra(0.8, 3)
    pro[8] = tra(-0.05, 0.05)
    pro[9] = tra(-0.05, 0.05)
    pro[10] = -1.001
    pro[11] = -1
    pro[14] = -0.1
    occhio[0] = px
    occhio[1] = py
    occhio[2] = pz
}

// ---- Ritaglio ----

func provaRitaglio() {
    semina(1)
    for i in 0..<400 {
        var ax = tra(-50, 150)
        var ay = tra(-50, 150)
        var bx = tra(-50, 150)
        var by = tra(-50, 150)
        let s = tra(-20, 40)
        let a = tra(-20, 40)
        let ds = s + tra(0, 120)
        let ba = a + tra(0, 120)
        if i % 7 == 3 { bx = ax }
        if i % 11 == 5 { by = ay }
        if i % 13 == 6 { ax = s }
        if i % 17 == 8 { ay = ba }
        var fuori = pieno(4, -7)
        let ok = Ritaglio.segmento(ax, ay, bx, by, s, a, ds, ba, &fuori)
        riga("Ritaglio.segmento \(i) \(b(ok)) \(ff(fuori))")
    }
    for dove in 0..<8 {
        for q in 0..<SPECIALI.count {
            var v: [Float] = [10, 10, 90, 60, 0, 0, 100, 100]
            v[dove] = SPECIALI[q]
            var fuori = pieno(4, -7)
            let ok = Ritaglio.segmento(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], &fuori)
            riga("Ritaglio.segmento s\(dove).\(q) \(b(ok)) \(ff(fuori))")
        }
    }
}

// ---- Formato ----

func provaFormato() {
    let nomi: [String?] = [nil, "3:4", "9:16", "1:1", "intero", "Intero", "", " 3:4", "4:3", "INTERO"]
    for i in 0..<nomi.count { riga("Formato.daNome \(i) \(Formato.daNome(nomi[i]))") }
    for i in 0..<Formato.NOMI.count { riga("Formato.NOMI \(i) \(Formato.NOMI[i]) \(Formato.ETICHETTE[i])") }
    riga("Formato.INTERO \(Formato.INTERO)")
    let misure: [[Int]] = [[1080, 1920], [1920, 1080], [1000, 1000], [1001, 1000], [999, 1333], [3, 4], [1, 1], [0, 0], [1, 2], [2, 1],
        [7, 100], [100, 7], [4000, 3000], [3000, 4001], [-5, 10], [10, -5], [1073741824, 5], [5, 2000000000], [2000000000, 2000000000], [1440, 1081], [1081, 1440]]
    for quale in -2...5 {
        for i in 0..<misure.count {
            var fuori = [-7, -7, -7, -7]
            Formato.riquadro(quale, misure[i][0], misure[i][1], &fuori)
            riga("Formato.riquadro \(quale) \(misure[i][0])x\(misure[i][1]) \(fuori[0]),\(fuori[1]),\(fuori[2]),\(fuori[3])")
        }
    }
    semina(2)
    for i in 0..<200 {
        let w = 1 + intero(5000)
        let h = 1 + intero(5000)
        let quale = intero(4)
        var fuori = [-7, -7, -7, -7]
        Formato.riquadro(quale, w, h, &fuori)
        riga("Formato.riquadro c\(i) \(quale) \(w)x\(h) \(fuori[0]),\(fuori[1]),\(fuori[2]),\(fuori[3])")
    }
}

// ---- FiltroDistanza ----

func provaFiltro() {
    for q in 0..<SPECIALI.count { riga("FiltroDistanza.tolleranza s\(q) \(f(FiltroDistanza.tolleranza(SPECIALI[q])))") }
    semina(3)
    for i in 0..<60 {
        let v = tra(-1, 12)
        riga("FiltroDistanza.tolleranza \(i) \(f(FiltroDistanza.tolleranza(v)))")
    }
    let capienze = [1, 2, 5, 7]
    for c in 0..<capienze.count {
        let filtro = FiltroDistanza(capienze[c])
        var base: Float = 2
        for i in 0..<220 {
            var v: Float = base + tra(-0.02, 0.02)
            if i % 17 == 9 { v = base * 1.6 }
            if i == 60 { base = 5 }
            if i >= 100 && i < 103 { v = Float.nan }
            if i == 110 { v = Float.nan }
            if i == 130 { filtro.azzera() }
            if i >= 140 && i < 146 { v = (i & 1) == 0 ? 0 : -0.0 }
            if i >= 150 && i < 153 { v = 0.01 * Float(i - 149) }
            if i == 160 { v = Float.infinity }
            if i >= 170 && i < 174 { v = -3 }
            if i >= 180 && i < 200 { v = base + 0.05 * Float(i - 180) }
            let esce = filtro.passa(v)
            riga("FiltroDistanza.passa \(capienze[c]).\(i) \(f(v)) \(f(esce)) | \(dentroFiltro(filtro))")
        }
    }
}

// ---- Mira ----

func provaMira() {
    semina(4)
    var vista = [Float](repeating: 0, count: 16)
    var pro = [Float](repeating: 0, count: 16)
    var occhio = [Float](repeating: 0, count: 3)
    for i in 0..<300 {
        camera(&vista, &pro, &occhio)
        let larghezza = tra(300, 2000)
        let altezza = tra(300, 2000)
        let x = tra(-100, larghezza + 100)
        let y = tra(-100, altezza + 100)
        var fuori = pieno(3, -7)
        let ok = Mira.direzione(vista, pro, x, y, larghezza, altezza, &fuori)
        riga("Mira.direzione \(i) \(b(ok)) \(ff(fuori))")
    }
    // I casi storti: uno alla volta, su una fotocamera buona
    for caso in 0..<40 {
        camera(&vista, &pro, &occhio)
        var larghezza: Float = 1080
        var altezza: Float = 1920
        var x: Float = 400
        var y: Float = 700
        if caso == 0 { larghezza = 0 }
        if caso == 1 { altezza = 0 }
        if caso == 2 { larghezza = -5 }
        if caso == 3 { larghezza = Float.nan }
        if caso == 4 { altezza = Float.nan }
        if caso == 5 { pro[12] = 0.001 }
        if caso == 6 { pro[13] = -0.001 }
        if caso == 7 { pro[15] = 1 }
        if caso == 8 { pro[12] = 0.0000005 }
        if caso == 9 { for k in 0..<16 { pro[k] = 0 } }
        if caso == 10 { for k in 0..<16 { vista[k] = 0 } }
        if caso == 11 { pro[11] = 1 }
        if caso == 12 { pro[0] = 0 }
        if caso == 13 { pro[5] = 0 }
        if caso == 14 { x = Float.nan }
        if caso == 15 { y = Float.nan }
        if caso == 16 { x = Float.infinity }
        if caso == 17 { pro[0] = Float.nan }
        if caso == 18 { vista[0] = Float.nan }
        if caso == 19 { pro[12] = Float.nan }
        if caso == 20 { larghezza = Float.infinity }
        if caso == 21 { pro[3] = 0.5; pro[7] = -0.25 }
        if caso == 22 { pro[4] = 0.3; pro[1] = -0.2 }
        if caso == 23 { x = 0; y = 0 }
        if caso == 24 { x = larghezza; y = altezza }
        if caso == 25 { pro[0] = 1e-12; pro[5] = 1e-12 }
        if caso == 26 { pro[11] = 0 }
        if caso == 27 { vista[2] = 0; vista[6] = 0; vista[10] = 0 }
        if caso == 28 { pro[0] = 1e20; pro[5] = 1e20 }
        if caso == 29 { x = -1e30 }
        var fuori = pieno(3, -7)
        let ok = Mira.direzione(vista, pro, x, y, larghezza, altezza, &fuori)
        riga("Mira.direzione s\(caso) \(b(ok)) \(ff(fuori))")
    }
    for i in 0..<300 {
        let mira = versore()
        var normale = versore()
        var verso = versore()
        let lontano = tra(-1, 6)
        verso[0] *= lontano
        verso[1] *= lontano
        verso[2] *= lontano
        if i % 3 == 0 {
            // Il punto sta quasi sulla linea di mira, come succede davvero
            verso[0] = mira[0] * lontano + tra(-0.02, 0.02)
            verso[1] = mira[1] * lontano + tra(-0.02, 0.02)
            verso[2] = mira[2] * lontano + tra(-0.02, 0.02)
        }
        if i % 5 == 0 {
            normale[0] = -mira[0] + tra(-0.3, 0.3)
            normale[1] = -mira[1] + tra(-0.3, 0.3)
            normale[2] = -mira[2] + tra(-0.3, 0.3)
        }
        riga("Mira.distanza \(i) \(f(Mira.distanza(verso, normale, mira, (i & 1) == 0))) \(f(Mira.distanza(verso, normale, mira, (i & 1) == 1)))")
    }
    for q in 0..<SPECIALI.count {
        for dove in 0..<9 {
            var verso: [Float] = [0.1, -0.2, -2]
            var normale: [Float] = [0, 0.6, 0.8]
            var mira: [Float] = [0, 0, -1]
            if dove < 3 { verso[dove] = SPECIALI[q] }
            else if dove < 6 { normale[dove - 3] = SPECIALI[q] }
            else { mira[dove - 6] = SPECIALI[q] }
            riga("Mira.distanza s\(q).\(dove) \(f(Mira.distanza(verso, normale, mira, true))) \(f(Mira.distanza(verso, normale, mira, false)))")
        }
    }
    do {
        // Normale di traverso alla mira: l'incontro col piano non c'è
        let verso: [Float] = [0, 0, -2]
        let normale: [Float] = [0, 1, 0]
        let mira: [Float] = [0, 0, -1]
        riga("Mira.distanza taglio \(f(Mira.distanza(verso, normale, mira, true))) \(f(Mira.distanza(verso, normale, mira, false)))")
        let zero: [Float] = [0, 0, 0]
        riga("Mira.distanza zero \(f(Mira.distanza(zero, normale, mira, true))) \(f(Mira.distanza(verso, zero, mira, false))) \(f(Mira.distanza(verso, normale, zero, true)))")
    }
    let lati = [0, 1, 2, 3, 7, 24, 48, 64]
    for i in 0..<80 {
        let c0 = tra(-3, 3)
        let c1 = tra(-3, 3)
        let c2 = tra(-3, 3)
        let centro: [Float] = [c0, c1, c2]
        var normale = versore()
        if i % 4 == 1 {
            normale[0] = tra(-0.2, 0.2)
            normale[2] = tra(-0.2, 0.2)
            normale[1] = i % 8 == 1 ? 1 : -1
        }
        if i == 70 { normale = [0, 1, 0] }
        if i == 71 { normale = [0, -1, 0] }
        if i == 72 { normale = [0, 0, 0] }
        if i == 73 { normale = [Float.nan, 0, 1] }
        if i == 74 { normale = [0, 0.9, 0] }
        if i == 75 { normale = [1, 0, 0] }
        if i == 76 { normale = [0, Float.nan, 0] }
        var raggio = tra(0.005, 0.3)
        if i == 77 { raggio = 0 }
        if i == 78 { raggio = Float.infinity }
        let quanti = lati[i % lati.count]
        var fuori = pieno(quanti * 3 + 3, -7)
        Mira.cerchio(centro, normale, raggio, quanti, &fuori)
        riga("Mira.cerchio \(i) \(quanti) \(ff(fuori))")
    }
    let lunghi = [0, 1, 2, 3, 4, 8, 9, 48, 96]
    for i in 0..<36 {
        var punti = [Float](repeating: 0, count: lunghi[i % lunghi.count])
        for k in 0..<punti.count { punti[k] = tra(-500, 1500) }
        if i == 20 && punti.count > 2 { punti[2] = Float.nan }
        if i == 21 && punti.count > 2 { punti[1] = Float.infinity }
        let cx = tra(0, 1000)
        let cy = tra(0, 2000)
        Mira.centra(&punti, cx, cy)
        riga("Mira.centra \(i) \(punti.count) \(ff(punti))")
    }
    for s in 0..<4 {
        let liscio = Mira.Liscio()
        var adesso: Int64 = 1000 * Int64(s)
        var base = versore()
        for i in 0..<180 {
            let salto = intero(20)
            let passo: Int64 = salto == 0 ? 0 : salto == 1 ? 450 : salto == 2 ? -30 : salto == 3 ? 401 : salto == 4 ? 400 : Int64(8 + intero(60))
            adesso &+= passo
            let n0 = base[0] + tra(-0.08, 0.08)
            let n1 = base[1] + tra(-0.08, 0.08)
            let n2 = base[2] + tra(-0.08, 0.08)
            var nuova: [Float] = [n0, n1, n2]
            let l = radice(nuova[0] * nuova[0] + nuova[1] * nuova[1] + nuova[2] * nuova[2])
            nuova[0] /= l
            nuova[1] /= l
            nuova[2] /= l
            let evento = intero(14)
            if evento == 0 { nuova = versore() }
            if evento == 1 { nuova[0] = -nuova[0]; nuova[1] = -nuova[1]; nuova[2] = -nuova[2] }
            if evento == 2 { nuova[intero(3)] = Float.nan }
            if i >= 60 && i < 66 { nuova = [base[1], base[2], base[0]] }
            if i == 90 { base = versore() }
            if i == 120 { liscio.azzera() }
            if i == 150 { nuova = [0, 0, 0] }
            if i == 151 { nuova = [-liscio.n[0], -liscio.n[1], -liscio.n[2]] }
            if i == 152 { adesso = Int64.max - 5 }
            if i == 153 { adesso = Int64.min + 5 }
            if i == 154 { adesso = 77 }
            liscio.passa(nuova, adesso)
            riga("Mira.Liscio.passa \(s).\(i) \(adesso) \(ff(liscio.n)) | \(dentroLiscio(liscio))")
        }
    }
}

// ---- Bordo ----

func provaBordo() {
    semina(5)
    let bordo = Bordo()
    riga("Bordo.costanti \(Bordo.LATO) \(Bordo.NODI) \(Bordo.NIENTE) \(Bordo.SOPRA) \(Bordo.ACCANTO)")
    var inversi = [Float](repeating: 0, count: Bordo.NODI)
    for i in 0..<420 {
        let tipo = i < 12 ? i : intero(8)
        let vicina = tra(0.2, 4)
        let a: Float = tra(-0.02, 0.02) * vicina
        let bb: Float = tra(-0.02, 0.02) * vicina
        let lontana: Float = vicina * tra(0.3, 0.95)
        let grana = tra(0, 0.012)
        let taglio = intero(Bordo.LATO + 2) - 1
        let perRighe = intero(2) == 0
        for k in 0..<Bordo.NODI {
            let col = k % Bordo.LATO - Bordo.LATO / 2
            let rig = k / Bordo.LATO - Bordo.LATO / 2
            let piana: Float = a * Float(col) + bb * Float(rig) + vicina
            let rumore: Float = 1 + tra(-1, 1) * grana
            var v: Float = piana * rumore
            let lungo = (perRighe ? k / Bordo.LATO : k % Bordo.LATO)
            if tipo == 1 || tipo == 2 || tipo == 3 {
                // Un bordo: di qua la superficie vicina, di là quella lontana, in mezzo una fascia sfumata
                if lungo > taglio { v = lontana * rumore }
                else if lungo == taglio && tipo != 3 { v = (piana + lontana) * 0.5 * rumore }
                else if lungo == taglio - 1 && tipo == 2 { v = (piana * 0.75 + lontana * 0.25) * rumore }
            }
            if tipo == 4 && intero(3) == 0 { v = 0 }
            if tipo == 5 { v = intero(5) == 0 ? vicina * rumore : 0 }
            if tipo == 6 { v = tra(0.05, 5) }
            if tipo == 7 && lungo > taglio { v = 0 }
            if tipo == 8 { v = 0 }
            if tipo == 9 && k % 13 == 0 { v = Float.nan }
            if tipo == 10 { v = k < 11 ? vicina : 0 }
            if tipo == 11 { v = -vicina }
            inversi[k] = v
        }
        var centro: Float = inversi[Bordo.NODI / 2]
        let come = intero(9)
        if come == 0 { centro = 0 }
        if come == 1 { centro = lontana }
        if come == 2 { centro = (vicina + lontana) * 0.5 }
        if come == 3 { centro = vicina * 1.5 }
        if come == 4 { centro = vicina }
        if i == 400 { centro = Float.nan }
        if i == 401 { centro = -1 }
        if i == 402 { centro = Float.infinity }
        var piano = pieno(3, -9)
        let esito = bordo.guarda(inversi, centro, &piano)
        riga("Bordo.guarda \(i) t\(tipo) \(f(centro)) \(esito) \(bordo.nodi) \(ff(piano)) | \(dentroBordo(bordo))")
        if esito != Bordo.NIENTE {
            let mira: [Float] = [0, 0, -1]
            var destra: [Float] = [0.02, 0, -1]
            var sotto: [Float] = [0, -0.02, -1]
            let avanti: [Float] = [0, 0, -1]
            let ld = radice(destra[0] * destra[0] + destra[2] * destra[2])
            destra[0] /= ld
            destra[2] /= ld
            sotto[1] /= ld
            sotto[2] /= ld
            var n = pieno(3, -7)
            let ok = Bordo.normale(piano, mira, destra, sotto, avanti, &n)
            var q = pieno(4, -7)
            if ok { Bordo.quaternione(n, &q) }
            riga("Bordo.normale da\(i) \(b(ok)) \(ff(n)) \(ff(q)) \(f(Bordo.distanza(piano[2], mira, avanti)))")
        }
    }
    // Superfici senza grana: tanti nodi hanno proprio lo stesso valore, e i semi da cui partire sono più di quanti se ne prendono
    for i in 0..<80 {
        let vicina = tra(0.2, 4)
        let lontana: Float = vicina * tra(0.3, 0.95)
        let taglio = intero(Bordo.LATO + 2) - 1
        let perRighe = intero(2) == 0
        for k in 0..<Bordo.NODI {
            let lungo = (perRighe ? k / Bordo.LATO : k % Bordo.LATO)
            inversi[k] = lungo > taglio ? lontana : vicina
        }
        let centro: Float = i % 5 == 0 ? 0 : i % 5 == 1 ? lontana : i % 5 == 2 ? (vicina + lontana) * 0.5 : i % 5 == 3 ? lontana * 0.9 : vicina * 1.5
        var piano = pieno(3, -9)
        let esito = bordo.guarda(inversi, centro, &piano)
        riga("Bordo.guarda netto \(i) \(f(centro)) \(esito) \(bordo.nodi) \(ff(piano)) | \(dentroBordo(bordo))")
    }
    for i in 0..<260 {
        var avanti = versore()
        let m0 = avanti[0] + tra(-0.3, 0.3)
        let m1 = avanti[1] + tra(-0.3, 0.3)
        let m2 = avanti[2] + tra(-0.3, 0.3)
        var mira: [Float] = [m0, m1, m2]
        let d0 = mira[0] + tra(-0.05, 0.05)
        let d1 = mira[1] + tra(-0.05, 0.05)
        let d2 = mira[2] + tra(-0.05, 0.05)
        var destra: [Float] = [d0, d1, d2]
        let s0 = mira[0] + tra(-0.05, 0.05)
        let s1 = mira[1] + tra(-0.05, 0.05)
        let s2 = mira[2] + tra(-0.05, 0.05)
        var sotto: [Float] = [s0, s1, s2]
        let p0 = tra(-0.05, 0.05)
        let p1 = tra(-0.05, 0.05)
        let p2 = tra(0.1, 3)
        var piano: [Float] = [p0, p1, p2]
        if i >= 200 {
            let quale = (i - 200) % 6
            let s = SPECIALI[(i - 200) % SPECIALI.count]
            if quale == 0 { piano[(i / 6) % 3] = s }
            if quale == 1 { mira[(i / 6) % 3] = s }
            if quale == 2 { destra[(i / 6) % 3] = s }
            if quale == 3 { sotto[(i / 6) % 3] = s }
            if quale == 4 { avanti[(i / 6) % 3] = s }
            if quale == 5 { avanti[0] = -avanti[0]; avanti[1] = -avanti[1]; avanti[2] = -avanti[2] }
        }
        if i == 190 { destra = mira; sotto = mira }
        if i == 191 { piano = [-1, 0, 1] }
        if i == 192 { piano = [0, -1, 1] }
        var n = pieno(3, -7)
        let ok = Bordo.normale(piano, mira, destra, sotto, avanti, &n)
        riga("Bordo.normale \(i) \(b(ok)) \(ff(n))")
        let w: Float = i >= 200 ? SPECIALI[i % SPECIALI.count] : tra(-0.5, 4)
        riga("Bordo.distanza \(i) \(f(Bordo.distanza(w, mira, avanti))) \(f(Bordo.inverso(w, mira, avanti)))")
    }
    for i in 0..<130 {
        var n = versore()
        if i == 100 { n = [0, -1, 0] }
        if i == 101 { n = [0, 1, 0] }
        if i == 102 { n = [0, 0, 0] }
        if i == 103 { n = [Float.nan, 0, 0] }
        if i == 104 { n = [0, Float.nan, 0] }
        if i == 105 { n = [0.001, -0.999999, 0.001] }
        if i == 106 { n = [0, -0.99999, 0] }
        if i == 107 { n = [0, -0.999, 0] }
        if i == 108 { n = [Float.infinity, 0, 0] }
        if i > 108 { n[1] = -1 + Float(i - 108) * 0.000002 }
        var q = pieno(4, -7)
        Bordo.quaternione(n, &q)
        riga("Bordo.quaternione \(i) \(ff(q))")
    }
}

// ---- Piano ----

/** Punti sparsi su un piano, con la profondità che trema e qualcuno che sta dietro. */
func nuvola(_ quanti: Int, _ centro: [Float], _ normale: [Float], _ largo: Float, _ alto: Float, _ trema: Float, _ dietro: Float, _ ogniQuanti: Int) -> [Float] {
    var p = [Float](repeating: 0, count: quanti * 3)
    var rx: Float = normale[2]
    let ry: Float = 0
    var rz: Float = -normale[0]
    var l = radice(rx * rx + ry * ry + rz * rz)
    if l < 0.1 {
        rx = 1
        rz = 0
        l = 1
    }
    rx /= l
    rz /= l
    let ux: Float = normale[1] * rz - normale[2] * ry
    let uy: Float = normale[2] * rx - normale[0] * rz
    let uz: Float = normale[0] * ry - normale[1] * rx
    for i in 0..<quanti {
        let r = tra(-largo, largo)
        let s = tra(-alto, alto)
        var t = tra(-trema, trema)
        if ogniQuanti > 0 && i % ogniQuanti == ogniQuanti - 1 { t = t - dietro }
        p[i * 3] = centro[0] + rx * r + ux * s + normale[0] * t
        p[i * 3 + 1] = centro[1] + ry * r + uy * s + normale[1] * t
        p[i * 3 + 2] = centro[2] + rz * r + uz * s + normale[2] * t
    }
    return p
}

func provaPiano() {
    semina(6)
    riga("Piano.costanti \(Piano.MINIMO) \(Piano.NIENTE) \(Piano.DISTANZA) \(Piano.IN_PIEDI) \(Piano.PIENO)")
    var quanteVolte = [0, 0, 0, 0]
    for i in 0..<360 {
        let tipo = i < 16 ? i : intero(8)
        var quanti = 10 + intero(400)
        let lontano = tra(0.3, 9)
        let o0 = tra(-1, 1)
        let o1 = tra(-1, 1)
        let o2 = tra(-1, 1)
        var occhio: [Float] = [o0, o1, o2]
        var mira = versore()
        if tipo != 5 { mira[1] *= 0.3 }
        let centro: [Float] = [occhio[0] + mira[0] * lontano, occhio[1] + mira[1] * lontano, occhio[2] + mira[2] * lontano]
        let n0 = -mira[0] + tra(-0.6, 0.6)
        let n1 = -mira[1] + tra(-0.6, 0.6)
        let n2 = -mira[2] + tra(-0.6, 0.6)
        var normale: [Float] = [n0, n1, n2]
        if tipo == 1 { normale[1] = 0 }
        if tipo == 2 {
            let a = tra(-0.1, 0.1)
            let c = tra(-0.1, 0.1)
            normale = [a, 1, c]
        }
        var ln = radice(normale[0] * normale[0] + normale[1] * normale[1] + normale[2] * normale[2])
        if !(ln > 0.001) {
            normale = [0, 0, 1]
            ln = 1
        }
        normale[0] /= ln
        normale[1] /= ln
        normale[2] /= ln
        var largo: Float = tra(0.02, 0.5) * lontano
        var alto: Float = tra(0.02, 0.5) * lontano
        var trema: Float = tra(0, 0.02) * lontano
        let dietro: Float = tra(0.05, 1.5) * lontano
        var ogni = tipo == 3 ? 2 + intero(6) : tipo == 4 ? 0 : intero(12)
        if tipo == 6 { largo = 0.0001 }
        if tipo == 7 { trema = 0.2 * lontano }
        if tipo == 8 { quanti = intero(12) }
        if tipo == 9 { largo = 0; alto = 0; trema = 0; ogni = 0 }
        if tipo == 10 { alto = 0; trema = 0; ogni = 0 }
        if tipo == 11 { ogni = 2 }
        if tipo == 12 { trema = 0; ogni = 0 }
        var punti = nuvola(quanti, centro, normale, largo, alto, trema, dietro, ogni)
        if tipo == 13 { punti[intero(quanti * 3)] = Float.nan }
        if tipo == 14 { occhio[0] = centro[0]; occhio[1] = centro[1]; occhio[2] = centro[2] }
        if tipo == 15 { punti[4] = Float.infinity }
        var c = pieno(3, -7)
        var n = pieno(3, -7)
        var lavoro = pieno(max(1, quanti) + (i % 3), -7)
        let esito = Piano.adatta(punti, quanti, occhio, &c, &n, &lavoro)
        quanteVolte[esito] += 1
        riga("Piano.adatta \(i) t\(tipo) \(quanti) \(esito) \(ff(c)) \(ff(n))")
    }
    riga("Piano.adatta esiti \(quanteVolte[0]) \(quanteVolte[1]) \(quanteVolte[2]) \(quanteVolte[3])")
    for i in 0..<260 {
        var raggi = [Float](repeating: 0, count: 12)
        for k in 0..<4 {
            let v = versore()
            raggi[k * 3] = v[0]
            raggi[k * 3 + 1] = v[1]
            raggi[k * 3 + 2] = v[2]
        }
        let o0 = tra(-1, 1)
        let o1 = tra(-1, 1)
        let o2 = tra(-1, 1)
        var occhio: [Float] = [o0, o1, o2]
        let c0 = tra(-5, 5)
        let c1 = tra(-5, 5)
        let c2 = tra(-5, 5)
        var centro: [Float] = [c0, c1, c2]
        var normale = versore()
        if i >= 200 {
            let s = SPECIALI[i % SPECIALI.count]
            let quale = (i / 10) % 4
            if quale == 0 { raggi[i % 12] = s }
            if quale == 1 { occhio[i % 3] = s }
            if quale == 2 { centro[i % 3] = s }
            if quale == 3 { normale[i % 3] = s }
        }
        if i == 190 { centro = occhio }
        if i == 191 { normale = [raggi[3], raggi[4], raggi[5]] }
        var fuori = pieno(14, -7)
        let ok = Piano.incontra(raggi, i % 4, occhio, centro, normale, &fuori, i % 12)
        riga("Piano.incontra \(i) \(b(ok)) \(ff(fuori))")
    }
    for i in 0..<140 {
        var mira = versore()
        if i % 5 == 0 { mira[0] *= 0.2; mira[2] *= 0.2 }
        if i >= 100 { mira[i % 3] = SPECIALI[(i - 100) % SPECIALI.count] }
        if i == 130 { mira = [0, 1, 0] }
        if i == 131 { mira = [0.3, 0.9, 0] }
        if i == 132 { mira = [0, 0, 0] }
        var n = pieno(3, -7)
        Piano.inPiedi(mira, &n)
        riga("Piano.inPiedi \(i) \(ff(n))")
    }
    for i in 0..<240 {
        let quanti = i < 8 ? i : 3 + intero(40)
        var normale = versore()
        if i % 4 == 1 {
            normale[0] = tra(-0.2, 0.2)
            normale[1] = 1
            normale[2] = tra(-0.2, 0.2)
        }
        let c0 = tra(-3, 3)
        let c1 = tra(-3, 3)
        let c2 = tra(-3, 3)
        let centro: [Float] = [c0, c1, c2]
        let largo = tra(0.01, 2)
        let altezza = tra(0.01, 2)
        var punti = nuvola(max(quanti, 1), centro, normale, largo, altezza, 0, 0, 0)
        var destra = versore()
        var alto = versore()
        if i % 6 == 2 { destra = [1, 0, 0]; alto = [0, 1, 0] }
        if i == 200 { destra = normale }
        if i == 201 { normale = [0, 1, 0]; destra = [0, 1, 0] }
        if i == 202 { normale = [0, 0, 0] }
        if i == 203 { punti[0] = Float.nan }
        if i == 204 && quanti > 3 { punti[5] = Float.nan }
        if i == 205 { normale = [Float.nan, 0, 1] }
        if i == 206 { destra = [0, 0, 0] }
        if i == 207 { alto = [Float.nan, 0, 0] }
        if i == 208 && quanti > 3 { punti[7] = Float.infinity }
        if i == 209 { normale = [0.1, 0.99, 0.1] }
        var fuori = pieno(12, -7)
        let ok = Piano.riquadro(punti, quanti, normale, destra, alto, &fuori)
        riga("Piano.riquadro \(i) \(quanti) \(b(ok)) \(ff(fuori))")
    }
    for i in 0..<80 {
        let quanti = i < 4 ? i : 3 + intero(10)
        var poligono = [Float](repeating: 0, count: max(quanti, 1) * 2)
        let tondi = i % 3 == 0
        for k in 0..<poligono.count { poligono[k] = tondi ? Float(intero(10)) : tra(0, 10) }
        if i == 70 { poligono[1] = Float.nan }
        if i == 71 { poligono[0] = Float.infinity }
        var s = ""
        for k in 0..<12 {
            var x: Float = tondi ? Float(intero(11)) : tra(-1, 11)
            var y: Float = tondi ? Float(intero(11)) : tra(-1, 11)
            if i == 72 && k == 0 { x = Float.nan }
            if i == 72 && k == 1 { y = Float.nan }
            s += Piano.dentro(poligono, quanti, x, y) ? "1" : "0"
        }
        riga("Piano.dentro \(i) \(quanti) \(s)")
    }
}

// ---- Sagoma ----

func provaSagomaForma() {
    semina(7)
    for i in 0..<300 {
        // Un rettangolo vero nello spazio, visto da un telefono che sta nell'origine
        let mira = versore()
        let lontano = tra(0.4, 8)
        let centro: [Float] = [mira[0] * lontano, mira[1] * lontano, mira[2] * lontano]
        let n0 = -mira[0] + tra(-0.7, 0.7)
        let n1 = -mira[1] + tra(-0.7, 0.7)
        let n2 = -mira[2] + tra(-0.7, 0.7)
        var normale: [Float] = [n0, n1, n2]
        let ln = radice(normale[0] * normale[0] + normale[1] * normale[1] + normale[2] * normale[2])
        normale[0] /= ln
        normale[1] /= ln
        normale[2] /= ln
        let quattro = nuvola(4, centro, normale, 0, 0, 0, 0, 0)
        var rx: Float = normale[2]
        var rz: Float = -normale[0]
        var l = radice(rx * rx + rz * rz)
        if l < 0.1 { rx = 1; rz = 0; l = 1 }
        rx /= l
        rz /= l
        let ux: Float = normale[1] * rz
        let uy: Float = normale[2] * rx - normale[0] * rz
        let uz: Float = -normale[1] * rx
        let largo: Float = tra(0.02, 0.4) * lontano
        let alto: Float = tra(0.02, 0.4) * lontano
        let storto: Float = i % 4 == 3 ? tra(-0.5, 0.5) : 0
        let segniR: [Float] = [-1, 1, 1, -1]
        let segniU: [Float] = [-1, -1, 1, 1]
        var raggi = [Float](repeating: 0, count: 12)
        for k in 0..<4 {
            let r: Float = segniR[k] * largo + segniU[k] * alto * storto
            let s: Float = segniU[k] * alto
            var x: Float = quattro[k * 3] + rx * r + ux * s
            var y: Float = quattro[k * 3 + 1] + uy * s
            var z: Float = quattro[k * 3 + 2] + rz * r + uz * s
            if i % 5 == 4 {
                x += tra(-0.01, 0.01) * lontano
                y += tra(-0.01, 0.01) * lontano
                z += tra(-0.01, 0.01) * lontano
            }
            let lp = radice(x * x + y * y + z * z)
            raggi[k * 3] = x / lp
            raggi[k * 3 + 1] = y / lp
            raggi[k * 3 + 2] = z / lp
        }
        if i >= 250 { raggi[i % 12] = SPECIALI[(i / 3) % SPECIALI.count] }
        if i == 240 { for k in 3..<12 { raggi[k] = raggi[k % 3] } }
        if i == 241 { for k in 0..<12 { raggi[k] = 0 } }
        if i == 242 { for k in 0..<3 { raggi[6 + k] = raggi[3 + k] } }
        var contati = pieno(12, -7)
        let ok = Sagoma.parallelogramma(raggi, &contati)
        riga("Sagoma.parallelogramma \(i) \(b(ok)) \(ff(contati))")
        if !ok {
            // Si va avanti lo stesso, con i raggi allungati a caso: le altre tre vanno provate comunque
            for k in 0..<12 { contati[k] = raggi[k] * (1 + 0.1 * Float(k / 3)) }
        }
        var distanza = tra(0.2, 9)
        if i == 230 { distanza = 0 }
        if i == 231 { distanza = -1 }
        if i == 232 { distanza = Float.nan }
        var miraForma = mira
        if i % 7 == 6 { miraForma = versore() }
        if i == 233 { miraForma = [0, 0, 0] }
        if i == 234 { miraForma = [Float.nan, 0, -1] }
        var n = pieno(3, -7)
        let prima = Sagoma.storta(contati)
        let scalata = Sagoma.scala(&contati, miraForma, distanza, &n)
        riga("Sagoma.scala \(i) \(b(scalata)) \(ff(contati)) \(ff(n))")
        riga("Sagoma.storta \(i) \(f(prima)) \(f(Sagoma.storta(contati)))")
        var destra = versore()
        var su = versore()
        if i % 3 == 0 { destra = [rx, 0, rz]; su = [0, 1, 0] }
        if i == 235 { destra = [0, 0, 0] }
        if i == 236 { su = [Float.nan, 1, 0] }
        var ordinati = pieno(12, -7)
        Sagoma.ordina(contati, destra, su, &ordinati)
        riga("Sagoma.ordina \(i) \(ff(ordinati))")
    }
    // Forme schiacciate: lati lunghi zero, punti tutti uguali
    for i in 0..<12 {
        var punti = [Float](repeating: 0, count: 12)
        for k in 0..<12 { punti[k] = tra(-2, 2) }
        if i == 0 { for k in 0..<12 { punti[k] = punti[k % 3] } }
        if i == 1 { for k in 0..<3 { punti[3 + k] = punti[k] } }
        if i == 2 { for k in 0..<3 { punti[9 + k] = punti[k] } }
        if i == 3 { for k in 0..<12 { punti[k] = 0 } }
        if i == 4 { for k in 0..<3 { punti[9 + k] = punti[k] + (punti[3 + k] - punti[k]) * 2 } }
        if i == 5 { for k in 0..<3 { punti[9 + k] = punti[k] - (punti[3 + k] - punti[k]) * 2 } }
        if i == 6 { punti[7] = Float.nan }
        if i == 7 { punti[0] = Float.infinity }
        let destra: [Float] = [1, 0, 0]
        let su: [Float] = [0, 1, 0]
        let mira: [Float] = [0, 0, -1]
        var ordinati = pieno(12, -7)
        Sagoma.ordina(punti, destra, su, &ordinati)
        let storta = Sagoma.storta(punti)
        var n = pieno(3, -7)
        let scalata = Sagoma.scala(&punti, mira, 2, &n)
        riga("Sagoma.schiacciata \(i) \(f(storta)) \(b(scalata)) \(ff(punti)) \(ff(n)) \(ff(ordinati))")
    }
}

/** Quanto un punto sta dentro un quadrilatero: da 0 a 1, sfumato sul bordo per la larghezza di un punto. */
func coperto(_ q: [Float], _ x: Float, _ y: Float) -> Float {
    var area: Float = 0
    for e in 0..<4 {
        let s = (e + 1) % 4
        area += q[e * 2] * q[s * 2 + 1] - q[s * 2] * q[e * 2 + 1]
    }
    let segno: Float = area < 0 ? -1 : 1
    var m: Float = 1e9
    for e in 0..<4 {
        let s = (e + 1) % 4
        let ex: Float = q[s * 2] - q[e * 2]
        let ey: Float = q[s * 2 + 1] - q[e * 2 + 1]
        let lungo = radice(ex * ex + ey * ey)
        let fuori: Float = ((x - q[e * 2]) * ey - (y - q[e * 2 + 1]) * ex) / lungo * -segno
        if fuori < m { m = fuori }
    }
    var c: Float = m + 0.5
    if c < 0 { c = 0 }
    if c > 1 { c = 1 }
    return c
}

/**
 * Un'immagine finta con un cartello: un quadrilatero su un fondo.
 * tipo: 1 cornice dipinta dentro, 2 riga che attraversa tutta l'immagine, 4 fondo che sfuma, 8 macchie dentro come scritte,
 * 16 un secondo cartello accanto, 32 spigolo lungo che prosegue oltre il cartello.
 */
func immagine(_ w: Int, _ h: Int, _ q: [Float], _ fondo: Float, _ tono: Float, _ grana: Float, _ tipo: Int) -> [UInt8] {
    var g = [UInt8](repeating: 0, count: w * h)
    let cx: Float = (q[0] + q[2] + q[4] + q[6]) / 4
    let cy: Float = (q[1] + q[3] + q[5] + q[7]) / 4
    var dentro = [Float](repeating: 0, count: 8)
    var accanto = [Float](repeating: 0, count: 8)
    for k in 0..<4 {
        dentro[k * 2] = cx + (q[k * 2] - cx) * 0.8
        dentro[k * 2 + 1] = cy + (q[k * 2 + 1] - cy) * 0.8
        accanto[k * 2] = cx + (q[k * 2] - cx) * 0.5 + Float(w) * 0.3
        accanto[k * 2 + 1] = cy + (q[k * 2 + 1] - cy) * 0.5 - Float(h) * 0.2
    }
    var macchie = [Float](repeating: 0, count: 40 * 4)
    for k in 0..<40 {
        let t0 = tra(-0.6, 0.6)
        let t1 = tra(-0.2, 0.2)
        macchie[k * 4] = cx + (q[0] - cx) * t0 + (q[2] - cx) * t1
        let t2 = tra(-0.6, 0.6)
        let t3 = tra(-0.2, 0.2)
        macchie[k * 4 + 1] = cy + (q[1] - cy) * t2 + (q[3] - cy) * t3
        macchie[k * 4 + 2] = tra(2, 9)
        macchie[k * 4 + 3] = tra(2, 5)
    }
    for y in 0..<h {
        for x in 0..<w {
            let px: Float = Float(x) + 0.5
            let py: Float = Float(y) + 0.5
            var v: Float = fondo
            if (tipo & 4) != 0 { v = fondo + 0.06 * px - 0.04 * py }
            if (tipo & 32) != 0 {
                // Lo spigolo di un palazzo: la retta del primo lato, lunga quanto l'immagine
                let ex: Float = q[2] - q[0]
                let ey: Float = q[3] - q[1]
                let lungo = radice(ex * ex + ey * ey)
                let fuori: Float = ((px - q[0]) * ey - (py - q[1]) * ex) / lungo
                var c: Float = fuori + 0.5
                if c < 0 { c = 0 }
                if c > 1 { c = 1 }
                v = v + 35 * c
            }
            if (tipo & 16) != 0 {
                let c = coperto(accanto, px, py)
                v = v + (tono * 0.8 - v) * c
            }
            let c = coperto(q, px, py)
            v = v + (tono - v) * c
            if (tipo & 1) != 0 {
                let c2 = coperto(dentro, px, py)
                v = v + (tono * 0.55 + 20 - v) * c2
            }
            if (tipo & 2) != 0 {
                var fuori: Float = py - cy
                if fuori < 0 { fuori = -fuori }
                var c2: Float = 2.5 - fuori
                if c2 < 0 { c2 = 0 }
                if c2 > 1 { c2 = 1 }
                v = v + (tono * 0.3 - v) * c2
            }
            if (tipo & 8) != 0 && c > 0.99 {
                for k in 0..<40 {
                    var mx: Float = px - macchie[k * 4]
                    var my: Float = py - macchie[k * 4 + 1]
                    if mx < 0 { mx = -mx }
                    if my < 0 { my = -my }
                    if mx < macchie[k * 4 + 2] && my < macchie[k * 4 + 3] { v = 30 }
                }
            }
            v = v + grana * (u() - 0.5)
            if !(v > 0) { v = 0 }
            if v > 255 { v = 255 }
            g[y * w + x] = UInt8(Int(v))
        }
    }
    return g
}

func impronta(_ g: [UInt8], _ quanti: Int) -> UInt64 {
    var hh: UInt64 = 0xcbf29ce484222325
    for i in 0..<quanti {
        hh ^= UInt64(g[i])
        hh = hh &* 0x100000001b3
    }
    return hh
}

/** Gli angoli di un cartello: un rettangolo girato, con un lato più corto dell'altro come visto di sbieco. */
func cartello(_ cx: Float, _ cy: Float, _ a: Float, _ bb: Float, _ t: Float, _ k: Float) -> [Float] {
    let c: Float = 1 / radice(1 + t * t)
    let s: Float = t * c
    let lx: [Float] = [-a, a, a, -a]
    let ly: [Float] = [-bb, -bb * (1 - k), bb * (1 - k), bb]
    var q = [Float](repeating: 0, count: 8)
    for i in 0..<4 {
        q[i * 2] = cx + lx[i] * c - ly[i] * s
        q[i * 2 + 1] = cy + lx[i] * s + ly[i] * c
    }
    return q
}

var casiSagoma = 0

func cerca(_ sagoma: Sagoma, _ nome: String, _ w: Int, _ h: Int, _ q: [Float], _ fondo: Float, _ tono: Float, _ grana: Float, _ tipo: Int, _ sx: Float, _ sy: Float) {
    let g = immagine(w, h, q, fondo, tono, grana, tipo)
    let ok = sagoma.cerca(g, w, h, sx, sy)
    riga("Sagoma.cerca \(nome) \(w)x\(h) \(esa(impronta(g, w * h), 16)) \(b(ok)) \(ff(sagoma.angoli)) \(f(sagoma.nitidezza)) | \(dentroSagoma(sagoma))")
    casiSagoma += 1
}

func provaSagomaCerca() {
    semina(8)
    let sagoma = Sagoma()
    // Lo stesso oggetto per tutte, come nell'app: così si prova anche che gli spazi di lavoro si riusano allo stesso modo
    cerca(sagoma, "dritto", 640, 480, cartello(320, 240, 120, 80, 0, 0), 60, 200, 3, 0, 320, 240)
    cerca(sagoma, "girato", 640, 480, cartello(300, 250, 130, 70, 0.2, 0), 60, 200, 3, 0, 300, 250)
    cerca(sagoma, "sbieco", 640, 480, cartello(330, 230, 110, 90, -0.15, 0.3), 70, 190, 4, 0, 330, 230)
    cerca(sagoma, "scuro su chiaro", 640, 480, cartello(320, 240, 100, 100, 0.4, 0.1), 210, 50, 3, 0, 310, 250)
    cerca(sagoma, "cornice dipinta", 640, 480, cartello(320, 240, 140, 100, 0.1, 0.15), 80, 220, 3, 1, 320, 240)
    cerca(sagoma, "riga in mezzo", 640, 480, cartello(320, 240, 140, 100, 0.05, 0), 80, 220, 3, 2, 330, 200)
    cerca(sagoma, "fondo sfumato", 640, 480, cartello(320, 240, 120, 90, -0.3, 0.2), 90, 230, 5, 4, 320, 240)
    cerca(sagoma, "scritte", 640, 480, cartello(320, 240, 150, 100, 0.08, 0.1), 60, 215, 3, 8, 320, 240)
    cerca(sagoma, "due cartelli", 640, 480, cartello(250, 280, 110, 80, 0.1, 0.1), 60, 200, 3, 16, 250, 280)
    cerca(sagoma, "spigolo lungo", 640, 480, cartello(320, 240, 120, 80, 0.12, 0), 60, 200, 3, 32, 320, 240)
    cerca(sagoma, "tutto insieme", 640, 480, cartello(300, 250, 130, 90, -0.1, 0.2), 70, 210, 4, 1 + 4 + 8 + 16, 300, 250)
    cerca(sagoma, "punto fuori", 640, 480, cartello(320, 240, 100, 70, 0.1, 0), 60, 200, 3, 0, 60, 60)
    cerca(sagoma, "punto sul bordo", 640, 480, cartello(320, 240, 100, 70, 0, 0), 60, 200, 3, 0, 221, 240)
    cerca(sagoma, "tinta unita", 640, 480, cartello(320, 240, 100, 70, 0, 0), 120, 120, 0, 0, 320, 240)
    cerca(sagoma, "solo grana", 640, 480, cartello(320, 240, 100, 70, 0, 0), 120, 120, 90, 0, 320, 240)
    cerca(sagoma, "tanta grana", 640, 480, cartello(320, 240, 120, 80, 0.2, 0.1), 60, 200, 60, 0, 320, 240)
    cerca(sagoma, "poco contrasto", 640, 480, cartello(320, 240, 120, 80, 0.2, 0.1), 100, 112, 2, 0, 320, 240)
    cerca(sagoma, "piccolo", 640, 480, cartello(320, 240, 14, 10, 0.1, 0), 60, 200, 3, 0, 320, 240)
    cerca(sagoma, "fuori quadro", 640, 480, cartello(600, 240, 120, 80, 0, 0), 60, 200, 3, 0, 560, 240)
    cerca(sagoma, "grande", 640, 480, cartello(320, 240, 290, 210, 0.01, 0.02), 60, 200, 3, 0, 320, 240)
    cerca(sagoma, "immagine piccola", 320, 240, cartello(160, 120, 70, 50, 0.15, 0.1), 60, 200, 3, 0, 160, 120)
    cerca(sagoma, "immagine alta", 240, 320, cartello(120, 160, 60, 90, -0.2, 0.1), 60, 200, 3, 1, 120, 160)
    cerca(sagoma, "immagine minima", 32, 32, cartello(16, 16, 9, 8, 0, 0), 60, 200, 0, 0, 16, 16)
    cerca(sagoma, "troppo stretta", 31, 200, cartello(16, 100, 9, 40, 0, 0), 60, 200, 0, 0, 16, 100)
    cerca(sagoma, "troppo bassa", 200, 31, cartello(100, 16, 40, 9, 0, 0), 60, 200, 0, 0, 100, 16)
    cerca(sagoma, "immagine ricca", 960, 720, cartello(480, 360, 200, 140, 0.25, 0.2), 60, 200, 4, 1 + 8, 480, 360)
    cerca(sagoma, "di nuovo piccola", 320, 240, cartello(150, 110, 80, 60, -0.1, 0.25), 200, 60, 3, 4, 150, 110)
    let q = cartello(320, 240, 120, 80, 0.1, 0.1)
    cerca(sagoma, "punto a 3", 640, 480, q, 60, 200, 3, 0, 3, 240)
    cerca(sagoma, "punto a 4", 640, 480, q, 60, 200, 3, 0, 4, 4)
    cerca(sagoma, "punto in fondo", 640, 480, q, 60, 200, 3, 0, 636, 240)
    cerca(sagoma, "punto quasi in fondo", 640, 480, q, 60, 200, 3, 0, 635.9, 475.9)
    cerca(sagoma, "punto non numero", 640, 480, q, 60, 200, 3, 0, Float.nan, 240)
    cerca(sagoma, "punto non numero 2", 640, 480, q, 60, 200, 3, 0, 320, Float.nan)
    cerca(sagoma, "punto infinito", 640, 480, q, 60, 200, 3, 0, Float.infinity, 240)
    cerca(sagoma, "punto negativo", 640, 480, q, 60, 200, 3, 0, -10, 240)
    cerca(sagoma, "punto tra due punti", 640, 480, q, 60, 200, 3, 0, 317.37, 243.71)
    for i in 0..<40 {
        let w = 200 + 40 * intero(12)
        let h = 160 + 40 * intero(10)
        let a: Float = tra(0.08, 0.42) * Float(w)
        let bb: Float = tra(0.08, 0.42) * Float(h)
        let cx: Float = Float(w) * tra(0.35, 0.65)
        let cy: Float = Float(h) * tra(0.35, 0.65)
        let t = tra(-0.6, 0.6)
        let k = tra(0, 0.4)
        let fondo = tra(20, 230)
        let tono = tra(20, 230)
        let grana = tra(0, 12)
        let tipo = intero(64)
        let sx: Float = cx + tra(-0.3, 0.3) * a
        let sy: Float = cy + tra(-0.3, 0.3) * bb
        let una = (i % 4 == 0) ? Sagoma() : sagoma
        cerca(una, "a caso \(i) tipo \(tipo)", w, h, cartello(cx, cy, a, bb, t, k), fondo, tono, grana, tipo, sx, sy)
    }
    riga("Sagoma.cerca casi \(casiSagoma)")
}

// ---- Aggancio ----

var zDavanti: Float = -0.25, zFondo: Float = -0.5, mezzoPannello: Float = 0.04
var fondoUnito = false, senzaPannello = false
var LARGO = 640, ALTO = 480

func casoScena(_ x: Int64, _ y: Int64, _ semeScena: Int) -> Double {
    var hh = UInt64(bitPattern: x &* 374761393 &+ y &* 668265263 &+ Int64(semeScena) &* 2147483647)
    hh = (hh ^ (hh >> 13)) &* 1274126177
    hh ^= hh >> 16
    return Double(hh & 0xFFFF) / 65535.0
}

func rumore(_ x0: Double, _ y0: Double, _ semeScena: Int) -> Double {
    var x = x0, y = y0
    var v = 0.0, peso = 1.0, tot = 0.0
    for o in 0..<4 {
        let fx = x.rounded(.down), fy = y.rounded(.down), ax = x - fx, ay = y - fy
        let a = casoScena(Int64(fx), Int64(fy), semeScena + o)
        let bb = casoScena(Int64(fx) + 1, Int64(fy), semeScena + o)
        let c = casoScena(Int64(fx), Int64(fy) + 1, semeScena + o)
        let dd = casoScena(Int64(fx) + 1, Int64(fy) + 1, semeScena + o)
        v += peso * ((a + (bb - a) * ax) * (1.0 - ay) + (c + (dd - c) * ax) * ay)
        tot += peso
        peso *= 0.6
        x *= 2.1
        y *= 2.1
    }
    return v / tot
}

/** Distanza lungo il raggio del primo oggetto incontrato, e il suo grigio in fuori[0]. */
func scena(_ o: [Float], _ r: [Float], _ fuori: inout [Double]) -> Double {
    if !senzaPannello && r[2] < 0 {
        let t = Double((zDavanti - o[2]) / r[2])
        let x = Double(o[0]) + Double(r[0]) * t
        let y = Double(o[1]) + Double(r[1]) * t
        if t > 0.0 && abs(x) <= Double(mezzoPannello) && abs(y) <= Double(mezzoPannello) {
            fuori[0] = 40.0 + 200.0 * rumore(x * 150.0, y * 150.0, 7)
            return t
        }
    }
    let t = Double((zFondo - o[2]) / r[2])
    let x = Double(o[0]) + Double(r[0]) * t
    let y = Double(o[1]) + Double(r[1]) * t
    fuori[0] = fondoUnito ? 22.0 : 30.0 + 190.0 * rumore(x * 60.0, y * 60.0, 91)
    return t
}

/** Un po' come una gaussiana, senza logaritmi: la somma di quattro numeri a caso. */
func campana() -> Double {
    let a = u()
    let bb = u()
    let c = u()
    let dd = u()
    return (Double(a) + Double(bb) + Double(c) + Double(dd) - 2.0) * 1.7320508
}

/** La fotocamera in (px,py,pz), girata attorno all'asse verticale: c e s sono coseno e seno dell'angolo. */
func foto(_ px: Float, _ py: Float, _ pz: Float, _ c: Float, _ s: Float, _ grana: Double) -> Aggancio.Foto {
    let f = Aggancio.Foto()
    f.largo = LARGO
    f.alto = ALTO
    f.lumi = [UInt8](repeating: 0, count: LARGO * ALTO)
    let R: [Float] = [c, 0, -s, 0, 1, 0, s, 0, c]
    f.vista[0] = R[0]; f.vista[4] = R[1]; f.vista[8] = R[2]
    f.vista[1] = R[3]; f.vista[5] = R[4]; f.vista[9] = R[5]
    f.vista[2] = R[6]; f.vista[6] = R[7]; f.vista[10] = R[8]
    f.vista[12] = -(R[0] * px + R[1] * py + R[2] * pz)
    f.vista[13] = -(R[3] * px + R[4] * py + R[5] * pz)
    f.vista[14] = -(R[6] * px + R[7] * py + R[8] * pz)
    f.vista[15] = 1
    f.proiezione[0] = 2.4; f.proiezione[5] = 1.5; f.proiezione[10] = -1.001; f.proiezione[11] = -1; f.proiezione[14] = -0.1
    // Come su un telefono tenuto dritto: l'immagine è coricata rispetto allo schermo, che ne mostra solo una parte
    f.carta[0] = 1.2; f.carta[1] = 1; f.carta[2] = 1.2; f.carta[3] = -1; f.carta[4] = -1.2; f.carta[5] = 1
    f.occhio[0] = px; f.occhio[1] = py; f.occhio[2] = pz
    if !f.prepara() { fatalError("foto non preparata") }
    var r = [Float](repeating: 0, count: 3)
    var g = [0.0]
    var lumi = [UInt8](repeating: 0, count: LARGO * ALTO)
    let occhio = f.occhio
    for j in 0..<ALTO {
        for i in 0..<LARGO {
            _ = f.raggio(Double(i) + 0.5, Double(j) + 0.5, &r)
            _ = scena(occhio, r, &g)
            var val = g[0]
            if grana > 0.0 { val = val + campana() * grana }
            var tondo = (val + 0.5).rounded(.down)
            if !(tondo > 0.0) { tondo = 0.0 }
            if tondo > 255.0 { tondo = 255.0 }
            lumi[j * LARGO + i] = UInt8(Int(tondo))
        }
    }
    f.lumi = lumi
    return f
}

func stato(_ a: Aggancio) -> String {
    var p = pieno(3, -7)
    var o = pieno(3, -7)
    a.punto(&p)
    a.occhio(&o)
    return "\(b(a.avviato())) \(b(a.certa())) \(b(a.finito())) \(f(a.distanza())) \(f(a.rapporto())) \(ff(p)) \(ff(o)) | \(dentroAggancio(a))"
}

/** Fissa il punto che sta sotto (u,v) dell'immagine di partenza, a `sbaglio` volte la distanza vera. */
func casoAggancio(_ nome: String, _ uu: Double, _ vv: Double, _ sbaglio: Double, _ passoLato: Double, _ passi: Int, _ grana: Double, _ tremito: Double, _ soloGiro: Bool) {
    semina(50)
    let base = foto(0, 0, 0, 1, 0, grana)
    var r = [Float](repeating: 0, count: 3)
    _ = base.raggio(uu, vv, &r)
    var g = [0.0]
    let vera = scena(base.occhio, r, &g)
    let d0 = Float(vera * sbaglio)
    let p: [Float] = [r[0] * d0, r[1] * d0, r[2] * d0]
    let a = Aggancio()
    let parte = a.avvia(base, p)
    riga("Aggancio.avvia \(nome) \(esa(impronta(base.lumi, LARGO * ALTO), 16)) \(d(vera)) \(f(d0)) \(b(parte)) \(stato(a))")
    if !parte { return }
    if passi < 1 { return }
    for k in 1...passi {
        // Con un passo negativo il telefono va avanti e indietro di quel tanto, invece di allontanarsi sempre:
        // così le immagini utili possono essere tante quante ne servono per arrivare alla fine
        let lato = Float(soloGiro ? 0.0 : passoLato < 0.0 ? ((k & 1) == 1 ? 1.0 : -1.0) * -passoLato * vera * (1.0 + 0.01 * Double(k)) : Double(k) * passoLato * vera)
        // La tangente dell'angolo di cui si gira, invece dell'angolo: così non servono seni e coseni
        let tangente: Double = soloGiro ? Double(k) * 0.01 : -(Double(lato) / vera) * 0.8
        let c = Float(1.0 / (1.0 + tangente * tangente).squareRoot())
        let s = Float(tangente / (1.0 + tangente * tangente).squareRoot())
        let tx = Float(campana() * tremito)
        let ty = Float(campana() * tremito)
        let tz = Float(campana() * tremito)
        let f = foto(lato + tx, ty + lato * 0.3, tz, c, s, grana)
        // Il tremito è l'errore del telefono sulla propria posizione: la foto è presa dal posto vero, ma lui crede di essere altrove
        f.occhio[0] = lato; f.occhio[1] = lato * 0.3; f.occhio[2] = 0
        f.vista[12] = -(c * lato); f.vista[13] = -(lato * 0.3); f.vista[14] = -(s * lato)
        let pronta = f.prepara()
        let cambia = a.guarda(f)
        riga("Aggancio.guarda \(nome) \(k) \(esa(impronta(f.lumi, LARGO * ALTO), 16)) \(b(pronta)) \(b(cambia)) \(stato(a))")
        if k == 3 {
            // La stessa immagine due volte: il telefono non si è mosso
            let ancora = a.guarda(f)
            riga("Aggancio.guarda \(nome) \(k)bis \(b(ancora)) \(stato(a))")
        }
    }
}

func provaFoto() {
    semina(9)
    let f = Aggancio.Foto()
    let p0 = f.prepara()
    riga("Aggancio.Foto.prepara vuota \(b(p0)) \(b(f.pronta))")
    f.largo = 64
    f.alto = 48
    f.lumi = [UInt8](repeating: 0, count: 64 * 48)
    for i in 0..<f.lumi.count { f.lumi[i] = UInt8(intero(256)) }
    var occhio = [Float](repeating: 0, count: 3)
    camera(&f.vista, &f.proiezione, &occhio)
    f.occhio = occhio
    let p1 = f.prepara()
    riga("Aggancio.Foto.prepara senza carta \(b(p1)) \(b(f.pronta))")
    f.carta[0] = -1; f.carta[1] = 1; f.carta[2] = 1; f.carta[3] = 1; f.carta[4] = -1; f.carta[5] = -1
    let p2 = f.prepara()
    riga("Aggancio.Foto.prepara buona \(b(p2)) \(b(f.pronta))")
    f.largo = 31
    let p3 = f.prepara()
    riga("Aggancio.Foto.prepara stretta \(b(p3)) \(b(f.pronta))")
    f.largo = 64
    f.alto = 31
    let p4 = f.prepara()
    riga("Aggancio.Foto.prepara bassa \(b(p4)) \(b(f.pronta))")
    f.alto = 49
    let p5 = f.prepara()
    riga("Aggancio.Foto.prepara corta \(b(p5)) \(b(f.pronta))")
    f.alto = 48
    f.carta[4] = 1; f.carta[5] = 1
    let p6 = f.prepara()
    riga("Aggancio.Foto.prepara carta in fila \(b(p6)) \(b(f.pronta))")
    f.carta[4] = Float.nan
    let p7 = f.prepara()
    riga("Aggancio.Foto.prepara carta non numero \(b(p7)) \(b(f.pronta))")

    for giro in 0..<6 {
        camera(&f.vista, &f.proiezione, &occhio)
        f.occhio = occhio
        if giro % 2 == 0 {
            f.carta[0] = -1; f.carta[1] = 1; f.carta[2] = 1; f.carta[3] = 1; f.carta[4] = -1; f.carta[5] = -1
        } else {
            f.carta[0] = 1.2; f.carta[1] = 1; f.carta[2] = 1.2; f.carta[3] = -1; f.carta[4] = -1.2; f.carta[5] = 1
        }
        let pronta = f.prepara()
        riga("Aggancio.Foto.prepara \(giro) \(b(pronta)) | \(dentroFoto(f))")
        var r = pieno(3, -7)
        var uv = [-7.0, -7.0]
        for i in 0..<60 {
            let uu = Double(tra(-10, 74))
            let vv = Double(tra(-10, 58))
            let ok = f.raggio(uu, vv, &r)
            riga("Aggancio.Foto.raggio \(giro).\(i) \(b(ok)) \(ff(r))")
            // Un punto lungo quel raggio deve tornare dov'era; uno dalla parte opposta sta dietro
            let lontano = tra(-2, 6)
            var dentro = f.nellImmagine(Double(occhio[0] + r[0] * lontano), Double(occhio[1] + r[1] * lontano), Double(occhio[2] + r[2] * lontano), &uv)
            riga("Aggancio.Foto.nellImmagine \(giro).\(i) \(b(dentro)) \(dd(uv))")
            let x = Double(tra(-5, 5))
            let y = Double(tra(-5, 5))
            let z = Double(tra(-5, 5))
            dentro = f.nellImmagine(x, y, z, &uv)
            riga("Aggancio.Foto.nellImmagine \(giro).\(i)b \(b(dentro)) \(dd(uv))")
            let l0 = f.luce(uu, vv)
            let a1 = Double(intero(66))
            let a2 = Double(intero(50))
            let l1 = f.luce(a1, a2)
            let a3 = Double(intero(66)) + 0.5
            let a4 = Double(intero(50)) + 0.5
            let l2 = f.luce(a3, a4)
            riga("Aggancio.Foto.luce \(giro).\(i) \(d(l0)) \(d(l1)) \(d(l2))")
        }
    }
    let strani: [Double] = [0.0, 0.5, 0.4999, 63.5, 63.4999, 62.5, 47.5, 47.4999, 46.5, -0.0, Double.nan, Double.infinity, -Double.infinity, 1e300, 64.0, 48.0, 1.0]
    for i in 0..<strani.count {
        for j in 0..<strani.count { riga("Aggancio.Foto.luce s\(i).\(j) \(d(f.luce(strani[i], strani[j])))") }
    }
    for i in 0..<strani.count {
        var uv = [-7.0, -7.0]
        var r = pieno(3, -7)
        let dentro = f.nellImmagine(strani[i], 1.0, -2.0, &uv)
        let ok = f.raggio(strani[i], 20.0, &r)
        let ok2 = f.raggio(20.0, strani[i], &r)
        riga("Aggancio.Foto.strani \(i) \(b(dentro)) \(dd(uv)) \(b(ok)) \(b(ok2)) \(ff(r))")
    }
    // La copia: prima in una foto nuova, poi in una più grande già usata, poi da una non pronta
    let copia = Aggancio.Foto()
    copia.copia(f)
    riga("Aggancio.Foto.copia nuova \(b(copia.pronta)) \(copia.largo)x\(copia.alto) \(copia.lumi.count) \(esa(impronta(copia.lumi, copia.lumi.count), 16)) \(ff(copia.vista)) \(ff(copia.proiezione)) \(ff(copia.occhio)) \(ff(copia.carta)) \(d(copia.luce(20.3, 17.8)))")
    let grande = Aggancio.Foto()
    grande.largo = 100
    grande.alto = 80
    grande.lumi = [UInt8](repeating: 0, count: 100 * 80)
    for i in 0..<grande.lumi.count { grande.lumi[i] = UInt8(intero(256)) }
    grande.copia(f)
    riga("Aggancio.Foto.copia in grande \(b(grande.pronta)) \(grande.largo)x\(grande.alto) \(grande.lumi.count) \(esa(impronta(grande.lumi, grande.lumi.count), 16)) \(d(grande.luce(20.3, 17.8)))")
    f.pronta = false
    copia.copia(f)
    riga("Aggancio.Foto.copia non pronta \(b(copia.pronta))")
    f.carta[0] = 1; f.carta[1] = 1; f.carta[2] = 1; f.carta[3] = 1
    f.pronta = true
    copia.copia(f)
    riga("Aggancio.Foto.copia guasta \(b(copia.pronta))")
    let stessa = Aggancio.Foto()
    stessa.copia(grande)
    stessa.copia(stessa)
    riga("Aggancio.Foto.copia se stessa \(b(stessa.pronta)) \(esa(impronta(stessa.lumi, stessa.lumi.count), 16))")
}

/** Un numero qualunque, anche stranissimo: 64 bit a caso letti come numero con la virgola. */
func qualunque() -> Double {
    let a = UInt64(prossimo24())
    let bb = UInt64(prossimo24())
    let c = UInt64(prossimo24())
    return Double(bitPattern: (a << 40) ^ (bb << 16) ^ c)
}

/** Math.hypot di Java contro la sua copia in Swift, che Aggancio usa al posto di quella della libreria di sistema. */
func provaIpotenusa() {
    let strani: [Double] = [0.0, -0.0, 1.0, -1.0, Double.nan, Double.infinity, -Double.infinity, Double.leastNonzeroMagnitude, Double.leastNormalMagnitude, Double(bitPattern: 0x12688b70e62b), 1e-300, 1e-200,
        1e200, 1e300, Double.greatestFiniteMagnitude, 3.0, 4.0, 0x1.0p500, 0x1.0p-500, 0x1.00000ffffffffp500, 0x1.00001p500, 0x1.0p60, 0x1.0p61, 0x1.fffffffffffffp59, 0x1.0p-1022, 0x1.0p600, 0x1.0p-600, Double(bitPattern: 7)]
    for i in 0..<strani.count {
        var s = ""
        for j in 0..<strani.count { s += " " + d(Aggancio.ipotenusa(strani[i], strani[j])) }
        riga("Aggancio.ipotenusa s\(i)\(s)")
    }
    semina(10)
    for blocco in 0..<6 {
        var hh: UInt64 = 0xcbf29ce484222325
        for i in 0..<200000 {
            let x: Double, y: Double
            if blocco == 0 {
                // Come nell'app: scarti di qualche punto, o di centinaia, tra due posti dell'immagine
                let x0 = Double(tra(-2000, 2000))
                x = x0 + Double(u()) * 0.001
                let y0 = Double(tra(-2000, 2000))
                y = y0 + Double(u()) * 0.001
            } else if blocco == 1 {
                let x0 = Double(tra(-20, 20))
                x = x0 * Double(u())
                let y0 = Double(tra(-20, 20))
                let y1 = Double(u())
                y = y0 * y1 * Double(u())
            } else if blocco == 2 {
                x = qualunque()
                y = qualunque()
            } else if blocco == 3 {
                // Quasi uguali
                x = qualunque()
                y = x * (1.0 + Double(tra(-1, 1)) * 1e-6)
            } else if blocco == 4 {
                // Uno circa 2^60 volte l'altro, dove il conto cambia strada
                x = qualunque()
                y = x * 0x1.0p-60 * (1.0 + Double(tra(-1, 1)))
            } else {
                x = qualunque()
                y = x * Double(tra(-3, 3))
            }
            let r = Aggancio.ipotenusa(x, y)
            hh = (hh ^ bitDi(r)) &* 0x100000001b3
            if i < 25 { riga("Aggancio.ipotenusa \(blocco).\(i) \(d(x)) \(d(y)) \(d(r))") }
        }
        riga("Aggancio.ipotenusa blocco \(blocco) \(esa(hh, 16))")
    }
}

func provaAggancio() {
    // Le chiamate che non devono fare niente
    let vuoto = Aggancio()
    riga("Aggancio.nuovo \(stato(vuoto))")
    let g0 = vuoto.guarda(nil)
    let a0 = vuoto.avvia(nil, [0, 0, -1])
    riga("Aggancio.guarda senza foto \(b(g0)) \(b(a0)) \(stato(vuoto))")
    let nonPronta = Aggancio.Foto()
    let a1 = vuoto.avvia(nonPronta, [0, 0, -1])
    let g1 = vuoto.guarda(nonPronta)
    riga("Aggancio.avvia non pronta \(b(a1)) \(b(g1)) \(stato(vuoto))")

    semina(51)
    let base = foto(0, 0, 0, 1, 0, 0.0)
    let punti: [[Float]] = [[0, 0, -0.25], [0, 0, 0.25], [0, 0, 0], [0, 0, -0.01], [5, 0, -0.25], [0.09, 0, -0.25], [0, 0.115, -0.25],
        [Float.nan, 0, -0.25], [0, 0, -Float.infinity], [0.01, -0.02, -0.3], [0, 0, -0.019], [0.07, 0.05, -0.5]]
    for i in 0..<punti.count {
        let a = Aggancio()
        let parte = a.avvia(base, punti[i])
        let s = stato(a)
        let g2 = a.guarda(base)
        let g3 = a.guarda(nil)
        riga("Aggancio.avvia punto \(i) \(b(parte)) \(s) \(b(g2)) \(b(g3))")
    }
    do {
        // Si riparte sullo stesso oggetto: quello che sapeva si dimentica
        let a = Aggancio()
        let uno = a.avvia(base, punti[0])
        let spostata = foto(0.02, 0.006, 0, 1, 0, 0.0)
        let due = a.guarda(spostata)
        let dopo = stato(a)
        let tre = a.avvia(base, punti[5])
        riga("Aggancio.avvia di nuovo \(b(uno)) \(b(due)) \(dopo) \(b(tre)) \(stato(a))")
        let quattro = a.avvia(base, punti[9])
        let cinque = a.guarda(spostata)
        riga("Aggancio.avvia di nuovo 2 \(b(quattro)) \(b(cinque)) \(stato(a))")
        // Una foto di un'altra misura in mezzo alle altre
        let copia = Aggancio.Foto()
        copia.copia(spostata)
        copia.largo = 320
        copia.alto = 480
        let pronta = copia.prepara()
        let sei = a.guarda(copia)
        riga("Aggancio.guarda altra misura \(b(pronta)) \(b(sei)) \(stato(a))")
    }

    let cu = 320.0, cv = 240.0
    casoAggancio("centro+20", cu, cv, 1.2, 0.01, 12, 0.0, 0.0, false)
    casoAggancio("centro-25", cu, cv, 0.75, 0.01, 12, 0.0, 0.0, false)
    casoAggancio("centro+20 grana", cu, cv, 1.2, 0.01, 12, 4.0, 0.0005, false)
    casoAggancio("angolo sul fondo", cu - 74.0, cv - 74.0, 2.0, 0.01, 12, 0.0, 0.0, false)
    casoAggancio("angolo sul fondo grana", cu - 74.0, cv - 74.0, 2.0, 0.01, 12, 4.0, 0.0005, false)
    fondoUnito = true
    casoAggancio("angolo fondo unito", cu - 74.0, cv - 74.0, 2.0, 0.01, 12, 4.0, 0.0005, false)
    casoAggancio("sul fondo unito", cu + 200.0, cv + 150.0, 1.0, 0.01, 12, 4.0, 0.0, false)
    fondoUnito = false
    casoAggancio("solo rotazione", cu, cv, 1.2, 0.01, 12, 0.0, 0.0, true)
    casoAggancio("avanti e indietro fino alla fine", cu, cv, 1.1, -0.04, 42, 2.0, 0.0002, false)
    casoAggancio("vicino al bordo", 30.0, 30.0, 1.1, 0.01, 8, 0.0, 0.0, false)
    casoAggancio("troppo vicino al bordo", 8.0, 240.0, 1.1, 0.01, 3, 0.0, 0.0, false)
    casoAggancio("passi grandi", cu, cv, 0.5, 0.06, 8, 2.0, 0.0, false)
    senzaPannello = true
    casoAggancio("solo fondo", cu + 50.0, cv - 30.0, 1.3, 0.01, 10, 2.0, 0.0003, false)
    casoAggancio("solo fondo quasi giusta", cu + 50.0, cv - 30.0, 1.003, 0.01, 10, 0.0, 0.0, false)
    senzaPannello = false
    zDavanti = -3; zFondo = -8; mezzoPannello = 0.3
    casoAggancio("3m centro+15", cu, cv, 1.15, 0.008, 14, 4.0, 0.002, false)
    casoAggancio("3m centro-30", cu, cv, 0.7, 0.008, 14, 4.0, 0.002, false)
    casoAggancio("3m angolo sul fondo", cu - 46.0, cv - 46.0, 2.4, 0.008, 14, 4.0, 0.002, false)
    casoAggancio("3m centro giusta", cu, cv, 1.0, 0.008, 14, 4.0, 0.002, false)
    LARGO = 1280; ALTO = 960
    casoAggancio("ricca centro+15", 640.0, 480.0, 1.15, 0.008, 10, 4.0, 0.002, false)
    casoAggancio("ricca angolo", 640.0 - 92.0, 480.0 - 92.0, 2.4, 0.008, 10, 2.0, 0.0, false)
    LARGO = 640; ALTO = 480
    zDavanti = -0.25; zFondo = -0.5; mezzoPannello = 0.04
}

// ---- Tempi ----

func adesso() -> Double {
    var t = timespec()
    clock_gettime(CLOCK_MONOTONIC, &t)
    return Double(t.tv_sec) * 1000.0 + Double(t.tv_nsec) / 1e6
}

/** Quanto ci mette Aggancio.guarda su immagini di 640 per 480, senza contare il tempo per disegnarle. */
func tempi() {
    semina(50)
    let grana = 4.0
    let base = foto(0, 0, 0, 1, 0, grana)
    var r = [Float](repeating: 0, count: 3)
    _ = base.raggio(320.0, 240.0, &r)
    var g = [0.0]
    let vera = scena(base.occhio, r, &g)
    let d0 = Float(vera * 1.2)
    let p: [Float] = [r[0] * d0, r[1] * d0, r[2] * d0]
    var foto12 = [Aggancio.Foto]()
    for k in 1...12 {
        let lato = Float(Double(k) * 0.01 * vera)
        let tangente: Double = -(Double(lato) / vera) * 0.8
        let c = Float(1.0 / (1.0 + tangente * tangente).squareRoot())
        let s = Float(tangente / (1.0 + tangente * tangente).squareRoot())
        foto12.append(foto(lato, lato * 0.3, 0, c, s, grana))
    }
    // Le chiamate che tornano subito (il telefono non si è ancora spostato abbastanza) non si contano con le altre:
    // quelle piene provano tutte le 151 distanze, e si riconoscono perché durano più di un centesimo di millisecondo
    var piene = 0, subito = 0
    var totale = 0.0, minimo = 1e9, massimo = 0.0
    var ultima: Float = 0
    for _ in 0..<200 {
        let a = Aggancio()
        if !a.avvia(base, p) { fatalError("non parte") }
        for f in foto12 {
            let prima = adesso()
            _ = a.guarda(f)
            let durata = adesso() - prima
            if durata < 0.01 {
                subito += 1
                continue
            }
            totale += durata
            if durata < minimo { minimo = durata }
            if durata > massimo { massimo = durata }
            piene += 1
        }
        ultima = a.distanza()
    }
    print(String(format: "Aggancio.guarda 640x480: %.3f ms a chiamata in media (la più svelta %.3f, la più lenta %.3f) su %d chiamate piene; altre %d tornano subito perché il telefono non si è spostato; distanza trovata %.4f m, vera %.4f", totale / Double(piene), minimo, massimo, piene, subito, ultima, vera))
    let t0 = adesso()
    var avvii = 0
    for _ in 0..<2000 {
        let a = Aggancio()
        if a.avvia(base, p) { avvii += 1 }
    }
    print(String(format: "Aggancio.avvia 640x480: %.4f ms a chiamata (%d)", (adesso() - t0) / 2000.0, avvii))

    semina(8)
    let sagoma = Sagoma()
    let immagini: [(String, [UInt8], Float, Float)] = [
        ("cartello semplice", immagine(640, 480, cartello(320, 240, 120, 80, 0.2, 0.1), 60, 200, 3, 0), 320, 240),
        ("cornice, scritte, fondo sfumato", immagine(640, 480, cartello(300, 250, 130, 90, -0.1, 0.2), 70, 210, 4, 1 + 4 + 8 + 16), 300, 250),
    ]
    for (nome, grigi, sx, sy) in immagini {
        var trovata = false
        _ = sagoma.cerca(grigi, 640, 480, sx, sy)
        let prima = adesso()
        for _ in 0..<50 { trovata = sagoma.cerca(grigi, 640, 480, sx, sy) }
        print(String(format: "Sagoma.cerca 640x480 (%@): %.3f ms a chiamata, trovata %@", nome as NSString, (adesso() - prima) / 50.0, (trovata ? "sì" : "no") as NSString))
    }
}

let quale = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "tutto"
if quale == "tempo" {
    tempi()
} else {
    let tutto = quale == "tutto"
    if tutto || quale == "Ritaglio" { provaRitaglio() }
    if tutto || quale == "Formato" { provaFormato() }
    if tutto || quale == "FiltroDistanza" { provaFiltro() }
    if tutto || quale == "Mira" { provaMira() }
    if tutto || quale == "Bordo" { provaBordo() }
    if tutto || quale == "Piano" { provaPiano() }
    if tutto || quale == "Sagoma" {
        provaSagomaForma()
        provaSagomaCerca()
    }
    if tutto || quale == "Aggancio" {
        provaIpotenusa()
        provaFoto()
        provaAggancio()
    }
    svuota()
}
