package it.rilievo.app;

/**
 * Riconosce dal colore l'oggetto che sta sotto il mirino: un cartello è fatto di poche tinte piene (il fondo, la
 * cornice, il disegno), chiuse una dentro l'altra, mentre quello che gli sta attorno o non ha una tinta sola o
 * arriva fino al bordo dell'immagine.
 *
 * Come lavora. L'immagine attorno al mirino si divide in zone di tinta unita. Si parte dalla zona sotto il mirino e
 * se ne chiudono i buchi (scritte e disegni). Poi si guarda che cosa le gira attorno: se è una tinta sola, chiusa,
 * e insieme fanno una forma piena, è la cornice (o il fondo, se il mirino stava su una scritta) e si prende anche
 * quella; si ripete finché attorno non c'è più una tinta sola. Quello che resta è l'oggetto: se ne dà il contorno,
 * e si dice se è un quadrilatero, un triangolo o altro (tondo, ottagono, freccia).
 *
 * Si prova a più grandezze, dalla più fine: un cartello lontano occupa pochi punti e va guardato a grandezza piena,
 * uno vicino riempie l'immagine e va guardato rimpicciolito.
 *
 * Solo conti: non usa niente del telefono, così si prova su un computer con fotografie vere.
 */
final class Tinta {

    /** Lato massimo, in punti, della finestra che si guarda a ogni grandezza. */
    static final int LATO = 224;
    static final int MAX_VERTICI = 40;

    static final int ALTRA = 0;
    static final int TRIANGOLO = 3;
    static final int QUADRILATERO = 4;

    /** Due punti vicini fanno parte della stessa zona se la loro tinta non differisce più di così. */
    private static final int PIATTO2 = 7 * 7;
    /** Un punto entra in una zona se la sua tinta non dista più di così da quella media della zona. */
    private static final int SIMILE2 = 24 * 24;
    /** Lo stesso, per le strisce sottili fatte dei punti che non stanno in nessuna zona piatta. */
    private static final int STRISCIA2 = 18 * 18;
    private static final int MINIMA = 9;
    /** Due zone che si toccano e hanno la stessa tinta entro questo scarto sono una zona sola, spezzata dalla grana. */
    private static final int UNISCI2 = 9 * 9;
    /** Tratti del contorno che deviano meno di 14 gradi fanno lo stesso lato. */
    private static final double COS_TRATTO = 0.970;
    private static final int TUTTE = 0;
    private static final int TINTA = 1;
    private static final int MINIMA_STRISCIA = 8;
    /** Quanta parte del giro dell'oggetto deve dare su zone che arrivano al bordo, perché convenga guardare più in grande. */
    private static final float ATTORNO = 0.4f;
    /** Quanta parte del giro deve toccare una tinta, perché sia la cornice dell'oggetto (o il fondo attorno a un disegno). */
    private static final float AVVOLGE = 0.55f;
    /** Lo stesso, quando la cornice è fatta di pezzi di tinte diverse. */
    private static final float AVVOLGE_TUTTE = 0.8f;
    /** Quanto dell'inviluppo convesso deve essere pieno: un cartello è una forma piena, senza rientranze. */
    private static final float CONVESSA = 0.9f;
    /** Aggiungendo un pezzo, la forma non deve farsi meno piena di così. */
    private static final float PEGGIO = 0.03f;
    /** Sotto questa pienezza una forma ha una rientranza: si cerca prima il pezzo che la riempie. */
    private static final float SENZA_RIENTRANZE = 0.97f;
    /** Una cornice, aggiunta a una forma piena, deve lasciarla piena almeno così. */
    private static final float PIENA_CON_CORNICE = 0.9f;
    /** Oltre questo salto di grandezza, ciò che sta attorno si prende solo se dentro ha altri pezzi come questo. */
    private static final float SALTO = 12f;

    private static final int NIENTE = 0;
    private static final int TROVATA = 1;
    private static final int TOCCA = 2;

    // ---- Esito ----

    /** QUADRILATERO, TRIANGOLO o ALTRA. */
    int forma;
    /** Contorno convesso dell'oggetto: coppie x, y nell'immagine intera (il punto in alto a sinistra è 0, 0). */
    int vertici;
    final float[] contorno = new float[MAX_VERTICI * 2];
    /** Se è un quadrilatero, i suoi quattro angoli affinati sul bordo vero. */
    final float[] angoli = new float[8];
    /** A quale grandezza è stato trovato: 0 è l'immagine piena, 1 la metà, e così via. */
    int livello;
    /** Superficie, in punti dell'immagine intera. */
    float area;

    // ---- Finestra della grandezza in esame ----

    private static final int N = LATO * LATO;
    private int fw;
    private int fh;
    private int x0;
    private int y0;
    private int passo;
    private final int[] ly = new int[N];
    private final int[] lu = new int[N];
    private final int[] lv = new int[N];
    private final int[] copia = new int[N];
    private final int[] etichetta = new int[N];
    private final boolean[] piatto = new boolean[N];
    private final int[] coda = new int[N];
    /** 1 se il punto è fuori dall'oggetto, raggiunto dal bordo della finestra. */
    private final byte[] fuori = new byte[N];

    // ---- Zone ----

    private int zone;
    private int[] zq = new int[512];
    private int[] zy = new int[512];
    private int[] zu = new int[512];
    private int[] zv = new int[512];
    private boolean[] zBordo = new boolean[512];
    private boolean[] zViva = new boolean[512];
    private boolean[] membro = new boolean[512];
    private int[] conta = new int[512];
    /** Quanto del tocco di ogni zona è con il pezzo più grande dell'oggetto. */
    private int[] contaG = new int[512];
    /** Per le prove al computer: racconta i passi. */
    static boolean DIARIO;
    /** Quanti millisecondi può durare una ricerca: oltre, ci si ferma alla grandezza a cui si è arrivati. 0 = quanto serve. */
    long limite;
    private int[] dentroZona = new int[512];
    private int[] zx0 = new int[512];
    private int[] zx1 = new int[512];
    private int[] zy0 = new int[512];
    private int[] zy1 = new int[512];
    private int[] vicine = new int[0];
    private int[] tocchi = new int[0];

    // ---- Immagine, e le sue riduzioni a metà, a un quarto e così via ----

    private byte[] iy;
    private byte[] iu;
    private byte[] iv;
    private int iw;
    private int ih;
    private final byte[][] ry = new byte[6][];
    private final byte[][] ru = new byte[6][];
    private final byte[][] rv = new byte[6][];
    private int ridotte;

    // ---- Oggetto ----

    private int oArea;
    private int oMinX;
    private int oMaxX;
    private int oMinY;
    private int oMaxY;
    private boolean oTocca;
    /** Da che parte l'oggetto esce dalla finestra: 1 sinistra, 2 destra, 4 alto, 8 basso. */
    private int oLati;
    private float oConvessa;
    private boolean aperta;
    /** Riquadro di lavoro: fuori da qui è tutto «fuori». */
    private int bx0;
    private int bx1;
    private int by0;
    private int by1;
    private final int[] candidate = new int[24];
    private final boolean[] stessa = new boolean[24];
    private int gTutto;
    private int gClasse;
    private int gClasseChiuso;
    private int gChiuso;
    /** Attorno all'oggetto ci sono solo zone chiuse: forse è un pezzo di qualcosa di più grande. */
    private boolean dentro;
    private boolean[] salvato = new boolean[512];
    private int[] genitore = new int[512];
    private final int[] fasciaZ = new int[6];
    private final int[] fasciaTocco = new int[6];
    private final int[] oltreZ = new int[8];
    private final int[] oltreTocco = new int[8];
    private final float[] tLungo = new float[LATO * 2 + 8];
    private final float[] tDx = new float[LATO * 2 + 8];
    private final float[] tDy = new float[LATO * 2 + 8];
    private final float[] tCx = new float[LATO * 2 + 8];
    private final float[] tCy = new float[LATO * 2 + 8];
    private float giroForma;
    private final float[] hx = new float[LATO * 2 + 8];
    private final float[] hy = new float[LATO * 2 + 8];
    private int hn;
    private final float[] px = new float[LATO * 2 + 8];
    private final float[] py = new float[LATO * 2 + 8];

    // Esito della grandezza in esame, prima di sapere se è il migliore
    private int eForma;
    private int eVertici;
    private final float[] eContorno = new float[MAX_VERTICI * 2];
    private final float[] eAngoli = new float[8];
    private float eArea;
    private float eMinX;
    private float eMaxX;
    private float eMinY;
    private float eMaxY;

