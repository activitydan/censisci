package it.rilievo.app;

import java.util.Arrays;

/**
 * Capisce su quale superficie sta un punto guardando la profondità tutto attorno, non solo sotto il punto.
 *
 * Ai bordi di un oggetto la profondità che dà il telefono è sfumata: tra il cartello e quello che gli sta dietro
 * c'è una fascia di valori di mezzo, e un punto messo lì non sta né sull'uno né sull'altro. Chi misura un oggetto,
 * però, i punti li mette proprio sui bordi. Qui si cerca, in una griglia di nodi attorno al punto, la superficie
 * più vicina al telefono: se è piana, ben rappresentata e arriva fino al punto, e il punto cade nella fascia sfumata,
 * il punto va portato su quella superficie, prolungata fin lì. Un punto che sta pulito su un'altra superficie
 * (il muro dietro, appena oltre il bordo) resta dov'è.
 *
 * I conti si fanno sull'inverso della profondità: per una superficie piana cambia in modo regolare da un nodo
 * all'altro, anche quando è vista molto di sbieco. Così un pavimento che si allontana non viene preso per un bordo.
 *
 * Non usa niente di Android: si prova sul computer.
 */
final class Bordo {

    /** Nodi per lato della griglia letta attorno al punto. Il punto è il nodo di mezzo. */
    static final int LATO = 11;
    static final int NODI = LATO * LATO;
    private static final int MEZZO = LATO / 2;

    /** Il punto non ha attorno una superficie leggibile. */
    static final int NIENTE = 0;
    /** Il punto sta già sulla superficie trovata: di quella si può usare l'orientamento. */
    static final int SOPRA = 1;
    /** Il punto è nella fascia sfumata o appena fuori: va portato sulla superficie trovata. */
    static final int ACCANTO = 2;

    /** Scarto, in proporzione, entro cui un nodo appartiene alla superficie. */
    private static final float STESSA = 0.04f;
    /** Di quanto il punto dev'essere più lontano della superficie perché lo si sposti: in proporzione e in metri. */
    private static final float STACCO = 0.06f;
    private static final float STACCO_METRI = 0.05f;
    /** La superficie deve avere almeno tanti nodi. */
    private static final int MINIMO = 12;
    /** Una superficie con tanti nodi, un quinto della griglia, è una superficie vera: un punto che ci sta sopra non è su un bordo. */
    private static final int PARECCHI = NODI / 5;
    /** Perché se ne usi l'orientamento ne servono di più: metà della griglia. */
    private static final int TANTI = NODI / 2;
    /** La superficie deve arrivare almeno a tanti nodi dal punto. */
    private static final int VICINANZA = 3;
    /** Freno sulla pendenza quando i nodi stanno quasi in fila: da una fila sola la pendenza di traverso non si ricava. */
    private static final float FRENO = 0.02f;

    private final float[] ordinati = new float[NODI];
    private final boolean[] dentro = new boolean[NODI];
    /** Quanti nodi ha la superficie trovata dall'ultima chiamata. */
    int nodi;

