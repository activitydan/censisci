package it.rilievo.app;

/**
 * La superficie di un oggetto ricavata da tutti i punti che gli stanno sopra, e le sue misure.
 * Il mirino da solo guarda un punto: se cade su una scritta lucida, su un riflesso o sul bordo, la distanza letta lì
 * è sbagliata, e con lei tutte le misure. Qui si prendono tutti i punti dentro la sagoma dell'oggetto, si scartano
 * quelli che non stanno con gli altri e si cerca il piano che passa in mezzo a quelli rimasti.
 */
final class Piano {

    private Piano() {}

    /** Quanti punti servono, come minimo, per fidarsi del piano. */
    static final int MINIMO = 10;

    /** Non c'è niente di cui fidarsi: i punti sono pochi o stanno a distanze troppo diverse. */
    static final int NIENTE = 0;
    /** Si sa solo quanto è lontano l'oggetto: il piano si prende in piedi, di fronte a chi guarda. */
    static final int DISTANZA = 1;
    /** Si sa quanto è lontano e come è girato di lato; lo si prende in piedi, come sta quasi sempre un cartello. */
    static final int IN_PIEDI = 2;
    /** Si conosce tutto il piano, com'è girato e com'è inclinato. */
    static final int PIENO = 3;

    /** Quanto può sbagliare l'inclinazione ricavata dai punti perché la si usi: circa quattro gradi. */
    private static final float DUBBIO = 0.07f;

