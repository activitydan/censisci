import Foundation

// Confronto tra Tinta.java (Android) e Tinta.swift (iOS): questa metà fa girare quella in Swift. È la copia, riga
// per riga, di ProvaIos.java: disegna le stesse immagini finte (stesso contatore per i numeri a caso, soli conti
// interi), chiama Tinta nello stesso modo e stampa le stesse righe. Le due stampe devono essere uguali.
//
// In più, qui ogni immagine è data a Tinta anche nell'altro modo, quello che serve su iOS: la memoria della
// fotocamera così com'è (righe più lunghe del necessario, i due colori alternati in un piano solo). Se il risultato
// non è lo stesso, esce una riga «DIVERSO», che in Java non c'è mai, e il confronto fallisce.

/** Larghezza, altezza, quanti casi. */
let TAVOLA: [[Int]] = [
    [640, 480, 110], [1280, 960, 36], [320, 240, 50], [641, 479, 30], [177, 133, 24], [64, 48, 12],
    [48, 36, 8], [1920, 1440, 6], [33, 32, 6], [31, 40, 2], [224, 224, 8], [225, 449, 8],
]

let GRANA = [0, 0, 1, 2, 3, 6]

final class Disegno {

    // ---- Numeri a caso, uguali nei due linguaggi ----

    var stato: UInt64 = 0

    @inline(__always)
    func prossimo() -> Int {
        stato = stato &* 6364136223846793005 &+ 1442695040888963407
        return Int(stato >> 33)
    }

    @inline(__always)
    func fino(_ n: Int) -> Int {
        return prossimo() % n
    }

    @inline(__always)
    func tra(_ a: Int, _ b: Int) -> Int {
        return a + fino(b - a + 1)
    }

    // ---- Immagine in costruzione ----

    var w = 0
    var h = 0
    var ty = [Int]()
    var tu = [Int]()
    var tv = [Int]()
    var tc = [Int]()
    var y = [UInt8]()
    var u = [UInt8]()
    var v = [UInt8]()
    var sx: Float = 0
    var sy: Float = 0

    @inline(__always)
    func stringi(_ a: Int) -> Int {
        return a < 0 ? 0 : a > 255 ? 255 : a
    }

    @inline(__always)
    func mescola(_ k: Int, _ copre: Int, _ cy: Int, _ cu: Int, _ cv: Int) {
        ty[k] = (ty[k] * (16 - copre) + cy * copre + 8) / 16
        tu[k] = (tu[k] * (16 - copre) + cu * copre + 8) / 16
        tv[k] = (tv[k] * (16 - copre) + cv * copre + 8) / 16
    }

    /** Poligono convesso, vertici in ottavi di punto. */
    func poligono(_ vx: [Int], _ vy: [Int], _ n: Int, _ cy: Int, _ cu: Int, _ cv: Int) {
        var minX = vx[0], maxX = vx[0], minY = vy[0], maxY = vy[0]
        for i in 1..<n {
            if vx[i] < minX { minX = vx[i] }
            if vx[i] > maxX { maxX = vx[i] }
            if vy[i] < minY { minY = vy[i] }
            if vy[i] > maxY { maxY = vy[i] }
        }
        let i0 = max(0, minX / 8 - 1), i1 = min(w - 1, maxX / 8 + 1)
        let j0 = max(0, minY / 8 - 1), j1 = min(h - 1, maxY / 8 + 1)
        if i0 > i1 || j0 > j1 { return }
        vx.withUnsafeBufferPointer { vx in
            vy.withUnsafeBufferPointer { vy in
                for j in j0...j1 {
                    for i in i0...i1 {
                        var copre = 0
                        for b in 0..<4 {
                            let py = 8 * j + 1 + 2 * b
                            for a in 0..<4 {
                                let px = 8 * i + 1 + 2 * a
                                var piu = true, meno = true
                                for e in 0..<n {
                                    let f = (e + 1) % n
                                    let g = (vx[f] - vx[e]) * (py - vy[e]) - (vy[f] - vy[e]) * (px - vx[e])
                                    if g < 0 { piu = false }
                                    if g > 0 { meno = false }
                                }
                                if piu || meno { copre += 1 }
                            }
                        }
                        if copre > 0 { mescola(j * w + i, copre, cy, cu, cv) }
                    }
                }
            }
        }
    }

