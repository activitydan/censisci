package it.rilievo.app;

import java.util.Random;

/**
 * Prova di Aggancio su una scena finta: un pannello con un disegno davanti a un fondo, visti da una fotocamera
 * che si sposta. Si fissa un punto a una distanza sbagliata e si guarda se torna su quella vera.
 * Si lancia con prova.sh, dalla cartella prove/aggancio.
 */
public final class ProvaAggancio {

    static float zDavanti = -0.25f, zFondo = -0.5f, mezzoPannello = 0.04f;
    static boolean fondoUnito, senzaPannello;
    static int LARGO = 640, ALTO = 480;

    static double rumore(double x, double y, int seme) {
        double v = 0, peso = 1, tot = 0;
        for (int o = 0; o < 4; o++) {
            double fx = Math.floor(x), fy = Math.floor(y), ax = x - fx, ay = y - fy;
            double a = caso((long) fx, (long) fy, seme + o), b = caso((long) fx + 1, (long) fy, seme + o);
            double c = caso((long) fx, (long) fy + 1, seme + o), d = caso((long) fx + 1, (long) fy + 1, seme + o);
            v += peso * ((a + (b - a) * ax) * (1 - ay) + (c + (d - c) * ax) * ay);
            tot += peso; peso *= 0.6; x *= 2.1; y *= 2.1;
        }
        return v / tot;
    }

    static double caso(long x, long y, int seme) {
        long h = x * 374761393L + y * 668265263L + seme * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0;
    }

    /** Distanza lungo il raggio del primo oggetto incontrato, e il suo grigio in fuori[0]. */
    static double scena(float[] o, float[] r, double[] fuori) {
        if (!senzaPannello && r[2] < 0) {
            double t = (zDavanti - o[2]) / r[2];
            double x = o[0] + r[0] * t, y = o[1] + r[1] * t;
            if (t > 0 && Math.abs(x) <= mezzoPannello && Math.abs(y) <= mezzoPannello) {
                fuori[0] = 40 + 200 * rumore(x * 150, y * 150, 7);
                return t;
            }
        }
        double t = (zFondo - o[2]) / r[2];
        double x = o[0] + r[0] * t, y = o[1] + r[1] * t;
        fuori[0] = fondoUnito ? 22 : 30 + 190 * rumore(x * 60, y * 60, 91);
        return t;
    }

    static Aggancio.Foto foto(float px, float py, float pz, float gira, Random caso, double grana) {
        Aggancio.Foto f = new Aggancio.Foto();
        f.largo = LARGO; f.alto = ALTO; f.lumi = new byte[LARGO * ALTO];
        // Fotocamera in (px,py,pz), girata di `gira` radianti attorno all'asse verticale
        float c = (float) Math.cos(gira), s = (float) Math.sin(gira);
        float[] R = { c, 0, -s, 0, 1, 0, s, 0, c }; // colonne: destra, alto, dietro
        float[] v = f.vista;
        v[0] = R[0]; v[4] = R[1]; v[8] = R[2];
        v[1] = R[3]; v[5] = R[4]; v[9] = R[5];
        v[2] = R[6]; v[6] = R[7]; v[10] = R[8];
        v[12] = -(R[0] * px + R[1] * py + R[2] * pz);
        v[13] = -(R[3] * px + R[4] * py + R[5] * pz);
        v[14] = -(R[6] * px + R[7] * py + R[8] * pz);
        v[15] = 1;
        float[] p = f.proiezione;
        p[0] = 2.4f; p[5] = 1.5f; p[10] = -1.001f; p[11] = -1f; p[14] = -0.1f;
        // Come su un telefono tenuto dritto: l'immagine è coricata rispetto allo schermo, che ne mostra solo una parte
        f.carta[0] = 1.2f; f.carta[1] = 1f; f.carta[2] = 1.2f; f.carta[3] = -1f; f.carta[4] = -1.2f; f.carta[5] = 1f;
        f.occhio[0] = px; f.occhio[1] = py; f.occhio[2] = pz;
        if (!f.prepara()) throw new IllegalStateException("foto non preparata");
        float[] r = new float[3];
        double[] g = new double[1];
        for (int j = 0; j < ALTO; j++) for (int i = 0; i < LARGO; i++) {
            f.raggio(i + 0.5, j + 0.5, r);
            scena(f.occhio, r, g);
            double val = g[0] + (grana > 0 ? caso.nextGaussian() * grana : 0);
            f.lumi[j * LARGO + i] = (byte) Math.max(0, Math.min(255, Math.round(val)));
        }
        return f;
    }

