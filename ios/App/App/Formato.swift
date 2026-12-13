import Foundation

/**
 * Formato dello scatto: quanta parte dell'immagine finisce nella foto.
 * I nomi sono gli stessi che usa la pagina (`src/lib/formato-scatto.ts`). Non usa niente di Android: si prova sul computer.
 */
final class Formato {

    /** Come li scambia la pagina. L'ultimo è tutto quello che si vede. */
    static let NOMI: [String] = ["3:4", "9:16", "1:1", "intero"]
    /** Come si leggono nel menu. */
    static let ETICHETTE: [String] = ["3:4", "9:16", "1:1", "Intero"]
    /** Lato lungo diviso lato corto; zero per l'immagine intera. */
    private static let RAPPORTI: [Float] = [4 / 3, 16 / 9, 1, 0]
    static let INTERO = 3

    private init() {}

    /** Il formato con quel nome; l'immagine intera se il nome manca o non si riconosce. */
    static func daNome(_ nome: String?) -> Int {
        guard let nome = nome else { return INTERO }
        // Uguali carattere per carattere, come `equals`: senza le equivalenze tra lettere accentate di Swift
        for i in 0..<NOMI.count where NOMI[i].utf16.elementsEqual(nome.utf16) { return i }
        return INTERO
    }

    /**
     * Riquadro della foto dentro un'immagine larga `w` e alta `h`: al centro, largo quanto il lato corto.
     * Scrive in `fuori` sinistra, alto, larghezza, altezza. Un formato più lungo dell'immagine dà l'immagine intera.
     * I due margini opposti sono sempre uguali, così il centro della foto è il centro dell'immagine.
     */
    static func riquadro(_ quale: Int, _ w: Int, _ h: Int, _ fuori: inout [Int]) {
        let rapporto: Float = quale >= 0 && quale < RAPPORTI.count ? RAPPORTI[quale] : 0
        var larga = w
        var alta = h
        if rapporto > 0 {
            if h >= w { alta = min(h, arrotonda(Float(w) * rapporto)) }
            else { larga = min(w, arrotonda(Float(h) * rapporto)) }
        }
        if ((w - larga) & 1) == 1 && larga > 1 { larga -= 1 }
        if ((h - alta) & 1) == 1 && alta > 1 { alta -= 1 }
        fuori[0] = (w - larga) / 2
        fuori[1] = (h - alta) / 2
        fuori[2] = larga
        fuori[3] = alta
    }

    /** L'intero più vicino, col mezzo verso l'alto, come `Math.round` di Java: zero per un non numero, fermo ai limiti dei 32 bit. */
    private static func arrotonda(_ v: Float) -> Int {
        let r = (Double(v) + 0.5).rounded(.down)
        if r != r { return 0 }
        if r >= 2147483647.0 { return 2147483647 }
        if r <= -2147483648.0 { return -2147483648 }
        return Int(r)
    }
}