    /** Ovale, centro e semiassi in ottavi di punto. */
    func ovale(_ cx: Int, _ cy8: Int, _ ra: Int, _ rb: Int, _ cy: Int, _ cu: Int, _ cv: Int) {
        if ra < 1 || rb < 1 { return }
        let i0 = max(0, (cx - ra) / 8 - 1), i1 = min(w - 1, (cx + ra) / 8 + 1)
        let j0 = max(0, (cy8 - rb) / 8 - 1), j1 = min(h - 1, (cy8 + rb) / 8 + 1)
        if i0 > i1 || j0 > j1 { return }
        let limite = ra * rb * ra * rb
        for j in j0...j1 {
            for i in i0...i1 {
                var copre = 0
                for b in 0..<4 {
                    let dy = (8 * j + 1 + 2 * b - cy8) * ra
                    for a in 0..<4 {
                        let dx = (8 * i + 1 + 2 * a - cx) * rb
                        if dx * dx + dy * dy <= limite { copre += 1 }
                    }
                }
                if copre > 0 { mescola(j * w + i, copre, cy, cu, cv) }
            }
        }
    }

    /** I vertici avvicinati al centro: num / den della distanza. */
    func scala(_ vx: [Int], _ vy: [Int], _ n: Int, _ cx: Int, _ cy: Int, _ num: Int, _ den: Int, _ ax: inout [Int], _ ay: inout [Int]) {
        for i in 0..<n {
            ax[i] = cx + (vx[i] - cx) * num / den
            ay[i] = cy + (vy[i] - cy) * num / den
        }
    }