    /**
     * @param inversi NODI valori per righe: l'inverso della profondità (1/metri) nei nodi; 0 dove non si sa
     * @param centro  l'inverso della profondità del punto; 0 se lì non c'è niente, o è troppo lontano
     * @param piano   esce la superficie: a, b, c con inverso(i, j) = a·i + b·j + c, dove i e j sono colonne e righe contate dal centro
     * @return NIENTE, SOPRA o ACCANTO
     */
    int guarda(float[] inversi, float centro, float[] piano) {
        nodi = 0;
        // Prima la superficie su cui sta il punto: si parte dai nodi che hanno la sua stessa profondità
        if (centro > 0f) {
            int semi = 0;
            for (int k = 0; k < NODI; k++) {
                dentro[k] = inversi[k] > 0f && Math.abs(inversi[k] - centro) <= STESSA * centro;
                if (dentro[k]) semi++;
            }
            if (semi >= 6 && cresci(inversi, piano) && nodi >= PARECCHI && Math.abs(centro - piano[2]) <= STESSA * piano[2]) {
                return nodi >= TANTI ? SOPRA : NIENTE;
            }
        }
        // Il punto non sta pulito su niente: si cerca la superficie più vicina al telefono.
        // Si parte da pochi nodi, i più vicini (l'inverso più grande): pochi, perché tra loro non finiscano quelli sfumati
        int validi = 0;
        for (int k = 0; k < NODI; k++) if (inversi[k] > 0f) ordinati[validi++] = inversi[k];
        if (validi < MINIMO) return NIENTE;
        Arrays.sort(ordinati, 0, validi);
        float soglia = ordinati[validi - Math.max(MINIMO, validi / 10)];
        int semi = 0;
        for (int k = 0; k < NODI; k++) {
            dentro[k] = inversi[k] > 0f && inversi[k] >= soglia && semi < MINIMO * 2;
            if (dentro[k]) semi++;
        }
        if (!cresci(inversi, piano) || nodi < MINIMO) return NIENTE;
        float qui = piano[2];

        if (centro > 0f && Math.abs(centro - qui) <= STESSA * qui) return nodi >= TANTI ? SOPRA : NIENTE;
        // Se il punto le sta davanti, o dietro di poco, si lascia dov'è
        if (centro >= qui * (1f - STACCO)) return NIENTE;
        if (centro > 0f && 1f / centro - 1f / qui < STACCO_METRI) return NIENTE;
        // La superficie deve arrivare fino al punto, o quasi
        int vicino = LATO;
        for (int k = 0; k < NODI; k++) {
            if (!dentro[k]) continue;
            int lontano = Math.max(Math.abs(k % LATO - MEZZO), Math.abs(k / LATO - MEZZO));
            if (lontano < vicino) vicino = lontano;
        }
        return vicino <= VICINANZA ? ACCANTO : NIENTE;
    }

    /**
     * Dai nodi segnati in `dentro` ricava la superficie, poi la allarga a tutti i nodi che le stanno sopra e la ricalcola,
     * finché non cambia più. Lascia in `dentro` i nodi della superficie e in `nodi` quanti sono.
     */
    private boolean cresci(float[] inversi, float[] piano) {
        nodi = 0;
        if (!adatta(inversi, piano)) return false;
        int prima = -1;
        for (int giro = 0; giro < 8; giro++) {
            int quanti = 0;
            for (int k = 0; k < NODI; k++) {
                float atteso = piano[0] * (k % LATO - MEZZO) + piano[1] * (k / LATO - MEZZO) + piano[2];
                dentro[k] = inversi[k] > 0f && atteso > 0f && Math.abs(inversi[k] - atteso) <= STESSA * atteso;
                if (dentro[k]) quanti++;
            }
            if (quanti < 3 || !adatta(inversi, piano)) return false;
            nodi = quanti;
            if (quanti == prima) break;
            prima = quanti;
        }
        return piano[2] > 0f && !Float.isNaN(piano[0]) && !Float.isNaN(piano[1]);
    }

    /** La superficie che passa meglio per i nodi segnati in `dentro`. */
    private boolean adatta(float[] inversi, float[] piano) {
        int n = 0;
        double mi = 0;
        double mj = 0;
        double mw = 0;
        for (int k = 0; k < NODI; k++) {
            if (!dentro[k]) continue;
            n++;
            mi += k % LATO - MEZZO;
            mj += k / LATO - MEZZO;
            mw += inversi[k];
        }
        if (n < 3) return false;
        mi /= n;
        mj /= n;
        mw /= n;
        double sii = 0;
        double sij = 0;
        double sjj = 0;
        double siw = 0;
        double sjw = 0;
        for (int k = 0; k < NODI; k++) {
            if (!dentro[k]) continue;
            double i = k % LATO - MEZZO - mi;
            double j = k / LATO - MEZZO - mj;
            double w = inversi[k] - mw;
            sii += i * i;
            sij += i * j;
            sjj += j * j;
            siw += i * w;
            sjw += j * w;
        }
        sii += FRENO * n;
        sjj += FRENO * n;
        double det = sii * sjj - sij * sij;
        if (!(det > 1e-9)) return false;
        double a = (siw * sjj - sjw * sij) / det;
        double b = (sjw * sii - siw * sij) / det;
        piano[0] = (float) a;
        piano[1] = (float) b;
        piano[2] = (float) (mw - a * mi - b * mj);
        return true;
    }

