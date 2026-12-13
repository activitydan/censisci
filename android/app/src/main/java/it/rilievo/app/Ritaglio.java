package it.rilievo.app;

/** Taglio di un segmento su un rettangolo dello schermo. Non usa niente di Android: si prova sul computer. */
final class Ritaglio {

    private Ritaglio() {}

    /**
     * Tiene del segmento (ax, ay)–(bx, by) solo il tratto dentro il rettangolo e lo scrive in `fuori` come ax, ay, bx, by.
     * Falso se dentro non ne resta niente: in quel caso `fuori` non viene toccato.
     */
    static boolean segmento(float ax, float ay, float bx, float by, float sinistra, float alto, float destra, float basso, float[] fuori) {
        float dx = bx - ax;
        float dy = by - ay;
        // Un valore che non è un numero non si confronta con niente: meglio dire subito che non c'è niente da disegnare
        if (dx != dx || dy != dy) return false;
        float da = 0f;
        float a = 1f;
        // Per ogni lato: `verso` dice se il segmento va verso fuori, `dentro` di quanto il primo estremo è dentro
        for (int lato = 0; lato < 4; lato++) {
            float verso = lato == 0 ? -dx : lato == 1 ? dx : lato == 2 ? -dy : dy;
            float dentro = lato == 0 ? ax - sinistra : lato == 1 ? destra - ax : lato == 2 ? ay - alto : basso - ay;
            if (verso == 0f) {
                // Parallelo a questo lato: o sta tutto dalla parte buona, o non si vede
                if (dentro < 0f) return false;
            } else {
                float t = dentro / verso;
                if (verso < 0f) {
                    if (t > a) return false;
                    if (t > da) da = t;
                } else {
                    if (t < da) return false;
                    if (t < a) a = t;
                }
            }
        }
        fuori[0] = ax + da * dx;
        fuori[1] = ay + da * dy;
        fuori[2] = ax + a * dx;
        fuori[3] = ay + a * dy;
        return true;
    }
}