    /** Disegna il caso `idx` in un'immagine larga `larga` e alta `alta`, e sceglie il punto del mirino. */
    func genera(_ idx: Int, _ larga: Int, _ alta: Int) {
        w = larga
        h = alta
        let n = w * h
        if ty.count < n {
            ty = [Int](repeating: 0, count: n)
            tu = [Int](repeating: 0, count: n)
            tv = [Int](repeating: 0, count: n)
            tc = [Int](repeating: 0, count: n)
        }
        stato = UInt64(idx) &* 0x9E3779B97F4A7C15 &+ 12345
        let tipo = idx % 13
        let m = min(w, h)

        // Sfondo
        let fy = tra(30, 220)
        let fu = tra(96, 160)
        let fv = tra(96, 160)
        let modo = fino(5)
        for k in 0..<n {
            ty[k] = fy
            tu[k] = fu
            tv[k] = fv
        }
        if modo == 1 {
            let g1 = tra(-40, 40)
            let g2 = tra(-30, 30)
            for j in 0..<h { for i in 0..<w { ty[j * w + i] = stringi(fy + i * g1 / w + j * g2 / h) } }
        } else if modo == 2 {
            let blocchi = tra(3, 9)
            for _ in 0..<blocchi {
                let bx = fino(w)
                let by = fino(h)
                let bw = tra(4, w / 2)
                let bh = tra(4, h / 2)
                let cy = tra(20, 235)
                let cu = tra(90, 170)
                let cv = tra(90, 170)
                for j in by..<min(h, by + bh) {
                    for i in bx..<min(w, bx + bw) {
                        ty[j * w + i] = cy
                        tu[j * w + i] = cu
                        tv[j * w + i] = cv
                    }
                }
            }
        } else if modo == 3 {
            let periodo = tra(8, 40)
            let salto = tra(5, 40)
            for j in 0..<h { for i in 0..<w { ty[j * w + i] = stringi(fy + ((i / periodo) & 1) * salto) } }
        } else if modo == 4 {
            // Scacchiera di tinte a caso: tantissime zone piccole
            let cella = tra(5, 8)
            for j in stride(from: 0, to: h, by: cella) {
                for i in stride(from: 0, to: w, by: cella) {
                    let cy = tra(20, 235)
                    let cu = tra(90, 170)
                    let cv = tra(90, 170)
                    for b in j..<min(h, j + cella) {
                        for a in i..<min(w, i + cella) {
                            ty[b * w + a] = cy
                            tu[b * w + a] = cu
                            tv[b * w + a] = cv
                        }
                    }
                }
            }
        }

        // Forme
        var primoX = w * 4, primoY = h * 4
        var primoR = max(2, m / 8)
        var quante: Int
        if tipo == 11 {
            quante = 0
        } else if tipo == 10 {
            quante = 3
        } else {
            quante = 1 + (fino(4) == 0 ? 1 : 0)
        }
        var vx = [Int](repeating: 0, count: 8), vy = [Int](repeating: 0, count: 8), ax = [Int](repeating: 0, count: 8), ay = [Int](repeating: 0, count: 8)
        for q in 0..<quante {
            let genere = q == 0 ? tipo : fino(10)
            let r: Int
            if genere == 3 {
                r = tra(4, 12)
            } else if genere == 4 {
                r = tra(m / 4, m * 9 / 20)
            } else if genere == 12 {
                r = m >= 240 ? tra(76, 88) : m / 3
            } else {
                r = tra(max(3, m / 16), max(4, m / 4))
            }
            // 0 quadrilatero, 1 tondo, 2 triangolo, 3 ottagono
            let specie: Int
            if genere == 5 {
                specie = 1
            } else if genere == 6 {
                specie = 2
            } else if genere == 8 {
                specie = fino(2) == 0 ? 1 : 3
            } else if genere == 7 || genere == 10 {
                specie = fino(4)
            } else {
                specie = 0
            }
            let cx: Int, cy: Int
            if genere == 7 {
                let dal = tra(-r / 2, 6)
                cx = fino(2) == 0 ? r + dal : w - 1 - r - dal
                let dal2 = tra(-r / 2, 6)
                if fino(3) == 0 {
                    cy = tra(0, h - 1)
                } else if fino(2) == 0 {
                    cy = r + dal2
                } else {
                    cy = h - 1 - r - dal2
                }
            } else {
                cx = w - 2 * r - 8 > 0 ? tra(r + 3, w - r - 4) : w / 2
                cy = h - 2 * r - 8 > 0 ? tra(r + 3, h - r - 4) : h / 2
            }
            let cx8 = cx * 8 + fino(8)
            let cy8 = cy * 8 + fino(8)
            let r8 = r * 8
            var oy = 0, ou = 0, ov = 0
            for _ in 0..<20 {
                oy = tra(20, 235)
                ou = tra(70, 190)
                ov = tra(70, 190)
                if abs(oy - fy) + abs(ou - fu) + abs(ov - fv) >= 50 { break }
            }
            var spesso = 0
            var ky = 0, ku = 0, kv = 0
            if fino(3) == 0 || genere == 9 {
                spesso = max(1, r / tra(4, 10))
                ky = tra(20, 235)
                ku = tra(70, 190)
                kv = tra(70, 190)
            }
            let segno = genere == 9 || genere == 12 || fino(4) == 0
            let sy0 = tra(20, 235)
            let su0 = tra(70, 190)
            let sv0 = tra(70, 190)
            var lati = 0
            let ra = r8
            var rb = r8
            if specie == 0 {
                lati = 4
                var variante = fino(3)
                if genere == 12 { variante = 0 }
                if variante == 0 {
                    var mezza = r8 * tra(5, 10) / 10
                    var scosta = r8 * tra(0, 25) / 100
                    if genere == 12 {
                        mezza = r8 * tra(7, 10) / 10
                        scosta = 0
                    }
                    vx[0] = cx8 - r8 + tra(-scosta, scosta)
                    vy[0] = cy8 - mezza + tra(-scosta, scosta)
                    vx[1] = cx8 + r8 + tra(-scosta, scosta)
                    vy[1] = cy8 - mezza + tra(-scosta, scosta)
                    vx[2] = cx8 + r8 + tra(-scosta, scosta)
                    vy[2] = cy8 + mezza + tra(-scosta, scosta)
                    vx[3] = cx8 - r8 + tra(-scosta, scosta)
                    vy[3] = cy8 + mezza + tra(-scosta, scosta)
                } else if variante == 1 {
                    let ux = r8 * tra(6, 10) / 10
                    let uy = r8 * tra(-6, 6) / 10
                    let kk = tra(5, 10)
                    let qx = -uy * kk / 10
                    let qy = ux * kk / 10
                    vx[0] = cx8 - ux - qx
                    vy[0] = cy8 - uy - qy
                    vx[1] = cx8 + ux - qx
                    vy[1] = cy8 + uy - qy
                    vx[2] = cx8 + ux + qx
                    vy[2] = cy8 + uy + qy
                    vx[3] = cx8 - ux + qx
                    vy[3] = cy8 - uy + qy
                } else {
                    let sopra = r8 * tra(5, 9) / 10
                    let altezza = r8 * tra(6, 10) / 10
                    let storta = r8 * tra(-3, 3) / 10
                    vx[0] = cx8 - sopra + storta
                    vy[0] = cy8 - altezza
                    vx[1] = cx8 + sopra + storta
                    vy[1] = cy8 - altezza
                    vx[2] = cx8 + r8
                    vy[2] = cy8 + altezza
                    vx[3] = cx8 - r8
                    vy[3] = cy8 + altezza
                }
            } else if specie == 2 {
                lati = 3
                let verso = fino(2) == 0 ? 1 : -1
                let punta = r8 * tra(-3, 3) / 10
                let base1 = r8 * tra(7, 10) / 10
                let base2 = r8 * tra(7, 10) / 10
                let giu = r8 * tra(6, 9) / 10
                vx[0] = cx8 + punta
                vy[0] = cy8 - verso * r8
                vx[1] = cx8 + base1
                vy[1] = cy8 + verso * giu
                vx[2] = cx8 - base2
                vy[2] = cy8 + verso * giu
            } else if specie == 3 {
                lati = 8
                let c = r8 * 41 / 100
                vx[0] = cx8 - c; vy[0] = cy8 - r8
                vx[1] = cx8 + c; vy[1] = cy8 - r8
                vx[2] = cx8 + r8; vy[2] = cy8 - c
                vx[3] = cx8 + r8; vy[3] = cy8 + c
                vx[4] = cx8 + c; vy[4] = cy8 + r8
                vx[5] = cx8 - c; vy[5] = cy8 + r8
                vx[6] = cx8 - r8; vy[6] = cy8 + c
                vx[7] = cx8 - r8; vy[7] = cy8 - c
            } else {
                rb = r8 * tra(6, 10) / 10
            }
            if lati > 0 {
                if spesso > 0 {
                    poligono(vx, vy, lati, ky, ku, kv)
                    scala(vx, vy, lati, cx8, cy8, r - spesso, r, &ax, &ay)
                    poligono(ax, ay, lati, oy, ou, ov)
                } else {
                    poligono(vx, vy, lati, oy, ou, ov)
                }
            } else {
                if spesso > 0 {
                    ovale(cx8, cy8, ra, rb, ky, ku, kv)
                    ovale(cx8, cy8, ra - spesso * 8, rb - spesso * 8, oy, ou, ov)
                } else {
                    ovale(cx8, cy8, ra, rb, oy, ou, ov)
                }
            }
            if segno {
                var mx = r8 / 3, my = r8 / 8 + 4
                var ox = 0
                if genere == 12 {
                    // Un segno grosso e fuori centro: il mirino andrà lì sopra
                    mx = r8 / 4
                    my = r8 / 4
                    ox = r8 / 2
                }
                ax[0] = cx8 + ox - mx; ay[0] = cy8 - my
                ax[1] = cx8 + ox + mx; ay[1] = cy8 - my
                ax[2] = cx8 + ox + mx; ay[2] = cy8 + my
                ax[3] = cx8 + ox - mx; ay[3] = cy8 + my
                poligono(ax, ay, 4, sy0, su0, sv0)
            }
            if q == 0 {
                primoX = cx8
                primoY = cy8
                primoR = r
                if genere == 12 {
                    primoX = cx8 + r8 / 2
                    primoR = r / 8
                }
            }
        }

        // Sfocatura
        if fino(3) == 0 {
            for giro in 0..<3 {
                var t = giro == 0 ? ty : giro == 1 ? tu : tv
                for k in 0..<n { tc[k] = t[k] }
                for j in 0..<h {
                    let su = max(0, j - 1) * w, qui = j * w, giu = min(h - 1, j + 1) * w
                    for i in 0..<w {
                        let a = max(0, i - 1), b = min(w - 1, i + 1)
                        t[qui + i] = (tc[su + a] + tc[su + i] + tc[su + b] + tc[qui + a] + tc[qui + i] + tc[qui + b] + tc[giu + a] + tc[giu + i] + tc[giu + b] + 4) / 9
                    }
                }
                if giro == 0 {
                    ty = t
                } else if giro == 1 {
                    tu = t
                } else {
                    tv = t
                }
            }
        }
        // Luce che cala da una parte
        if fino(4) == 0 {
            let cala = tra(20, 90)
            for j in 0..<h { for i in 0..<w { ty[j * w + i] = ty[j * w + i] * (256 - i * cala / w) / 256 } }
        }
        // Grana
        let grana = GRANA[fino(6)]
        if grana > 0 {
            for k in 0..<n { ty[k] = stringi(ty[k] + tra(-grana, grana)) }
            if grana >= 3 {
                for k in 0..<n {
                    tu[k] = stringi(tu[k] + tra(-1, 1))
                    tv[k] = stringi(tv[k] + tra(-1, 1))
                }
            }
        }

        // Le tre tabelle come le dà la fotocamera
        let cw = (w + 1) / 2, ch = (h + 1) / 2
        y = [UInt8](repeating: 0, count: n)
        u = [UInt8](repeating: 0, count: cw * ch)
        v = [UInt8](repeating: 0, count: cw * ch)
        for k in 0..<n { y[k] = UInt8(stringi(ty[k])) }
        for j in 0..<ch {
            let a = min(h - 1, j * 2) * w, b = min(h - 1, j * 2 + 1) * w
            for i in 0..<cw {
                let c = min(w - 1, i * 2), d = min(w - 1, i * 2 + 1)
                u[j * cw + i] = UInt8(stringi((tu[a + c] + tu[a + d] + tu[b + c] + tu[b + d] + 2) >> 2))
                v[j * cw + i] = UInt8(stringi((tv[a + c] + tv[a + d] + tv[b + c] + tv[b + d] + 2) >> 2))
            }
        }

        // Mirino
        var doveSeme = fino(10)
        if tipo == 12 { doveSeme = 0 }
        let sx8: Int, sy8: Int
        if doveSeme <= 6 {
            let j = primoR * 8 / 3
            sx8 = primoX + tra(-j, j)
            sy8 = primoY + tra(-j, j)
        } else if doveSeme == 7 {
            sx8 = tra(0, w * 8)
            sy8 = tra(0, h * 8)
        } else if doveSeme == 8 {
            sx8 = primoX + primoR * 8 - 8
            sy8 = primoY + tra(-8, 8)
        } else {
            let quale = fino(6)
            sx8 = quale == 0 ? 16 : quale == 1 ? (w - 2) * 8 : quale == 2 ? -40 : quale == 3 ? 20 : quale == 4 ? (w - 2) * 8 + 3 : w * 4
            sy8 = quale == 0 ? 16 : quale == 1 ? (h - 2) * 8 : quale == 2 ? h * 4 : quale == 3 ? 20 : quale == 4 ? (h - 2) * 8 + 3 : h * 4
            if quale == 5 {
                sx = Float.nan
                sy = Float(sy8) / 8 - 0.5
                return
            }
        }
        sx = Float(sx8) / 8 - 0.5
        sy = Float(sy8) / 8 - 0.5
    }
}

