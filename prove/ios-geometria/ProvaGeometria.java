package it.rilievo.app;

/**
 * Prova che le classi di geometria portate in Swift per iOS fanno gli stessi conti di quelle Java, bit per bit.
 * Questo programma e ProvaGeometria.swift danno gli stessi ingressi (da un generatore di numeri scritto uguale nelle
 * due lingue) a ogni metodo, e scrivono ogni risultato con i suoi bit esatti: le due uscite devono essere uguali.
 * Si lancia con prova.sh. Qui dentro i conti sono scritti con le conversioni in chiaro, perché la copia in Swift
 * si possa fare riga per riga senza sbagliare.
 */
public final class ProvaGeometria {

    // ---- Numeri a caso uguali nelle due lingue ----

    static long seme;

    static void semina(long s) {
        seme = s;
    }

    static int prossimo24() {
        seme = seme * 6364136223846793005L + 1442695040888963407L;
        return (int) (seme >>> 40);
    }

    /** Da 0 a 1 escluso. */
    static float u() {
        return prossimo24() / 16777216f;
    }

    static float tra(float a, float b) {
        float t = u();
        return a + (b - a) * t;
    }

    static int intero(int n) {
        return prossimo24() % n;
    }

    // ---- Scrittura ----

    static final StringBuilder uscita = new StringBuilder();
    static final char[] CIFRE = "0123456789abcdef".toCharArray();

    static String esa(long v, int cifre) {
        char[] c = new char[cifre];
        for (int i = cifre - 1; i >= 0; i--) {
            c[i] = CIFRE[(int) (v & 15)];
            v >>>= 4;
        }
        return new String(c);
    }

    static String f(float v) {
        return Float.isNaN(v) ? "NaN" : esa(Float.floatToRawIntBits(v) & 0xFFFFFFFFL, 8);
    }

    static String d(double v) {
        return Double.isNaN(v) ? "NaN" : esa(Double.doubleToRawLongBits(v), 16);
    }