    /**
     * Cerca l'oggetto attorno al punto (sx, sy) di un'immagine a colori data come la dà una fotocamera: la luce a
     * grandezza piena, i due colori a metà grandezza (larghi e alti la metà, arrotondata in su).
     */
    boolean cerca(byte[] y, byte[] u, byte[] v, int w, int h, float sx, float sy) {
        if (w < 32 || h < 32 || !(sx >= 2f) || !(sy >= 2f) || !(sx < w - 2f) || !(sy < h - 2f)) return false;
        iy = y;
        iu = u;
        iv = v;
        iw = w;
        ih = h;
        ridotte = 0;
        boolean trovato = false;
        float minX = 0f, maxX = 0f, minY = 0f, maxY = 0f;
        int aVuoto = 0;
        long scade = limite > 0L ? System.nanoTime() + limite * 1000000L : 0L;
        for (int l = 0; l < 6; l++) {
            int p = 1 << l;
            if ((w >> l) < 24 || (h >> l) < 24) break;
            if (scade != 0L && l > 0 && System.nanoTime() > scade) break;
            int esito = guarda(sx, sy, sx, sy, l);
            if (esito == TOCCA) {
                // L'oggetto esce dalla finestra da una parte: la si sposta di quanto basta a farcelo stare, se ci
                // sta. A una grandezza più grossa i bordi sottili si perdono, e conviene guardarlo qui
                boolean sinistra = (oLati & 1) != 0, destra = (oLati & 2) != 0, alto = (oLati & 4) != 0, basso = (oLati & 8) != 0;
                float dx = 0f, dy = 0f;
                if (sinistra != destra) dx = sinistra ? -(fw - 5 - bx1) : bx0 - 4;
                if (alto != basso) dy = alto ? -(fh - 5 - by1) : by0 - 4;
                boolean possibile = !(sinistra && destra) && !(alto && basso) && (sinistra == destra || (sinistra ? dx < 0f : dx > 0f)) && (alto == basso || (alto ? dy < 0f : dy > 0f));
                if (possibile) esito = guarda(sx, sy, x0 + fw * p / 2f + dx * p, y0 + fh * p / 2f + dy * p, l);
            }
            if (esito == TROVATA) {
                boolean prendi = !trovato;
                // A una grandezza più grossa si prende solo un oggetto più grande che contiene quello di prima
                if (trovato && eArea >= 1.5f * area && eMinX <= minX + p && eMaxX >= maxX - p && eMinY <= minY + p && eMaxY >= maxY - p) {
                    prendi = true;
                    // Enormemente più grande va bene solo se il mirino era su una lettera di una scritta (dentro
                    // ci sono le altre lettere). Altrimenti è lo sfondo attorno a un cartello lontano
                    if (eArea > 16f * area) {
                        int piccola = Math.max(1, Math.round(area / (p * p)));
                        prendi = fratelliFuori(piccola, (minX - x0) / p, (maxX - x0) / p, (minY - y0) / p, (maxY - y0) / p) >= 2;
                    }
                }
                if (prendi) {
                    trovato = true;
                    tieni(l);
                    minX = eMinX;
                    maxX = eMaxX;
                    minY = eMinY;
                    maxY = eMaxY;
                    aVuoto = 0;
                } else {
                    aVuoto++;
                }
                // Se attorno non c'è niente che arrivi al bordo della finestra, più grande di così non c'è niente
                if (!aperta && !dentro) break;
            } else if (trovato) {
                aVuoto++;
            }
            // Più in grande l'oggetto trovato diventa piccolo e i cartelli vicini si confondono tra loro: dopo due
            // grandezze che non hanno dato niente di più grande ci si ferma
            if (trovato && aVuoto >= 2) break;
            // Tutta l'immagine è già stata guardata
            if (fw * p >= w - p && fh * p >= h - p) break;
        }
        if (!trovato || livello == 0) return trovato;
        if (scade != 0L && System.nanoTime() > scade) return true;
        // Trovato a una grandezza grossa perché il mirino non era al centro: se a una più fine l'oggetto sta nella
        // finestra messa attorno a lui, lo si riguarda lì, dove i bordi sono più precisi
        float lato = Math.max(maxX - minX, maxY - minY);
        int fine = 0;
        while (fine < livello && (LATO << fine) < 1.25f * lato) fine++;
        if (fine < livello) {
            int esito = guarda(sx, sy, (minX + maxX) / 2f, (minY + maxY) / 2f, fine);
            float scarto = 0.12f * lato + (1 << livello);
            if (esito == TROVATA && Math.abs(eMinX - minX) <= scarto && Math.abs(eMaxX - maxX) <= scarto && Math.abs(eMinY - minY) <= scarto && Math.abs(eMaxY - maxY) <= scarto) tieni(fine);
        }
        return true;
    }

    private void tieni(int l) {
        forma = eForma;
        vertici = eVertici;
        System.arraycopy(eContorno, 0, contorno, 0, eVertici * 2);
        System.arraycopy(eAngoli, 0, angoli, 0, 8);
        area = eArea;
        livello = l;
    }