    /**
     * Il piano che passa in mezzo ai punti, dopo aver scartato quelli che ne stanno lontani.
     * L'inclinazione ricavata dai punti vale solo se l'oggetto è largo rispetto a quanto trema la profondità: di un
     * cartello stretto e lontano si conosce bene la distanza, non come è girato. Per questo la risposta dice fin dove
     * ci si può fidare.
     *
     * @param punti    i punti nello spazio: x, y, z uno dopo l'altro
     * @param quanti   quanti sono
     * @param occhio   da dove si guarda: la normale esce rivolta lì
     * @param centro   esce un punto del piano, in mezzo ai punti buoni
     * @param normale  esce la normale, lunga uno
     * @param lavoro   spazio di lavoro, lungo almeno quanto i punti
     * @return {@link #NIENTE}, {@link #DISTANZA}, {@link #IN_PIEDI} oppure {@link #PIENO}
     */
    static int adatta(float[] punti, int quanti, float[] occhio, float[] centro, float[] normale, float[] lavoro) {
        if (quanti < MINIMO) return NIENTE;
        boolean[] vicino = new boolean[quanti];
        boolean[] buono = new boolean[quanti];
        // Per cominciare si tengono i punti che stanno alla distanza di mezzo e quelli che le si attaccano senza
        // salti: lo sfondo visto oltre il bordo sta più in là di un salto netto, e farebbe girare il piano di taglio.
        // Non si taglia a una distanza fissa, perché un cartello visto di sbieco ha un capo ben più lontano dell'altro
        for (int i = 0; i < quanti; i++) lavoro[i] = lunga(punti[i * 3] - occhio[0], punti[i * 3 + 1] - occhio[1], punti[i * 3 + 2] - occhio[2]);
        float[] ordinati = java.util.Arrays.copyOf(lavoro, quanti);
        java.util.Arrays.sort(ordinati);
        int da = quanti / 2, a = quanti / 2;
        while (da > 0 && ordinati[da] - ordinati[da - 1] <= Math.max(0.07f * ordinati[da], 0.08f)) da--;
        while (a < quanti - 1 && ordinati[a + 1] - ordinati[a] <= Math.max(0.07f * ordinati[a], 0.08f)) a++;
        float minima = ordinati[da], massima = ordinati[a];
        int vicini = 0;
        double mx = 0, my = 0, mz = 0;
        for (int i = 0; i < quanti; i++) {
            vicino[i] = lavoro[i] >= minima && lavoro[i] <= massima;
            buono[i] = vicino[i];
            if (!vicino[i]) continue;
            vicini++;
            mx += punti[i * 3];
            my += punti[i * 3 + 1];
            mz += punti[i * 3 + 2];
        }
        // Se nemmeno metà dei punti sta alla stessa distanza, lì dentro non c'è un oggetto solo
        if (vicini < MINIMO || vicini * 2 < quanti) return NIENTE;
        float[] mezzo = { (float) (mx / vicini), (float) (my / vicini), (float) (mz / vicini) };
        float lontano = lunga(mezzo[0] - occhio[0], mezzo[1] - occhio[1], mezzo[2] - occhio[2]);
        if (!(lontano > 0.05f)) return NIENTE;
        float[] mira = { (mezzo[0] - occhio[0]) / lontano, (mezzo[1] - occhio[1]) / lontano, (mezzo[2] - occhio[2]) / lontano };

        int buoni = vicini;
        boolean piano = true;
        boolean pieno = false;
        float[] pn = new float[3], pc = new float[3];
        for (int giro = 0; giro < 3 && piano; giro++) {
            piano = minimiQuadrati(punti, quanti, buono, centro, normale);
            if (!piano) break;
            // Quanto dista ogni punto dal piano; la distanza di mezzo dice quanto trema la profondità
            int n = 0;
            for (int i = 0; i < quanti; i++) {
                if (buono[i]) lavoro[n++] = Math.abs(scarto(punti, i, centro, normale));
            }
            java.util.Arrays.sort(lavoro, 0, n);
            // Fuori chi sta oltre tre volte la distanza di mezzo, ma mai chi sta entro quattro millesimi della distanza
            float soglia = Math.max(3f * lavoro[n / 2], 0.004f * lontano);
            int prima = buoni;
            buoni = 0;
            for (int i = 0; i < quanti; i++) {
                buono[i] = vicino[i] && Math.abs(scarto(punti, i, centro, normale)) <= soglia;
                if (buono[i]) buoni++;
            }
            if (buoni < MINIMO) piano = false;
            else if (buoni == prima) break;
        }
        if (piano) piano = minimiQuadrati(punti, quanti, buono, centro, normale);
        if (piano) {
            // Quanto tremano i punti attorno al piano, e quanto sono sparsi di lato e in altezza
            float rx = normale[2], ry = 0f, rz = -normale[0];
            float l = lunga(rx, ry, rz);
            if (l < 0.2f) {
                rx = 1f;
                ry = 0f;
                rz = 0f;
                float d = normale[0];
                rx -= d * normale[0];
                ry -= d * normale[1];
                rz -= d * normale[2];
                l = lunga(rx, ry, rz);
            }
            rx /= l;
            ry /= l;
            rz /= l;
            float ux = normale[1] * rz - normale[2] * ry;
            float uy = normale[2] * rx - normale[0] * rz;
            float uz = normale[0] * ry - normale[1] * rx;
            double trema = 0, largo = 0, alto = 0;
            for (int i = 0; i < quanti; i++) {
                if (!buono[i]) continue;
                float x = punti[i * 3] - centro[0], y = punti[i * 3 + 1] - centro[1], z = punti[i * 3 + 2] - centro[2];
                float s = x * normale[0] + y * normale[1] + z * normale[2];
                float r = x * rx + y * ry + z * rz;
                float u = x * ux + y * uy + z * uz;
                trema += s * s;
                largo += r * r;
                alto += u * u;
            }
            float t = (float) Math.sqrt(trema / buoni);
            float stretto = (float) Math.sqrt(Math.min(largo, alto) / buoni);
            float verso = -(mira[0] * normale[0] + mira[1] * normale[1] + mira[2] * normale[2]);
            if (verso < 0f) {
                normale[0] = -normale[0];
                normale[1] = -normale[1];
                normale[2] = -normale[2];
                verso = -verso;
            }
            // Vale tutto il piano se trema poco, non è visto di taglio e l'oggetto è abbastanza largo nei due versi
            pieno = t <= Math.max(0.01f, 0.04f * lontano) && verso >= 0.2f && stretto > 1e-4f && t / (3f * stretto) < DUBBIO;
            // Un cartello sta quasi sempre in piedi: il piano inclinato si prende solo se lo è di oltre quindici gradi
            if (pieno && Math.abs(normale[1]) > 0.26f && t / (3f * stretto) < DUBBIO / 2f) return PIENO;
            if (pieno) {
                pn[0] = normale[0];
                pn[1] = normale[1];
                pn[2] = normale[2];
                pc[0] = centro[0];
                pc[1] = centro[1];
                pc[2] = centro[2];
            }
        }

        // Il piano in piedi: si guarda solo come i punti buoni si dispongono visti dall'alto
        if (!piano) System.arraycopy(vicino, 0, buono, 0, quanti);
        double cx = 0, cy = 0, cz = 0;
        int n = 0;
        for (int i = 0; i < quanti; i++) {
            if (!buono[i]) continue;
            cx += punti[i * 3];
            cy += punti[i * 3 + 1];
            cz += punti[i * 3 + 2];
            n++;
        }
        cx /= n;
        cy /= n;
        cz /= n;
        double xx = 0, xz = 0, zz = 0;
        for (int i = 0; i < quanti; i++) {
            if (!buono[i]) continue;
            double x = punti[i * 3] - cx, z = punti[i * 3 + 2] - cz;
            xx += x * x;
            xz += x * z;
            zz += z * z;
        }
        centro[0] = (float) cx;
        centro[1] = (float) cy;
        centro[2] = (float) cz;
        // La direzione in cui i punti sono più sparsi è la traccia del piano per terra; la normale le sta di traverso
        double meta = (xx + zz) / 2, scarto = Math.sqrt((xx - zz) * (xx - zz) / 4 + xz * xz);
        double grande = meta + scarto, piccolo = Math.max(0, meta - scarto);
        if (grande > 1e-12) {
            double angolo = 0.5 * Math.atan2(2 * xz, xx - zz);
            float nx = (float) -Math.sin(angolo), nz = (float) Math.cos(angolo);
            float t = (float) Math.sqrt(piccolo / n);
            float sparso = (float) Math.sqrt(grande / n);
            float verso = -(mira[0] * nx + mira[2] * nz);
            if (verso < 0f) {
                nx = -nx;
                nz = -nz;
                verso = -verso;
            }
            if (t <= Math.max(0.01f, 0.04f * lontano) && verso >= 0.2f && t / (3f * sparso) < DUBBIO) {
                normale[0] = nx;
                normale[1] = 0f;
                normale[2] = nz;
                return IN_PIEDI;
            }
        }
        if (pieno) {
            normale[0] = pn[0];
            normale[1] = pn[1];
            normale[2] = pn[2];
            centro[0] = pc[0];
            centro[1] = pc[1];
            centro[2] = pc[2];
            return PIENO;
        }
        inPiedi(mira, normale);
        return DISTANZA;
    }

