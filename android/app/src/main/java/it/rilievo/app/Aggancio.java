package it.rilievo.app;

/**
 * Tiene un punto fissato attaccato alla superficie vera.
 *
 * Quando si fissa un punto, la sua distanza viene da quello che il telefono stima in quell'istante (un piano, la mappa
 * di profondità): se è sbagliata, il punto sta sulla linea di mira giusta ma più avanti o più indietro dell'oggetto, e
 * appena il telefono si sposta lo si vede scivolare via. Qui la distanza si ricava di nuovo da quello che si vede:
 * si ricorda il pezzetto di immagine attorno al punto e, a ogni spostamento del telefono, si prova per tante distanze
 * lungo la linea di mira dove quel pezzetto dovrebbe cadere nell'immagine nuova. La distanza giusta è quella per cui
 * ci cade davvero. È lo stesso principio dei due occhi: più il telefono si è spostato, più la risposta è precisa.
 *
 * Non usa niente del telefono: solo immagini in grigio e le matrici della fotocamera. Così si prova anche su un computer.
 */
final class Aggancio {

    /** Un'immagine della fotocamera con quello che serve per sapere dove cade in lei un punto dello spazio. */
    static final class Foto {

        /** La luce dell'immagine, una riga dopo l'altra. */
        byte[] lumi = new byte[0];
        int largo;
        int alto;
        final float[] vista = new float[16];
        /** La proiezione senza zoom. */
        final float[] proiezione = new float[16];
        final float[] occhio = new float[3];
        /** Dove cadono, nelle coordinate del disegno (da -1 a 1), tre punti dell'immagine: (0,0), (largo,0), (0,alto). */
        final float[] carta = new float[6];
        boolean pronta;

        private final float[] vp = new float[16];
        private double e1x;
        private double e1y;
        private double e2x;
        private double e2y;
        private double det;

        /** Da chiamare dopo aver riempito i campi. Falso se i dati non descrivono una fotocamera. */
        boolean prepara() {
            pronta = false;
            if (largo < 32 || alto < 32 || lumi.length < largo * alto) return false;
            for (int c = 0; c < 4; c++) {
                for (int r = 0; r < 4; r++) {
                    float v = 0f;
                    for (int k = 0; k < 4; k++) v += proiezione[k * 4 + r] * vista[c * 4 + k];
                    vp[c * 4 + r] = v;
                }
            }
            e1x = carta[2] - carta[0];
            e1y = carta[3] - carta[1];
            e2x = carta[4] - carta[0];
            e2y = carta[5] - carta[1];
            det = e1x * e2y - e2x * e1y;
            if (!(Math.abs(det) > 1e-9)) return false;
            pronta = true;
            return true;
        }

        void copia(Foto da) {
            if (lumi.length < da.largo * da.alto) lumi = new byte[da.largo * da.alto];
            System.arraycopy(da.lumi, 0, lumi, 0, da.largo * da.alto);
            largo = da.largo;
            alto = da.alto;
            System.arraycopy(da.vista, 0, vista, 0, 16);
            System.arraycopy(da.proiezione, 0, proiezione, 0, 16);
            System.arraycopy(da.occhio, 0, occhio, 0, 3);
            System.arraycopy(da.carta, 0, carta, 0, 6);
            pronta = da.pronta && prepara();
        }