    /**
     * Per le prove: guarda una sola grandezza e copia le zone trovate (una per punto della finestra) e l'oggetto
     * (1 dove c'è). In `misure` mette larghezza e altezza della finestra, la sua origine e il passo.
     */
    int spia(byte[] y, byte[] u, byte[] v, int w, int h, float sx, float sy, int l, int[] zoneFuori, byte[] oggetto, int[] misure) {
        iy = y;
        iu = u;
        iv = v;
        iw = w;
        ih = h;
        ridotte = 0;
        int esito = guarda(sx, sy, sx, sy, l);
        int n = fw * fh;
        System.arraycopy(etichetta, 0, zoneFuori, 0, n);
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) oggetto[k] = (byte) (esito != TOCCA && zone > 0 && !eFuori(i, j) ? 1 : 0);
        }
        misure[0] = fw;
        misure[1] = fh;
        misure[2] = x0;
        misure[3] = y0;
        misure[4] = passo;
        return esito;
    }

    // ---- Una grandezza ----

    /** Guarda attorno al mirino (sx, sy) a una grandezza, con la finestra messa attorno al punto (cx, cy). */
    private int guarda(float sx, float sy, float cx, float cy, int l) {
        finestra(cx, cy, l);
        int semeX = (int) ((sx - x0) / passo);
        int semeY = (int) ((sy - y0) / passo);
        if (semeX < 1 || semeY < 1 || semeX >= fw - 1 || semeY >= fh - 1) return NIENTE;
        dividi();
        if (zone == 0) return NIENTE;
        int seme = etichetta[semeY * fw + semeX];
        if (seme < 0) return NIENTE;

        java.util.Arrays.fill(membro, 0, zone, false);
        membro[seme] = true;
        aperta = false;
        estranei = 0;
        riempi();
        if (DIARIO && oTocca) System.out.println(" livello " + l + ": la zona del mirino tocca il bordo " + oLati);
        if (oTocca) return TOCCA;
        for (int giro = 0; giro < 24; giro++) {
            int quante = attorno();
            if (quante == 0) break;
            // Prima i pezzi che riempiono una rientranza: una scritta che arriva al bordo, la barra di un divieto,
            // un pezzo dello stesso cartello che la luce ha reso di un'altra tinta
            if (DIARIO) System.out.println(" giro " + giro + ": piena " + oConvessa + " area " + oArea + " " + (oMaxX - oMinX + 1) + "x" + (oMaxY - oMinY + 1) + " attorno " + gTutto + " chiuso " + gChiuso + " tinta " + gClasse + "/" + gClasseChiuso + " candidate " + quante);
            if (oConvessa < SENZA_RIENTRANZE && rientranze(quante, Integer.MAX_VALUE, false)) continue;
            float piena = oConvessa;
            boolean eraPiena = piena >= CONVESSA;
            // Una forma piena si allarga solo a ciò che la lascia piena; una che non lo è, a ciò che la migliora
            float soglia = eraPiena ? Math.max(PIENA_CON_CORNICE, piena - PEGGIO) : piena + 0.004f;
            // Tutti i pezzi chiusi attorno, se insieme fanno il giro: il mirino sta dentro qualcosa
            if (gChiuso >= AVVOLGE_TUTTE * gTutto && prova(quante, TUTTE, eraPiena ? soglia : piena - 0.02f, eraPiena, !eraPiena)) continue;
            // La sola tinta che fa più di metà giro: è la cornice. Il palo e le foglie non fanno il giro
            if (gClasseChiuso >= AVVOLGE * gTutto && prova(quante, TINTA, soglia, eraPiena, true)) continue;
            // Un cartello a fasce: oltre una fascia di un altro colore ce n'è un'altra del colore di questa
            if (fasce(quante, soglia, eraPiena)) continue;
            break;
        }
        // Com'è il giro dell'oggetto finito: dice se conviene guardare più in grande
        attorno();
        dentro = gTutto > 0 && gChiuso >= AVVOLGE_TUTTE * gTutto;
        if (DIARIO) System.out.println(" livello " + l + " finestra " + fw + "x" + fh + " zone " + zone + ": piena " + oConvessa + " area " + oArea + " " + (oMaxX - oMinX + 1) + "x" + (oMaxY - oMinY + 1) + " valido " + valido() + " aperta " + aperta + " dentro " + dentro);
        if (!valido()) return NIENTE;
        descrivi();
        return TROVATA;
    }

    /**
     * Guarda che cosa gira attorno all'oggetto. Mette in `candidate` le zone chiuse (che non arrivano al bordo della
     * finestra) che lo toccano, da quella che lo tocca di più, e in `stessa` se hanno la tinta di ciò che lo tocca
     * di più in assoluto. Conta il giro: tutto, quello della tinta che tocca di più, quello delle zone chiuse.
     */
    private int attorno() {
        java.util.Arrays.fill(conta, 0, zone, 0);
        java.util.Arrays.fill(contaG, 0, zone, 0);
        int grande = maggiore();
        gTutto = 0;
        for (int j = oMinY; j <= oMaxY; j++) {
            for (int i = oMinX, k = j * fw + oMinX; i <= oMaxX; i++, k++) {
                if (fuori[k] != 0) continue;
                int g = etichetta[k] == grande ? 1 : 0;
                if (i > 0 && eFuori(i - 1, j)) {
                    conta[etichetta[k - 1]]++;
                    contaG[etichetta[k - 1]] += g;
                    gTutto++;
                }
                if (i < fw - 1 && eFuori(i + 1, j)) {
                    conta[etichetta[k + 1]]++;
                    contaG[etichetta[k + 1]] += g;
                    gTutto++;
                }
                if (j > 0 && eFuori(i, j - 1)) {
                    conta[etichetta[k - fw]]++;
                    contaG[etichetta[k - fw]] += g;
                    gTutto++;
                }
                if (j < fh - 1 && eFuori(i, j + 1)) {
                    conta[etichetta[k + fw]]++;
                    contaG[etichetta[k + fw]] += g;
                    gTutto++;
                }
            }
        }
        int prima = -1;
        for (int z = 0; z < zone; z++) if (conta[z] > 0 && (prima < 0 || conta[z] > conta[prima])) prima = z;
        gClasse = 0;
        gClasseChiuso = 0;
        gChiuso = 0;
        int alBordo = 0;
        int quante = 0;
        for (int z = 0; z < zone; z++) {
            if (conta[z] == 0) continue;
            boolean uguale = famiglia(z, prima);
            if (uguale) gClasse += conta[z];
            if (zBordo[z]) {
                alBordo += conta[z];
                continue;
            }
            gChiuso += conta[z];
            if (uguale) gClasseChiuso += conta[z];
            // In ordine, da quella che tocca di più
            int posto;
            if (quante < candidate.length) {
                posto = quante++;
            } else {
                posto = candidate.length - 1;
                if (conta[candidate[posto]] >= conta[z]) continue;
            }
            while (posto > 0 && conta[candidate[posto - 1]] < conta[z]) {
                candidate[posto] = candidate[posto - 1];
                stessa[posto] = stessa[posto - 1];
                posto--;
            }
            candidate[posto] = z;
            stessa[posto] = uguale;
        }
        aperta = gTutto > 0 && (alBordo >= ATTORNO * gTutto || (gClasse >= AVVOLGE * gTutto && gClasseChiuso < AVVOLGE * gTutto));
        return quante;
    }

    /**
     * Prova ad aggiungere, uno alla volta, i pezzi che riempiono una rientranza: quelli che rendono la forma più
     * piena. Un pezzo che non c'entra la rende meno piena, e resta fuori.
     */
    /** Quanti punti si possono ancora aggiungere, pezzo dopo pezzo, per completare una forma in prova. */
    private int scorta;

    /** Quanti punti di un altro colore sono entrati a riempire le rientranze, da quando si guarda questa finestra. */
    private int estranei;

    private boolean rientranze(int quante, int pezzoMassimo, boolean contata) {
        float piena = oConvessa;
        boolean presa = false;
        int prove = Math.min(quante, 10);
        int grande = maggiore();
        for (int i = 0; i < prove; i++) {
            int z = candidate[i];
            if (membro[z] || zq[z] > pezzoMassimo || (contata && zq[z] > scorta)) continue;
            // Un pezzo di un altro colore che riempie una rientranza è una scritta o un disegno: piccolo. I pezzi
            // grandi di un altro colore sono lo sfondo che sta tra due cartelli vicini
            boolean estraneo = grande >= 0 && !famiglia(z, grande);
            // (non vale per ciò che gira attorno a più di metà dell'oggetto: quello è il fondo su cui sta un disegno)
            if (estraneo && conta[z] * 20 < gTutto * 11 && (zq[z] * 5 > oArea || (estranei + zq[z]) * 10 > oArea * 3)) continue;
            int areaPrima = oArea;
            membro[z] = true;
            riempi();
            if (!oTocca && oConvessa >= piena + 0.004f) {
                piena = oConvessa;
                presa = true;
                if (contata) scorta -= zq[z];
                if (estraneo) estranei += zq[z];
            } else {
                membro[z] = false;
            }
        }
        riempi();
        return presa;
    }

    /**
     * Prova ad aggiungere i pezzi che girano attorno: tutti, o solo quelli della tinta che gira di più. Li tiene se
     * la forma resta piena almeno quanto la soglia.
     */
    private boolean prova(int quante, int modo, float soglia, boolean eraPiena, boolean completa) {
        boolean validoPrima = eraPiena && valido();
        int areaPrima = oArea;
        int grande = maggiore();
        System.arraycopy(membro, 0, salvato, 0, zone);
        int prima = -1;
        for (int i = 0; i < quante; i++) {
            if (modo == TINTA && !stessa[i]) continue;
            membro[candidate[i]] = true;
            if (prima < 0) prima = candidate[i];
        }
        if (prima < 0) return false;
        if (DIARIO) System.out.println("  prova " + (modo == TUTTE ? "tutte" : "tinta") + " piena " + oConvessa + " soglia " + soglia + " area " + oArea);
        return decidi(soglia, validoPrima, areaPrima, grande, prima, completa);
    }

    /**
     * Dopo un'aggiunta di prova: lascia che la forma si completi (i pezzi che ne riempiono le rientranze) e decide
     * se tenerla. Se no, rimette tutto com'era.
     */
    private boolean decidi(float soglia, boolean validoPrima, int areaPrima, int grande, int prima, boolean completa) {
        riempi();
        if (DIARIO) System.out.println("    aggiunta: tocca " + oTocca + " piena " + oConvessa + " area " + oArea);
        // I pezzi che completano la forma sono piccoli: se per farla tornare piena serve aggiungerne di grandi,
        // l'aggiunta era sbagliata (per esempio il cartello accanto)
        // (un pezzo piccolo può però chiudere un anello, e allora ciò che l'anello racchiude entra da sé)
        scorta = oArea * 3 / 10;
        for (int r = 0; completa && r < 4 && !oTocca && oConvessa < SENZA_RIENTRANZE; r++) {
            int q = attorno();
            if (q == 0 || !rientranze(q, Math.max(12, oArea * 3 / 20), true)) break;
        }
        boolean bene = !oTocca && oConvessa >= soglia;
        // Un salto grande va bene se è la stessa tinta (il mirino era nel buco di una lettera) o se dentro ci sono
        // altri pezzi come quello di prima (le altre lettere della scritta). Altrimenti l'oggetto era già intero,
        // e questo è ciò su cui è montato: una porta, un pannello
        if (bene && validoPrima && oArea > SALTO * areaPrima) {
            boolean uguale = grande >= 0 && dista(zy[grande], zu[grande], zv[grande], zy[prima], zu[prima], zv[prima]) <= SIMILE2;
            if (!uguale && fratelli(areaPrima) < 2) bene = false;
        }
        if (DIARIO) System.out.println("    " + (bene ? "tenuta" : "scartata") + ": tocca " + oTocca + " piena " + oConvessa + " area " + oArea);
        if (bene) return true;
        System.arraycopy(salvato, 0, membro, 0, zone);
        riempi();
        attorno();
        return false;
    }

    /**
     * Un cartello diviso in fasce: il senso vietato visto da lontano (rosso, barra bianca, rosso), le frecce a
     * strisce, una scritta grande che taglia il fondo in due. Si prende un pezzo vicino dello stesso colore, oppure
     * una fascia di un altro colore insieme al pezzo dello stesso colore che le sta oltre, se la forma resta piena.
     */
    private boolean fasce(int quante, float soglia, boolean eraPiena) {
        boolean validoPrima = eraPiena && valido();
        int areaPrima = oArea;
        int grande = maggiore();
        if (grande < 0 || areaPrima < 40) return false;
        int n = Math.min(quante, fasciaZ.length);
        int quanteFasce = 0;
        for (int i = 0; i < quante && quanteFasce < fasciaZ.length; i++) {
            int z = candidate[i];
            // La fascia tocca il fondo stesso dell'oggetto. Se tocca la sua cornice, l'oggetto è già intero e
            // quello accanto è un altro cartello
            if (contaG[z] * 2 < conta[z]) continue;
            fasciaZ[quanteFasce] = z;
            fasciaTocco[quanteFasce] = conta[z];
            quanteFasce++;
        }
        n = quanteFasce;
        int giro = gTutto;
        for (int i = 0; i < n; i++) {
            int z = fasciaZ[i];
            if (fasciaTocco[i] * 12 < giro) continue;
            if (famiglia(z, grande)) {
                // Due pezzi dello stesso cartello si toccano per un lungo tratto; due cartelli vicini dello stesso
                // colore per poco
                if (zq[z] * 10 < areaPrima || fasciaTocco[i] * 20 < giro * 3) continue;
                System.arraycopy(membro, 0, salvato, 0, zone);
                membro[z] = true;
                if (DIARIO) System.out.println("  fascia dello stesso colore");
                if (decidi(soglia, validoPrima, areaPrima, grande, z, true)) return true;
                continue;
            }
            // Che cosa c'è oltre questa fascia
            int oltre = 0;
            for (int j = zy0[z]; j <= zy1[z]; j++) {
                for (int x = zx0[z], k = j * fw + zx0[z]; x <= zx1[z]; x++, k++) {
                    if (etichetta[k] != z) continue;
                    for (int d = 0; d < 4; d++) {
                        int q;
                        if (d == 0) {
                            if (x == 0) continue;
                            q = k - 1;
                        } else if (d == 1) {
                            if (x == fw - 1) continue;
                            q = k + 1;
                        } else if (d == 2) {
                            if (j == 0) continue;
                            q = k - fw;
                        } else {
                            if (j == fh - 1) continue;
                            q = k + fw;
                        }
                        int altra = etichetta[q];
                        if (altra == z || membro[altra] || zBordo[altra] || zq[altra] * 10 < areaPrima || !famiglia(altra, grande)) continue;
                        int t = 0;
                        while (t < oltre && oltreZ[t] != altra) t++;
                        if (t == oltre) {
                            if (oltre == oltreZ.length) continue;
                            oltreZ[oltre] = altra;
                            oltreTocco[oltre] = 0;
                            oltre++;
                        }
                        oltreTocco[t]++;
                    }
                }
            }
            for (int prove = 0; prove < 2; prove++) {
                int scelta = -1;
                for (int t = 0; t < oltre; t++) if (oltreTocco[t] >= 3 && (scelta < 0 || oltreTocco[t] > oltreTocco[scelta])) scelta = t;
                if (scelta < 0) break;
                oltreTocco[scelta] = 0;
                System.arraycopy(membro, 0, salvato, 0, zone);
                membro[z] = true;
                membro[oltreZ[scelta]] = true;
                if (DIARIO) System.out.println("  fascia con il pezzo oltre");
                if (decidi(soglia, validoPrima, areaPrima, grande, z, true)) return true;
            }
        }
        return false;
    }

    /** Due zone sono della stessa famiglia di tinta: stesso colore, anche se una è in ombra e l'altra al sole. */
    private boolean famiglia(int a, int b) {
        int dy = zy[a] - zy[b];
        int du = zu[a] - zu[b];
        int dv = zv[a] - zv[b];
        return dy * dy / 4 + du * du + dv * dv <= SIMILE2;
    }

    /** La zona più grande tra quelle che fanno l'oggetto. */
    private int maggiore() {
        int scelta = -1;
        for (int z = 0; z < zone; z++) if (membro[z] && (scelta < 0 || zq[z] > zq[scelta])) scelta = z;
        return scelta;
    }

    /** L'oggetto è una forma piena, né troppo piccola né un filo. */
    private boolean valido() {
        int larga = oMaxX - oMinX + 1;
        int alta = oMaxY - oMinY + 1;
        if (oTocca || oArea < 110 || larga < 12 || alta < 12) return false;
        if (larga > 8 * alta || alta > 8 * larga) return false;
        return oConvessa >= CONVESSA;
    }

    /** Quante altre zone, grandi almeno un po', stanno dentro l'oggetto senza farne parte: le altre lettere di una scritta. */
    private int fratelli(int areaPrima) {
        java.util.Arrays.fill(dentroZona, 0, zone, 0);
        for (int j = oMinY; j <= oMaxY; j++) {
            for (int i = oMinX, k = j * fw + oMinX; i <= oMaxX; i++, k++) {
                if (fuori[k] == 0 && !membro[etichetta[k]]) dentroZona[etichetta[k]]++;
            }
        }
        int soglia = Math.max(8, areaPrima / 10);
        int quanti = 0;
        for (int z = 0; z < zone; z++) if (dentroZona[z] >= soglia) quanti++;
        return quanti;
    }

    /** Come sopra, ma conta solo i pezzi grandi all'incirca come l'oggetto di prima e che stanno fuori dal suo riquadro. */
    private int fratelliFuori(int areaPrima, float ax0, float ax1, float ay0, float ay1) {
        java.util.Arrays.fill(dentroZona, 0, zone, 0);
        for (int j = oMinY; j <= oMaxY; j++) {
            for (int i = oMinX, k = j * fw + oMinX; i <= oMaxX; i++, k++) {
                if (fuori[k] == 0 && !membro[etichetta[k]]) dentroZona[etichetta[k]]++;
            }
        }
        int soglia = Math.max(6, areaPrima / 10);
        int quanti = 0;
        for (int z = 0; z < zone; z++) {
            if (dentroZona[z] < soglia || dentroZona[z] > areaPrima * 10L) continue;
            float mx = (zx0[z] + zx1[z] + 1) / 2f;
            float my = (zy0[z] + zy1[z] + 1) / 2f;
            if (mx >= ax0 && mx <= ax1 && my >= ay0 && my <= ay1) continue;
            quanti++;
        }
        return quanti;
    }

    // ---- Finestra ----

    /** Prepara le riduzioni dell'immagine fino alla grandezza chiesta: ognuna è la media, a quattro a quattro, di quella prima. */
    private void riduci(int fino) {
        while (ridotte < fino) {
            int l = ridotte + 1;
            int lw = iw >> l;
            int lh = ih >> l;
            int n = lw * lh;
            if (ry[l] == null || ry[l].length < n) {
                ry[l] = new byte[n];
                ru[l] = new byte[n];
                rv[l] = new byte[n];
            }
            byte[] daY = l == 1 ? iy : ry[l - 1];
            int daW = l == 1 ? iw : iw >> (l - 1);
            byte[] aY = ry[l];
            for (int j = 0; j < lh; j++) {
                int su = (j * 2) * daW;
                int giu = su + daW;
                for (int i = 0, k = j * lw; i < lw; i++, k++) {
                    int a = i * 2;
                    aY[k] = (byte) (((daY[su + a] & 0xFF) + (daY[su + a + 1] & 0xFF) + (daY[giu + a] & 0xFF) + (daY[giu + a + 1] & 0xFF) + 2) >> 2);
                }
            }
            if (l == 1) {
                // I colori arrivano già a metà grandezza
                int cw = (iw + 1) / 2;
                for (int j = 0; j < lh; j++) {
                    System.arraycopy(iu, j * cw, ru[1], j * lw, lw);
                    System.arraycopy(iv, j * cw, rv[1], j * lw, lw);
                }
            } else {
                int cw = iw >> (l - 1);
                byte[] daU = ru[l - 1];
                byte[] daV = rv[l - 1];
                for (int j = 0; j < lh; j++) {
                    int su = (j * 2) * cw;
                    int giu = su + cw;
                    for (int i = 0, k = j * lw; i < lw; i++, k++) {
                        int a = i * 2;
                        ru[l][k] = (byte) (((daU[su + a] & 0xFF) + (daU[su + a + 1] & 0xFF) + (daU[giu + a] & 0xFF) + (daU[giu + a + 1] & 0xFF) + 2) >> 2);
                        rv[l][k] = (byte) (((daV[su + a] & 0xFF) + (daV[su + a + 1] & 0xFF) + (daV[giu + a] & 0xFF) + (daV[giu + a + 1] & 0xFF) + 2) >> 2);
                    }
                }
            }
            ridotte = l;
        }
    }

    /** Copia la finestra della grandezza `l` attorno al punto (cx, cy) dell'immagine intera. */
    private void finestra(float cx, float cy, int l) {
        passo = 1 << l;
        int lw = iw >> l;
        int lh = ih >> l;
        fw = Math.min(LATO, lw);
        fh = Math.min(LATO, lh);
        int ox = Math.max(0, Math.min(lw - fw, Math.round(cx / passo - fw / 2f)));
        int oy = Math.max(0, Math.min(lh - fh, Math.round(cy / passo - fh / 2f)));
        if (l == 0) {
            ox &= ~1;
            oy &= ~1;
        }
        x0 = ox * passo;
        y0 = oy * passo;
        if (l == 0) {
            int cw = (iw + 1) / 2;
            int ch = (ih + 1) / 2;
            for (int j = 0; j < fh; j++) {
                int riga = (oy + j) * iw + ox;
                int rigaC = Math.min(ch - 1, (oy + j) >> 1) * cw;
                for (int i = 0, k = j * fw; i < fw; i++, k++) {
                    copia[k] = iy[riga + i] & 0xFF;
                    int c = rigaC + Math.min(cw - 1, (ox + i) >> 1);
                    lu[k] = iu[c] & 0xFF;
                    lv[k] = iv[c] & 0xFF;
                }
            }
            // A grandezza piena la luce porta la grana del sensore: una media su nove punti la spiana
            for (int j = 0; j < fh; j++) {
                int su = Math.max(0, j - 1) * fw;
                int qui = j * fw;
                int giu = Math.min(fh - 1, j + 1) * fw;
                for (int i = 0; i < fw; i++) {
                    int a = Math.max(0, i - 1);
                    int b = Math.min(fw - 1, i + 1);
                    ly[qui + i] = (copia[su + a] + copia[su + i] + copia[su + b] + copia[qui + a] + copia[qui + i] + copia[qui + b] + copia[giu + a] + copia[giu + i] + copia[giu + b] + 4) / 9;
                }
            }
            return;
        }
        riduci(l);
        byte[] daY = ry[l];
        byte[] daU = ru[l];
        byte[] daV = rv[l];
        for (int j = 0; j < fh; j++) {
            int riga = (oy + j) * lw + ox;
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                ly[k] = daY[riga + i] & 0xFF;
                lu[k] = daU[riga + i] & 0xFF;
                lv[k] = daV[riga + i] & 0xFF;
            }
        }
    }

    /** Distanza tra due tinte, al quadrato. La luce pesa meno del colore: un'ombra non cambia la tinta di un cartello. */
    private static int dista(int y1, int u1, int v1, int y2, int u2, int v2) {
        int dy = y1 - y2;
        int du = u1 - u2;
        int dv = v1 - v2;
        return dy * dy * 3 / 5 + du * du + dv * dv;
    }

    // ---- Zone di tinta unita ----

    private void spazio(int quante) {
        if (quante <= zq.length) return;
        int n = Math.max(quante, zq.length * 2);
        zq = java.util.Arrays.copyOf(zq, n);
        zy = java.util.Arrays.copyOf(zy, n);
        zu = java.util.Arrays.copyOf(zu, n);
        zv = java.util.Arrays.copyOf(zv, n);
        zBordo = java.util.Arrays.copyOf(zBordo, n);
        zViva = java.util.Arrays.copyOf(zViva, n);
        membro = java.util.Arrays.copyOf(membro, n);
        conta = java.util.Arrays.copyOf(conta, n);
        contaG = java.util.Arrays.copyOf(contaG, n);
        dentroZona = java.util.Arrays.copyOf(dentroZona, n);
        zx0 = java.util.Arrays.copyOf(zx0, n);
        zx1 = java.util.Arrays.copyOf(zx1, n);
        zy0 = java.util.Arrays.copyOf(zy0, n);
        zy1 = java.util.Arrays.copyOf(zy1, n);
        salvato = java.util.Arrays.copyOf(salvato, n);
        genitore = java.util.Arrays.copyOf(genitore, n);
    }

    /** Divide la finestra in zone: ogni punto finisce in una. */
    private void dividi() {
        int n = fw * fh;
        // Un punto è «piatto» se i quattro vicini hanno la sua tinta: i bordi tra due tinte non lo sono
        java.util.Arrays.fill(piatto, 0, n, true);
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                if (i < fw - 1 && dista(ly[k], lu[k], lv[k], ly[k + 1], lu[k + 1], lv[k + 1]) > PIATTO2) {
                    piatto[k] = false;
                    piatto[k + 1] = false;
                }
                if (j < fh - 1 && dista(ly[k], lu[k], lv[k], ly[k + fw], lu[k + fw], lv[k + fw]) > PIATTO2) {
                    piatto[k] = false;
                    piatto[k + fw] = false;
                }
            }
        }
        for (int k = 0; k < n; k++) etichetta[k] = piatto[k] ? -1 : -2;
        zone = 0;
        // Le zone piatte: crescono da un punto finché la tinta resta quella
        for (int k = 0; k < n; k++) {
            if (etichetta[k] != -1) continue;
            cresci(k, zone, -1, SIMILE2, MINIMA);
        }
        int piatte = zone;
        // I punti rimasti fuori si raggruppano anche loro per tinta: sono le strisce sottili, cioè le cornici strette
        // viste da lontano, oppure le sfumature tra una zona e l'altra
        for (int k = 0; k < n; k++) {
            if (etichetta[k] != -2) continue;
            cresci(k, zone, -2, STRISCIA2, MINIMA_STRISCIA);
        }
        // Una striscia che ha la tinta di mezzo tra due cose che tocca è una sfumatura, non una cornice: si scioglie
        if (zone > piatte) sciogli(piatte);
        assegna();
        unisci();
        // Le zone, rifatte con tutti i punti
        java.util.Arrays.fill(zq, 0, zone, 0);
        java.util.Arrays.fill(zy, 0, zone, 0);
        java.util.Arrays.fill(zu, 0, zone, 0);
        java.util.Arrays.fill(zv, 0, zone, 0);
        java.util.Arrays.fill(zBordo, 0, zone, false);
        java.util.Arrays.fill(zx0, 0, zone, fw);
        java.util.Arrays.fill(zx1, 0, zone, -1);
        java.util.Arrays.fill(zy0, 0, zone, fh);
        java.util.Arrays.fill(zy1, 0, zone, -1);
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                int z = etichetta[k];
                if (z < 0) continue;
                zq[z]++;
                zy[z] += ly[k];
                zu[z] += lu[k];
                zv[z] += lv[k];
                if (i == 0 || j == 0 || i == fw - 1 || j == fh - 1) zBordo[z] = true;
                if (i < zx0[z]) zx0[z] = i;
                if (i > zx1[z]) zx1[z] = i;
                if (j < zy0[z]) zy0[z] = j;
                if (j > zy1[z]) zy1[z] = j;
            }
        }
        for (int z = 0; z < zone; z++) {
            if (zq[z] == 0) continue;
            zy[z] /= zq[z];
            zu[z] /= zq[z];
            zv[z] /= zq[z];
        }
    }

    /**
     * Fa crescere una zona dal punto dato, tra i punti che hanno l'etichetta `libero`. Se resta più piccola del
     * minimo i suoi punti tornano «avanzi» (-3) e la zona non nasce.
     */
    private void cresci(int da, int z, int libero, int soglia, int minimo) {
        spazio(z + 1);
        int testa = 0;
        int fine = 0;
        coda[fine++] = da;
        etichetta[da] = z;
        long sy = ly[da];
        long su = lu[da];
        long sv = lv[da];
        int quanti = 1;
        while (testa < fine) {
            int k = coda[testa++];
            int i = k % fw;
            int j = k / fw;
            int my = (int) (sy / quanti);
            int mu = (int) (su / quanti);
            int mv = (int) (sv / quanti);
            for (int d = 0; d < 4; d++) {
                int q;
                if (d == 0) {
                    if (i == 0) continue;
                    q = k - 1;
                } else if (d == 1) {
                    if (i == fw - 1) continue;
                    q = k + 1;
                } else if (d == 2) {
                    if (j == 0) continue;
                    q = k - fw;
                } else {
                    if (j == fh - 1) continue;
                    q = k + fw;
                }
                if (etichetta[q] != libero) continue;
                if (dista(ly[q], lu[q], lv[q], my, mu, mv) > soglia) continue;
                etichetta[q] = z;
                coda[fine++] = q;
                sy += ly[q];
                su += lu[q];
                sv += lv[q];
                quanti++;
            }
        }
        if (quanti < minimo) {
            for (int t = 0; t < fine; t++) etichetta[coda[t]] = -3;
            return;
        }
        zq[z] = quanti;
        zy[z] = (int) (sy / quanti);
        zu[z] = (int) (su / quanti);
        zv[z] = (int) (sv / quanti);
        zViva[z] = true;
        zone = z + 1;
    }

    /** Scioglie le strisce (zone da `piatte` in su) che sono la sfumatura tra due cose vicine. */
    private void sciogli(int piatte) {
        int strisce = zone - piatte;
        // Per ogni striscia, le zone che tocca di più: fino a sei
        if (vicine.length < strisce * 6) {
            vicine = new int[strisce * 6];
            tocchi = new int[strisce * 6];
        }
        java.util.Arrays.fill(vicine, 0, strisce * 6, -1);
        java.util.Arrays.fill(tocchi, 0, strisce * 6, 0);
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                int z = etichetta[k];
                if (z < piatte) continue;
                int base = (z - piatte) * 6;
                for (int d = 0; d < 4; d++) {
                    int q;
                    if (d == 0) {
                        if (i == 0) continue;
                        q = k - 1;
                    } else if (d == 1) {
                        if (i == fw - 1) continue;
                        q = k + 1;
                    } else if (d == 2) {
                        if (j == 0) continue;
                        q = k - fw;
                    } else {
                        if (j == fh - 1) continue;
                        q = k + fw;
                    }
                    int altra = etichetta[q];
                    if (altra < 0 || altra == z) continue;
                    int posto = -1;
                    for (int t = 0; t < 6; t++) {
                        if (vicine[base + t] == altra) {
                            posto = t;
                            break;
                        }
                        if (vicine[base + t] < 0 && posto < 0) posto = t;
                    }
                    if (posto < 0) continue;
                    vicine[base + posto] = altra;
                    tocchi[base + posto]++;
                }
            }
        }
        for (int s = 0; s < strisce; s++) {
            int z = piatte + s;
            int base = s * 6;
            boolean sfumatura = false;
            int una = -1;
            int quanteVicine = 0;
            for (int a = 0; a < 6 && !sfumatura; a++) {
                int za = vicine[base + a];
                if (za < 0 || tocchi[base + a] < 2) continue;
                quanteVicine++;
                una = za;
                double da = Math.sqrt(dista(zy[z], zu[z], zv[z], zy[za], zu[za], zv[za]));
                for (int b = a + 1; b < 6; b++) {
                    int zb = vicine[base + b];
                    if (zb < 0 || tocchi[base + b] < 2) continue;
                    double db = Math.sqrt(dista(zy[z], zu[z], zv[z], zy[zb], zu[zb], zv[zb]));
                    double ab = Math.sqrt(dista(zy[za], zu[za], zv[za], zy[zb], zu[zb], zv[zb]));
                    if (ab >= 20 && da + db <= 1.25 * ab) {
                        sfumatura = true;
                        break;
                    }
                }
            }
            // Con una sola vicina: se ha quasi la sua tinta ne è il bordo sfumato
            if (!sfumatura && quanteVicine == 1 && dista(zy[z], zu[z], zv[z], zy[una], zu[una], zv[una]) <= SIMILE2) sfumatura = true;
            zViva[z] = !sfumatura;
        }
        int n = fw * fh;
        for (int k = 0; k < n; k++) {
            int z = etichetta[k];
            if (z >= piatte && !zViva[z]) etichetta[k] = -3;
        }
    }

    private int radice(int z) {
        while (genitore[z] != z) {
            genitore[z] = genitore[genitore[z]];
            z = genitore[z];
        }
        return z;
    }

    /**
     * Unisce le zone che si toccano e hanno la stessa tinta: erano una zona sola, spezzata da una riga di grana.
     * Due zone con una tinta anche poco diversa restano divise: tra loro c'è un bordo vero, per quanto debole.
     */
    private void unisci() {
        for (int z = 0; z < zone; z++) {
            genitore[z] = z;
            // Da medie a somme, per poterle unire
            zy[z] *= zq[z];
            zu[z] *= zq[z];
            zv[z] *= zq[z];
        }
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                int a = etichetta[k];
                if (a < 0) continue;
                for (int d = 0; d < 2; d++) {
                    if (d == 0 ? i == fw - 1 : j == fh - 1) continue;
                    int b = etichetta[d == 0 ? k + 1 : k + fw];
                    if (b < 0 || b == a) continue;
                    int ra = radice(a);
                    int rb = radice(b);
                    if (ra == rb || zq[ra] == 0 || zq[rb] == 0) continue;
                    if (dista(zy[ra] / zq[ra], zu[ra] / zq[ra], zv[ra] / zq[ra], zy[rb] / zq[rb], zu[rb] / zq[rb], zv[rb] / zq[rb]) > UNISCI2) continue;
                    genitore[rb] = ra;
                    zq[ra] += zq[rb];
                    zy[ra] += zy[rb];
                    zu[ra] += zu[rb];
                    zv[ra] += zv[rb];
                }
            }
        }
        int n = fw * fh;
        for (int k = 0; k < n; k++) if (etichetta[k] >= 0) etichetta[k] = radice(etichetta[k]);
    }

    /** Dà una zona a ogni punto che non ne ha: quella, tra le vicine, che ha la tinta più simile alla sua. */
    private void assegna() {
        int n = fw * fh;
        System.arraycopy(etichetta, 0, copia, 0, n);
        int[] chi = new int[6];
        int[] sy = new int[6];
        int[] su = new int[6];
        int[] sv = new int[6];
        int[] quanti = new int[6];
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                if (copia[k] >= 0) continue;
                int trovate = 0;
                int j0 = Math.max(0, j - 3);
                int j1 = Math.min(fh - 1, j + 3);
                int i0 = Math.max(0, i - 3);
                int i1 = Math.min(fw - 1, i + 3);
                for (int b = j0; b <= j1; b++) {
                    for (int a = i0, q = b * fw + i0; a <= i1; a++, q++) {
                        int z = copia[q];
                        if (z < 0) continue;
                        int t = 0;
                        while (t < trovate && chi[t] != z) t++;
                        if (t == trovate) {
                            if (trovate == 6) continue;
                            chi[t] = z;
                            sy[t] = 0;
                            su[t] = 0;
                            sv[t] = 0;
                            quanti[t] = 0;
                            trovate++;
                        }
                        sy[t] += ly[q];
                        su[t] += lu[q];
                        sv[t] += lv[q];
                        quanti[t]++;
                    }
                }
                int meglio = -1;
                int vicina = Integer.MAX_VALUE;
                for (int t = 0; t < trovate; t++) {
                    int d = dista(ly[k], lu[k], lv[k], sy[t] / quanti[t], su[t] / quanti[t], sv[t] / quanti[t]);
                    if (d < vicina) {
                        vicina = d;
                        meglio = chi[t];
                    }
                }
                if (meglio >= 0) etichetta[k] = meglio;
            }
        }
        // Quelli che non avevano nessuna zona entro tre punti: a strati, da quelle che toccano
        int fine = 0;
        for (int j = 0; j < fh; j++) {
            for (int i = 0, k = j * fw; i < fw; i++, k++) {
                if (etichetta[k] >= 0) continue;
                if ((i > 0 && etichetta[k - 1] >= 0) || (i < fw - 1 && etichetta[k + 1] >= 0) || (j > 0 && etichetta[k - fw] >= 0) || (j < fh - 1 && etichetta[k + fw] >= 0)) {
                    coda[fine++] = k;
                    etichetta[k] = -4;
                }
            }
        }
        int testa = 0;
        while (testa < fine) {
            int k = coda[testa++];
            int i = k % fw;
            int j = k / fw;
            int meglio = -1;
            int vicina = Integer.MAX_VALUE;
            for (int d = 0; d < 4; d++) {
                int q;
                if (d == 0) {
                    if (i == 0) continue;
                    q = k - 1;
                } else if (d == 1) {
                    if (i == fw - 1) continue;
                    q = k + 1;
                } else if (d == 2) {
                    if (j == 0) continue;
                    q = k - fw;
                } else {
                    if (j == fh - 1) continue;
                    q = k + fw;
                }
                int z = etichetta[q];
                if (z == -4) continue;
                if (z < 0) {
                    etichetta[q] = -4;
                    coda[fine++] = q;
                    continue;
                }
                int dd = dista(ly[k], lu[k], lv[k], zy[z], zu[z], zv[z]);
                if (dd < vicina) {
                    vicina = dd;
                    meglio = z;
                }
            }
            etichetta[k] = meglio;
        }
    }

    // ---- Oggetto ----

    /** Vero se il punto non fa parte dell'oggetto. */
    private boolean eFuori(int i, int j) {
        return i < bx0 || i > bx1 || j < by0 || j > by1 || fuori[j * fw + i] != 0;
    }

    /**
     * L'oggetto è fatto delle zone che ne fanno parte più tutto quello che racchiudono. Qui si segna ciò che sta
     * fuori, partendo dal bordo del riquadro che contiene quelle zone, e si misura l'oggetto.
     */
    private void riempi() {
        bx0 = fw;
        bx1 = -1;
        by0 = fh;
        by1 = -1;
        for (int z = 0; z < zone; z++) {
            if (!membro[z] || zq[z] == 0) continue;
            if (zx0[z] < bx0) bx0 = zx0[z];
            if (zx1[z] > bx1) bx1 = zx1[z];
            if (zy0[z] < by0) by0 = zy0[z];
            if (zy1[z] > by1) by1 = zy1[z];
        }
        oArea = 0;
        oConvessa = 0f;
        oTocca = false;
        oLati = 0;
        if (bx1 < 0) return;
        if (bx0 == 0) oLati |= 1;
        if (bx1 == fw - 1) oLati |= 2;
        if (by0 == 0) oLati |= 4;
        if (by1 == fh - 1) oLati |= 8;
        if (oLati != 0) {
            oTocca = true;
            return;
        }
        bx0--;
        bx1++;
        by0--;
        by1++;
        for (int j = by0; j <= by1; j++) java.util.Arrays.fill(fuori, j * fw + bx0, j * fw + bx1 + 1, (byte) 0);
        int fine = 0;
        // Il giro del riquadro è tutto fuori: le zone dell'oggetto stanno un punto più dentro
        for (int i = bx0; i <= bx1; i++) {
            fuori[by0 * fw + i] = 1;
            coda[fine++] = by0 * fw + i;
            fuori[by1 * fw + i] = 1;
            coda[fine++] = by1 * fw + i;
        }
        for (int j = by0 + 1; j < by1; j++) {
            fuori[j * fw + bx0] = 1;
            coda[fine++] = j * fw + bx0;
            fuori[j * fw + bx1] = 1;
            coda[fine++] = j * fw + bx1;
        }
        int testa = 0;
        while (testa < fine) {
            int k = coda[testa++];
            int i = k % fw;
            int j = k / fw;
            if (i > bx0) fine = esci(k - 1, fine);
            if (i < bx1) fine = esci(k + 1, fine);
            if (j > by0) fine = esci(k - fw, fine);
            if (j < by1) fine = esci(k + fw, fine);
        }
        oMinX = fw;
        oMaxX = -1;
        oMinY = fh;
        oMaxY = -1;
        for (int j = by0; j <= by1; j++) {
            for (int i = bx0, k = j * fw + bx0; i <= bx1; i++, k++) {
                if (fuori[k] != 0) continue;
                oArea++;
                if (i < oMinX) oMinX = i;
                if (i > oMaxX) oMaxX = i;
                if (j < oMinY) oMinY = j;
                if (j > oMaxY) oMaxY = j;
            }
        }
        if (oArea == 0) return;
        inviluppo(fuori);
        double area = 0;
        double giro = 0;
        for (int i = 0; i < hn; i++) {
            int j = (i + 1) % hn;
            area += hx[i] * hy[j] - hx[j] * hy[i];
            giro += Math.hypot(hx[j] - hx[i], hy[j] - hy[i]);
        }
        area = Math.abs(area) / 2;
        // L'inviluppo passa per i centri dei punti: quello vero sta mezzo punto più in fuori
        oConvessa = (float) (oArea / (area + giro * 0.5 + 0.785));
    }

    private int esci(int k, int fine) {
        if (fuori[k] != 0) return fine;
        int z = etichetta[k];
        if (z >= 0 && membro[z]) return fine;
        fuori[k] = 1;
        coda[fine++] = k;
        return fine;
    }

    /** Inviluppo convesso dell'oggetto, dai centri dei suoi punti: in hx, hy, percorso in un solo verso. */
    private void inviluppo(byte[] fuori) {
        // Di ogni riga bastano il primo e l'ultimo punto
        int quanti = 0;
        for (int j = oMinY; j <= oMaxY; j++) {
            int primo = -1;
            int ultimo = -1;
            for (int i = oMinX, k = j * fw + oMinX; i <= oMaxX; i++, k++) {
                if (fuori[k] != 0) continue;
                if (primo < 0) primo = i;
                ultimo = i;
            }
            if (primo < 0) continue;
            px[quanti] = primo + 0.5f;
            py[quanti] = j + 0.5f;
            quanti++;
            if (ultimo != primo) {
                px[quanti] = ultimo + 0.5f;
                py[quanti] = j + 0.5f;
                quanti++;
            }
        }
        // I punti sono già in ordine di riga e poi di colonna: catena monotona
        hn = 0;
        for (int i = 0; i < quanti; i++) {
            while (hn >= 2 && giro(hx[hn - 2], hy[hn - 2], hx[hn - 1], hy[hn - 1], px[i], py[i]) <= 0) hn--;
            hx[hn] = px[i];
            hy[hn] = py[i];
            hn++;
        }
        int sotto = hn + 1;
        for (int i = quanti - 2; i >= 0; i--) {
            while (hn >= sotto && giro(hx[hn - 2], hy[hn - 2], hx[hn - 1], hy[hn - 1], px[i], py[i]) <= 0) hn--;
            hx[hn] = px[i];
            hy[hn] = py[i];
            hn++;
        }
        if (hn > 1) hn--;
    }

    private final byte[] senza = new byte[N];

    /**
     * L'oggetto senza le sporgenze sottili: un pezzo di palo o una staffa che ha la stessa tinta del bordo. Si
     * toglie tutto ciò che è più stretto di un decimo del suo lato corto. Gli angoli vivi si smussano appena: i
     * lati si ricavano poi dai tratti dritti, e gli angoli tornano dove le rette si incontrano.
     */
    private byte[] pulita() {
        int larga = oMaxX - oMinX + 1;
        int alta = oMaxY - oMinY + 1;
        int r = Math.round(0.05f * Math.min(larga, alta));
        if (r < 1) return fuori;
        int lato = 2 * r + 1;
        // Quattro passate: si restringe (in riga, poi in colonna) e si riallarga
        for (int j = oMinY; j <= oMaxY; j++) {
            int riga = j * fw;
            int fila = 0;
            for (int i = oMinX; i <= oMaxX; i++) {
                fila = fuori[riga + i] == 0 ? fila + 1 : 0;
                copia[riga + i] = 0;
                if (fila >= lato) copia[riga + i - r] = 1;
            }
        }
        for (int i = oMinX; i <= oMaxX; i++) {
            int fila = 0;
            for (int j = oMinY; j <= oMaxY; j++) {
                fila = copia[j * fw + i] != 0 ? fila + 1 : 0;
                coda[j * fw + i] = 0;
                if (fila >= lato) coda[(j - r) * fw + i] = 1;
            }
        }
        int rimasti = 0;
        for (int j = oMinY; j <= oMaxY; j++) {
            int riga = j * fw;
            int fino = -1;
            for (int i = oMinX; i <= oMaxX; i++) copia[riga + i] = 0;
            for (int i = oMinX; i <= oMaxX; i++) {
                if (coda[riga + i] == 0) continue;
                int da = Math.max(Math.max(oMinX, i - r), fino + 1);
                int a = Math.min(oMaxX, i + r);
                for (int x = da; x <= a; x++) copia[riga + x] = 1;
                fino = a;
            }
        }
        for (int i = oMinX; i <= oMaxX; i++) {
            int fino = -1;
            for (int j = oMinY; j <= oMaxY; j++) senza[j * fw + i] = 1;
            for (int j = oMinY; j <= oMaxY; j++) {
                if (copia[j * fw + i] == 0) continue;
                int da = Math.max(Math.max(oMinY, j - r), fino + 1);
                int a = Math.min(oMaxY, j + r);
                for (int y = da; y <= a; y++) {
                    // Solo dove l'oggetto c'era: riallargando non si esce dalla sua sagoma
                    if (fuori[y * fw + i] == 0) {
                        senza[y * fw + i] = 0;
                        rimasti++;
                    }
                }
                fino = a;
            }
        }
        if (rimasti * 10 < oArea * 6) return fuori;
        return senza;
    }

    private static float giro(float ax, float ay, float bx, float by, float cx, float cy) {
        return (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
    }

    private static double area(float[] x, float[] y, int n) {
        double a = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            a += (double) x[i] * y[j] - (double) x[j] * y[i];
        }
        return a / 2;
    }

    // ---- Forma ----

    /** Dall'oggetto trovato ricava contorno e forma, nelle coordinate dell'immagine intera. */
    private void descrivi() {
        byte[] maschera = pulita();
        inviluppo(maschera);
        int n = hn;
        // Verso unico, e mezzo punto più in fuori: dai centri dei punti al loro bordo
        if (area(hx, hy, n) < 0) {
            for (int i = 0; i < n / 2; i++) {
                float t = hx[i];
                hx[i] = hx[n - 1 - i];
                hx[n - 1 - i] = t;
                t = hy[i];
                hy[i] = hy[n - 1 - i];
                hy[n - 1 - i] = t;
            }
        }
        for (int i = 0; i < n; i++) {
            int a = (i + n - 1) % n;
            int b = (i + 1) % n;
            // Normali dei due lati che si incontrano nel vertice, verso fuori (il giro è antiorario con y in su,
            // cioè con l'area positiva: fuori sta a destra di chi lo percorre)
            float n1x = hy[i] - hy[a], n1y = -(hx[i] - hx[a]);
            float n2x = hy[b] - hy[i], n2y = -(hx[b] - hx[i]);
            float l1 = (float) Math.hypot(n1x, n1y);
            float l2 = (float) Math.hypot(n2x, n2y);
            float mx = (l1 > 0 ? n1x / l1 : 0) + (l2 > 0 ? n2x / l2 : 0);
            float my = (l1 > 0 ? n1y / l1 : 0) + (l2 > 0 ? n2y / l2 : 0);
            float lm = (float) Math.hypot(mx, my);
            px[i] = hx[i] + (lm > 0 ? mx / lm * 0.5f : 0f);
            py[i] = hy[i] + (lm > 0 ? my / lm * 0.5f : 0f);
        }
        double piena = area(px, py, n);
        eArea = (float) (piena * passo * passo);
        float pMinX = Float.MAX_VALUE, pMaxX = -Float.MAX_VALUE, pMinY = Float.MAX_VALUE, pMaxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            pMinX = Math.min(pMinX, px[i]);
            pMaxX = Math.max(pMaxX, px[i]);
            pMinY = Math.min(pMinY, py[i]);
            pMaxY = Math.max(pMaxY, py[i]);
        }
        eMinX = x0 + pMinX * passo;
        eMaxX = x0 + pMaxX * passo;
        eMinY = y0 + pMinY * passo;
        eMaxY = y0 + pMaxY * passo;

        // I lati: i tratti del contorno che vanno nella stessa direzione. Un rettangolo ne ha quattro lunghi (più
        // gli angoli tondi, corti), un triangolo tre, un tondo tanti corti
        float[] qx = new float[n];
        float[] qy = new float[n];
        int m;
        eForma = ALTRA;
        int quanti = tratti(n);
        float[] quattro = new float[8];
        if (quanti >= 4 && poligono(4, quanti, quattro, 0.78f, 0.07f, piena, 1.12)) {
            float corto = Float.MAX_VALUE;
            float lungo = 0f;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                float lato = (float) Math.hypot(quattro[j * 2] - quattro[i * 2], quattro[j * 2 + 1] - quattro[i * 2 + 1]);
                corto = Math.min(corto, lato);
                lungo = Math.max(lungo, lato);
            }
            if (corto >= 0.2f * lungo) {
                affina(quattro);
                eForma = QUADRILATERO;
                eVertici = 4;
                for (int i = 0; i < 4; i++) {
                    eAngoli[i * 2] = x0 + quattro[i * 2] * passo;
                    eAngoli[i * 2 + 1] = y0 + quattro[i * 2 + 1] * passo;
                    eContorno[i * 2] = eAngoli[i * 2];
                    eContorno[i * 2 + 1] = eAngoli[i * 2 + 1];
                }
                return;
            }
        }
        if (quanti >= 3 && poligono(3, quanti, quattro, 0.7f, 0.15f, piena, 1.25)) {
            eForma = TRIANGOLO;
            eVertici = 3;
            for (int i = 0; i < 3; i++) {
                eContorno[i * 2] = x0 + quattro[i * 2] * passo;
                eContorno[i * 2 + 1] = y0 + quattro[i * 2 + 1] * passo;
            }
            return;
        }
        // Altra forma: il contorno si sfoltisce togliendo i vertici che contano meno
        System.arraycopy(px, 0, qx, 0, n);
        System.arraycopy(py, 0, qy, 0, n);
        m = n;
        while (m > 8) {
            int meno = -1;
            double poco = Double.MAX_VALUE;
            for (int i = 0; i < m; i++) {
                int a = (i + m - 1) % m;
                int b = (i + 1) % m;
                double t = Math.abs(giro(qx[a], qy[a], qx[i], qy[i], qx[b], qy[b])) / 2;
                if (t < poco) {
                    poco = t;
                    meno = i;
                }
            }
            if (m <= MAX_VERTICI && poco > 0.004 * piena) break;
            for (int i = meno; i < m - 1; i++) {
                qx[i] = qx[i + 1];
                qy[i] = qy[i + 1];
            }
            m--;
        }
        eVertici = m;
        for (int i = 0; i < m; i++) {
            eContorno[i * 2] = x0 + qx[i] * passo;
            eContorno[i * 2 + 1] = y0 + qy[i] * passo;
        }
    }

    /** Divide il contorno (in px, py) in tratti che vanno nella stessa direzione. Dice quanti sono. */
    private int tratti(int n) {
        // Si parte dalla svolta più netta, per non spezzare un lato in due
        int inizio = 0;
        float massima = -1f;
        for (int i = 0; i < n; i++) {
            int a = (i + n - 1) % n;
            int b = (i + 1) % n;
            float ux = px[i] - px[a], uy = py[i] - py[a], vx = px[b] - px[i], vy = py[b] - py[i];
            float lu = (float) Math.hypot(ux, uy);
            float lv = (float) Math.hypot(vx, vy);
            if (lu < 1e-3f || lv < 1e-3f) continue;
            float seno = Math.abs(ux * vy - uy * vx) / (lu * lv);
            float svolta = ux * vx + uy * vy < 0f ? 2f - seno : seno;
            if (svolta > massima) {
                massima = svolta;
                inizio = i;
            }
        }
        int quanti = 0;
        double sx = 0, sy = 0, cx = 0, cy = 0, lungo = 0;
        giroForma = 0f;
        for (int passi = 0; passi < n; passi++) {
            int i = (inizio + passi) % n;
            int j = (i + 1) % n;
            float ex = px[j] - px[i], ey = py[j] - py[i];
            float l = (float) Math.hypot(ex, ey);
            if (l < 1e-3f) continue;
            giroForma += l;
            if (lungo > 0) {
                double ls = Math.hypot(sx, sy);
                if ((sx * ex + sy * ey) / (ls * l) < COS_TRATTO) {
                    tLungo[quanti] = (float) lungo;
                    tDx[quanti] = (float) (sx / ls);
                    tDy[quanti] = (float) (sy / ls);
                    tCx[quanti] = (float) (cx / lungo);
                    tCy[quanti] = (float) (cy / lungo);
                    quanti++;
                    sx = 0;
                    sy = 0;
                    cx = 0;
                    cy = 0;
                    lungo = 0;
                }
            }
            sx += ex;
            sy += ey;
            cx += (px[i] + px[j]) * 0.5 * l;
            cy += (py[i] + py[j]) * 0.5 * l;
            lungo += l;
        }
        if (lungo > 0) {
            double ls = Math.hypot(sx, sy);
            tLungo[quanti] = (float) lungo;
            tDx[quanti] = (float) (sx / ls);
            tDy[quanti] = (float) (sy / ls);
            tCx[quanti] = (float) (cx / lungo);
            tCy[quanti] = (float) (cy / lungo);
            quanti++;
        }
        return quanti;
    }

    /**
     * Il poligono fatto dai tratti più lunghi del contorno: i suoi angoli sono dove le loro rette si incontrano.
     * Vale se quei tratti fanno quasi tutto il giro e il poligono non è molto più grande della forma.
     */
    private boolean poligono(int lati, int quanti, float[] fuoriAngoli, float copertura, float minimo, double piena, double largo) {
        boolean[] preso = new boolean[quanti];
        float somma = 0f;
        float corto = Float.MAX_VALUE;
        for (int s = 0; s < lati; s++) {
            int m = -1;
            for (int t = 0; t < quanti; t++) if (!preso[t] && (m < 0 || tLungo[t] > tLungo[m])) m = t;
            preso[m] = true;
            somma += tLungo[m];
            corto = Math.min(corto, tLungo[m]);
        }
        if (somma < copertura * giroForma || corto < minimo * giroForma) return false;
        // Con tre lati, il quarto tratto deve essere corto: altrimenti è un quadrilatero mancato, non un triangolo
        int[] scelti = new int[lati];
        int k = 0;
        for (int t = 0; t < quanti; t++) if (preso[t]) scelti[k++] = t;
        for (int s = 0; s < lati; s++) {
            int a = scelti[s];
            int b = scelti[(s + 1) % lati];
            double det = tDx[a] * tDy[b] - tDy[a] * tDx[b];
            if (Math.abs(det) < 0.08) return false;
            double t = ((tCx[b] - tCx[a]) * tDy[b] - (tCy[b] - tCy[a]) * tDx[b]) / det;
            fuoriAngoli[s * 2] = (float) (tCx[a] + tDx[a] * t);
            fuoriAngoli[s * 2 + 1] = (float) (tCy[a] + tDy[a] * t);
        }
        // Superficie, e che sia convesso
        double doppia = 0;
        int verso = 0;
        for (int s = 0; s < lati; s++) {
            int b = (s + 1) % lati;
            int c = (s + 2) % lati;
            doppia += (double) fuoriAngoli[s * 2] * fuoriAngoli[b * 2 + 1] - (double) fuoriAngoli[b * 2] * fuoriAngoli[s * 2 + 1];
            float g = giro(fuoriAngoli[s * 2], fuoriAngoli[s * 2 + 1], fuoriAngoli[b * 2], fuoriAngoli[b * 2 + 1], fuoriAngoli[c * 2], fuoriAngoli[c * 2 + 1]);
            int segno = g > 0 ? 1 : g < 0 ? -1 : 0;
            if (segno == 0 || (verso != 0 && segno != verso)) return false;
            verso = segno;
        }
        double superficie = Math.abs(doppia) / 2;
        return superficie >= 0.96 * piena && superficie <= largo * piena;
    }

    /** Tinta in un punto qualunque della finestra, tra i quattro punti vicini. */
    private void tinta(float x, float y, float[] fuoriTinta) {
        float fx = Math.max(0f, Math.min(fw - 1.001f, x - 0.5f));
        float fy = Math.max(0f, Math.min(fh - 1.001f, y - 0.5f));
        int i = (int) fx;
        int j = (int) fy;
        float a = fx - i;
        float b = fy - j;
        int k = j * fw + i;
        float w00 = (1 - a) * (1 - b), w10 = a * (1 - b), w01 = (1 - a) * b, w11 = a * b;
        fuoriTinta[0] = ly[k] * w00 + ly[k + 1] * w10 + ly[k + fw] * w01 + ly[k + fw + 1] * w11;
        fuoriTinta[1] = lu[k] * w00 + lu[k + 1] * w10 + lu[k + fw] * w01 + lu[k + fw + 1] * w11;
        fuoriTinta[2] = lv[k] * w00 + lv[k + 1] * w10 + lv[k + fw] * w01 + lv[k + fw + 1] * w11;
    }

    /**
     * Porta i quattro lati di un quadrilatero sul bordo vero: lungo ogni lato si cerca, di traverso, dove la tinta
     * cambia di più, e per quei punti si fa passare la retta. Gli angoli sono dove le rette si incontrano.
     */
    private void affina(float[] q) {
        float[] rette = new float[12];
        float[] prima = new float[3];
        float[] dopo = new float[3];
        float[] sx = new float[64];
        float[] sy = new float[64];
        float[] sw = new float[64];
        for (int lato = 0; lato < 4; lato++) {
            int a = lato;
            int b = (lato + 1) % 4;
            float ax = q[a * 2], ay = q[a * 2 + 1], bx = q[b * 2], by = q[b * 2 + 1];
            float dx = bx - ax, dy = by - ay;
            float lunga = (float) Math.hypot(dx, dy);
            float tx = dx / lunga, ty = dy / lunga;
            float nx = ty, ny = -tx;
            int campioni = Math.max(6, Math.min(64, (int) (lunga * 0.8f)));
            int buoni = 0;
            for (int c = 0; c < campioni; c++) {
                // Solo la parte di mezzo: gli angoli dei cartelli sono tondi
                float lungo = lunga * (0.12f + 0.76f * (c + 0.5f) / campioni);
                float cx = ax + tx * lungo, cy = ay + ty * lungo;
                float meglio = 0f;
                float dove = 0f;
                float[] forze = new float[13];
                for (int s = 0; s < 13; s++) {
                    float o = (s - 6) * 0.5f;
                    tinta(cx + nx * (o - 1f), cy + ny * (o - 1f), prima);
                    tinta(cx + nx * (o + 1f), cy + ny * (o + 1f), dopo);
                    float d0 = prima[0] - dopo[0], d1 = prima[1] - dopo[1], d2 = prima[2] - dopo[2];
                    forze[s] = d0 * d0 * 0.6f + d1 * d1 + d2 * d2;
                    if (forze[s] > meglio) {
                        meglio = forze[s];
                        dove = s;
                    }
                }
                if (meglio < 100f) continue;
                int s = (int) dove;
                float o = (s - 6) * 0.5f;
                if (s > 0 && s < 12) {
                    float prima1 = forze[s - 1], dopo1 = forze[s + 1];
                    float curva = prima1 - 2 * meglio + dopo1;
                    if (curva < 0f) o += 0.5f * 0.5f * (prima1 - dopo1) / curva;
                }
                sx[buoni] = cx + nx * o;
                sy[buoni] = cy + ny * o;
                sw[buoni] = 1f;
                buoni++;
            }
            // Retta di partenza: quella del lato
            float rnx = nx, rny = ny, rc = nx * ax + ny * ay;
            if (buoni >= 6) {
                for (int giro = 0; giro < 3; giro++) {
                    double mx = 0, my = 0, tot = 0;
                    for (int i = 0; i < buoni; i++) {
                        mx += sx[i] * sw[i];
                        my += sy[i] * sw[i];
                        tot += sw[i];
                    }
                    if (tot < 4) break;
                    mx /= tot;
                    my /= tot;
                    double xx = 0, xy = 0, yy = 0;
                    for (int i = 0; i < buoni; i++) {
                        double ex = sx[i] - mx, ey = sy[i] - my;
                        xx += ex * ex * sw[i];
                        xy += ex * ey * sw[i];
                        yy += ey * ey * sw[i];
                    }
                    // Direzione della retta: l'asse lungo dei punti
                    double angolo = 0.5 * Math.atan2(2 * xy, xx - yy);
                    float ux = (float) Math.cos(angolo), uy = (float) Math.sin(angolo);
                    float vx = uy, vy = -ux;
                    // Non deve girarsi troppo rispetto al lato
                    if (Math.abs(vx * nx + vy * ny) < 0.94f) break;
                    if (vx * nx + vy * ny < 0f) {
                        vx = -vx;
                        vy = -vy;
                    }
                    rnx = vx;
                    rny = vy;
                    rc = (float) (vx * mx + vy * my);
                    // I punti lontani dalla retta contano meno al giro dopo
                    for (int i = 0; i < buoni; i++) {
                        float scarto = Math.abs(rnx * sx[i] + rny * sy[i] - rc);
                        sw[i] = scarto > 1.5f ? 0f : scarto > 0.75f ? 0.5f : 1f;
                    }
                }
            }
            rette[lato * 3] = rnx;
            rette[lato * 3 + 1] = rny;
            rette[lato * 3 + 2] = rc;
        }
        // L'angolo i sta tra il lato i-1 e il lato i
        float[] nuovi = new float[8];
        for (int i = 0; i < 4; i++) {
            int a = (i + 3) % 4;
            float a1 = rette[a * 3], b1 = rette[a * 3 + 1], c1 = rette[a * 3 + 2];
            float a2 = rette[i * 3], b2 = rette[i * 3 + 1], c2 = rette[i * 3 + 2];
            float det = a1 * b2 - a2 * b1;
            if (Math.abs(det) < 1e-4f) return;
            float x = (c1 * b2 - c2 * b1) / det;
            float y = (a1 * c2 - a2 * c1) / det;
            // Un angolo che scappa lontano da dov'era è un errore: si lascia tutto com'era
            if (Math.hypot(x - q[i * 2], y - q[i * 2 + 1]) > 4.0) return;
            nuovi[i * 2] = x;
            nuovi[i * 2 + 1] = y;
        }
        System.arraycopy(nuovi, 0, q, 0, 8);
    }
}