// ---- Stampa ----

@inline(__always)
func impasta(_ hh: UInt64, _ valore: Int) -> UInt64 {
    return (hh ^ UInt64(UInt32(truncatingIfNeeded: valore))) &* 1099511628211
}

func bit(_ f: Float) -> String {
    return String(f.bitPattern, radix: 16)
}

var zoneFuori = [Int](repeating: 0, count: Tinta.LATO * Tinta.LATO)
var oggetto = [UInt8](repeating: 0, count: Tinta.LATO * Tinta.LATO)
var misure = [Int](repeating: 0, count: 5)
var zoneFuori2 = [Int](repeating: 0, count: Tinta.LATO * Tinta.LATO)
var oggetto2 = [UInt8](repeating: 0, count: Tinta.LATO * Tinta.LATO)
var misure2 = [Int](repeating: 0, count: 5)
var diversi = 0

/** L'immagine come sta nella memoria della fotocamera di iOS: righe più lunghe, i due colori alternati. */
struct Fotocamera {
    var luce: [UInt8]
    var colori: [UInt8]
    var rigaY: Int
    var rigaUV: Int

    init(_ d: Disegno) {
        let w = d.w, h = d.h
        let cw = (w + 1) / 2, ch = (h + 1) / 2
        rigaY = w + 13
        rigaUV = cw * 2 + 6
        luce = [UInt8](repeating: 0xAA, count: rigaY * h)
        colori = [UInt8](repeating: 0x55, count: rigaUV * ch)
        for j in 0..<h { for i in 0..<w { luce[j * rigaY + i] = d.y[j * w + i] } }
        for j in 0..<ch {
            for i in 0..<cw {
                colori[j * rigaUV + i * 2] = d.u[j * cw + i]
                colori[j * rigaUV + i * 2 + 1] = d.v[j * cw + i]
            }
        }
    }
}

