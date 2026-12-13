package it.rilievo.app;

/**
 * Conti del mirino che non dipendono dal telefono: la linea di mira di un punto dello schermo
 * e il cerchio disteso sulla superficie che gli sta sotto.
 */
final class Mira {

    private Mira() {
    }

    /**
     * Direzione, nello spazio, della linea che parte dal telefono e passa per il punto dello schermo (x, y).
     * È l'inverso esatto del conto che porta un punto dello spazio sullo schermo: un punto preso su questa linea
     * torna a cadere su (x, y). Il punto che il telefono restituisce quando gli si chiede cosa c'è sotto (x, y),
     * invece, può cadere qualche pixel più in là.
     *
     * @param vista      matrice di vista, 16 valori per colonne
     * @param proiezione matrice di proiezione in prospettiva, 16 valori per colonne
     * @param fuori      tre valori: la direzione, lunga uno
     * @return falso se le matrici non sono quelle di una fotocamera in prospettiva
     */
    static boolean direzione(float[] vista, float[] proiezione, float x, float y, float larghezza, float altezza, float[] fuori) {
        if (!(larghezza > 0f) || !(altezza > 0f)) return false;
        // Una proiezione in prospettiva non sposta l'occhio: questi tre valori sono zero
        if (Math.abs(proiezione[12]) > 1e-6f || Math.abs(proiezione[13]) > 1e-6f || Math.abs(proiezione[15]) > 1e-6f) return false;
        double nx = 2.0 * x / larghezza - 1.0;
        double ny = 1.0 - 2.0 * y / altezza;

        // Davanti alla fotocamera la linea è (a, b, -1): a e b sono le due incognite di due equazioni
        double m00 = proiezione[0] - nx * proiezione[3];
        double m01 = proiezione[4] - nx * proiezione[7];
        double m10 = proiezione[1] - ny * proiezione[3];
        double m11 = proiezione[5] - ny * proiezione[7];
        double t0 = proiezione[8] - nx * proiezione[11];
        double t1 = proiezione[9] - ny * proiezione[11];
        double det = m00 * m11 - m01 * m10;
        if (!(Math.abs(det) > 1e-9)) return false;
        double a = (t0 * m11 - m01 * t1) / det;
        double b = (m00 * t1 - t0 * m10) / det;
        // La linea deve andare in avanti: sul punto a distanza uno il quarto valore dev'essere positivo
        if (!(proiezione[3] * a + proiezione[7] * b - proiezione[11] > 0.0)) return false;

        // Dalla fotocamera al mondo: la rotazione della vista, al contrario
        double dx = vista[0] * a + vista[1] * b - vista[2];
        double dy = vista[4] * a + vista[5] * b - vista[6];
        double dz = vista[8] * a + vista[9] * b - vista[10];
        double lunga = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(lunga > 1e-9)) return false;
        fuori[0] = (float) (dx / lunga);
        fuori[1] = (float) (dy / lunga);
        fuori[2] = (float) (dz / lunga);
        return !Float.isNaN(fuori[0]) && !Float.isNaN(fuori[1]) && !Float.isNaN(fuori[2]);
    }

    /**
     * Distanza, lungo la linea di mira, del punto in cui la linea incontra la superficie trovata dal telefono.
     * La superficie è quella che passa per il punto restituito dal telefono, con la sua normale; se la normale
     * non è affidabile (superficie vista di taglio, o stima della profondità), si tiene la distanza del punto.
     *
     * @param versoPunto dal telefono al punto restituito, tre valori
     * @param normale    normale della superficie in quel punto
     * @param mira       direzione della linea di mira, lunga uno
     * @param piano      vero se la superficie è un piano riconosciuto: allora la normale è buona
     * @return la distanza, oppure un valore non positivo se la linea non va verso il punto
     */
    static float distanza(float[] versoPunto, float[] normale, float[] mira, boolean piano) {
        float lungo = versoPunto[0] * mira[0] + versoPunto[1] * mira[1] + versoPunto[2] * mira[2];
        if (!(lungo > 0f)) return lungo;
        float incidenza = mira[0] * normale[0] + mira[1] * normale[1] + mira[2] * normale[2];
        float sulPiano = (versoPunto[0] * normale[0] + versoPunto[1] * normale[1] + versoPunto[2] * normale[2]) / incidenza;
        float scarto = Math.abs(sulPiano - lungo);
        if (piano) {
            // Su un piano vale l'incontro esatto, salvo di taglio, dove un niente lo porta lontanissimo
            if (Math.abs(incidenza) > 0.05f && sulPiano > 0f && scarto <= Math.max(0.05f, 0.25f * lungo)) return sulPiano;
        } else if (Math.abs(incidenza) >= 0.3f && sulPiano > 0f && scarto <= Math.max(0.01f, 0.03f * lungo)) {
            return sulPiano;
        }
        return lungo;
    }

    /**
     * Punti di un cerchio disteso su una superficie: centro, normale e raggio.
     *
     * @param fuori tre valori per ogni punto
     */
    static void cerchio(float[] centro, float[] normale, float raggio, int lati, float[] fuori) {
        // Due direzioni sulla superficie, ad angolo retto tra loro e con la normale
        float ax = Math.abs(normale[1]) < 0.9f ? 0f : 1f;
        float ay = Math.abs(normale[1]) < 0.9f ? 1f : 0f;
        float ux = normale[1] * 0f - normale[2] * ay;
        float uy = normale[2] * ax - normale[0] * 0f;
        float uz = normale[0] * ay - normale[1] * ax;
        float lunga = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= lunga;
        uy /= lunga;
        uz /= lunga;
        float vx = normale[1] * uz - normale[2] * uy;
        float vy = normale[2] * ux - normale[0] * uz;
        float vz = normale[0] * uy - normale[1] * ux;
        for (int i = 0; i < lati; i++) {
            double angolo = Math.PI * 2 * i / lati;
            float c = (float) (raggio * Math.cos(angolo));
            float s = (float) (raggio * Math.sin(angolo));
            fuori[i * 3] = centro[0] + ux * c + vx * s;
            fuori[i * 3 + 1] = centro[1] + uy * c + vy * s;
            fuori[i * 3 + 2] = centro[2] + uz * c + vz * s;
        }
    }

    /** Sposta i punti (coppie x, y) in modo che il loro centro cada su (cx, cy). */
    static void centra(float[] punti, float cx, float cy) {
        int quanti = punti.length / 2;
        if (quanti == 0) return;
        float mx = 0f;
        float my = 0f;
        for (int i = 0; i < quanti; i++) {
            mx += punti[i * 2];
            my += punti[i * 2 + 1];
        }
        float dx = cx - mx / quanti;
        float dy = cy - my / quanti;
        for (int i = 0; i < quanti; i++) {
            punti[i * 2] += dx;
            punti[i * 2 + 1] += dy;
        }
    }

    /**
     * Normale della superficie sotto il mirino, addolcita nel tempo. Quella che dà il telefono trema da un fotogramma
     * all'altro, soprattutto con poca luce, e ogni tanto ne arriva una del tutto storta: disegnato con quella,
     * il cerchio del mirino si schiaccia e si raddrizza di continuo.
     */
    static final class Liscio {

        /** Millisecondi in cui la normale mostrata recupera circa due terzi della distanza da quella nuova. */
        private static final double TEMPO = 140.0;
        /** Dopo una pausa così lunga non c'è più niente da addolcire: si riparte dalla normale nuova. */
        private static final long PAUSA = 400;
        /** Coseno di 25 gradi: oltre, la normale nuova è un salto. */
        private static final float SALTO = 0.906f;
        /** Un salto vale solo se dura: un fotogramma storto, o due, non contano. */
        private static final int CONFERME = 3;

        final float[] n = new float[3];
        private boolean pronto;
        private long quando;
        private int salti;

        void azzera() {
            pronto = false;
            salti = 0;
        }

        void passa(float[] nuova, long adesso) {
            float nx = nuova[0];
            float ny = nuova[1];
            float nz = nuova[2];
            if (Float.isNaN(nx) || Float.isNaN(ny) || Float.isNaN(nz)) return;
            if (!pronto || adesso - quando > PAUSA || adesso < quando) {
                n[0] = nx;
                n[1] = ny;
                n[2] = nz;
                pronto = true;
                salti = 0;
                quando = adesso;
                return;
            }
            float accordo = n[0] * nx + n[1] * ny + n[2] * nz;
            // Il cerchio è lo stesso da una parte e dall'altra della superficie
            if (accordo < 0f) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                accordo = -accordo;
            }
            float peso = (float) (1.0 - Math.exp(-(adesso - quando) / TEMPO));
            quando = adesso;
            if (accordo < SALTO) {
                if (salti < CONFERME) salti++;
                if (salti < CONFERME) return;
            } else {
                salti = 0;
            }
            float x = n[0] + (nx - n[0]) * peso;
            float y = n[1] + (ny - n[1]) * peso;
            float z = n[2] + (nz - n[2]) * peso;
            float lunga = (float) Math.sqrt(x * x + y * y + z * z);
            if (!(lunga > 1e-4f)) return;
            n[0] = x / lunga;
            n[1] = y / lunga;
            n[2] = z / lunga;
        }
    }
}
