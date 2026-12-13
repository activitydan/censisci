package it.rilievo.app;

/**
 * Trova, in un'immagine in grigi, il quadrilatero dai bordi dritti che sta attorno a un punto: il contorno di un cartello,
 * come fa uno scanner con i bordi di un foglio. Poi ne ricava la forma vera nello spazio.
 *
 * Come cerca: ogni punto in cui l'immagine cambia tono vota per le rette che possono passargli sopra; le rette più
 * votate sono i candidati ai lati. Tra tutte le quaterne di rette che chiudono il punto si tengono quelle con i quattro
 * lati coperti davvero da un bordo. Poi conta dove i bordi finiscono: i lati di un cartello si fermano agli angoli,
 * mentre gli spigoli di un palazzo, o la riga che divide un cartello in due fasce, proseguono oltre. Tra le forme dal
 * bordo netto si sceglie la più grande, contando la metà quelle con un lato che prosegue e un quarto quelle con due:
 * così, di un cartello con la cornice dipinta, si prende il bordo di fuori. Le scritte non fanno rette lunghe.
 *
 * Non usa niente di Android: si prova sul computer.
 */
final class Sagoma {

    /** Direzioni in cui si cercano le rette: una ogni grado e mezzo. */
    private static final int ANGOLI = 240;
    private static final int MAX_RETTE = 64;
    private static final int MAX_FORME = 800;
    /** Una retta più vicina di così al punto non può essere un lato. */
    private static final float PIU_VICINA = 5f;
    /** Quanta parte di un lato deve stare sopra un bordo vero. */
    private static final float COPERTO = 0.62f;
    /** Si sceglie tra le forme nitide almeno tanto, rispetto alla più nitida. */
    private static final float NITIDA = 0.3f;
    /** Quanti capi di lato possono proseguire oltre il loro angolo, al massimo, su otto. */
    private static final int APERTI = 2;
    private static final float[] COS = new float[ANGOLI];
    private static final float[] SEN = new float[ANGOLI];

    static {
        for (int i = 0; i < ANGOLI; i++) {
            COS[i] = (float) Math.cos(2 * Math.PI * i / ANGOLI);
            SEN[i] = (float) Math.sin(2 * Math.PI * i / ANGOLI);
        }
    }

    private int capienza;
    private float[] gx = new float[0];
    private float[] gy = new float[0];
    private float[] forza = new float[0];
    private int bordi;
    /** Per ogni punto di bordo: dove sta rispetto al punto di partenza, verso dove cambia il tono, quanto è netto. */
    private float[] bx = new float[0];
    private float[] by = new float[0];
    private float[] ux = new float[0];
    private float[] uy = new float[0];
    private float[] bm = new float[0];
    private short[] direzione = new short[0];
    private boolean[] preso = new boolean[0];
    private final int[] cima = new int[ANGOLI];
    private final int[] doveCima = new int[ANGOLI];
    private final boolean[] daRifare = new boolean[ANGOLI];
    private int raggi;
    private int[] voti = new int[0];

    private final float[] nx = new float[MAX_RETTE];
    private final float[] ny = new float[MAX_RETTE];
    private final float[] rho = new float[MAX_RETTE];
    private final int[] votiRetta = new int[MAX_RETTE];
    private int rette;
    private int celle;
    private float[] forzaCella = new float[0];
    private int[] pieneFino = new int[0];
    private float[] forzaFino = new float[0];
    private int[] forteFino = new int[0];

    private final int[] formaRette = new int[MAX_FORME * 4];
    private final float[] formaNitida = new float[MAX_FORME];
    private final float[] formaArea = new float[MAX_FORME];
    private final int[] formaAperti = new int[MAX_FORME];
    private final float[] a2 = new float[2];
    private final float[] b2 = new float[2];
    private final float[] c2 = new float[2];
    private final float[] d2 = new float[2];
    /** Dall'ultimo lato guardato: quanto è netto il suo bordo e quanti dei suoi due capi proseguono oltre l'angolo. */
    private float latoNitido;
    private int latoAperti;
    /** L'immagine e il punto dell'ultima ricerca. */
    private int larga;
    private int alta;
    private float daX;
    private float daY;