func uguali(_ a: Tinta, _ b: Tinta) -> Bool {
    if a.forma != b.forma || a.vertici != b.vertici || a.livello != b.livello || a.area.bitPattern != b.area.bitPattern { return false }
    for i in 0..<(Tinta.MAX_VERTICI * 2) where a.contorno[i].bitPattern != b.contorno[i].bitPattern { return false }
    for i in 0..<8 where a.angoli[i].bitPattern != b.angoli[i].bitPattern { return false }
    return true
}

func caso(_ tinta: Tinta, _ tinta2: Tinta, _ d: Disegno, _ idx: Int, _ riga: inout String) {
    let w = d.w, h = d.h, sx = d.sx, sy = d.sy
    var hh: UInt64 = 0xcbf29ce484222325
    for k in 0..<d.y.count { hh = impasta(hh, Int(d.y[k])) }
    for k in 0..<d.u.count { hh = impasta(hh, Int(d.u[k])) }
    for k in 0..<d.v.count { hh = impasta(hh, Int(d.v[k])) }
    riga += "caso \(idx) \(w)x\(h) img=\(String(hh, radix: 16))"
    riga += " seme=\(bit(sx)),\(bit(sy))"
    tinta.limite = idx % 2 == 0 ? 0 : 100000
    tinta2.limite = tinta.limite
    let trovato = tinta.cerca(d.y, d.u, d.v, w, h, sx, sy)
    riga += " trovato=\(trovato ? 1 : 0) forma=\(tinta.forma) vertici=\(tinta.vertici)"
    riga += " livello=\(tinta.livello) area=\(bit(tinta.area)) contorno="
    for i in 0..<(Tinta.MAX_VERTICI * 2) { riga += (i > 0 ? "," : "") + bit(tinta.contorno[i]) }
    riga += " angoli="
    for i in 0..<8 { riga += (i > 0 ? "," : "") + bit(tinta.angoli[i]) }
    // Come in MisuraArActivity.cercaNelloSpazio
    riga += " poligono="
    if trovato {
        let quattro = tinta.forma == Tinta.QUADRILATERO
        let n = quattro ? 4 : tinta.vertici
        if n < 3 || n > Tinta.MAX_VERTICI {
            riga += "nessuno"
        } else {
            let da = quattro ? tinta.angoli : tinta.contorno
            for i in 0..<(n * 2) { riga += (i > 0 ? "," : "") + bit(da[i] + 0.5) }
        }
    } else {
        riga += "no"
    }
    riga += "\n"

    // La stessa immagine, data come la dà la fotocamera di iOS
    let foto = Fotocamera(d)
    let trovato2: Bool = foto.luce.withUnsafeBufferPointer { py in
        foto.colori.withUnsafeBufferPointer { pc in
            // Come in Tinta.cerca con le tabelle: sotto i 32 punti non si guarda nemmeno
            tinta2.cerca(y: py.baseAddress!, rigaY: foto.rigaY, u: pc.baseAddress!, v: pc.baseAddress! + 1, rigaUV: foto.rigaUV, passoUV: 2, w: w, h: h, sx: sx, sy: sy)
        }
    }
    if trovato2 != trovato || !uguali(tinta, tinta2) {
        riga += "DIVERSO cerca dalla memoria della fotocamera, caso \(idx)\n"
        diversi += 1
    }

    for l in 0..<4 {
        if (min(w, h) >> l) < 24 { break }
        let esito = tinta.spia(d.y, d.u, d.v, w, h, sx, sy, l, &zoneFuori, &oggetto, &misure)
        let n = misure[0] * misure[1]
        var hz: UInt64 = 0xcbf29ce484222325, ho: UInt64 = 0xcbf29ce484222325
        for k in 0..<n {
            hz = impasta(hz, zoneFuori[k])
            ho = impasta(ho, Int(oggetto[k]))
        }
        riga += " spia l=\(l) esito=\(esito) misure=\(misure[0]),\(misure[1]),\(misure[2]),\(misure[3]),\(misure[4])"
        riga += " zone=\(String(hz, radix: 16)) oggetto=\(String(ho, radix: 16))\n"

        let esito2: Int = foto.luce.withUnsafeBufferPointer { py in
            foto.colori.withUnsafeBufferPointer { pc in
                tinta2.spia(y: py.baseAddress!, rigaY: foto.rigaY, u: pc.baseAddress!, v: pc.baseAddress! + 1, rigaUV: foto.rigaUV, passoUV: 2, w: w, h: h, sx: sx, sy: sy, l: l, zoneFuori: &zoneFuori2, oggetto: &oggetto2, misure: &misure2)
            }
        }
        var stesso = esito2 == esito && misure2 == misure
        if stesso {
            for k in 0..<n where zoneFuori2[k] != zoneFuori[k] || oggetto2[k] != oggetto[k] {
                stesso = false
                break
            }
        }
        if !stesso {
            riga += "DIVERSO spia dalla memoria della fotocamera, caso \(idx) grandezza \(l)\n"
            diversi += 1
        }
    }
}

