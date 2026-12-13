package it.rilievo.app;

/**
 * Formato dello scatto: quanta parte dell'immagine finisce nella foto.
 * I nomi sono gli stessi che usa la pagina (`src/lib/formato-scatto.ts`). Non usa niente di Android: si prova sul computer.
 */
final class Formato {

    /** Come li scambia la pagina. L'ultimo è tutto quello che si vede. */
    static final String[] NOMI = { "3:4", "9:16", "1:1", "intero" };
    /** Come si leggono nel menu. */
    static final String[] ETICHETTE = { "3:4", "9:16", "1:1", "Intero" };
    /** Lato lungo diviso lato corto; zero per l'immagine intera. */
    private static final float[] RAPPORTI = { 4f / 3f, 16f / 9f, 1f, 0f };
    static final int INTERO = 3;

    private Formato() {}

    /** Il formato con quel nome; l'immagine intera se il nome manca o non si riconosce. */
    static int daNome(String nome) {
        for (int i = 0; i < NOMI.length; i++) if (NOMI[i].equals(nome)) return i;
        return INTERO;
    }

    /**
     * Riquadro della foto dentro un'immagine larga `w` e alta `h`: al centro, largo quanto il lato corto.
     * Scrive in `fuori` sinistra, alto, larghezza, altezza. Un formato più lungo dell'immagine dà l'immagine intera.
     * I due margini opposti sono sempre uguali, così il centro della foto è il centro dell'immagine.
     */
    static void riquadro(int quale, int w, int h, int[] fuori) {
        float rapporto = quale >= 0 && quale < RAPPORTI.length ? RAPPORTI[quale] : 0f;
        int larga = w;
        int alta = h;
        if (rapporto > 0f) {
            if (h >= w) alta = Math.min(h, Math.round(w * rapporto));
            else larga = Math.min(w, Math.round(h * rapporto));
        }
        if (((w - larga) & 1) == 1 && larga > 1) larga--;
        if (((h - alta) & 1) == 1 && alta > 1) alta--;
        fuori[0] = (w - larga) / 2;
        fuori[1] = (h - alta) / 2;
        fuori[2] = larga;
        fuori[3] = alta;
    }
}