    private static float scarto(float[] punti, int i, float[] centro, float[] normale) {
        return (punti[i * 3] - centro[0]) * normale[0] + (punti[i * 3 + 1] - centro[1]) * normale[1] + (punti[i * 3 + 2] - centro[2]) * normale[2];
    }

    private static float lunga(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** Il piano ai minimi quadrati tra i punti buoni. Falso se i punti stanno in fila o tutti nello stesso posto. */
    private static boolean minimiQuadrati(float[] punti, int quanti, boolean[] buono, float[] centro, float[] normale) {
        double cx = 0, cy = 0, cz = 0;
        int n = 0;
        for (int i = 0; i < quanti; i++) {
            if (!buono[i]) continue;
            cx += punti[i * 3];
            cy += punti[i * 3 + 1];
            cz += punti[i * 3 + 2];
            n++;
        }
        if (n < 3) return false;
        cx /= n;
        cy /= n;
        cz /= n;
        double xx = 0, xy = 0, xz = 0, yy = 0, yz = 0, zz = 0;
        for (int i = 0; i < quanti; i++) {
            if (!buono[i]) continue;
            double x = punti[i * 3] - cx;
            double y = punti[i * 3 + 1] - cy;
            double z = punti[i * 3 + 2] - cz;
            xx += x * x;
            xy += x * y;
            xz += x * z;
            yy += y * y;
            yz += y * z;
            zz += z * z;
        }
        // Per ogni asse, il piano che meglio spiega quella coordinata con le altre due: si pesa ognuno con quanto è
        // ben determinato, e si sommano. È il modo che non richiede di sapere prima com'è girato il piano
        double nx = 0, ny = 0, nz = 0;
        double dx = yy * zz - yz * yz;
        double dy = xx * zz - xz * xz;
        double dz = xx * yy - xy * xy;
        double massimo = Math.max(dx, Math.max(dy, dz));
        if (!(massimo > 1e-18)) return false;
        double ax = dx, ay = xz * yz - xy * zz, az = xy * yz - xz * yy;
        double bx = xz * yz - xy * zz, by = dy, bz = xy * xz - yz * xx;
        double gx = xy * yz - xz * yy, gy = xy * xz - yz * xx, gz = dz;
        // I tre vettori puntano nella stessa direzione, a meno del verso: si allineano a quello più sicuro
        double rx, ry, rz;
        if (dx >= dy && dx >= dz) {
            rx = ax;
            ry = ay;
            rz = az;
        } else if (dy >= dz) {
            rx = bx;
            ry = by;
            rz = bz;
        } else {
            rx = gx;
            ry = gy;
            rz = gz;
        }
        double[][] tre = { { ax, ay, az, dx }, { bx, by, bz, dy }, { gx, gy, gz, dz } };
        for (double[] v : tre) {
            double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            if (!(l > 0)) continue;
            double segno = v[0] * rx + v[1] * ry + v[2] * rz < 0 ? -1 : 1;
            double peso = v[3] * v[3] * segno / l;
            nx += v[0] * peso;
            ny += v[1] * peso;
            nz += v[2] * peso;
        }
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(l > 0)) return false;
        centro[0] = (float) cx;
        centro[1] = (float) cy;
        centro[2] = (float) cz;
        normale[0] = (float) (nx / l);
        normale[1] = (float) (ny / l);
        normale[2] = (float) (nz / l);
        return true;
    }