func tempo(_ larga: Int, _ alta: Int, _ quanti: Int, _ giri: Int) {
    let d = Disegno()
    var ys = [[UInt8]](), us = [[UInt8]](), vs = [[UInt8]]()
    var xs = [Float](), zs = [Float]()
    for i in 0..<quanti {
        d.genera(i, larga, alta)
        ys.append(d.y)
        us.append(d.u)
        vs.append(d.v)
        xs.append(d.sx)
        zs.append(d.sy)
    }
    let tinta = Tinta()
    tinta.limite = 0
    var peggio: UInt64 = 0, somma: UInt64 = 0
    var trovati = 0
    for g in -1..<giri {
        for i in 0..<quanti {
            let t0 = DispatchTime.now().uptimeNanoseconds
            let ok = tinta.cerca(ys[i], us[i], vs[i], larga, alta, xs[i], zs[i])
            let dt = DispatchTime.now().uptimeNanoseconds - t0
            if g < 0 { continue }
            somma += dt
            if dt > peggio { peggio = dt }
            if g == 0 && ok { trovati += 1 }
        }
    }
    print(String(format: "Swift %dx%d: %.3f ms per immagine in media, %.3f la peggiore (%d immagini, %d giri, trovati %d)", larga, alta, Double(somma) / 1e6 / Double(quanti * giri), Double(peggio) / 1e6, quanti, giri, trovati))
}

if CommandLine.arguments.count > 1 && CommandLine.arguments[1] == "tempo" {
    tempo(640, 480, 110, 10)
    tempo(1280, 960, 36, 5)
    tempo(1920, 1440, 12, 5)
} else {
    let tinta = Tinta()
    let tinta2 = Tinta()
    let d = Disegno()
    var idx = 0
    var riga = ""
    for t in TAVOLA {
        for _ in 0..<t[2] {
            d.genera(idx, t[0], t[1])
            riga = ""
            caso(tinta, tinta2, d, idx, &riga)
            print(riga, terminator: "")
            idx += 1
        }
    }
    print("casi \(idx)")
    if diversi > 0 {
        FileHandle.standardError.write("Tinta.swift: \(diversi) risultati diversi tra le tabelle e la memoria della fotocamera\n".data(using: .utf8)!)
        exit(1)
    }
}