    /** Fissa il punto che sta sotto (u,v) dell'immagine di partenza, a `sbaglio` volte la distanza vera. */
    static void caso(String nome, double u, double v, double sbaglio, double passoLato, int passi, double grana, double tremito, boolean soloGiro) {
        Random caso = new Random(5);
        Aggancio.Foto base = foto(0, 0, 0, 0, caso, grana);
        float[] r = new float[3];
        base.raggio(u, v, r);
        double[] g = new double[1];
        double vera = scena(base.occhio, r, g);
        float d0 = (float) (vera * sbaglio);
        float[] p = { r[0] * d0, r[1] * d0, r[2] * d0 };
        Aggancio a = new Aggancio();
        if (!a.avvia(base, p)) { System.out.printf("%-34s non parte (niente a cui aggrapparsi)%n", nome); return; }
        int primaCerta = -1;
        long t0 = System.nanoTime();
        for (int k = 1; k <= passi; k++) {
            float lato = (float) (soloGiro ? 0 : k * passoLato * vera);
            float gira = (float) (soloGiro ? k * 0.01 : -Math.atan2(lato, vera) * 0.8);
            Aggancio.Foto f = foto(lato + (float) (caso.nextGaussian() * tremito), (float) (caso.nextGaussian() * tremito) + lato * 0.3f, (float) (caso.nextGaussian() * tremito), gira, caso, grana);
            // Il tremito è l'errore del telefono sulla propria posizione: la foto è presa dal posto vero, ma lui crede di essere altrove
            f.occhio[0] = lato; f.occhio[1] = lato * 0.3f; f.occhio[2] = 0;
            float c = (float) Math.cos(gira), s = (float) Math.sin(gira);
            f.vista[12] = -(c * lato); f.vista[13] = -(lato * 0.3f); f.vista[14] = -(s * lato);
            f.prepara();
            a.guarda(f);
            if (a.certa() && primaCerta < 0) primaCerta = k;
        }
        double ms = (System.nanoTime() - t0) / 1e6 / passi;
        System.out.printf("%-34s vera %.3f m, fissata a %.3f, %s%s%n", nome, vera, d0,
            a.certa() ? String.format("trovata %.3f (errore %+.1f%%), certa dopo %d spostamenti", a.distanza(), (a.distanza() / vera - 1) * 100, primaCerta) : "resta com'era (non certa)",
            String.format("  [%.1f ms a immagine, resa compresa]", ms));
    }

    public static void main(String[] args) {
        double cu = 320, cv = 240;
        System.out.println("-- Pannello a 25 cm, fondo a 50 cm, spostamenti di 1% della distanza --");
        caso("centro del pannello, +20%", cu, cv, 1.2, 0.01, 12, 0, 0, false);
        caso("centro del pannello, -25%", cu, cv, 0.75, 0.01, 12, 0, 0, false);
        caso("centro, +20%, grana e tremito", cu, cv, 1.2, 0.01, 12, 4, 0.0005, false);
        // Angolo del pannello: 4 cm a 25 cm con fuoco 480 sono 77 punti dal centro
        caso("angolo, fissato sul fondo", cu - 74, cv - 74, 2.0, 0.01, 12, 0, 0, false);
        caso("angolo, fissato sul fondo, grana", cu - 74, cv - 74, 2.0, 0.01, 12, 4, 0.0005, false);
        fondoUnito = true;
        caso("angolo, fondo scuro unito", cu - 74, cv - 74, 2.0, 0.01, 12, 4, 0.0005, false);
        caso("sul fondo unito", cu + 200, cv + 150, 1.0, 0.01, 12, 4, 0, false);
        fondoUnito = false;
        caso("solo rotazione, +20%", cu, cv, 1.2, 0.01, 12, 0, 0, true);
        System.out.println("-- Cartello a 3 m, fondo a 8 m --");
        zDavanti = -3f; zFondo = -8f; mezzoPannello = 0.3f;
        caso("centro, +15%", cu, cv, 1.15, 0.008, 14, 4, 0.002, false);
        caso("centro, -30%", cu, cv, 0.7, 0.008, 14, 4, 0.002, false);
        caso("angolo, fissato sul fondo", cu - 46, cv - 46, 2.4, 0.008, 14, 4, 0.002, false);
        caso("centro, giusta", cu, cv, 1.0, 0.008, 14, 4, 0.002, false);
        System.out.println("-- Immagine ricca 1280x960 --");
        LARGO = 1280; ALTO = 960;
        caso("centro, +15%", 640, 480, 1.15, 0.008, 10, 4, 0.002, false);
    }
}