    /**
     * Dove la linea che parte dall'occhio incontra il piano.
     *
     * @param raggi   le direzioni, lunghe uno: tre valori ognuna
     * @param quale   quale direzione
     * @param fuori   esce il punto, contato dall'occhio
     * @return falso se la linea non lo incontra davanti, o lo sfiora di taglio
     */
    static boolean incontra(float[] raggi, int quale, float[] occhio, float[] centro, float[] normale, float[] fuori, int dove) {
        float quota = (centro[0] - occhio[0]) * normale[0] + (centro[1] - occhio[1]) * normale[1] + (centro[2] - occhio[2]) * normale[2];
        float verso = raggi[quale * 3] * normale[0] + raggi[quale * 3 + 1] * normale[1] + raggi[quale * 3 + 2] * normale[2];
        if (!(Math.abs(verso) > 0.12f)) return false;
        float t = quota / verso;
        if (!(t > 0.02f && t < 80f)) return false;
        fuori[dove] = raggi[quale * 3] * t;
        fuori[dove + 1] = raggi[quale * 3 + 1] * t;
        fuori[dove + 2] = raggi[quale * 3 + 2] * t;
        return true;
    }

    /**
     * Un piano in piedi, rivolto a chi guarda, che passa per un punto: è come sta di solito un cartello lontano,
     * quando non si riesce a leggerne l'inclinazione.
     *
     * @param mira     direzione in cui si guarda il punto, lunga uno
     * @param normale  esce la normale
     */
    static void inPiedi(float[] mira, float[] normale) {
        float l = (float) Math.sqrt(mira[0] * mira[0] + mira[2] * mira[2]);
        if (l > 0.3f) {
            normale[0] = -mira[0] / l;
            normale[1] = 0f;
            normale[2] = -mira[2] / l;
        } else {
            // Si guarda quasi dritto in su o in giù: il piano si prende di fronte
            normale[0] = -mira[0];
            normale[1] = -mira[1];
            normale[2] = -mira[2];
        }
    }

