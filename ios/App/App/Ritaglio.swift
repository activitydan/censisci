import Foundation

/** Taglio di un segmento su un rettangolo dello schermo. Non usa niente di Android: si prova sul computer. */
final class Ritaglio {

    private init() {}

    /**
     * Tiene del segmento (ax, ay)–(bx, by) solo il tratto dentro il rettangolo e lo scrive in `fuori` come ax, ay, bx, by.
     * Falso se dentro non ne resta niente: in quel caso `fuori` non viene toccato.
     */
    static func segmento(_ ax: Float, _ ay: Float, _ bx: Float, _ by: Float, _ sinistra: Float, _ alto: Float, _ destra: Float, _ basso: Float, _ fuori: inout [Float]) -> Bool {
        let dx = bx - ax
        let dy = by - ay
        // Un valore che non è un numero non si confronta con niente: meglio dire subito che non c'è niente da disegnare
        if dx != dx || dy != dy { return false }
        var da: Float = 0
        var a: Float = 1
        // Per ogni lato: `verso` dice se il segmento va verso fuori, `dentro` di quanto il primo estremo è dentro
        for lato in 0..<4 {
            let verso: Float = lato == 0 ? -dx : lato == 1 ? dx : lato == 2 ? -dy : dy
            let dentro: Float = lato == 0 ? ax - sinistra : lato == 1 ? destra - ax : lato == 2 ? ay - alto : basso - ay
            if verso == 0 {
                // Parallelo a questo lato: o sta tutto dalla parte buona, o non si vede
                if dentro < 0 { return false }
            } else {
                let t = dentro / verso
                if verso < 0 {
                    if t > a { return false }
                    if t > da { da = t }
                } else {
                    if t < da { return false }
                    if t < a { a = t }
                }
            }
        }
        fuori[0] = ax + da * dx
        fuori[1] = ay + da * dy
        fuori[2] = ax + a * dx
        fuori[3] = ay + a * dy
        return true
    }
}