        /** Dove cade nell'immagine un punto dello spazio. Falso se sta dietro alla fotocamera. */
        boolean nellImmagine(double x, double y, double z, double[] fuori) {
            double cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12];
            double cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13];
            double cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
            if (!(cw > 0.02)) return false;
            double nx = cx / cw - carta[0];
            double ny = cy / cw - carta[1];
            fuori[0] = (nx * e2y - e2x * ny) / det * largo;
            fuori[1] = (e1x * ny - nx * e1y) / det * alto;
            return true;
        }

        /** La linea di mira di un punto dell'immagine. */
        boolean raggio(double u, double v, float[] fuori) {
            double a = u / largo;
            double b = v / alto;
            double nx = carta[0] + a * e1x + b * e2x;
            double ny = carta[1] + a * e1y + b * e2y;
            return Mira.direzione(vista, proiezione, (float) (nx + 1.0), (float) (1.0 - ny), 2f, 2f, fuori);
        }

        /** La luce in un punto qualunque dell'immagine, sfumata tra i quattro punti vicini. Negativa se è fuori. */
        double luce(double u, double v) {
            double x = u - 0.5;
            double y = v - 0.5;
            if (!(x >= 0.0 && y >= 0.0 && x < largo - 1 && y < alto - 1)) return -1.0;
            int i = (int) x;
            int j = (int) y;
            double fx = x - i;
            double fy = y - j;
            int k = j * largo + i;
            double a = lumi[k] & 0xFF;
            double b = lumi[k + 1] & 0xFF;
            double c = lumi[k + largo] & 0xFF;
            double d = lumi[k + largo + 1] & 0xFF;
            return (a + (b - a) * fx) * (1.0 - fy) + (c + (d - c) * fx) * fy;
        }
    }

    /** Il pezzetto di immagine ricordato: un quadrato di LATO punti per lato. */
    private static final int MEZZO = 8;
    private static final int LATO = MEZZO * 2 + 1;
    /** Le distanze provate, da un quarto a due volte e mezzo quella di partenza, a passi uguali in proporzione (un punto e mezzo per cento). */
    private static final int PASSI = 151;
    private static final double LOG_MINIMO = Math.log(0.25);
    private static final double LOG_PASSO = (Math.log(2.5) - LOG_MINIMO) / (PASSI - 1);
    /** Dopo tante immagini utili la risposta non cambia più: il punto è a posto. */
    private static final int MASSIMO = 36;

    private final double[] modello = new double[LATO * LATO];
    private final float[] occhio0 = new float[3];
    private final float[] mira0 = new float[3];
    private final float[] avanti0 = new float[3];
    /** Le linee di mira dei quattro angoli del pezzetto, e quanto ciascuna va in avanti. */
    private final float[] angoli = new float[12];
    private final double[] angoliAvanti = new double[4];
    private double mira0Avanti;
    private float distanza0;
    /** Quanti punti dell'immagine vale un punto del pezzetto: le immagini più ricche si leggono a passi più larghi. */
    private int passo = 1;

    private final double[] somma = new double[PASSI];
    private final double[] pesi = new double[PASSI];
    private final double[] media = new double[PASSI];
    private final double[] voti = new double[PASSI];
    private final float[] ultimoOcchio = new float[3];
    private int viste;
    /** Di quanti punti dell'immagine, al massimo, il telefono spostandosi ha fatto scorrere il punto. */
    private double scorrimento;
    private boolean avviato;
    private boolean certa;
    private float distanza;

    private final double[] uv = new double[2];
    private final double[] uv2 = new double[2];
    private final double[] quattro = new double[8];
    private final float[] tre = new float[3];

    /**
     * Ricorda il punto p (tre valori, nello spazio) così come si vede nell'immagine.
     * Falso se lì l'immagine non ha niente a cui aggrapparsi (una tinta unita), o il punto è troppo vicino al bordo.
     */
    boolean avvia(Foto f, float[] p) {
        avviato = false;
        certa = false;
        viste = 0;
        scorrimento = 0.0;
        java.util.Arrays.fill(somma, 0.0);
        java.util.Arrays.fill(pesi, 0.0);
        if (f == null || !f.pronta) return false;
        if (!f.nellImmagine(p[0], p[1], p[2], uv)) return false;
        double u0 = uv[0];
        double v0 = uv[1];
        passo = Math.max(1, Math.round(Math.max(f.largo, f.alto) / 640f));
        double mezzo = MEZZO * passo;
        if (!(u0 - mezzo >= 1.0 && v0 - mezzo >= 1.0 && u0 + mezzo < f.largo - 1 && v0 + mezzo < f.alto - 1)) return false;

        double s = 0.0;
        for (int j = 0, k = 0; j < LATO; j++) {
            for (int i = 0; i < LATO; i++, k++) {
                double l = f.luce(u0 + (i - MEZZO) * passo, v0 + (j - MEZZO) * passo);
                if (l < 0.0) return false;
                modello[k] = l;
                s += l;
            }
        }
        double m = s / modello.length;
        double q = 0.0;
        for (int k = 0; k < modello.length; k++) {
            modello[k] -= m;
            q += modello[k] * modello[k];
        }
        // Una tinta unita si ritrova uguale dappertutto: non dice niente
        if (!(Math.sqrt(q / modello.length) >= 4.0)) return false;
        double norma = Math.sqrt(q);
        for (int k = 0; k < modello.length; k++) modello[k] /= norma;

        System.arraycopy(f.occhio, 0, occhio0, 0, 3);
        double dx = p[0] - occhio0[0];
        double dy = p[1] - occhio0[1];
        double dz = p[2] - occhio0[2];
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (!(d > 0.02)) return false;
        mira0[0] = (float) (dx / d);
        mira0[1] = (float) (dy / d);
        mira0[2] = (float) (dz / d);
        avanti0[0] = -f.vista[2];
        avanti0[1] = -f.vista[6];
        avanti0[2] = -f.vista[10];
        mira0Avanti = mira0[0] * avanti0[0] + mira0[1] * avanti0[1] + mira0[2] * avanti0[2];
        if (!(mira0Avanti > 0.2)) return false;
        for (int a = 0; a < 4; a++) {
            double du = (a % 2 == 0 ? -mezzo : mezzo);
            double dv = (a < 2 ? -mezzo : mezzo);
            if (!f.raggio(u0 + du, v0 + dv, tre)) return false;
            System.arraycopy(tre, 0, angoli, a * 3, 3);
            angoliAvanti[a] = tre[0] * avanti0[0] + tre[1] * avanti0[1] + tre[2] * avanti0[2];
            if (!(angoliAvanti[a] > 0.2)) return false;
        }
        distanza0 = (float) d;
        distanza = distanza0;
        System.arraycopy(occhio0, 0, ultimoOcchio, 0, 3);
        avviato = true;
        return true;
    }

    boolean avviato() {
        return avviato;
    }

    /** Vero quando il telefono si è spostato abbastanza da dire con sicurezza quanto è lontano il punto. */
    boolean certa() {
        return certa;
    }

    /** Vero quando non c'è più niente da imparare: le immagini nuove non si guardano più. */
    boolean finito() {
        return !avviato || viste >= MASSIMO;
    }

    /** La distanza del punto dal posto in cui era il telefono quando lo si è fissato. Vale solo se certa() è vera. */
    float distanza() {
        return distanza;
    }

    /** Di quanto la distanza trovata è più grande (o più piccola) di quella con cui il punto era stato fissato. */
    float rapporto() {
        return distanza / distanza0;
    }

    /** Dov'era il telefono quando il punto è stato fissato. */
    void occhio(float[] fuori) {
        System.arraycopy(occhio0, 0, fuori, 0, 3);
    }

    /** Dove sta il punto nello spazio, alla distanza trovata. */
    void punto(float[] fuori) {
        fuori[0] = occhio0[0] + mira0[0] * distanza;
        fuori[1] = occhio0[1] + mira0[1] * distanza;
        fuori[2] = occhio0[2] + mira0[2] * distanza;
    }

    private boolean centro(Foto f, double d, double[] fuori) {
        return f.nellImmagine(occhio0[0] + mira0[0] * d, occhio0[1] + mira0[1] * d, occhio0[2] + mira0[2] * d, fuori);
    }

    /**
     * Guarda un'immagine nuova. Conta solo se da quando si è guardata l'ultima il telefono si è spostato.
     *
     * @return vero se da questa immagine la distanza del punto è cambiata, o è diventata certa
     */
    boolean guarda(Foto f) {
        if (finito() || f == null || !f.pronta) return false;
        // Di quanto scorre il punto nell'immagine se è più vicino o più lontano di quanto si crede: se non scorre,
        // il telefono è ancora dov'era e l'immagine non insegna niente
        if (!centro(f, distanza0 * 0.7, uv) || !centro(f, distanza0 * 1.4, uv2)) return false;
        double scorre = Math.hypot(uv[0] - uv2[0], uv[1] - uv2[1]);
        if (!(scorre >= 5.0 * passo)) return false;
        double mosso = Math.sqrt(quadrato(f.occhio[0] - ultimoOcchio[0]) + quadrato(f.occhio[1] - ultimoOcchio[1]) + quadrato(f.occhio[2] - ultimoOcchio[2]));
        if (viste > 0 && mosso < 0.01 * distanza0) return false;

        double migliore = -1.0;
        int validi = 0;
        for (int k = 0; k < PASSI; k++) {
            double d = distanza0 * Math.exp(LOG_MINIMO + k * LOG_PASSO);
            voti[k] = accordo(f, d);
            if (voti[k] > -1.5) {
                validi++;
                if (voti[k] > migliore) migliore = voti[k];
            }
        }
        // Un'immagine in cui il pezzetto non si ritrova a nessuna distanza (coperto, mosso, fuori quadro) non conta
        if (validi < PASSI / 3 || migliore < 0.35) return false;
        double peso = Math.min(scorre / (14.0 * passo), 3.0);
        peso *= peso;
        for (int k = 0; k < PASSI; k++) {
            if (voti[k] > -1.5) {
                somma[k] += peso * voti[k];
                pesi[k] += peso;
            }
        }
        viste++;
        if (scorre > scorrimento) scorrimento = scorre;
        System.arraycopy(f.occhio, 0, ultimoOcchio, 0, 3);
        return stima();
    }

    private static double quadrato(double v) {
        return v * v;
    }

    /**
     * Quanto il pezzetto ricordato somiglia a quello che si vede nell'immagine nuova se il punto è a distanza d:
     * da -1 a 1. Meno due se a quella distanza il pezzetto esce dall'immagine.
     */
    private double accordo(Foto f, double d) {
        // Il pezzetto si suppone piatto e rivolto al telefono com'era quando il punto è stato fissato
        double fondo = d * mira0Avanti;
        for (int a = 0; a < 4; a++) {
            double t = fondo / angoliAvanti[a];
            if (!f.nellImmagine(occhio0[0] + angoli[a * 3] * t, occhio0[1] + angoli[a * 3 + 1] * t, occhio0[2] + angoli[a * 3 + 2] * t, uv)) return -2.0;
            quattro[a * 2] = uv[0];
            quattro[a * 2 + 1] = uv[1];
        }
        double s = 0.0;
        double ss = 0.0;
        double sm = 0.0;
        double ultimo = LATO - 1;
        for (int j = 0, k = 0; j < LATO; j++) {
            double b = j / ultimo;
            double sx = quattro[0] + (quattro[4] - quattro[0]) * b;
            double sy = quattro[1] + (quattro[5] - quattro[1]) * b;
            double ex = quattro[2] + (quattro[6] - quattro[2]) * b;
            double ey = quattro[3] + (quattro[7] - quattro[3]) * b;
            for (int i = 0; i < LATO; i++, k++) {
                double a = i / ultimo;
                double l = f.luce(sx + (ex - sx) * a, sy + (ey - sy) * a);
                if (l < 0.0) return -2.0;
                s += l;
                ss += l * l;
                sm += l * modello[k];
            }
        }
        int n = LATO * LATO;
        double varianza = ss - s * s / n;
        if (!(varianza > n * 4.0)) return 0.0;
        // Il modello ha già media zero e lunghezza uno
        return sm / Math.sqrt(varianza);
    }

    /** Rifà la stima dalle immagini guardate fin qui. Vero se è cambiata. */
    private boolean stima() {
        double massimo = 0.0;
        for (int k = 0; k < PASSI; k++) if (pesi[k] > massimo) massimo = pesi[k];
        if (!(massimo > 0.0)) return false;
        int cima = -1;
        int quanti = 0;
        for (int k = 0; k < PASSI; k++) {
            if (pesi[k] >= 0.6 * massimo) {
                media[k] = somma[k] / pesi[k];
                voti[quanti++] = media[k];
                if (cima < 0 || media[k] > media[cima]) cima = k;
            } else {
                media[k] = -2.0;
            }
        }
        if (cima < 0 || quanti < PASSI / 3) return false;
        // Sul bordo di un oggetto mezzo pezzetto è l'oggetto e mezzo è quello che gli sta dietro, e l'accordo ha due cime:
        // chi mira al bordo di un oggetto vuole l'oggetto, cioè la cima più vicina
        int largo = (int) Math.ceil(Math.log(1.1) / LOG_PASSO);
        for (int k = 1; k < cima - largo; k++) {
            if (media[k] > -1.5 && media[k] >= media[cima] - 0.05 && media[k] >= media[k - 1] && media[k] >= media[k + 1]) {
                cima = k;
                break;
            }
        }
        java.util.Arrays.sort(voti, 0, quanti);
        double mediana = voti[quanti / 2];
        // Si crede alla cima se è netta, non sta in fondo all'intervallo provato e il telefono si è spostato abbastanza
        boolean netta = media[cima] >= 0.5 && media[cima] - mediana >= 0.12 && cima >= 2 && cima <= PASSI - 3
            && media[cima - 1] > -1.5 && media[cima + 1] > -1.5 && scorrimento >= 14.0 * passo;
        if (!netta) return false;
        // Tra un passo e l'altro: la cima della parabola che passa per i tre voti
        double a = media[cima - 1];
        double b = media[cima];
        double c = media[cima + 1];
        double curva = a - 2.0 * b + c;
        double fine = curva < -1e-9 ? 0.5 * (a - c) / curva : 0.0;
        fine = Math.max(-0.5, Math.min(0.5, fine));
        float nuova = (float) (distanza0 * Math.exp(LOG_MINIMO + (cima + fine) * LOG_PASSO));
        boolean cambia = !certa || Math.abs(nuova - distanza) > 0.004f * distanza;
        certa = true;
        if (cambia) distanza = nuova;
        return cambia;
    }
}