    /**
     * Il rettangolo, disteso sul piano, che racchiude l'oggetto: la sua larghezza è presa in orizzontale e l'altezza
     * in verticale, come le misurerebbe un metro. Per un tondo sono due diametri, per un triangolo base e altezza.
     *
     * @param punti    i punti del contorno sul piano: x, y, z uno dopo l'altro
     * @param quanti   quanti sono
     * @param normale  la normale del piano
     * @param destra   verso destra per chi guarda lo schermo
     * @param alto     verso l'alto per chi guarda lo schermo
     * @param fuori    escono i quattro angoli: in basso a sinistra, in basso a destra, in alto a destra, in alto a sinistra
     * @return falso se i punti non bastano
     */
    static boolean riquadro(float[] punti, int quanti, float[] normale, float[] destra, float[] alto, float[] fuori) {
        if (quanti < 3) return false;
        // L'orizzontale del piano: perpendicolare alla verticale del mondo e alla normale
        float rx = normale[2];
        float ry = 0f;
        float rz = -normale[0];
        float l = (float) Math.sqrt(rx * rx + rz * rz);
        if (l < 0.25f) {
            // Piano quasi disteso per terra: non ha una verticale, e si prende la destra di chi guarda
            float d = destra[0] * normale[0] + destra[1] * normale[1] + destra[2] * normale[2];
            rx = destra[0] - d * normale[0];
            ry = destra[1] - d * normale[1];
            rz = destra[2] - d * normale[2];
            l = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (!(l > 1e-4f)) return false;
        }
        rx /= l;
        ry /= l;
        rz /= l;
        if (rx * destra[0] + ry * destra[1] + rz * destra[2] < 0f) {
            rx = -rx;
            ry = -ry;
            rz = -rz;
        }
        float ux = normale[1] * rz - normale[2] * ry;
        float uy = normale[2] * rx - normale[0] * rz;
        float uz = normale[0] * ry - normale[1] * rx;
        if (ux * alto[0] + uy * alto[1] + uz * alto[2] < 0f) {
            ux = -ux;
            uy = -uy;
            uz = -uz;
        }
        float r0 = Float.MAX_VALUE, r1 = -Float.MAX_VALUE, u0 = Float.MAX_VALUE, u1 = -Float.MAX_VALUE;
        for (int i = 0; i < quanti; i++) {
            float x = punti[i * 3] - punti[0];
            float y = punti[i * 3 + 1] - punti[1];
            float z = punti[i * 3 + 2] - punti[2];
            float r = x * rx + y * ry + z * rz;
            float u = x * ux + y * uy + z * uz;
            r0 = Math.min(r0, r);
            r1 = Math.max(r1, r);
            u0 = Math.min(u0, u);
            u1 = Math.max(u1, u);
        }
        float[] rr = { r0, r1, r1, r0 };
        float[] uu = { u0, u0, u1, u1 };
        for (int i = 0; i < 4; i++) {
            fuori[i * 3] = punti[0] + rr[i] * rx + uu[i] * ux;
            fuori[i * 3 + 1] = punti[1] + rr[i] * ry + uu[i] * uy;
            fuori[i * 3 + 2] = punti[2] + rr[i] * rz + uu[i] * uz;
        }
        return true;
    }

    /** Vero se il punto (x, y) sta dentro il poligono dato come coppie x, y. */
    static boolean dentro(float[] poligono, int quanti, float x, float y) {
        boolean si = false;
        for (int i = 0, j = quanti - 1; i < quanti; j = i++) {
            float xi = poligono[i * 2], yi = poligono[i * 2 + 1];
            float xj = poligono[j * 2], yj = poligono[j * 2 + 1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) si = !si;
        }
        return si;
    }
}