    static String ff(float[] a) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) s.append(',');
            s.append(f(a[i]));
        }
        return s.toString();
    }

    static String dd(double[] a) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) s.append(',');
            s.append(d(a[i]));
        }
        return s.toString();
    }

    static String b(boolean v) {
        return v ? "true" : "false";
    }

    static void riga(String s) {
        uscita.append(s).append('\n');
        if (uscita.length() > 1 << 16) svuota();
    }

    static void svuota() {
        System.out.print(uscita);
        uscita.setLength(0);
    }

    // ---- Dentro gli oggetti ----
    // Non basta che escano gli stessi risultati: si confronta anche quello che ogni oggetto tiene per sé tra una chiamata
    // e l'altra (i voti, le rette, le somme), letto qui con la riflessione e in Swift con Mirror. Di ogni vettore si scrive un'impronta.

    static Object campo(Object o, String nome) {
        try {
            java.lang.reflect.Field c = o.getClass().getDeclaredField(nome);
            c.setAccessible(true);
            return c.get(o);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static int campoInt(Object o, String nome) {
        return ((Number) campo(o, nome)).intValue();
    }

    /** L'impronta dei primi n valori di un vettore: i non numeri contano tutti uguali. */
    static String imp(Object a, int n) {
        long hh = 0xcbf29ce484222325L;
        for (int i = 0; i < n; i++) {
            long v;
            if (a instanceof float[]) {
                float x = ((float[]) a)[i];
                v = Float.isNaN(x) ? 0x7fc00000L : Float.floatToRawIntBits(x) & 0xFFFFFFFFL;
            } else if (a instanceof double[]) {
                double x = ((double[]) a)[i];
                v = Double.isNaN(x) ? 0x7ff8000000000000L : Double.doubleToRawLongBits(x);
            } else if (a instanceof int[]) {
                v = ((int[]) a)[i] & 0xFFFFFFFFL;
            } else if (a instanceof short[]) {
                v = ((short[]) a)[i] & 0xFFFFL;
            } else if (a instanceof boolean[]) {
                v = ((boolean[]) a)[i] ? 1L : 0L;
            } else {
                throw new IllegalStateException("vettore sconosciuto");
            }
            hh = (hh ^ v) * 0x100000001b3L;
        }
        return esa(hh, 16);
    }

    static String impCampo(Object o, String nome, int n) {
        return imp(campo(o, nome), n);
    }

    static String dentroFiltro(FiltroDistanza x) {
        int n = ((float[]) campo(x, "valori")).length;
        return campoInt(x, "quanti") + " " + campoInt(x, "prossimo") + " " + campoInt(x, "salti") + " " + impCampo(x, "valori", n) + " " + impCampo(x, "ordinati", n);
    }

    static String dentroLiscio(Mira.Liscio x) {
        return b((Boolean) campo(x, "pronto")) + " " + campo(x, "quando") + " " + campoInt(x, "salti");
    }

    static String dentroBordo(Bordo x) {
        return impCampo(x, "ordinati", Bordo.NODI) + " " + impCampo(x, "dentro", Bordo.NODI);
    }

    static String dentroFoto(Aggancio.Foto x) {
        return impCampo(x, "vp", 16) + " " + d((Double) campo(x, "e1x")) + " " + d((Double) campo(x, "e1y")) + " " + d((Double) campo(x, "e2x")) + " " + d((Double) campo(x, "e2y")) + " " + d((Double) campo(x, "det"));
    }

    static String dentroAggancio(Aggancio x) {
        return campoInt(x, "viste") + " " + campoInt(x, "passo") + " " + d((Double) campo(x, "scorrimento")) + " " + d((Double) campo(x, "mira0Avanti")) + " " + f((Float) campo(x, "distanza0"))
            + " " + impCampo(x, "modello", 289) + " " + impCampo(x, "occhio0", 3) + " " + impCampo(x, "mira0", 3) + " " + impCampo(x, "avanti0", 3) + " " + impCampo(x, "angoli", 12)
            + " " + impCampo(x, "angoliAvanti", 4) + " " + impCampo(x, "somma", 151) + " " + impCampo(x, "pesi", 151) + " " + impCampo(x, "media", 151) + " " + impCampo(x, "voti", 151)
            + " " + impCampo(x, "ultimoOcchio", 3);
    }

    static String dentroSagoma(Sagoma x) {
        int bordi = campoInt(x, "bordi"), raggi = campoInt(x, "raggi"), rette = campoInt(x, "rette"), celle = campoInt(x, "celle");
        int punti = campoInt(x, "larga") * campoInt(x, "alta");
        return campoInt(x, "capienza") + " " + bordi + " " + raggi + " " + rette + " " + celle + " " + f((Float) campo(x, "latoNitido")) + " " + campoInt(x, "latoAperti")
            + " " + campoInt(x, "larga") + " " + campoInt(x, "alta") + " " + f((Float) campo(x, "daX")) + " " + f((Float) campo(x, "daY"))
            + " " + impCampo(x, "gx", punti) + " " + impCampo(x, "gy", punti) + " " + impCampo(x, "forza", punti)
            + " " + impCampo(x, "bx", bordi) + " " + impCampo(x, "by", bordi) + " " + impCampo(x, "ux", bordi) + " " + impCampo(x, "uy", bordi) + " " + impCampo(x, "bm", bordi)
            + " " + impCampo(x, "direzione", bordi) + " " + impCampo(x, "preso", bordi)
            + " " + impCampo(x, "cima", 240) + " " + impCampo(x, "doveCima", 240) + " " + impCampo(x, "daRifare", 240) + " " + impCampo(x, "voti", 240 * raggi)
            + " " + impCampo(x, "nx", rette) + " " + impCampo(x, "ny", rette) + " " + impCampo(x, "rho", rette) + " " + impCampo(x, "votiRetta", rette)
            + " " + impCampo(x, "forzaCella", rette * celle) + " " + impCampo(x, "pieneFino", rette * celle) + " " + impCampo(x, "forzaFino", rette * celle) + " " + impCampo(x, "forteFino", rette * celle)
            + " " + impCampo(x, "a2", 2) + " " + impCampo(x, "b2", 2) + " " + impCampo(x, "c2", 2) + " " + impCampo(x, "d2", 2);
    }

    static final float[] SPECIALI = { 0f, -0f, 1f, -1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 1e-30f, 3.4e38f, 0.5f };

    static float[] pieno(int n, float v) {
        float[] a = new float[n];
        for (int i = 0; i < n; i++) a[i] = v;
        return a;
    }

    static float radice(float v) {
        return (float) Math.sqrt(v);
    }

    /** Un vettore lungo uno, a caso. */
    static float[] versore() {
        float x = tra(-1f, 1f);
        float y = tra(-1f, 1f);
        float z = tra(-1f, 1f);
        float l = radice(x * x + y * y + z * z);
        if (!(l > 0.001f)) {
            x = 1f;
            l = radice(x * x + y * y + z * z);
        }
        return new float[] { x / l, y / l, z / l };
    }

    /** Una fotocamera a caso: vista e proiezione per colonne, e dove sta. */
    static void camera(float[] vista, float[] pro, float[] occhio) {
        float qx = tra(-1f, 1f);
        float qy = tra(-1f, 1f);
        float qz = tra(-1f, 1f);
        float qw = tra(-1f, 1f);
        float l = radice(qx * qx + qy * qy + qz * qz + qw * qw);
        if (!(l > 0.01f)) {
            qw = 1f;
            l = radice(qx * qx + qy * qy + qz * qz + qw * qw);
        }
        qx /= l;
        qy /= l;
        qz /= l;
        qw /= l;
        float r00 = 1f - 2f * (qy * qy + qz * qz);
        float r01 = 2f * (qx * qy - qz * qw);
        float r02 = 2f * (qx * qz + qy * qw);
        float r10 = 2f * (qx * qy + qz * qw);
        float r11 = 1f - 2f * (qx * qx + qz * qz);
        float r12 = 2f * (qy * qz - qx * qw);
        float r20 = 2f * (qx * qz - qy * qw);
        float r21 = 2f * (qy * qz + qx * qw);
        float r22 = 1f - 2f * (qx * qx + qy * qy);
        float px = tra(-3f, 3f);
        float py = tra(-3f, 3f);
        float pz = tra(-3f, 3f);
        for (int i = 0; i < 16; i++) {
            vista[i] = 0f;
            pro[i] = 0f;
        }
        vista[0] = r00;
        vista[4] = r01;
        vista[8] = r02;
        vista[1] = r10;
        vista[5] = r11;
        vista[9] = r12;
        vista[2] = r20;
        vista[6] = r21;
        vista[10] = r22;
        vista[12] = -(r00 * px + r01 * py + r02 * pz);
        vista[13] = -(r10 * px + r11 * py + r12 * pz);
        vista[14] = -(r20 * px + r21 * py + r22 * pz);
        vista[15] = 1f;
        pro[0] = tra(0.8f, 3f);
        pro[5] = tra(0.8f, 3f);
        pro[8] = tra(-0.05f, 0.05f);
        pro[9] = tra(-0.05f, 0.05f);
        pro[10] = -1.001f;
        pro[11] = -1f;
        pro[14] = -0.1f;
        occhio[0] = px;
        occhio[1] = py;
        occhio[2] = pz;
    }

    // ---- Ritaglio ----

    static void provaRitaglio() {
        semina(1);
        for (int i = 0; i < 400; i++) {
            float ax = tra(-50f, 150f);
            float ay = tra(-50f, 150f);
            float bx = tra(-50f, 150f);
            float by = tra(-50f, 150f);
            float s = tra(-20f, 40f);
            float a = tra(-20f, 40f);
            float ds = s + tra(0f, 120f);
            float ba = a + tra(0f, 120f);
            if (i % 7 == 3) bx = ax;
            if (i % 11 == 5) by = ay;
            if (i % 13 == 6) ax = s;
            if (i % 17 == 8) ay = ba;
            float[] fuori = pieno(4, -7f);
            boolean ok = Ritaglio.segmento(ax, ay, bx, by, s, a, ds, ba, fuori);
            riga("Ritaglio.segmento " + i + " " + b(ok) + " " + ff(fuori));
        }
        for (int dove = 0; dove < 8; dove++) {
            for (int q = 0; q < SPECIALI.length; q++) {
                float[] v = { 10f, 10f, 90f, 60f, 0f, 0f, 100f, 100f };
                v[dove] = SPECIALI[q];
                float[] fuori = pieno(4, -7f);
                boolean ok = Ritaglio.segmento(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], fuori);
                riga("Ritaglio.segmento s" + dove + "." + q + " " + b(ok) + " " + ff(fuori));
            }
        }
    }

    // ---- Formato ----

    static void provaFormato() {
        String[] nomi = { null, "3:4", "9:16", "1:1", "intero", "Intero", "", " 3:4", "4:3", "INTERO" };
        for (int i = 0; i < nomi.length; i++) riga("Formato.daNome " + i + " " + Formato.daNome(nomi[i]));
        for (int i = 0; i < Formato.NOMI.length; i++) riga("Formato.NOMI " + i + " " + Formato.NOMI[i] + " " + Formato.ETICHETTE[i]);
        riga("Formato.INTERO " + Formato.INTERO);
        int[][] misure = { { 1080, 1920 }, { 1920, 1080 }, { 1000, 1000 }, { 1001, 1000 }, { 999, 1333 }, { 3, 4 }, { 1, 1 }, { 0, 0 }, { 1, 2 }, { 2, 1 },
            { 7, 100 }, { 100, 7 }, { 4000, 3000 }, { 3000, 4001 }, { -5, 10 }, { 10, -5 }, { 1073741824, 5 }, { 5, 2000000000 }, { 2000000000, 2000000000 }, { 1440, 1081 }, { 1081, 1440 } };
        for (int quale = -2; quale <= 5; quale++) {
            for (int i = 0; i < misure.length; i++) {
                int[] fuori = { -7, -7, -7, -7 };
                Formato.riquadro(quale, misure[i][0], misure[i][1], fuori);
                riga("Formato.riquadro " + quale + " " + misure[i][0] + "x" + misure[i][1] + " " + fuori[0] + "," + fuori[1] + "," + fuori[2] + "," + fuori[3]);
            }
        }
        semina(2);
        for (int i = 0; i < 200; i++) {
            int w = 1 + intero(5000);
            int h = 1 + intero(5000);
            int quale = intero(4);
            int[] fuori = { -7, -7, -7, -7 };
            Formato.riquadro(quale, w, h, fuori);
            riga("Formato.riquadro c" + i + " " + quale + " " + w + "x" + h + " " + fuori[0] + "," + fuori[1] + "," + fuori[2] + "," + fuori[3]);
        }
    }

    // ---- FiltroDistanza ----

    static void provaFiltro() {
        for (int q = 0; q < SPECIALI.length; q++) riga("FiltroDistanza.tolleranza s" + q + " " + f(FiltroDistanza.tolleranza(SPECIALI[q])));
        semina(3);
        for (int i = 0; i < 60; i++) {
            float v = tra(-1f, 12f);
            riga("FiltroDistanza.tolleranza " + i + " " + f(FiltroDistanza.tolleranza(v)));
        }
        int[] capienze = { 1, 2, 5, 7 };
        for (int c = 0; c < capienze.length; c++) {
            FiltroDistanza filtro = new FiltroDistanza(capienze[c]);
            float base = 2f;
            for (int i = 0; i < 220; i++) {
                float v = base + tra(-0.02f, 0.02f);
                if (i % 17 == 9) v = base * 1.6f;
                if (i == 60) base = 5f;
                if (i >= 100 && i < 103) v = Float.NaN;
                if (i == 110) v = Float.NaN;
                if (i == 130) filtro.azzera();
                if (i >= 140 && i < 146) v = (i & 1) == 0 ? 0f : -0f;
                if (i >= 150 && i < 153) v = 0.01f * (i - 149);
                if (i == 160) v = Float.POSITIVE_INFINITY;
                if (i >= 170 && i < 174) v = -3f;
                if (i >= 180 && i < 200) v = base + 0.05f * (i - 180);
                riga("FiltroDistanza.passa " + capienze[c] + "." + i + " " + f(v) + " " + f(filtro.passa(v)) + " | " + dentroFiltro(filtro));
            }
        }
    }

    // ---- Mira ----

    static void provaMira() {
        semina(4);
        float[] vista = new float[16];
        float[] pro = new float[16];
        float[] occhio = new float[3];
        for (int i = 0; i < 300; i++) {
            camera(vista, pro, occhio);
            float larghezza = tra(300f, 2000f);
            float altezza = tra(300f, 2000f);
            float x = tra(-100f, larghezza + 100f);
            float y = tra(-100f, altezza + 100f);
            float[] fuori = pieno(3, -7f);
            boolean ok = Mira.direzione(vista, pro, x, y, larghezza, altezza, fuori);
            riga("Mira.direzione " + i + " " + b(ok) + " " + ff(fuori));
        }
        // I casi storti: uno alla volta, su una fotocamera buona
        for (int caso = 0; caso < 40; caso++) {
            camera(vista, pro, occhio);
            float larghezza = 1080f;
            float altezza = 1920f;
            float x = 400f;
            float y = 700f;
            if (caso == 0) larghezza = 0f;
            if (caso == 1) altezza = 0f;
            if (caso == 2) larghezza = -5f;
            if (caso == 3) larghezza = Float.NaN;
            if (caso == 4) altezza = Float.NaN;
            if (caso == 5) pro[12] = 0.001f;
            if (caso == 6) pro[13] = -0.001f;
            if (caso == 7) pro[15] = 1f;
            if (caso == 8) pro[12] = 0.0000005f;
            if (caso == 9) for (int k = 0; k < 16; k++) pro[k] = 0f;
            if (caso == 10) for (int k = 0; k < 16; k++) vista[k] = 0f;
            if (caso == 11) pro[11] = 1f;
            if (caso == 12) pro[0] = 0f;
            if (caso == 13) pro[5] = 0f;
            if (caso == 14) x = Float.NaN;
            if (caso == 15) y = Float.NaN;
            if (caso == 16) x = Float.POSITIVE_INFINITY;
            if (caso == 17) pro[0] = Float.NaN;
            if (caso == 18) vista[0] = Float.NaN;
            if (caso == 19) pro[12] = Float.NaN;
            if (caso == 20) larghezza = Float.POSITIVE_INFINITY;
            if (caso == 21) { pro[3] = 0.5f; pro[7] = -0.25f; }
            if (caso == 22) { pro[4] = 0.3f; pro[1] = -0.2f; }
            if (caso == 23) { x = 0f; y = 0f; }
            if (caso == 24) { x = larghezza; y = altezza; }
            if (caso == 25) { pro[0] = 1e-12f; pro[5] = 1e-12f; }
            if (caso == 26) { pro[11] = 0f; }
            if (caso == 27) { vista[2] = 0f; vista[6] = 0f; vista[10] = 0f; }
            if (caso == 28) { pro[0] = 1e20f; pro[5] = 1e20f; }
            if (caso == 29) { x = -1e30f; }
            float[] fuori = pieno(3, -7f);
            boolean ok = Mira.direzione(vista, pro, x, y, larghezza, altezza, fuori);
            riga("Mira.direzione s" + caso + " " + b(ok) + " " + ff(fuori));
        }
        for (int i = 0; i < 300; i++) {
            float[] mira = versore();
            float[] normale = versore();
            float[] verso = versore();
            float lontano = tra(-1f, 6f);
            verso[0] *= lontano;
            verso[1] *= lontano;
            verso[2] *= lontano;
            if (i % 3 == 0) {
                // Il punto sta quasi sulla linea di mira, come succede davvero
                verso[0] = mira[0] * lontano + tra(-0.02f, 0.02f);
                verso[1] = mira[1] * lontano + tra(-0.02f, 0.02f);
                verso[2] = mira[2] * lontano + tra(-0.02f, 0.02f);
            }
            if (i % 5 == 0) {
                normale[0] = -mira[0] + tra(-0.3f, 0.3f);
                normale[1] = -mira[1] + tra(-0.3f, 0.3f);
                normale[2] = -mira[2] + tra(-0.3f, 0.3f);
            }
            riga("Mira.distanza " + i + " " + f(Mira.distanza(verso, normale, mira, (i & 1) == 0)) + " " + f(Mira.distanza(verso, normale, mira, (i & 1) == 1)));
        }
        for (int q = 0; q < SPECIALI.length; q++) {
            for (int dove = 0; dove < 9; dove++) {
                float[] verso = { 0.1f, -0.2f, -2f };
                float[] normale = { 0f, 0.6f, 0.8f };
                float[] mira = { 0f, 0f, -1f };
                if (dove < 3) verso[dove] = SPECIALI[q];
                else if (dove < 6) normale[dove - 3] = SPECIALI[q];
                else mira[dove - 6] = SPECIALI[q];
                riga("Mira.distanza s" + q + "." + dove + " " + f(Mira.distanza(verso, normale, mira, true)) + " " + f(Mira.distanza(verso, normale, mira, false)));
            }
        }
        {
            // Normale di traverso alla mira: l'incontro col piano non c'è
            float[] verso = { 0f, 0f, -2f };
            float[] normale = { 0f, 1f, 0f };
            float[] mira = { 0f, 0f, -1f };
            riga("Mira.distanza taglio " + f(Mira.distanza(verso, normale, mira, true)) + " " + f(Mira.distanza(verso, normale, mira, false)));
            float[] zero = { 0f, 0f, 0f };
            riga("Mira.distanza zero " + f(Mira.distanza(zero, normale, mira, true)) + " " + f(Mira.distanza(verso, zero, mira, false)) + " " + f(Mira.distanza(verso, normale, zero, true)));
        }
        int[] lati = { 0, 1, 2, 3, 7, 24, 48, 64 };
        for (int i = 0; i < 80; i++) {
            float[] centro = { tra(-3f, 3f), tra(-3f, 3f), tra(-3f, 3f) };
            float[] normale = versore();
            if (i % 4 == 1) {
                normale[0] = tra(-0.2f, 0.2f);
                normale[2] = tra(-0.2f, 0.2f);
                normale[1] = i % 8 == 1 ? 1f : -1f;
            }
            if (i == 70) normale = new float[] { 0f, 1f, 0f };
            if (i == 71) normale = new float[] { 0f, -1f, 0f };
            if (i == 72) normale = new float[] { 0f, 0f, 0f };
            if (i == 73) normale = new float[] { Float.NaN, 0f, 1f };
            if (i == 74) normale = new float[] { 0f, 0.9f, 0f };
            if (i == 75) normale = new float[] { 1f, 0f, 0f };
            if (i == 76) normale = new float[] { 0f, Float.NaN, 0f };
            float raggio = tra(0.005f, 0.3f);
            if (i == 77) raggio = 0f;
            if (i == 78) raggio = Float.POSITIVE_INFINITY;
            int quanti = lati[i % lati.length];
            float[] fuori = pieno(quanti * 3 + 3, -7f);
            Mira.cerchio(centro, normale, raggio, quanti, fuori);
            riga("Mira.cerchio " + i + " " + quanti + " " + ff(fuori));
        }
        int[] lunghi = { 0, 1, 2, 3, 4, 8, 9, 48, 96 };
        for (int i = 0; i < 36; i++) {
            float[] punti = new float[lunghi[i % lunghi.length]];
            for (int k = 0; k < punti.length; k++) punti[k] = tra(-500f, 1500f);
            if (i == 20 && punti.length > 2) punti[2] = Float.NaN;
            if (i == 21 && punti.length > 2) punti[1] = Float.POSITIVE_INFINITY;
            float cx = tra(0f, 1000f);
            float cy = tra(0f, 2000f);
            Mira.centra(punti, cx, cy);
            riga("Mira.centra " + i + " " + punti.length + " " + ff(punti));
        }
        for (int s = 0; s < 4; s++) {
            Mira.Liscio liscio = new Mira.Liscio();
            long adesso = 1000L * s;
            float[] base = versore();
            for (int i = 0; i < 180; i++) {
                int salto = intero(20);
                long passo = salto == 0 ? 0L : salto == 1 ? 450L : salto == 2 ? -30L : salto == 3 ? 401L : salto == 4 ? 400L : (long) (8 + intero(60));
                adesso += passo;
                float[] nuova = { base[0] + tra(-0.08f, 0.08f), base[1] + tra(-0.08f, 0.08f), base[2] + tra(-0.08f, 0.08f) };
                float l = radice(nuova[0] * nuova[0] + nuova[1] * nuova[1] + nuova[2] * nuova[2]);
                nuova[0] /= l;
                nuova[1] /= l;
                nuova[2] /= l;
                int evento = intero(14);
                if (evento == 0) nuova = versore();
                if (evento == 1) { nuova[0] = -nuova[0]; nuova[1] = -nuova[1]; nuova[2] = -nuova[2]; }
                if (evento == 2) nuova[intero(3)] = Float.NaN;
                if (i >= 60 && i < 66) nuova = new float[] { base[1], base[2], base[0] };
                if (i == 90) base = versore();
                if (i == 120) liscio.azzera();
                if (i == 150) nuova = new float[] { 0f, 0f, 0f };
                if (i == 151) nuova = new float[] { -liscio.n[0], -liscio.n[1], -liscio.n[2] };
                if (i == 152) adesso = Long.MAX_VALUE - 5;
                if (i == 153) adesso = Long.MIN_VALUE + 5;
                if (i == 154) adesso = 77L;
                liscio.passa(nuova, adesso);
                riga("Mira.Liscio.passa " + s + "." + i + " " + adesso + " " + ff(liscio.n) + " | " + dentroLiscio(liscio));
            }
        }
    }

    // ---- Bordo ----

    static void provaBordo() {
        semina(5);
        Bordo bordo = new Bordo();
        riga("Bordo.costanti " + Bordo.LATO + " " + Bordo.NODI + " " + Bordo.NIENTE + " " + Bordo.SOPRA + " " + Bordo.ACCANTO);
        float[] inversi = new float[Bordo.NODI];
        for (int i = 0; i < 420; i++) {
            int tipo = i < 12 ? i : intero(8);
            float vicina = tra(0.2f, 4f);
            float a = tra(-0.02f, 0.02f) * vicina;
            float bb = tra(-0.02f, 0.02f) * vicina;
            float lontana = vicina * tra(0.3f, 0.95f);
            float grana = tra(0f, 0.012f);
            int taglio = intero(Bordo.LATO + 2) - 1;
            boolean perRighe = intero(2) == 0;
            for (int k = 0; k < Bordo.NODI; k++) {
                int col = k % Bordo.LATO - Bordo.LATO / 2;
                int rig = k / Bordo.LATO - Bordo.LATO / 2;
                float piana = a * col + bb * rig + vicina;
                float rumore = 1f + tra(-1f, 1f) * grana;
                float v = piana * rumore;
                int lungo = (perRighe ? k / Bordo.LATO : k % Bordo.LATO);
                if (tipo == 1 || tipo == 2 || tipo == 3) {
                    // Un bordo: di qua la superficie vicina, di là quella lontana, in mezzo una fascia sfumata
                    if (lungo > taglio) v = lontana * rumore;
                    else if (lungo == taglio && tipo != 3) v = (piana + lontana) * 0.5f * rumore;
                    else if (lungo == taglio - 1 && tipo == 2) v = (piana * 0.75f + lontana * 0.25f) * rumore;
                }
                if (tipo == 4 && intero(3) == 0) v = 0f;
                if (tipo == 5) v = intero(5) == 0 ? vicina * rumore : 0f;
                if (tipo == 6) v = tra(0.05f, 5f);
                if (tipo == 7 && lungo > taglio) v = 0f;
                if (tipo == 8) v = 0f;
                if (tipo == 9 && k % 13 == 0) v = Float.NaN;
                if (tipo == 10) v = k < 11 ? vicina : 0f;
                if (tipo == 11) v = -vicina;
                inversi[k] = v;
            }
            float centro = inversi[Bordo.NODI / 2];
            int come = intero(9);
            if (come == 0) centro = 0f;
            if (come == 1) centro = lontana;
            if (come == 2) centro = (vicina + lontana) * 0.5f;
            if (come == 3) centro = vicina * 1.5f;
            if (come == 4) centro = vicina;
            if (i == 400) centro = Float.NaN;
            if (i == 401) centro = -1f;
            if (i == 402) centro = Float.POSITIVE_INFINITY;
            float[] piano = pieno(3, -9f);
            int esito = bordo.guarda(inversi, centro, piano);
            riga("Bordo.guarda " + i + " t" + tipo + " " + f(centro) + " " + esito + " " + bordo.nodi + " " + ff(piano) + " | " + dentroBordo(bordo));
            if (esito != Bordo.NIENTE) {
                float[] mira = { 0f, 0f, -1f };
                float[] destra = { 0.02f, 0f, -1f };
                float[] sotto = { 0f, -0.02f, -1f };
                float[] avanti = { 0f, 0f, -1f };
                float ld = radice(destra[0] * destra[0] + destra[2] * destra[2]);
                destra[0] /= ld;
                destra[2] /= ld;
                sotto[1] /= ld;
                sotto[2] /= ld;
                float[] n = pieno(3, -7f);
                boolean ok = Bordo.normale(piano, mira, destra, sotto, avanti, n);
                float[] q = pieno(4, -7f);
                if (ok) Bordo.quaternione(n, q);
                riga("Bordo.normale da" + i + " " + b(ok) + " " + ff(n) + " " + ff(q) + " " + f(Bordo.distanza(piano[2], mira, avanti)));
            }
        }
        // Superfici senza grana: tanti nodi hanno proprio lo stesso valore, e i semi da cui partire sono più di quanti se ne prendono
        for (int i = 0; i < 80; i++) {
            float vicina = tra(0.2f, 4f);
            float lontana = vicina * tra(0.3f, 0.95f);
            int taglio = intero(Bordo.LATO + 2) - 1;
            boolean perRighe = intero(2) == 0;
            for (int k = 0; k < Bordo.NODI; k++) {
                int lungo = (perRighe ? k / Bordo.LATO : k % Bordo.LATO);
                inversi[k] = lungo > taglio ? lontana : vicina;
            }
            float centro = i % 5 == 0 ? 0f : i % 5 == 1 ? lontana : i % 5 == 2 ? (vicina + lontana) * 0.5f : i % 5 == 3 ? lontana * 0.9f : vicina * 1.5f;
            float[] piano = pieno(3, -9f);
            int esito = bordo.guarda(inversi, centro, piano);
            riga("Bordo.guarda netto " + i + " " + f(centro) + " " + esito + " " + bordo.nodi + " " + ff(piano) + " | " + dentroBordo(bordo));
        }
        for (int i = 0; i < 260; i++) {
            float[] avanti = versore();
            float[] mira = { avanti[0] + tra(-0.3f, 0.3f), avanti[1] + tra(-0.3f, 0.3f), avanti[2] + tra(-0.3f, 0.3f) };
            float[] destra = { mira[0] + tra(-0.05f, 0.05f), mira[1] + tra(-0.05f, 0.05f), mira[2] + tra(-0.05f, 0.05f) };
            float[] sotto = { mira[0] + tra(-0.05f, 0.05f), mira[1] + tra(-0.05f, 0.05f), mira[2] + tra(-0.05f, 0.05f) };
            float[] piano = { tra(-0.05f, 0.05f), tra(-0.05f, 0.05f), tra(0.1f, 3f) };
            if (i >= 200) {
                int quale = (i - 200) % 6;
                float s = SPECIALI[(i - 200) % SPECIALI.length];
                if (quale == 0) piano[(i / 6) % 3] = s;
                if (quale == 1) mira[(i / 6) % 3] = s;
                if (quale == 2) destra[(i / 6) % 3] = s;
                if (quale == 3) sotto[(i / 6) % 3] = s;
                if (quale == 4) avanti[(i / 6) % 3] = s;
                if (quale == 5) { avanti[0] = -avanti[0]; avanti[1] = -avanti[1]; avanti[2] = -avanti[2]; }
            }
            if (i == 190) { destra = mira; sotto = mira; }
            if (i == 191) piano = new float[] { -1f, 0f, 1f };
            if (i == 192) piano = new float[] { 0f, -1f, 1f };
            float[] n = pieno(3, -7f);
            boolean ok = Bordo.normale(piano, mira, destra, sotto, avanti, n);
            riga("Bordo.normale " + i + " " + b(ok) + " " + ff(n));
            float w = i >= 200 ? SPECIALI[i % SPECIALI.length] : tra(-0.5f, 4f);
            riga("Bordo.distanza " + i + " " + f(Bordo.distanza(w, mira, avanti)) + " " + f(Bordo.inverso(w, mira, avanti)));
        }
        for (int i = 0; i < 130; i++) {
            float[] n = versore();
            if (i == 100) n = new float[] { 0f, -1f, 0f };
            if (i == 101) n = new float[] { 0f, 1f, 0f };
            if (i == 102) n = new float[] { 0f, 0f, 0f };
            if (i == 103) n = new float[] { Float.NaN, 0f, 0f };
            if (i == 104) n = new float[] { 0f, Float.NaN, 0f };
            if (i == 105) n = new float[] { 0.001f, -0.999999f, 0.001f };
            if (i == 106) n = new float[] { 0f, -0.99999f, 0f };
            if (i == 107) n = new float[] { 0f, -0.999f, 0f };
            if (i == 108) n = new float[] { Float.POSITIVE_INFINITY, 0f, 0f };
            if (i > 108) n[1] = -1f + (i - 108) * 0.000002f;
            float[] q = pieno(4, -7f);
            Bordo.quaternione(n, q);
            riga("Bordo.quaternione " + i + " " + ff(q));
        }
    }

    // ---- Piano ----

    /** Punti sparsi su un piano, con la profondità che trema e qualcuno che sta dietro. */
    static float[] nuvola(int quanti, float[] centro, float[] normale, float largo, float alto, float trema, float dietro, int ogniQuanti) {
        float[] p = new float[quanti * 3];
        float rx = normale[2];
        float ry = 0f;
        float rz = -normale[0];
        float l = radice(rx * rx + ry * ry + rz * rz);
        if (l < 0.1f) {
            rx = 1f;
            rz = 0f;
            l = 1f;
        }
        rx /= l;
        rz /= l;
        float ux = normale[1] * rz - normale[2] * ry;
        float uy = normale[2] * rx - normale[0] * rz;
        float uz = normale[0] * ry - normale[1] * rx;
        for (int i = 0; i < quanti; i++) {
            float r = tra(-largo, largo);
            float s = tra(-alto, alto);
            float t = tra(-trema, trema);
            if (ogniQuanti > 0 && i % ogniQuanti == ogniQuanti - 1) t = t - dietro;
            p[i * 3] = centro[0] + rx * r + ux * s + normale[0] * t;
            p[i * 3 + 1] = centro[1] + ry * r + uy * s + normale[1] * t;
            p[i * 3 + 2] = centro[2] + rz * r + uz * s + normale[2] * t;
        }
        return p;
    }

    static void provaPiano() {
        semina(6);
        riga("Piano.costanti " + Piano.MINIMO + " " + Piano.NIENTE + " " + Piano.DISTANZA + " " + Piano.IN_PIEDI + " " + Piano.PIENO);
        int[] quanteVolte = new int[4];
        for (int i = 0; i < 360; i++) {
            int tipo = i < 16 ? i : intero(8);
            int quanti = 10 + intero(400);
            float lontano = tra(0.3f, 9f);
            float[] occhio = { tra(-1f, 1f), tra(-1f, 1f), tra(-1f, 1f) };
            float[] mira = versore();
            if (tipo != 5) mira[1] *= 0.3f;
            float[] centro = { occhio[0] + mira[0] * lontano, occhio[1] + mira[1] * lontano, occhio[2] + mira[2] * lontano };
            float[] normale = { -mira[0] + tra(-0.6f, 0.6f), -mira[1] + tra(-0.6f, 0.6f), -mira[2] + tra(-0.6f, 0.6f) };
            if (tipo == 1) normale[1] = 0f;
            if (tipo == 2) normale = new float[] { tra(-0.1f, 0.1f), 1f, tra(-0.1f, 0.1f) };
            float ln = radice(normale[0] * normale[0] + normale[1] * normale[1] + normale[2] * normale[2]);
            if (!(ln > 0.001f)) {
                normale = new float[] { 0f, 0f, 1f };
                ln = 1f;
            }
            normale[0] /= ln;
            normale[1] /= ln;
            normale[2] /= ln;
            float largo = tra(0.02f, 0.5f) * lontano;
            float alto = tra(0.02f, 0.5f) * lontano;
            float trema = tra(0f, 0.02f) * lontano;
            float dietro = tra(0.05f, 1.5f) * lontano;
            int ogni = tipo == 3 ? 2 + intero(6) : tipo == 4 ? 0 : intero(12);
            if (tipo == 6) largo = 0.0001f;
            if (tipo == 7) trema = 0.2f * lontano;
            if (tipo == 8) quanti = intero(12);
            if (tipo == 9) { largo = 0f; alto = 0f; trema = 0f; ogni = 0; }
            if (tipo == 10) { alto = 0f; trema = 0f; ogni = 0; }
            if (tipo == 11) { ogni = 2; }
            if (tipo == 12) { trema = 0f; ogni = 0; }
            float[] punti = nuvola(quanti, centro, normale, largo, alto, trema, dietro, ogni);
            if (tipo == 13) punti[intero(quanti * 3)] = Float.NaN;
            if (tipo == 14) { occhio[0] = centro[0]; occhio[1] = centro[1]; occhio[2] = centro[2]; }
            if (tipo == 15) punti[4] = Float.POSITIVE_INFINITY;
            float[] c = pieno(3, -7f);
            float[] n = pieno(3, -7f);
            float[] lavoro = pieno(Math.max(1, quanti) + (i % 3), -7f);
            int esito = Piano.adatta(punti, quanti, occhio, c, n, lavoro);
            quanteVolte[esito]++;
            riga("Piano.adatta " + i + " t" + tipo + " " + quanti + " " + esito + " " + ff(c) + " " + ff(n));
        }
        riga("Piano.adatta esiti " + quanteVolte[0] + " " + quanteVolte[1] + " " + quanteVolte[2] + " " + quanteVolte[3]);
        for (int i = 0; i < 260; i++) {
            float[] raggi = new float[12];
            for (int k = 0; k < 4; k++) {
                float[] v = versore();
                raggi[k * 3] = v[0];
                raggi[k * 3 + 1] = v[1];
                raggi[k * 3 + 2] = v[2];
            }
            float[] occhio = { tra(-1f, 1f), tra(-1f, 1f), tra(-1f, 1f) };
            float[] centro = { tra(-5f, 5f), tra(-5f, 5f), tra(-5f, 5f) };
            float[] normale = versore();
            if (i >= 200) {
                float s = SPECIALI[i % SPECIALI.length];
                int quale = (i / 10) % 4;
                if (quale == 0) raggi[i % 12] = s;
                if (quale == 1) occhio[i % 3] = s;
                if (quale == 2) centro[i % 3] = s;
                if (quale == 3) normale[i % 3] = s;
            }
            if (i == 190) centro = occhio;
            if (i == 191) normale = new float[] { raggi[3], raggi[4], raggi[5] };
            float[] fuori = pieno(14, -7f);
            boolean ok = Piano.incontra(raggi, i % 4, occhio, centro, normale, fuori, i % 12);
            riga("Piano.incontra " + i + " " + b(ok) + " " + ff(fuori));
        }
        for (int i = 0; i < 140; i++) {
            float[] mira = versore();
            if (i % 5 == 0) { mira[0] *= 0.2f; mira[2] *= 0.2f; }
            if (i >= 100) mira[i % 3] = SPECIALI[(i - 100) % SPECIALI.length];
            if (i == 130) mira = new float[] { 0f, 1f, 0f };
            if (i == 131) mira = new float[] { 0.3f, 0.9f, 0f };
            if (i == 132) mira = new float[] { 0f, 0f, 0f };
            float[] n = pieno(3, -7f);
            Piano.inPiedi(mira, n);
            riga("Piano.inPiedi " + i + " " + ff(n));
        }
        for (int i = 0; i < 240; i++) {
            int quanti = i < 8 ? i : 3 + intero(40);
            float[] normale = versore();
            if (i % 4 == 1) { normale[0] = tra(-0.2f, 0.2f); normale[1] = 1f; normale[2] = tra(-0.2f, 0.2f); }
            float[] centro = { tra(-3f, 3f), tra(-3f, 3f), tra(-3f, 3f) };
            float[] punti = nuvola(Math.max(quanti, 1), centro, normale, tra(0.01f, 2f), tra(0.01f, 2f), 0f, 0f, 0);
            float[] destra = versore();
            float[] alto = versore();
            if (i % 6 == 2) { destra = new float[] { 1f, 0f, 0f }; alto = new float[] { 0f, 1f, 0f }; }
            if (i == 200) destra = normale;
            if (i == 201) { normale = new float[] { 0f, 1f, 0f }; destra = new float[] { 0f, 1f, 0f }; }
            if (i == 202) normale = new float[] { 0f, 0f, 0f };
            if (i == 203) punti[0] = Float.NaN;
            if (i == 204 && quanti > 3) punti[5] = Float.NaN;
            if (i == 205) normale = new float[] { Float.NaN, 0f, 1f };
            if (i == 206) destra = new float[] { 0f, 0f, 0f };
            if (i == 207) alto = new float[] { Float.NaN, 0f, 0f };
            if (i == 208 && quanti > 3) punti[7] = Float.POSITIVE_INFINITY;
            if (i == 209) normale = new float[] { 0.1f, 0.99f, 0.1f };
            float[] fuori = pieno(12, -7f);
            boolean ok = Piano.riquadro(punti, quanti, normale, destra, alto, fuori);
            riga("Piano.riquadro " + i + " " + quanti + " " + b(ok) + " " + ff(fuori));
        }
        for (int i = 0; i < 80; i++) {
            int quanti = i < 4 ? i : 3 + intero(10);
            float[] poligono = new float[Math.max(quanti, 1) * 2];
            boolean tondi = i % 3 == 0;
            for (int k = 0; k < poligono.length; k++) poligono[k] = tondi ? (float) intero(10) : tra(0f, 10f);
            if (i == 70) poligono[1] = Float.NaN;
            if (i == 71) poligono[0] = Float.POSITIVE_INFINITY;
            StringBuilder s = new StringBuilder();
            for (int k = 0; k < 12; k++) {
                float x = tondi ? (float) intero(11) : tra(-1f, 11f);
                float y = tondi ? (float) intero(11) : tra(-1f, 11f);
                if (i == 72 && k == 0) x = Float.NaN;
                if (i == 72 && k == 1) y = Float.NaN;
                s.append(Piano.dentro(poligono, quanti, x, y) ? '1' : '0');
            }
            riga("Piano.dentro " + i + " " + quanti + " " + s);
        }
    }

    // ---- Sagoma ----

    static void provaSagomaForma() {
        semina(7);
        for (int i = 0; i < 300; i++) {
            // Un rettangolo vero nello spazio, visto da un telefono che sta nell'origine
            float[] mira = versore();
            float lontano = tra(0.4f, 8f);
            float[] centro = { mira[0] * lontano, mira[1] * lontano, mira[2] * lontano };
            float[] normale = { -mira[0] + tra(-0.7f, 0.7f), -mira[1] + tra(-0.7f, 0.7f), -mira[2] + tra(-0.7f, 0.7f) };
            float ln = radice(normale[0] * normale[0] + normale[1] * normale[1] + normale[2] * normale[2]);
            normale[0] /= ln;
            normale[1] /= ln;
            normale[2] /= ln;
            float[] quattro = nuvola(4, centro, normale, 0f, 0f, 0f, 0f, 0);
            float rx = normale[2];
            float rz = -normale[0];
            float l = radice(rx * rx + rz * rz);
            if (l < 0.1f) { rx = 1f; rz = 0f; l = 1f; }
            rx /= l;
            rz /= l;
            float ux = normale[1] * rz;
            float uy = normale[2] * rx - normale[0] * rz;
            float uz = -normale[1] * rx;
            float largo = tra(0.02f, 0.4f) * lontano;
            float alto = tra(0.02f, 0.4f) * lontano;
            float storto = i % 4 == 3 ? tra(-0.5f, 0.5f) : 0f;
            float[] segniR = { -1f, 1f, 1f, -1f };
            float[] segniU = { -1f, -1f, 1f, 1f };
            float[] raggi = new float[12];
            for (int k = 0; k < 4; k++) {
                float r = segniR[k] * largo + segniU[k] * alto * storto;
                float s = segniU[k] * alto;
                float x = quattro[k * 3] + rx * r + ux * s;
                float y = quattro[k * 3 + 1] + uy * s;
                float z = quattro[k * 3 + 2] + rz * r + uz * s;
                if (i % 5 == 4) {
                    x += tra(-0.01f, 0.01f) * lontano;
                    y += tra(-0.01f, 0.01f) * lontano;
                    z += tra(-0.01f, 0.01f) * lontano;
                }
                float lp = radice(x * x + y * y + z * z);
                raggi[k * 3] = x / lp;
                raggi[k * 3 + 1] = y / lp;
                raggi[k * 3 + 2] = z / lp;
            }
            if (i >= 250) raggi[i % 12] = SPECIALI[(i / 3) % SPECIALI.length];
            if (i == 240) for (int k = 3; k < 12; k++) raggi[k] = raggi[k % 3];
            if (i == 241) for (int k = 0; k < 12; k++) raggi[k] = 0f;
            if (i == 242) for (int k = 0; k < 3; k++) raggi[6 + k] = raggi[3 + k];
            float[] contati = pieno(12, -7f);
            boolean ok = Sagoma.parallelogramma(raggi, contati);
            riga("Sagoma.parallelogramma " + i + " " + b(ok) + " " + ff(contati));
            if (!ok) {
                // Si va avanti lo stesso, con i raggi allungati a caso: le altre tre vanno provate comunque
                for (int k = 0; k < 12; k++) contati[k] = raggi[k] * (1f + 0.1f * (k / 3));
            }
            float distanza = tra(0.2f, 9f);
            if (i == 230) distanza = 0f;
            if (i == 231) distanza = -1f;
            if (i == 232) distanza = Float.NaN;
            float[] miraForma = mira;
            if (i % 7 == 6) miraForma = versore();
            if (i == 233) miraForma = new float[] { 0f, 0f, 0f };
            if (i == 234) miraForma = new float[] { Float.NaN, 0f, -1f };
            float[] n = pieno(3, -7f);
            float prima = Sagoma.storta(contati);
            boolean scalata = Sagoma.scala(contati, miraForma, distanza, n);
            riga("Sagoma.scala " + i + " " + b(scalata) + " " + ff(contati) + " " + ff(n));
            riga("Sagoma.storta " + i + " " + f(prima) + " " + f(Sagoma.storta(contati)));
            float[] destra = versore();
            float[] su = versore();
            if (i % 3 == 0) { destra = new float[] { rx, 0f, rz }; su = new float[] { 0f, 1f, 0f }; }
            if (i == 235) destra = new float[] { 0f, 0f, 0f };
            if (i == 236) su = new float[] { Float.NaN, 1f, 0f };
            float[] ordinati = pieno(12, -7f);
            Sagoma.ordina(contati, destra, su, ordinati);
            riga("Sagoma.ordina " + i + " " + ff(ordinati));
        }
        // Forme schiacciate: lati lunghi zero, punti tutti uguali
        for (int i = 0; i < 12; i++) {
            float[] punti = new float[12];
            for (int k = 0; k < 12; k++) punti[k] = tra(-2f, 2f);
            if (i == 0) for (int k = 0; k < 12; k++) punti[k] = punti[k % 3];
            if (i == 1) for (int k = 0; k < 3; k++) punti[3 + k] = punti[k];
            if (i == 2) for (int k = 0; k < 3; k++) punti[9 + k] = punti[k];
            if (i == 3) for (int k = 0; k < 12; k++) punti[k] = 0f;
            if (i == 4) for (int k = 0; k < 3; k++) punti[9 + k] = punti[k] + (punti[3 + k] - punti[k]) * 2f;
            if (i == 5) for (int k = 0; k < 3; k++) punti[9 + k] = punti[k] - (punti[3 + k] - punti[k]) * 2f;
            if (i == 6) punti[7] = Float.NaN;
            if (i == 7) punti[0] = Float.POSITIVE_INFINITY;
            float[] destra = { 1f, 0f, 0f };
            float[] su = { 0f, 1f, 0f };
            float[] mira = { 0f, 0f, -1f };
            float[] ordinati = pieno(12, -7f);
            Sagoma.ordina(punti, destra, su, ordinati);
            float storta = Sagoma.storta(punti);
            float[] n = pieno(3, -7f);
            boolean scalata = Sagoma.scala(punti, mira, 2f, n);
            riga("Sagoma.schiacciata " + i + " " + f(storta) + " " + b(scalata) + " " + ff(punti) + " " + ff(n) + " " + ff(ordinati));
        }
    }

    /** Quanto un punto sta dentro un quadrilatero: da 0 a 1, sfumato sul bordo per la larghezza di un punto. */
    static float coperto(float[] q, float x, float y) {
        float area = 0f;
        for (int e = 0; e < 4; e++) {
            int s = (e + 1) % 4;
            area += q[e * 2] * q[s * 2 + 1] - q[s * 2] * q[e * 2 + 1];
        }
        float segno = area < 0f ? -1f : 1f;
        float m = 1e9f;
        for (int e = 0; e < 4; e++) {
            int s = (e + 1) % 4;
            float ex = q[s * 2] - q[e * 2];
            float ey = q[s * 2 + 1] - q[e * 2 + 1];
            float lungo = radice(ex * ex + ey * ey);
            float fuori = ((x - q[e * 2]) * ey - (y - q[e * 2 + 1]) * ex) / lungo * -segno;
            if (fuori < m) m = fuori;
        }
        float c = m + 0.5f;
        if (c < 0f) c = 0f;
        if (c > 1f) c = 1f;
        return c;
    }

    /**
     * Un'immagine finta con un cartello: un quadrilatero su un fondo.
     * tipo: 1 cornice dipinta dentro, 2 riga che attraversa tutta l'immagine, 4 fondo che sfuma, 8 macchie dentro come scritte,
     * 16 un secondo cartello accanto, 32 spigolo lungo che prosegue oltre il cartello.
     */
    static byte[] immagine(int w, int h, float[] q, float fondo, float tono, float grana, int tipo) {
        byte[] g = new byte[w * h];
        float cx = (q[0] + q[2] + q[4] + q[6]) / 4f;
        float cy = (q[1] + q[3] + q[5] + q[7]) / 4f;
        float[] dentro = new float[8];
        float[] accanto = new float[8];
        for (int k = 0; k < 4; k++) {
            dentro[k * 2] = cx + (q[k * 2] - cx) * 0.8f;
            dentro[k * 2 + 1] = cy + (q[k * 2 + 1] - cy) * 0.8f;
            accanto[k * 2] = cx + (q[k * 2] - cx) * 0.5f + w * 0.3f;
            accanto[k * 2 + 1] = cy + (q[k * 2 + 1] - cy) * 0.5f - h * 0.2f;
        }
        float[] macchie = new float[40 * 4];
        for (int k = 0; k < 40; k++) {
            macchie[k * 4] = cx + (q[0] - cx) * tra(-0.6f, 0.6f) + (q[2] - cx) * tra(-0.2f, 0.2f);
            macchie[k * 4 + 1] = cy + (q[1] - cy) * tra(-0.6f, 0.6f) + (q[3] - cy) * tra(-0.2f, 0.2f);
            macchie[k * 4 + 2] = tra(2f, 9f);
            macchie[k * 4 + 3] = tra(2f, 5f);
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float px = x + 0.5f;
                float py = y + 0.5f;
                float v = fondo;
                if ((tipo & 4) != 0) v = fondo + 0.06f * px - 0.04f * py;
                if ((tipo & 32) != 0) {
                    // Lo spigolo di un palazzo: la retta del primo lato, lunga quanto l'immagine
                    float ex = q[2] - q[0];
                    float ey = q[3] - q[1];
                    float lungo = radice(ex * ex + ey * ey);
                    float fuori = ((px - q[0]) * ey - (py - q[1]) * ex) / lungo;
                    float c = fuori + 0.5f;
                    if (c < 0f) c = 0f;
                    if (c > 1f) c = 1f;
                    v = v + 35f * c;
                }
                if ((tipo & 16) != 0) {
                    float c = coperto(accanto, px, py);
                    v = v + (tono * 0.8f - v) * c;
                }
                float c = coperto(q, px, py);
                v = v + (tono - v) * c;
                if ((tipo & 1) != 0) {
                    float c2 = coperto(dentro, px, py);
                    v = v + (tono * 0.55f + 20f - v) * c2;
                }
                if ((tipo & 2) != 0) {
                    float fuori = py - cy;
                    if (fuori < 0f) fuori = -fuori;
                    float c2 = 2.5f - fuori;
                    if (c2 < 0f) c2 = 0f;
                    if (c2 > 1f) c2 = 1f;
                    v = v + (tono * 0.3f - v) * c2;
                }
                if ((tipo & 8) != 0 && c > 0.99f) {
                    for (int k = 0; k < 40; k++) {
                        float mx = px - macchie[k * 4];
                        float my = py - macchie[k * 4 + 1];
                        if (mx < 0f) mx = -mx;
                        if (my < 0f) my = -my;
                        if (mx < macchie[k * 4 + 2] && my < macchie[k * 4 + 3]) v = 30f;
                    }
                }
                v = v + grana * (u() - 0.5f);
                if (!(v > 0f)) v = 0f;
                if (v > 255f) v = 255f;
                g[y * w + x] = (byte) (int) v;
            }
        }
        return g;
    }

    static long impronta(byte[] g, int quanti) {
        long hh = 0xcbf29ce484222325L;
        for (int i = 0; i < quanti; i++) {
            hh ^= g[i] & 0xFF;
            hh *= 0x100000001b3L;
        }
        return hh;
    }

    /** Gli angoli di un cartello: un rettangolo girato, con un lato più corto dell'altro come visto di sbieco. */
    static float[] cartello(float cx, float cy, float a, float bb, float t, float k) {
        float c = 1f / radice(1f + t * t);
        float s = t * c;
        float[] lx = { -a, a, a, -a };
        float[] ly = { -bb, -bb * (1f - k), bb * (1f - k), bb };
        float[] q = new float[8];
        for (int i = 0; i < 4; i++) {
            q[i * 2] = cx + lx[i] * c - ly[i] * s;
            q[i * 2 + 1] = cy + lx[i] * s + ly[i] * c;
        }
        return q;
    }

    static int casiSagoma;

    static void cerca(Sagoma sagoma, String nome, int w, int h, float[] q, float fondo, float tono, float grana, int tipo, float sx, float sy) {
        byte[] g = immagine(w, h, q, fondo, tono, grana, tipo);
        boolean ok = sagoma.cerca(g, w, h, sx, sy);
        riga("Sagoma.cerca " + nome + " " + w + "x" + h + " " + esa(impronta(g, w * h), 16) + " " + b(ok) + " " + ff(sagoma.angoli) + " " + f(sagoma.nitidezza) + " | " + dentroSagoma(sagoma));
        casiSagoma++;
    }

    static void provaSagomaCerca() {
        semina(8);
        Sagoma sagoma = new Sagoma();
        // Lo stesso oggetto per tutte, come nell'app: così si prova anche che gli spazi di lavoro si riusano allo stesso modo
        cerca(sagoma, "dritto", 640, 480, cartello(320f, 240f, 120f, 80f, 0f, 0f), 60f, 200f, 3f, 0, 320f, 240f);
        cerca(sagoma, "girato", 640, 480, cartello(300f, 250f, 130f, 70f, 0.2f, 0f), 60f, 200f, 3f, 0, 300f, 250f);
        cerca(sagoma, "sbieco", 640, 480, cartello(330f, 230f, 110f, 90f, -0.15f, 0.3f), 70f, 190f, 4f, 0, 330f, 230f);
        cerca(sagoma, "scuro su chiaro", 640, 480, cartello(320f, 240f, 100f, 100f, 0.4f, 0.1f), 210f, 50f, 3f, 0, 310f, 250f);
        cerca(sagoma, "cornice dipinta", 640, 480, cartello(320f, 240f, 140f, 100f, 0.1f, 0.15f), 80f, 220f, 3f, 1, 320f, 240f);
        cerca(sagoma, "riga in mezzo", 640, 480, cartello(320f, 240f, 140f, 100f, 0.05f, 0f), 80f, 220f, 3f, 2, 330f, 200f);
        cerca(sagoma, "fondo sfumato", 640, 480, cartello(320f, 240f, 120f, 90f, -0.3f, 0.2f), 90f, 230f, 5f, 4, 320f, 240f);
        cerca(sagoma, "scritte", 640, 480, cartello(320f, 240f, 150f, 100f, 0.08f, 0.1f), 60f, 215f, 3f, 8, 320f, 240f);
        cerca(sagoma, "due cartelli", 640, 480, cartello(250f, 280f, 110f, 80f, 0.1f, 0.1f), 60f, 200f, 3f, 16, 250f, 280f);
        cerca(sagoma, "spigolo lungo", 640, 480, cartello(320f, 240f, 120f, 80f, 0.12f, 0f), 60f, 200f, 3f, 32, 320f, 240f);
        cerca(sagoma, "tutto insieme", 640, 480, cartello(300f, 250f, 130f, 90f, -0.1f, 0.2f), 70f, 210f, 4f, 1 + 4 + 8 + 16, 300f, 250f);
        cerca(sagoma, "punto fuori", 640, 480, cartello(320f, 240f, 100f, 70f, 0.1f, 0f), 60f, 200f, 3f, 0, 60f, 60f);
        cerca(sagoma, "punto sul bordo", 640, 480, cartello(320f, 240f, 100f, 70f, 0f, 0f), 60f, 200f, 3f, 0, 221f, 240f);
        cerca(sagoma, "tinta unita", 640, 480, cartello(320f, 240f, 100f, 70f, 0f, 0f), 120f, 120f, 0f, 0, 320f, 240f);
        cerca(sagoma, "solo grana", 640, 480, cartello(320f, 240f, 100f, 70f, 0f, 0f), 120f, 120f, 90f, 0, 320f, 240f);
        cerca(sagoma, "tanta grana", 640, 480, cartello(320f, 240f, 120f, 80f, 0.2f, 0.1f), 60f, 200f, 60f, 0, 320f, 240f);
        cerca(sagoma, "poco contrasto", 640, 480, cartello(320f, 240f, 120f, 80f, 0.2f, 0.1f), 100f, 112f, 2f, 0, 320f, 240f);
        cerca(sagoma, "piccolo", 640, 480, cartello(320f, 240f, 14f, 10f, 0.1f, 0f), 60f, 200f, 3f, 0, 320f, 240f);
        cerca(sagoma, "fuori quadro", 640, 480, cartello(600f, 240f, 120f, 80f, 0f, 0f), 60f, 200f, 3f, 0, 560f, 240f);
        cerca(sagoma, "grande", 640, 480, cartello(320f, 240f, 290f, 210f, 0.01f, 0.02f), 60f, 200f, 3f, 0, 320f, 240f);
        cerca(sagoma, "immagine piccola", 320, 240, cartello(160f, 120f, 70f, 50f, 0.15f, 0.1f), 60f, 200f, 3f, 0, 160f, 120f);
        cerca(sagoma, "immagine alta", 240, 320, cartello(120f, 160f, 60f, 90f, -0.2f, 0.1f), 60f, 200f, 3f, 1, 120f, 160f);
        cerca(sagoma, "immagine minima", 32, 32, cartello(16f, 16f, 9f, 8f, 0f, 0f), 60f, 200f, 0f, 0, 16f, 16f);
        cerca(sagoma, "troppo stretta", 31, 200, cartello(16f, 100f, 9f, 40f, 0f, 0f), 60f, 200f, 0f, 0, 16f, 100f);
        cerca(sagoma, "troppo bassa", 200, 31, cartello(100f, 16f, 40f, 9f, 0f, 0f), 60f, 200f, 0f, 0, 100f, 16f);
        cerca(sagoma, "immagine ricca", 960, 720, cartello(480f, 360f, 200f, 140f, 0.25f, 0.2f), 60f, 200f, 4f, 1 + 8, 480f, 360f);
        cerca(sagoma, "di nuovo piccola", 320, 240, cartello(150f, 110f, 80f, 60f, -0.1f, 0.25f), 200f, 60f, 3f, 4, 150f, 110f);
        float[] q = cartello(320f, 240f, 120f, 80f, 0.1f, 0.1f);
        cerca(sagoma, "punto a 3", 640, 480, q, 60f, 200f, 3f, 0, 3f, 240f);
        cerca(sagoma, "punto a 4", 640, 480, q, 60f, 200f, 3f, 0, 4f, 4f);
        cerca(sagoma, "punto in fondo", 640, 480, q, 60f, 200f, 3f, 0, 636f, 240f);
        cerca(sagoma, "punto quasi in fondo", 640, 480, q, 60f, 200f, 3f, 0, 635.9f, 475.9f);
        cerca(sagoma, "punto non numero", 640, 480, q, 60f, 200f, 3f, 0, Float.NaN, 240f);
        cerca(sagoma, "punto non numero 2", 640, 480, q, 60f, 200f, 3f, 0, 320f, Float.NaN);
        cerca(sagoma, "punto infinito", 640, 480, q, 60f, 200f, 3f, 0, Float.POSITIVE_INFINITY, 240f);
        cerca(sagoma, "punto negativo", 640, 480, q, 60f, 200f, 3f, 0, -10f, 240f);
        cerca(sagoma, "punto tra due punti", 640, 480, q, 60f, 200f, 3f, 0, 317.37f, 243.71f);
        for (int i = 0; i < 40; i++) {
            int w = 200 + 40 * intero(12);
            int h = 160 + 40 * intero(10);
            float a = tra(0.08f, 0.42f) * w;
            float bb = tra(0.08f, 0.42f) * h;
            float cx = w * tra(0.35f, 0.65f);
            float cy = h * tra(0.35f, 0.65f);
            float t = tra(-0.6f, 0.6f);
            float k = tra(0f, 0.4f);
            float fondo = tra(20f, 230f);
            float tono = tra(20f, 230f);
            float grana = tra(0f, 12f);
            int tipo = intero(64);
            float sx = cx + tra(-0.3f, 0.3f) * a;
            float sy = cy + tra(-0.3f, 0.3f) * bb;
            Sagoma una = (i % 4 == 0) ? new Sagoma() : sagoma;
            cerca(una, "a caso " + i + " tipo " + tipo, w, h, cartello(cx, cy, a, bb, t, k), fondo, tono, grana, tipo, sx, sy);
        }
        riga("Sagoma.cerca casi " + casiSagoma);
    }

    // ---- Aggancio ----

    static float zDavanti = -0.25f, zFondo = -0.5f, mezzoPannello = 0.04f;
    static boolean fondoUnito, senzaPannello;
    static int LARGO = 640, ALTO = 480;

    static double casoScena(long x, long y, int semeScena) {
        long hh = x * 374761393L + y * 668265263L + (long) semeScena * 2147483647L;
        hh = (hh ^ (hh >>> 13)) * 1274126177L;
        hh ^= hh >>> 16;
        return (double) (hh & 0xFFFFL) / 65535.0;
    }

    static double rumore(double x, double y, int semeScena) {
        double v = 0.0, peso = 1.0, tot = 0.0;
        for (int o = 0; o < 4; o++) {
            double fx = Math.floor(x), fy = Math.floor(y), ax = x - fx, ay = y - fy;
            double a = casoScena((long) fx, (long) fy, semeScena + o);
            double bb = casoScena((long) fx + 1L, (long) fy, semeScena + o);
            double c = casoScena((long) fx, (long) fy + 1L, semeScena + o);
            double dd = casoScena((long) fx + 1L, (long) fy + 1L, semeScena + o);
            v += peso * ((a + (bb - a) * ax) * (1.0 - ay) + (c + (dd - c) * ax) * ay);
            tot += peso;
            peso *= 0.6;
            x *= 2.1;
            y *= 2.1;
        }
        return v / tot;
    }

    /** Distanza lungo il raggio del primo oggetto incontrato, e il suo grigio in fuori[0]. */
    static double scena(float[] o, float[] r, double[] fuori) {
        if (!senzaPannello && r[2] < 0f) {
            double t = (double) ((zDavanti - o[2]) / r[2]);
            double x = (double) o[0] + (double) r[0] * t;
            double y = (double) o[1] + (double) r[1] * t;
            if (t > 0.0 && Math.abs(x) <= (double) mezzoPannello && Math.abs(y) <= (double) mezzoPannello) {
                fuori[0] = 40.0 + 200.0 * rumore(x * 150.0, y * 150.0, 7);
                return t;
            }
        }
        double t = (double) ((zFondo - o[2]) / r[2]);
        double x = (double) o[0] + (double) r[0] * t;
        double y = (double) o[1] + (double) r[1] * t;
        fuori[0] = fondoUnito ? 22.0 : 30.0 + 190.0 * rumore(x * 60.0, y * 60.0, 91);
        return t;
    }

    /** Un po' come una gaussiana, senza logaritmi: la somma di quattro numeri a caso. */
    static double campana() {
        float a = u();
        float bb = u();
        float c = u();
        float dd = u();
        return ((double) a + (double) bb + (double) c + (double) dd - 2.0) * 1.7320508;
    }

    /** La fotocamera in (px,py,pz), girata attorno all'asse verticale: c e s sono coseno e seno dell'angolo. */
    static Aggancio.Foto foto(float px, float py, float pz, float c, float s, double grana) {
        Aggancio.Foto f = new Aggancio.Foto();
        f.largo = LARGO;
        f.alto = ALTO;
        f.lumi = new byte[LARGO * ALTO];
        float[] R = { c, 0f, -s, 0f, 1f, 0f, s, 0f, c };
        float[] v = f.vista;
        v[0] = R[0]; v[4] = R[1]; v[8] = R[2];
        v[1] = R[3]; v[5] = R[4]; v[9] = R[5];
        v[2] = R[6]; v[6] = R[7]; v[10] = R[8];
        v[12] = -(R[0] * px + R[1] * py + R[2] * pz);
        v[13] = -(R[3] * px + R[4] * py + R[5] * pz);
        v[14] = -(R[6] * px + R[7] * py + R[8] * pz);
        v[15] = 1f;
        float[] p = f.proiezione;
        p[0] = 2.4f; p[5] = 1.5f; p[10] = -1.001f; p[11] = -1f; p[14] = -0.1f;
        // Come su un telefono tenuto dritto: l'immagine è coricata rispetto allo schermo, che ne mostra solo una parte
        f.carta[0] = 1.2f; f.carta[1] = 1f; f.carta[2] = 1.2f; f.carta[3] = -1f; f.carta[4] = -1.2f; f.carta[5] = 1f;
        f.occhio[0] = px; f.occhio[1] = py; f.occhio[2] = pz;
        if (!f.prepara()) throw new IllegalStateException("foto non preparata");
        float[] r = new float[3];
        double[] g = new double[1];
        for (int j = 0; j < ALTO; j++) {
            for (int i = 0; i < LARGO; i++) {
                f.raggio((double) i + 0.5, (double) j + 0.5, r);
                scena(f.occhio, r, g);
                double val = g[0];
                if (grana > 0.0) val = val + campana() * grana;
                double tondo = Math.floor(val + 0.5);
                if (!(tondo > 0.0)) tondo = 0.0;
                if (tondo > 255.0) tondo = 255.0;
                f.lumi[j * LARGO + i] = (byte) (int) tondo;
            }
        }
        return f;
    }

    static String stato(Aggancio a) {
        float[] p = pieno(3, -7f);
        float[] o = pieno(3, -7f);
        a.punto(p);
        a.occhio(o);
        return b(a.avviato()) + " " + b(a.certa()) + " " + b(a.finito()) + " " + f(a.distanza()) + " " + f(a.rapporto()) + " " + ff(p) + " " + ff(o) + " | " + dentroAggancio(a);
    }

    /** Fissa il punto che sta sotto (u,v) dell'immagine di partenza, a `sbaglio` volte la distanza vera. */
    static void casoAggancio(String nome, double uu, double vv, double sbaglio, double passoLato, int passi, double grana, double tremito, boolean soloGiro) {
        semina(50);
        Aggancio.Foto base = foto(0f, 0f, 0f, 1f, 0f, grana);
        float[] r = new float[3];
        base.raggio(uu, vv, r);
        double[] g = new double[1];
        double vera = scena(base.occhio, r, g);
        float d0 = (float) (vera * sbaglio);
        float[] p = { r[0] * d0, r[1] * d0, r[2] * d0 };
        Aggancio a = new Aggancio();
        boolean parte = a.avvia(base, p);
        riga("Aggancio.avvia " + nome + " " + esa(impronta(base.lumi, LARGO * ALTO), 16) + " " + d(vera) + " " + f(d0) + " " + b(parte) + " " + stato(a));
        if (!parte) return;
        for (int k = 1; k <= passi; k++) {
            // Con un passo negativo il telefono va avanti e indietro di quel tanto, invece di allontanarsi sempre:
            // così le immagini utili possono essere tante quante ne servono per arrivare alla fine
            float lato = (float) (soloGiro ? 0.0 : passoLato < 0.0 ? ((k & 1) == 1 ? 1.0 : -1.0) * -passoLato * vera * (1.0 + 0.01 * (double) k) : (double) k * passoLato * vera);
            // La tangente dell'angolo di cui si gira, invece dell'angolo: così non servono seni e coseni
            double tangente = soloGiro ? (double) k * 0.01 : -((double) lato / vera) * 0.8;
            float c = (float) (1.0 / Math.sqrt(1.0 + tangente * tangente));
            float s = (float) (tangente / Math.sqrt(1.0 + tangente * tangente));
            float tx = (float) (campana() * tremito);
            float ty = (float) (campana() * tremito);
            float tz = (float) (campana() * tremito);
            Aggancio.Foto f = foto(lato + tx, ty + lato * 0.3f, tz, c, s, grana);
            // Il tremito è l'errore del telefono sulla propria posizione: la foto è presa dal posto vero, ma lui crede di essere altrove
            f.occhio[0] = lato; f.occhio[1] = lato * 0.3f; f.occhio[2] = 0f;
            f.vista[12] = -(c * lato); f.vista[13] = -(lato * 0.3f); f.vista[14] = -(s * lato);
            boolean pronta = f.prepara();
            boolean cambia = a.guarda(f);
            riga("Aggancio.guarda " + nome + " " + k + " " + esa(impronta(f.lumi, LARGO * ALTO), 16) + " " + b(pronta) + " " + b(cambia) + " " + stato(a));
            if (k == 3) {
                // La stessa immagine due volte: il telefono non si è mosso
                boolean ancora = a.guarda(f);
                riga("Aggancio.guarda " + nome + " " + k + "bis " + b(ancora) + " " + stato(a));
            }
        }
    }

    static void provaFoto() {
        semina(9);
        Aggancio.Foto f = new Aggancio.Foto();
        riga("Aggancio.Foto.prepara vuota " + b(f.prepara()) + " " + b(f.pronta));
        f.largo = 64;
        f.alto = 48;
        f.lumi = new byte[64 * 48];
        for (int i = 0; i < f.lumi.length; i++) f.lumi[i] = (byte) intero(256);
        float[] occhio = new float[3];
        camera(f.vista, f.proiezione, occhio);
        System.arraycopy(occhio, 0, f.occhio, 0, 3);
        riga("Aggancio.Foto.prepara senza carta " + b(f.prepara()) + " " + b(f.pronta));
        f.carta[0] = -1f; f.carta[1] = 1f; f.carta[2] = 1f; f.carta[3] = 1f; f.carta[4] = -1f; f.carta[5] = -1f;
        riga("Aggancio.Foto.prepara buona " + b(f.prepara()) + " " + b(f.pronta));
        f.largo = 31;
        riga("Aggancio.Foto.prepara stretta " + b(f.prepara()) + " " + b(f.pronta));
        f.largo = 64;
        f.alto = 31;
        riga("Aggancio.Foto.prepara bassa " + b(f.prepara()) + " " + b(f.pronta));
        f.alto = 49;
        riga("Aggancio.Foto.prepara corta " + b(f.prepara()) + " " + b(f.pronta));
        f.alto = 48;
        f.carta[4] = 1f; f.carta[5] = 1f;
        riga("Aggancio.Foto.prepara carta in fila " + b(f.prepara()) + " " + b(f.pronta));
        f.carta[4] = Float.NaN;
        riga("Aggancio.Foto.prepara carta non numero " + b(f.prepara()) + " " + b(f.pronta));

        for (int giro = 0; giro < 6; giro++) {
            camera(f.vista, f.proiezione, occhio);
            System.arraycopy(occhio, 0, f.occhio, 0, 3);
            if (giro % 2 == 0) {
                f.carta[0] = -1f; f.carta[1] = 1f; f.carta[2] = 1f; f.carta[3] = 1f; f.carta[4] = -1f; f.carta[5] = -1f;
            } else {
                f.carta[0] = 1.2f; f.carta[1] = 1f; f.carta[2] = 1.2f; f.carta[3] = -1f; f.carta[4] = -1.2f; f.carta[5] = 1f;
            }
            riga("Aggancio.Foto.prepara " + giro + " " + b(f.prepara()) + " | " + dentroFoto(f));
            float[] r = pieno(3, -7f);
            double[] uv = { -7.0, -7.0 };
            for (int i = 0; i < 60; i++) {
                double uu = (double) tra(-10f, 74f);
                double vv = (double) tra(-10f, 58f);
                boolean ok = f.raggio(uu, vv, r);
                riga("Aggancio.Foto.raggio " + giro + "." + i + " " + b(ok) + " " + ff(r));
                // Un punto lungo quel raggio deve tornare dov'era; uno dalla parte opposta sta dietro
                float lontano = tra(-2f, 6f);
                boolean dentro = f.nellImmagine((double) (occhio[0] + r[0] * lontano), (double) (occhio[1] + r[1] * lontano), (double) (occhio[2] + r[2] * lontano), uv);
                riga("Aggancio.Foto.nellImmagine " + giro + "." + i + " " + b(dentro) + " " + dd(uv));
                double x = (double) tra(-5f, 5f);
                double y = (double) tra(-5f, 5f);
                double z = (double) tra(-5f, 5f);
                dentro = f.nellImmagine(x, y, z, uv);
                riga("Aggancio.Foto.nellImmagine " + giro + "." + i + "b " + b(dentro) + " " + dd(uv));
                riga("Aggancio.Foto.luce " + giro + "." + i + " " + d(f.luce(uu, vv)) + " " + d(f.luce((double) intero(66), (double) intero(50))) + " " + d(f.luce((double) intero(66) + 0.5, (double) intero(50) + 0.5)));
            }
        }
        double[] strani = { 0.0, 0.5, 0.4999, 63.5, 63.4999, 62.5, 47.5, 47.4999, 46.5, -0.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e300, 64.0, 48.0, 1.0 };
        for (int i = 0; i < strani.length; i++) {
            for (int j = 0; j < strani.length; j++) riga("Aggancio.Foto.luce s" + i + "." + j + " " + d(f.luce(strani[i], strani[j])));
        }
        for (int i = 0; i < strani.length; i++) {
            double[] uv = { -7.0, -7.0 };
            float[] r = pieno(3, -7f);
            boolean dentro = f.nellImmagine(strani[i], 1.0, -2.0, uv);
            boolean ok = f.raggio(strani[i], 20.0, r);
            boolean ok2 = f.raggio(20.0, strani[i], r);
            riga("Aggancio.Foto.strani " + i + " " + b(dentro) + " " + dd(uv) + " " + b(ok) + " " + b(ok2) + " " + ff(r));
        }
        // La copia: prima in una foto nuova, poi in una più grande già usata, poi da una non pronta
        Aggancio.Foto copia = new Aggancio.Foto();
        copia.copia(f);
        riga("Aggancio.Foto.copia nuova " + b(copia.pronta) + " " + copia.largo + "x" + copia.alto + " " + copia.lumi.length + " " + esa(impronta(copia.lumi, copia.lumi.length), 16) + " " + ff(copia.vista) + " " + ff(copia.proiezione) + " " + ff(copia.occhio) + " " + ff(copia.carta) + " " + d(copia.luce(20.3, 17.8)));
        Aggancio.Foto grande = new Aggancio.Foto();
        grande.largo = 100;
        grande.alto = 80;
        grande.lumi = new byte[100 * 80];
        for (int i = 0; i < grande.lumi.length; i++) grande.lumi[i] = (byte) intero(256);
        grande.copia(f);
        riga("Aggancio.Foto.copia in grande " + b(grande.pronta) + " " + grande.largo + "x" + grande.alto + " " + grande.lumi.length + " " + esa(impronta(grande.lumi, grande.lumi.length), 16) + " " + d(grande.luce(20.3, 17.8)));
        f.pronta = false;
        copia.copia(f);
        riga("Aggancio.Foto.copia non pronta " + b(copia.pronta));
        f.carta[0] = 1f; f.carta[1] = 1f; f.carta[2] = 1f; f.carta[3] = 1f;
        f.pronta = true;
        copia.copia(f);
        riga("Aggancio.Foto.copia guasta " + b(copia.pronta));
        Aggancio.Foto stessa = new Aggancio.Foto();
        stessa.copia(grande);
        stessa.copia(stessa);
        riga("Aggancio.Foto.copia se stessa " + b(stessa.pronta) + " " + esa(impronta(stessa.lumi, stessa.lumi.length), 16));
    }

    /** Un numero qualunque, anche stranissimo: 64 bit a caso letti come numero con la virgola. */
    static double qualunque() {
        long a = prossimo24();
        long bb = prossimo24();
        long c = prossimo24();
        return Double.longBitsToDouble((a << 40) ^ (bb << 16) ^ c);
    }

    /** Math.hypot di Java contro la sua copia in Swift, che Aggancio usa al posto di quella della libreria di sistema. */
    static void provaIpotenusa() {
        double[] strani = { 0.0, -0.0, 1.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, Double.MIN_NORMAL, Double.longBitsToDouble(0x12688b70e62bL), 1e-300, 1e-200,
            1e200, 1e300, Double.MAX_VALUE, 3.0, 4.0, 0x1.0p500, 0x1.0p-500, 0x1.00000ffffffffp500, 0x1.00001p500, 0x1.0p60, 0x1.0p61, 0x1.fffffffffffffp59, 0x1.0p-1022, 0x1.0p600, 0x1.0p-600, Double.longBitsToDouble(7L) };
        for (int i = 0; i < strani.length; i++) {
            StringBuilder s = new StringBuilder();
            for (int j = 0; j < strani.length; j++) s.append(' ').append(d(Math.hypot(strani[i], strani[j])));
            riga("Aggancio.ipotenusa s" + i + s);
        }
        semina(10);
        for (int blocco = 0; blocco < 6; blocco++) {
            long hh = 0xcbf29ce484222325L;
            for (int i = 0; i < 200000; i++) {
                double x, y;
                if (blocco == 0) {
                    // Come nell'app: scarti di qualche punto, o di centinaia, tra due posti dell'immagine
                    x = (double) tra(-2000f, 2000f) + (double) u() * 0.001;
                    y = (double) tra(-2000f, 2000f) + (double) u() * 0.001;
                } else if (blocco == 1) {
                    x = (double) tra(-20f, 20f) * (double) u();
                    y = (double) tra(-20f, 20f) * (double) u() * (double) u();
                } else if (blocco == 2) {
                    x = qualunque();
                    y = qualunque();
                } else if (blocco == 3) {
                    // Quasi uguali
                    x = qualunque();
                    y = x * (1.0 + (double) tra(-1f, 1f) * 1e-6);
                } else if (blocco == 4) {
                    // Uno circa 2^60 volte l'altro, dove il conto cambia strada
                    x = qualunque();
                    y = x * 0x1.0p-60 * (1.0 + (double) tra(-1f, 1f));
                } else {
                    x = qualunque();
                    y = x * (double) tra(-3f, 3f);
                }
                double r = Math.hypot(x, y);
                long v = Double.isNaN(r) ? 0x7ff8000000000000L : Double.doubleToRawLongBits(r);
                hh = (hh ^ v) * 0x100000001b3L;
                if (i < 25) riga("Aggancio.ipotenusa " + blocco + "." + i + " " + d(x) + " " + d(y) + " " + d(r));
            }
            riga("Aggancio.ipotenusa blocco " + blocco + " " + esa(hh, 16));
        }
    }

    static void provaAggancio() {
        // Le chiamate che non devono fare niente
        Aggancio vuoto = new Aggancio();
        riga("Aggancio.nuovo " + stato(vuoto));
        riga("Aggancio.guarda senza foto " + b(vuoto.guarda(null)) + " " + b(vuoto.avvia(null, new float[] { 0f, 0f, -1f })) + " " + stato(vuoto));
        Aggancio.Foto nonPronta = new Aggancio.Foto();
        riga("Aggancio.avvia non pronta " + b(vuoto.avvia(nonPronta, new float[] { 0f, 0f, -1f })) + " " + b(vuoto.guarda(nonPronta)) + " " + stato(vuoto));

        semina(51);
        Aggancio.Foto base = foto(0f, 0f, 0f, 1f, 0f, 0.0);
        float[][] punti = { { 0f, 0f, -0.25f }, { 0f, 0f, 0.25f }, { 0f, 0f, 0f }, { 0f, 0f, -0.01f }, { 5f, 0f, -0.25f }, { 0.09f, 0f, -0.25f }, { 0f, 0.115f, -0.25f },
            { Float.NaN, 0f, -0.25f }, { 0f, 0f, Float.NEGATIVE_INFINITY }, { 0.01f, -0.02f, -0.3f }, { 0f, 0f, -0.019f }, { 0.07f, 0.05f, -0.5f } };
        for (int i = 0; i < punti.length; i++) {
            Aggancio a = new Aggancio();
            boolean parte = a.avvia(base, punti[i]);
            riga("Aggancio.avvia punto " + i + " " + b(parte) + " " + stato(a) + " " + b(a.guarda(base)) + " " + b(a.guarda(null)));
        }
        {
            // Si riparte sullo stesso oggetto: quello che sapeva si dimentica
            Aggancio a = new Aggancio();
            boolean uno = a.avvia(base, punti[0]);
            Aggancio.Foto spostata = foto(0.02f, 0.006f, 0f, 1f, 0f, 0.0);
            boolean due = a.guarda(spostata);
            String dopo = stato(a);
            boolean tre = a.avvia(base, punti[5]);
            riga("Aggancio.avvia di nuovo " + b(uno) + " " + b(due) + " " + dopo + " " + b(tre) + " " + stato(a));
            boolean quattro = a.avvia(base, punti[9]);
            boolean cinque = a.guarda(spostata);
            riga("Aggancio.avvia di nuovo 2 " + b(quattro) + " " + b(cinque) + " " + stato(a));
            // Una foto di un'altra misura in mezzo alle altre
            Aggancio.Foto copia = new Aggancio.Foto();
            copia.copia(spostata);
            copia.largo = 320;
            copia.alto = 480;
            boolean pronta = copia.prepara();
            boolean sei = a.guarda(copia);
            riga("Aggancio.guarda altra misura " + b(pronta) + " " + b(sei) + " " + stato(a));
        }

        double cu = 320.0, cv = 240.0;
        casoAggancio("centro+20", cu, cv, 1.2, 0.01, 12, 0.0, 0.0, false);
        casoAggancio("centro-25", cu, cv, 0.75, 0.01, 12, 0.0, 0.0, false);
        casoAggancio("centro+20 grana", cu, cv, 1.2, 0.01, 12, 4.0, 0.0005, false);
        casoAggancio("angolo sul fondo", cu - 74.0, cv - 74.0, 2.0, 0.01, 12, 0.0, 0.0, false);
        casoAggancio("angolo sul fondo grana", cu - 74.0, cv - 74.0, 2.0, 0.01, 12, 4.0, 0.0005, false);
        fondoUnito = true;
        casoAggancio("angolo fondo unito", cu - 74.0, cv - 74.0, 2.0, 0.01, 12, 4.0, 0.0005, false);
        casoAggancio("sul fondo unito", cu + 200.0, cv + 150.0, 1.0, 0.01, 12, 4.0, 0.0, false);
        fondoUnito = false;
        casoAggancio("solo rotazione", cu, cv, 1.2, 0.01, 12, 0.0, 0.0, true);
        casoAggancio("avanti e indietro fino alla fine", cu, cv, 1.1, -0.04, 42, 2.0, 0.0002, false);
        casoAggancio("vicino al bordo", 30.0, 30.0, 1.1, 0.01, 8, 0.0, 0.0, false);
        casoAggancio("troppo vicino al bordo", 8.0, 240.0, 1.1, 0.01, 3, 0.0, 0.0, false);
        casoAggancio("passi grandi", cu, cv, 0.5, 0.06, 8, 2.0, 0.0, false);
        senzaPannello = true;
        casoAggancio("solo fondo", cu + 50.0, cv - 30.0, 1.3, 0.01, 10, 2.0, 0.0003, false);
        casoAggancio("solo fondo quasi giusta", cu + 50.0, cv - 30.0, 1.003, 0.01, 10, 0.0, 0.0, false);
        senzaPannello = false;
        zDavanti = -3f; zFondo = -8f; mezzoPannello = 0.3f;
        casoAggancio("3m centro+15", cu, cv, 1.15, 0.008, 14, 4.0, 0.002, false);
        casoAggancio("3m centro-30", cu, cv, 0.7, 0.008, 14, 4.0, 0.002, false);
        casoAggancio("3m angolo sul fondo", cu - 46.0, cv - 46.0, 2.4, 0.008, 14, 4.0, 0.002, false);
        casoAggancio("3m centro giusta", cu, cv, 1.0, 0.008, 14, 4.0, 0.002, false);
        LARGO = 1280; ALTO = 960;
        casoAggancio("ricca centro+15", 640.0, 480.0, 1.15, 0.008, 10, 4.0, 0.002, false);
        casoAggancio("ricca angolo", 640.0 - 92.0, 480.0 - 92.0, 2.4, 0.008, 10, 2.0, 0.0, false);
        LARGO = 640; ALTO = 480;
        zDavanti = -0.25f; zFondo = -0.5f; mezzoPannello = 0.04f;
    }

    public static void main(String[] args) {
        String quale = args.length > 0 ? args[0] : "tutto";
        boolean tutto = quale.equals("tutto");
        if (tutto || quale.equals("Ritaglio")) provaRitaglio();
        if (tutto || quale.equals("Formato")) provaFormato();
        if (tutto || quale.equals("FiltroDistanza")) provaFiltro();
        if (tutto || quale.equals("Mira")) provaMira();
        if (tutto || quale.equals("Bordo")) provaBordo();
        if (tutto || quale.equals("Piano")) provaPiano();
        if (tutto || quale.equals("Sagoma")) {
            provaSagomaForma();
            provaSagomaCerca();
        }
        if (tutto || quale.equals("Aggancio")) {
            provaIpotenusa();
            provaFoto();
            provaAggancio();
        }
        svuota();
    }
}