    /**
     * Com'è girata la superficie trovata da `guarda`, nello spazio.
     *
     * @param piano  la superficie, come esce da `guarda`
     * @param mira   linea di mira del punto, lunga uno
     * @param destra linea di mira del nodo due colonne più a destra
     * @param sotto  linea di mira del nodo due righe più sotto
     * @param avanti verso dove guarda la fotocamera, lungo uno: la profondità è misurata lungo questa direzione
     * @param fuori  esce la normale, lunga uno, rivolta verso il telefono
     * @return falso se non si ricava
     */
    static boolean normale(float[] piano, float[] mira, float[] destra, float[] sotto, float[] avanti, float[] fuori) {
        float w0 = piano[2];
        float w1 = piano[2] + 2f * piano[0];
        float w2 = piano[2] + 2f * piano[1];
        if (!(w0 > 0f) || !(w1 > 0f) || !(w2 > 0f)) return false;
        float c0 = mira[0] * avanti[0] + mira[1] * avanti[1] + mira[2] * avanti[2];
        float c1 = destra[0] * avanti[0] + destra[1] * avanti[1] + destra[2] * avanti[2];
        float c2 = sotto[0] * avanti[0] + sotto[1] * avanti[1] + sotto[2] * avanti[2];
        if (!(c0 > 0.2f) || !(c1 > 0.2f) || !(c2 > 0.2f)) return false;
        // Tre punti della superficie, contati dal telefono
        float d0 = 1f / (w0 * c0);
        float d1 = 1f / (w1 * c1);
        float d2 = 1f / (w2 * c2);
        float ux = destra[0] * d1 - mira[0] * d0;
        float uy = destra[1] * d1 - mira[1] * d0;
        float uz = destra[2] * d1 - mira[2] * d0;
        float vx = sotto[0] * d2 - mira[0] * d0;
        float vy = sotto[1] * d2 - mira[1] * d0;
        float vz = sotto[2] * d2 - mira[2] * d0;
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float lunga = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(lunga > 1e-9f)) return false;
        // Verso il telefono: contro la linea di mira
        if (nx * mira[0] + ny * mira[1] + nz * mira[2] > 0f) lunga = -lunga;
        fuori[0] = nx / lunga;
        fuori[1] = ny / lunga;
        fuori[2] = nz / lunga;
        return !Float.isNaN(fuori[0]) && !Float.isNaN(fuori[1]) && !Float.isNaN(fuori[2]);
    }

    /**
     * Rotazione che porta l'asse Y sulla normale data: è l'orientamento di una superficie, come lo scrive il telefono.
     *
     * @param normale lunga uno
     * @param fuori   escono x, y, z, w
     */
    static void quaternione(float[] normale, float[] fuori) {
        float w = 1f + normale[1];
        if (!(w > 1e-5f)) {
            // La normale guarda in giù: mezzo giro attorno all'asse X
            fuori[0] = 1f;
            fuori[1] = 0f;
            fuori[2] = 0f;
            fuori[3] = 0f;
            return;
        }
        float x = normale[2];
        float z = -normale[0];
        float lungo = (float) Math.sqrt(x * x + z * z + w * w);
        fuori[0] = x / lungo;
        fuori[1] = 0f;
        fuori[2] = z / lungo;
        fuori[3] = w / lungo;
    }

    /** Distanza lungo la linea di mira di un punto che ha quell'inverso di profondità. */
    static float distanza(float inverso, float[] mira, float[] avanti) {
        float coseno = mira[0] * avanti[0] + mira[1] * avanti[1] + mira[2] * avanti[2];
        if (!(inverso > 0f) || !(coseno > 0.2f)) return 0f;
        return 1f / (inverso * coseno);
    }

    /** L'inverso della profondità di un punto a quella distanza lungo la linea di mira. */
    static float inverso(float distanza, float[] mira, float[] avanti) {
        float coseno = mira[0] * avanti[0] + mira[1] * avanti[1] + mira[2] * avanti[2];
        if (!(distanza > 0f) || !(coseno > 0.2f)) return 0f;
        return 1f / (distanza * coseno);
    }
}