    /** I quattro angoli trovati, in ordine lungo il contorno: x e y in punti dell'immagine. */
    final float[] angoli = new float[8];
    /** Quanto è netto il bordo più debole dei quattro: toni di grigio per punto. */
    float nitidezza;

    /**
     * @param grigi  l'immagine, una riga dopo l'altra, un byte per punto
     * @param sx     il punto attorno a cui cercare
     * @return vero se attorno al punto c'è un quadrilatero: allora gli angoli sono in `angoli`
     */
    boolean cerca(byte[] grigi, int w, int h, float sx, float sy) {
        if (w < 32 || h < 32 || !(sx >= 4 && sy >= 4 && sx < w - 4 && sy < h - 4)) return false;
        prepara(w, h);
        larga = w;
        alta = h;
        daX = sx;
        daY = sy;

        // Dove l'immagine cambia tono, e in che direzione
        double somma = 0;
        for (int y = 1; y < h - 1; y++) {
            int r = y * w;
            for (int x = 1; x < w - 1; x++) {
                int k = r + x;
                int a = grigi[k - w - 1] & 0xFF;
                int b = grigi[k - w] & 0xFF;
                int c = grigi[k - w + 1] & 0xFF;
                int d = grigi[k - 1] & 0xFF;
                int f = grigi[k + 1] & 0xFF;
                int g = grigi[k + w - 1] & 0xFF;
                int i = grigi[k + w] & 0xFF;
                int l = grigi[k + w + 1] & 0xFF;
                float vx = ((c - a) + 2 * (f - d) + (l - g)) / 8f;
                float vy = ((g - a) + 2 * (i - b) + (l - c)) / 8f;
                float m = (float) Math.sqrt(vx * vx + vy * vy);
                gx[k] = vx;
                gy[k] = vy;
                forza[k] = m;
                somma += m;
            }
        }
        float soglia = Math.max(5f, 1.3f * (float) (somma / ((w - 2) * (h - 2))));
        int tanti = 0;
        for (int giro = 0; giro < 4; giro++) {
            tanti = 0;
            for (int y = 1; y < h - 1; y++) {
                for (int x = 1, k = y * w + 1; x < w - 1; x++, k++) {
                    if (forza[k] >= soglia) tanti++;
                }
            }
            // Troppi punti di bordo: è una trama, non un contorno. Si alza la soglia
            if (tanti <= w * h * 3 / 10) break;
            soglia *= 1.5f;
        }
        if (tanti < 40 || tanti > w * h * 3 / 10) return false;
        if (bx.length < tanti) {
            bx = new float[tanti];
            by = new float[tanti];
            ux = new float[tanti];
            uy = new float[tanti];
            bm = new float[tanti];
            direzione = new short[tanti];
            preso = new boolean[tanti];
        }
        bordi = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1, k = y * w + 1; x < w - 1; x++, k++) {
                float m = forza[k];
                if (m < soglia) continue;
                bx[bordi] = x - sx;
                by[bordi] = y - sy;
                ux[bordi] = gx[k] / m;
                uy[bordi] = gy[k] / m;
                bm[bordi] = m;
                int verso = Math.round((float) (Math.atan2(gy[k], gx[k]) * ANGOLI / (2 * Math.PI)));
                direzione[bordi] = (short) ((verso % ANGOLI + ANGOLI) % ANGOLI);
                preso[bordi] = false;
                bordi++;
            }
        }

        // Ogni punto di bordo vota per le rette che gli passano sopra con la sua direzione, o poco diversa.
        // Il voto pesa quanto è netto il bordo: le righe lunghe ma deboli di un muro non devono togliere il posto
        // ai lati, più corti ma netti, di un cartello
        java.util.Arrays.fill(voti, 0, ANGOLI * raggi, 0);
        for (int e = 0; e < bordi; e++) vota(e, 1);

        // Le rette, dalla più votata. Presa una, si tolgono i voti dei suoi punti: altrimenti una retta forte copre
        // con le sue code quella più debole che le corre accanto, come il bordo di un cartello accanto alla cornice dipinta
        int minimo = (int) (Math.max(10, Math.min(w, h) / 20) * soglia);
        for (int t = 0; t < ANGOLI; t++) cimaDi(t);
        rette = 0;
        while (rette < MAX_RETTE) {
            int t = 0;
            for (int i = 1; i < ANGOLI; i++) if (cima[i] > cima[t]) t = i;
            int v = cima[t];
            if (v < minimo) break;
            int q = doveCima[t];
            nx[rette] = COS[t];
            ny[rette] = SEN[t];
            rho[rette] = q;
            votiRetta[rette] = v;
            rette++;
            for (int e = 0; e < bordi; e++) {
                if (preso[e]) continue;
                float fuori = bx[e] * COS[t] + by[e] * SEN[t] - q;
                if (fuori > 2.5f || fuori < -2.5f) continue;
                float verso = ux[e] * COS[t] + uy[e] * SEN[t];
                if (verso < 0.97f && verso > -0.97f) continue;
                preso[e] = true;
                vota(e, -1);
            }
            // Quel che resta in cima non deve tornare: la stessa retta non si prende due volte
            voti[t * raggi + q] = 0;
            daRifare[t] = true;
            for (int i = 0; i < ANGOLI; i++) {
                if (!daRifare[i]) continue;
                daRifare[i] = false;
                cimaDi(i);
            }
        }
        if (rette < 4) return false;

        // Per ogni retta, dove è coperta da un bordo vero e quanto è netto lì
        java.util.Arrays.fill(forzaCella, 0, rette * celle, 0f);
        for (int e = 0; e < bordi; e++) {
            float dx = bx[e];
            float dy = by[e];
            float m = bm[e];
            float vx = ux[e];
            float vy = uy[e];
            for (int i = 0; i < rette; i++) {
                float fuori = dx * nx[i] + dy * ny[i] - rho[i];
                if (fuori > 1.5f || fuori < -1.5f) continue;
                float verso = vx * nx[i] + vy * ny[i];
                if (verso < 0.92f && verso > -0.92f) continue;
                int cella = i * celle + (int) Math.floor(-dx * ny[i] + dy * nx[i]) + raggi;
                if (m > forzaCella[cella]) forzaCella[cella] = m;
            }
        }
        for (int i = 0; i < rette; i++) {
            int da = i * celle;
            int piene = 0;
            float tanta = 0f;
            int forti = 0;
            for (int c = 0; c < celle; c++) {
                float qui = forzaCella[da + c];
                // Un buco di un punto solo non interrompe un bordo
                boolean piena = qui > 0f || (c > 0 && forzaCella[da + c - 1] > 0f) || (c + 1 < celle && forzaCella[da + c + 1] > 0f);
                if (piena) piene++;
                if (qui > 0f) {
                    tanta += qui;
                    forti++;
                }
                pieneFino[da + c] = piene;
                forzaFino[da + c] = tanta;
                forteFino[da + c] = forti;
            }
        }

        // Le quaterne di rette che chiudono il punto: a e c una di fronte all'altra, b e d di traverso
        float corto = Math.max(16f, 0.1f * Math.min(w, h));
        int forme = 0;
        for (int a = 0; a < rette; a++) {
            for (int c = a + 1; c < rette; c++) {
                if (nx[a] * nx[c] + ny[a] * ny[c] > -0.906f) continue;
                for (int b = 0; b < rette; b++) {
                    if (b == a || b == c) continue;
                    float ab = nx[a] * nx[b] + ny[a] * ny[b];
                    if (ab > 0.574f || ab < -0.574f || nx[a] * ny[b] - ny[a] * nx[b] <= 0f) continue;
                    for (int d = 0; d < rette; d++) {
                        if (d == a || d == b || d == c) continue;
                        float ad = nx[a] * nx[d] + ny[a] * ny[d];
                        if (ad > 0.574f || ad < -0.574f || nx[a] * ny[d] - ny[a] * nx[d] >= 0f) continue;
                        if (nx[b] * nx[d] + ny[b] * ny[d] > -0.82f) continue;
                        if (!incontro(a, b, a2) || !incontro(b, c, b2) || !incontro(c, d, c2) || !incontro(d, a, d2)) continue;
                        if (!dentro(a2, c, d) || !dentro(b2, d, a) || !dentro(c2, a, b) || !dentro(d2, b, c)) continue;
                        if (!nellImmagine(a2, sx, sy, w, h) || !nellImmagine(b2, sx, sy, w, h) || !nellImmagine(c2, sx, sy, w, h) || !nellImmagine(d2, sx, sy, w, h)) continue;
                        if (!copre(a, d2, a2, corto)) continue;
                        float nitida = latoNitido;
                        int aperti = latoAperti;
                        if (!copre(b, a2, b2, corto)) continue;
                        nitida = Math.min(nitida, latoNitido);
                        aperti += latoAperti;
                        if (!copre(c, b2, c2, corto)) continue;
                        nitida = Math.min(nitida, latoNitido);
                        aperti += latoAperti;
                        if (!copre(d, c2, d2, corto)) continue;
                        nitida = Math.min(nitida, latoNitido);
                        aperti += latoAperti;
                        if (aperti > APERTI) continue;
                        float area = 0.5f * Math.abs((a2[0] * b2[1] - b2[0] * a2[1]) + (b2[0] * c2[1] - c2[0] * b2[1]) + (c2[0] * d2[1] - d2[0] * c2[1]) + (d2[0] * a2[1] - a2[0] * d2[1]));
                        if (forme < MAX_FORME) {
                            formaAperti[forme] = aperti;
                            formaRette[forme * 4] = a;
                            formaRette[forme * 4 + 1] = b;
                            formaRette[forme * 4 + 2] = c;
                            formaRette[forme * 4 + 3] = d;
                            formaNitida[forme] = nitida;
                            formaArea[forme] = area;
                            forme++;
                        }
                    }
                }
            }
        }
        if (forme == 0) return false;
        float piuNitida = 0f;
        for (int i = 0; i < forme; i++) if (formaNitida[i] > piuNitida) piuNitida = formaNitida[i];
        int scelta = -1;
        float meglio = 0f;
        for (int i = 0; i < forme; i++) {
            if (formaNitida[i] < NITIDA * piuNitida) continue;
            // Ogni capo che prosegue oltre il suo angolo dimezza il valore della forma
            float vale = formaArea[i] / (1 << formaAperti[i]);
            if (scelta < 0 || vale > meglio) {
                scelta = i;
                meglio = vale;
            }
        }
        int a = formaRette[scelta * 4];
        int b = formaRette[scelta * 4 + 1];
        int c = formaRette[scelta * 4 + 2];
        int d = formaRette[scelta * 4 + 3];
        nitidezza = formaNitida[scelta];

        // Ogni lato si rifà passando in mezzo ai punti del suo bordo: così gli angoli vengono più fini di un punto
        for (int giro = 0; giro < 2; giro++) {
            if (!incontro(a, b, a2) || !incontro(b, c, b2) || !incontro(c, d, c2) || !incontro(d, a, d2)) return false;
            affina(a, d2, a2);
            affina(b, a2, b2);
            affina(c, b2, c2);
            affina(d, c2, d2);
        }
        if (!incontro(a, b, a2) || !incontro(b, c, b2) || !incontro(c, d, c2) || !incontro(d, a, d2)) return false;
        angoli[0] = a2[0] + sx;
        angoli[1] = a2[1] + sy;
        angoli[2] = b2[0] + sx;
        angoli[3] = b2[1] + sy;
        angoli[4] = c2[0] + sx;
        angoli[5] = c2[1] + sy;
        angoli[6] = d2[0] + sx;
        angoli[7] = d2[1] + sy;
        for (float v : angoli) if (Float.isNaN(v) || Float.isInfinite(v)) return false;
        return true;
    }

    private void prepara(int w, int h) {
        int punti = w * h;
        if (punti > capienza) {
            capienza = punti;
            gx = new float[punti];
            gy = new float[punti];
            forza = new float[punti];
        }
        raggi = (int) Math.ceil(Math.sqrt((double) w * w + (double) h * h)) + 2;
        celle = 2 * raggi + 1;
        if (voti.length < ANGOLI * raggi) voti = new int[ANGOLI * raggi];
        if (forzaCella.length < MAX_RETTE * celle) {
            forzaCella = new float[MAX_RETTE * celle];
            pieneFino = new int[MAX_RETTE * celle];
            forzaFino = new float[MAX_RETTE * celle];
            forteFino = new int[MAX_RETTE * celle];
        }
    }

    /** Il punto di bordo dà (segno 1) o ritira (segno -1) il suo voto alle rette che gli passano sopra. */
    private void vota(int e, int segno) {
        int peso = segno * (bm[e] >= 64f ? 64 : (int) bm[e]);
        int base = direzione[e];
        for (int s = -4; s <= 4; s++) {
            int t = base + s;
            if (t < 0) t += ANGOLI;
            else if (t >= ANGOLI) t -= ANGOLI;
            float r = bx[e] * COS[t] + by[e] * SEN[t];
            if (r < 0f) {
                // La stessa retta, guardata dal punto: la normale va dal punto verso la retta
                r = -r;
                t = t >= ANGOLI / 2 ? t - ANGOLI / 2 : t + ANGOLI / 2;
            }
            int q = (int) (r + 0.5f);
            if (r >= PIU_VICINA && q < raggi) {
                voti[t * raggi + q] += peso;
                if (segno < 0) daRifare[t] = true;
            }
        }
    }

    /** La retta più votata tra quelle di una direzione. */
    private void cimaDi(int t) {
        int da = t * raggi;
        int meglio = 0;
        int dove = 0;
        for (int q = 0; q < raggi; q++) {
            if (voti[da + q] > meglio) {
                meglio = voti[da + q];
                dove = q;
            }
        }
        cima[t] = meglio;
        doveCima[t] = dove;
    }

    /** Dove si incontrano due rette, contato dal punto di partenza. */
    private boolean incontro(int i, int j, float[] fuori) {
        float det = nx[i] * ny[j] - ny[i] * nx[j];
        if (det < 0.2f && det > -0.2f) return false;
        fuori[0] = (rho[i] * ny[j] - rho[j] * ny[i]) / det;
        fuori[1] = (nx[i] * rho[j] - nx[j] * rho[i]) / det;
        return true;
    }

    /** L'angolo sta dalla parte del punto di partenza rispetto alle altre due rette. */
    private boolean dentro(float[] p, int i, int j) {
        return p[0] * nx[i] + p[1] * ny[i] < rho[i] - 1f && p[0] * nx[j] + p[1] * ny[j] < rho[j] - 1f;
    }

    private static boolean nellImmagine(float[] p, float sx, float sy, int w, int h) {
        float x = p[0] + sx;
        float y = p[1] + sy;
        return x >= 2f && y >= 2f && x <= w - 3f && y <= h - 3f;
    }

    /**
     * Quanto del lato, tra i suoi due angoli, sta sopra un bordo vero. Lascia in latoNitido quanto è netto quel bordo
     * e in latoAperti quanti dei suoi due capi proseguono oltre l'angolo. Gli estremi non si contano: lì il bordo gira.
     */
    private boolean copre(int i, float[] da, float[] a, float corto) {
        float t1 = -da[0] * ny[i] + da[1] * nx[i];
        float t2 = -a[0] * ny[i] + a[1] * nx[i];
        float inizio = Math.min(t1, t2);
        float fine = Math.max(t1, t2);
        float lungo = fine - inizio;
        if (lungo < corto) return false;
        float margine = Math.max(2f, 0.06f * lungo);
        int c1 = (int) Math.floor(inizio + margine) + raggi;
        int c2 = (int) Math.floor(fine - margine) + raggi;
        if (c1 < 1 || c2 >= celle || c2 <= c1) return false;
        int base = i * celle;
        int quante = c2 - c1 + 1;
        int piene = pieneFino[base + c2] - pieneFino[base + c1 - 1];
        if (piene < COPERTO * quante) return false;
        int forti = forteFino[base + c2] - forteFino[base + c1 - 1];
        latoNitido = forti > 0 ? (forzaFino[base + c2] - forzaFino[base + c1 - 1]) / forti : 0f;
        // Il bordo deve arrivare fino agli angoli: un lato che si ferma prima è una retta presa a prestito da altro
        int capo = Math.round(Math.max(4f, 0.1f * lungo));
        int k1 = (int) Math.floor(inizio) + raggi + 2;
        int k2 = (int) Math.floor(fine) + raggi - 2;
        if (k1 < 1 || k2 >= celle || k2 - capo < 0) return false;
        if (pieneFino[base + k1 + capo - 1] - pieneFino[base + k1 - 1] < 0.5f * capo) return false;
        if (pieneFino[base + k2] - pieneFino[base + k2 - capo] < 0.5f * capo) return false;
        // Oltre ciascun angolo, per un tratto: se il bordo c'è ancora, netto almeno la metà del lato, il lato non finisce lì
        int oltre = Math.round(Math.max(6f, 0.12f * lungo));
        latoAperti = 0;
        // Il tratto di retta che sta dentro l'immagine: fuori non si può sapere
        float tDa = -1e9f;
        float tA = 1e9f;
        float x0 = daX + nx[i] * rho[i];
        float y0 = daY + ny[i] * rho[i];
        if (Math.abs(ny[i]) > 1e-4f) {
            float u = (x0 - 1f) / ny[i];
            float v = (x0 - (larga - 2f)) / ny[i];
            tDa = Math.max(tDa, Math.min(u, v));
            tA = Math.min(tA, Math.max(u, v));
        }
        if (Math.abs(nx[i]) > 1e-4f) {
            float u = (1f - y0) / nx[i];
            float v = (alta - 2f - y0) / nx[i];
            tDa = Math.max(tDa, Math.min(u, v));
            tA = Math.min(tA, Math.max(u, v));
        }
        if (prosegue(base, Math.max((int) Math.ceil(tDa), (int) Math.floor(inizio) - 2 - oltre) + raggi, (int) Math.floor(inizio) - 3 + raggi)) latoAperti++;
        if (prosegue(base, (int) Math.floor(fine) + 3 + raggi, Math.min((int) Math.floor(tA), (int) Math.floor(fine) + 2 + oltre) + raggi)) latoAperti++;
        return true;
    }

    /** Il bordo c'è ancora, dalla cella `da` alla cella `a` di una retta: coperto, e netto almeno la metà del lato appena guardato. */
    private boolean prosegue(int base, int da, int a) {
        if (da < 1 || a >= celle || a - da + 1 < 4) return false;
        int quante = a - da + 1;
        if (pieneFino[base + a] - pieneFino[base + da - 1] < 0.6f * quante) return false;
        int forti = forteFino[base + a] - forteFino[base + da - 1];
        return forti > 0 && (forzaFino[base + a] - forzaFino[base + da - 1]) / forti >= 0.5f * latoNitido;
    }

    /** Rifà la retta i facendola passare in mezzo ai punti di bordo che le stanno sopra, tra i due angoli. */
    private void affina(int i, float[] da, float[] a) {
        float t1 = -da[0] * ny[i] + da[1] * nx[i];
        float t2 = -a[0] * ny[i] + a[1] * nx[i];
        float inizio = Math.min(t1, t2);
        float fine = Math.max(t1, t2);
        float margine = Math.max(2f, 0.06f * (fine - inizio));
        inizio += margine;
        fine -= margine;
        double peso = 0;
        double mx = 0;
        double my = 0;
        double xx = 0;
        double xy = 0;
        double yy = 0;
        int quanti = 0;
        for (int e = 0; e < bordi; e++) {
            float dx = bx[e];
            float dy = by[e];
            float fuori = dx * nx[i] + dy * ny[i] - rho[i];
            if (fuori > 2f || fuori < -2f) continue;
            float t = -dx * ny[i] + dy * nx[i];
            if (t < inizio || t > fine) continue;
            float m = bm[e];
            float verso = ux[e] * nx[i] + uy[e] * ny[i];
            if (verso < 0.9f && verso > -0.9f) continue;
            peso += m;
            mx += m * dx;
            my += m * dy;
            xx += m * dx * dx;
            xy += m * dx * dy;
            yy += m * dy * dy;
            quanti++;
        }
        if (quanti < 8 || !(peso > 0)) return;
        mx /= peso;
        my /= peso;
        xx = xx / peso - mx * mx;
        xy = xy / peso - mx * my;
        yy = yy / peso - my * my;
        // La direzione lungo cui i punti sono più sparsi è quella della retta
        double giro = 0.5 * Math.atan2(2 * xy, xx - yy);
        float px = (float) -Math.sin(giro);
        float py = (float) Math.cos(giro);
        // Non deve girare di molto: se lo fa, i punti non erano quelli di un bordo solo
        float come = px * nx[i] + py * ny[i];
        if (come < 0f) {
            px = -px;
            py = -py;
            come = -come;
        }
        if (come < 0.985f) return;
        float r = (float) (mx * px + my * py);
        if (!(r >= PIU_VICINA)) return;
        nx[i] = px;
        ny[i] = py;
        rho[i] = r;
    }

    // ---- Dalla forma sull'immagine alla forma nello spazio ----

    /**
     * Un rettangolo visto di sbieco si riconosce da solo: dalle linee di mira dei suoi quattro angoli si ricava come
     * sta nello spazio, a meno della grandezza, chiedendo soltanto che i lati opposti siano uguali e paralleli.
     *
     * @param raggi le linee di mira dei quattro angoli, in ordine lungo il contorno, lunghe uno: 12 valori
     * @param fuori i quattro angoli contati dal telefono, col primo a distanza uno: 12 valori
     * @return falso se le linee di mira non chiudono una forma del genere
     */
    static boolean parallelogramma(float[] raggi, float[] fuori) {
        // t1·r1 − t2·r2 + t3·r3 = r0
        double a11 = raggi[3], a12 = -raggi[6], a13 = raggi[9];
        double a21 = raggi[4], a22 = -raggi[7], a23 = raggi[10];
        double a31 = raggi[5], a32 = -raggi[8], a33 = raggi[11];
        double b1 = raggi[0], b2 = raggi[1], b3 = raggi[2];
        double det = a11 * (a22 * a33 - a23 * a32) - a12 * (a21 * a33 - a23 * a31) + a13 * (a21 * a32 - a22 * a31);
        if (!(Math.abs(det) > 1e-9)) return false;
        double t1 = (b1 * (a22 * a33 - a23 * a32) - a12 * (b2 * a33 - a23 * b3) + a13 * (b2 * a32 - a22 * b3)) / det;
        double t2 = (a11 * (b2 * a33 - a23 * b3) - b1 * (a21 * a33 - a23 * a31) + a13 * (a21 * b3 - b2 * a31)) / det;
        double t3 = (a11 * (a22 * b3 - b2 * a32) - a12 * (a21 * b3 - b2 * a31) + b1 * (a21 * a32 - a22 * a31)) / det;
        if (!(t1 > 0.2 && t1 < 5 && t2 > 0.2 && t2 < 5 && t3 > 0.2 && t3 < 5)) return false;
        for (int k = 0; k < 3; k++) {
            fuori[k] = raggi[k];
            fuori[3 + k] = (float) (t1 * raggi[3 + k]);
            fuori[6 + k] = (float) (t2 * raggi[6 + k]);
            fuori[9 + k] = (float) (t3 * raggi[9 + k]);
        }
        return true;
    }

    /**
     * Porta la forma alla grandezza vera: la linea di mira del mirino, che sta dentro la forma, la incontra a una distanza nota.
     *
     * @param punti    i quattro angoli contati dal telefono: 12 valori, cambiati sul posto
     * @param normale  esce la normale della forma, rivolta al telefono
     */
    static boolean scala(float[] punti, float[] mira, float distanza, float[] normale) {
        float ux = punti[3] - punti[0], uy = punti[4] - punti[1], uz = punti[5] - punti[2];
        float vx = punti[9] - punti[0], vy = punti[10] - punti[1], vz = punti[11] - punti[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float lunga = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(lunga > 1e-9f)) return false;
        nx /= lunga;
        ny /= lunga;
        nz /= lunga;
        float incidenza = nx * mira[0] + ny * mira[1] + nz * mira[2];
        if (incidenza > -0.15f && incidenza < 0.15f) return false;
        float adesso = (nx * punti[0] + ny * punti[1] + nz * punti[2]) / incidenza;
        if (!(adesso > 1e-6f) || !(distanza > 0f)) return false;
        float k = distanza / adesso;
        for (int i = 0; i < 12; i++) punti[i] *= k;
        if (incidenza > 0f) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        normale[0] = nx;
        normale[1] = ny;
        normale[2] = nz;
        return true;
    }

    /**
     * Quanto la forma è un rettangolo: lo scarto dall'angolo retto, in gradi, tra due lati vicini.
     * Per un parallelogramma basta guardarne uno.
     */
    static float storta(float[] punti) {
        float ux = punti[3] - punti[0], uy = punti[4] - punti[1], uz = punti[5] - punti[2];
        float vx = punti[9] - punti[0], vy = punti[10] - punti[1], vz = punti[11] - punti[2];
        float lu = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        float lv = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (!(lu > 1e-6f && lv > 1e-6f)) return 90f;
        float coseno = (ux * vx + uy * vy + uz * vz) / (lu * lv);
        return (float) Math.abs(Math.toDegrees(Math.asin(Math.max(-1f, Math.min(1f, coseno)))));
    }

    /**
     * Mette gli angoli nell'ordine in cui li vede chi guarda: in basso a sinistra, in basso a destra, in alto a destra,
     * in alto a sinistra. La larghezza è il lato che sullo schermo appare più orizzontale.
     *
     * @param punti  i quattro angoli lungo il contorno: 12 valori
     * @param destra verso destra per chi guarda lo schermo, nello stesso spazio dei punti
     * @param alto   verso l'alto per chi guarda lo schermo
     * @param fuori  i quattro angoli nell'ordine detto: 12 valori
     */
    static void ordina(float[] punti, float[] destra, float[] alto, float[] fuori) {
        float ux = punti[3] - punti[0], uy = punti[4] - punti[1], uz = punti[5] - punti[2];
        float vx = punti[9] - punti[0], vy = punti[10] - punti[1], vz = punti[11] - punti[2];
        float lu = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        float lv = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        float uDestra = (ux * destra[0] + uy * destra[1] + uz * destra[2]) / lu;
        float vDestra = (vx * destra[0] + vy * destra[1] + vz * destra[2]) / lv;
        // Il lato largo è u o v; l'altro è quello alto
        boolean largoU = Math.abs(uDestra) >= Math.abs(vDestra);
        float lx = largoU ? ux : vx, ly = largoU ? uy : vy, lz = largoU ? uz : vz;
        float hx = largoU ? vx : ux, hy = largoU ? vy : uy, hz = largoU ? vz : uz;
        if (lx * destra[0] + ly * destra[1] + lz * destra[2] < 0f) {
            lx = -lx;
            ly = -ly;
            lz = -lz;
        }
        if (hx * alto[0] + hy * alto[1] + hz * alto[2] < 0f) {
            hx = -hx;
            hy = -hy;
            hz = -hz;
        }
        float cx = (punti[0] + punti[3] + punti[6] + punti[9]) / 4f;
        float cy = (punti[1] + punti[4] + punti[7] + punti[10]) / 4f;
        float cz = (punti[2] + punti[5] + punti[8] + punti[11]) / 4f;
        for (int i = 0; i < 4; i++) {
            float px = punti[i * 3] - cx, py = punti[i * 3 + 1] - cy, pz = punti[i * 3 + 2] - cz;
            boolean aDestra = px * lx + py * ly + pz * lz > 0f;
            boolean inAlto = px * hx + py * hy + pz * hz > 0f;
            int dove = inAlto ? (aDestra ? 2 : 3) : (aDestra ? 1 : 0);
            fuori[dove * 3] = punti[i * 3];
            fuori[dove * 3 + 1] = punti[i * 3 + 1];
            fuori[dove * 3 + 2] = punti[i * 3 + 2];
        }
    }
}
