package it.rilievo.app;

import java.util.Random;

/**
 * Quanto è preciso il contorno che Tinta trova: si disegna un quadrato di lato noto, con i bordi sfumati come li dà
 * una fotocamera, e si confronta il lato trovato con quello vero. Si lancia con prova.sh.
 */
public final class ProvaLato {

    static double[] prova(int w, int h, double lato, double sfuma, int chiaro, int scuro, double ombra, double gira, long seme) {
        Random caso = new Random(seme);
        double cx = w / 2.0 + caso.nextDouble(), cy = h / 2.0 + caso.nextDouble();
        byte[] y = new byte[w * h], u = new byte[((w + 1) / 2) * ((h + 1) / 2)], v = new byte[u.length];
        java.util.Arrays.fill(u, (byte) 128);
        java.util.Arrays.fill(v, (byte) 128);
        double c = Math.cos(gira), s = Math.sin(gira);
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            double dx = i + 0.5 - cx, dy = j + 0.5 - cy;
            double rx = c * dx + s * dy, ry = -s * dx + c * dy;
            // Distanza con segno dal bordo del quadrato (positiva dentro), e bordo sfumato
            double d = lato / 2 - Math.max(Math.abs(rx), Math.abs(ry));
            double dentro = 1 / (1 + Math.exp(-d / (sfuma * 0.6)));
            double fondo = scuro;
            // Ombra sotto e a destra del quadrato
            if (ombra > 0) {
                double do_ = lato / 2 - Math.max(Math.abs(rx - ombra), Math.abs(ry - ombra));
                fondo = scuro - 35 / (1 + Math.exp(-do_ / (ombra * 0.5)));
            }
            double val = fondo + (chiaro - fondo) * dentro + caso.nextGaussian() * 2.5;
            y[j * w + i] = (byte) Math.max(0, Math.min(255, Math.round(val)));
        }
        Tinta t = new Tinta();
        if (!t.cerca(y, u, v, w, h, (float) cx, (float) cy) || t.forma != Tinta.QUADRILATERO) return null;
        double[] lati = new double[4];
        double somma = 0;
        for (int k = 0; k < 4; k++) {
            int n = (k + 1) % 4;
            lati[k] = Math.hypot(t.angoli[n * 2] - t.angoli[k * 2], t.angoli[n * 2 + 1] - t.angoli[k * 2 + 1]);
            somma += lati[k];
        }
        return new double[] { somma / 4, t.livello };
    }

    static void serie(String nome, int w, int h, double lato, double sfuma, int chiaro, int scuro, double ombra) {
        double tot = 0, peggio = 0; int n = 0, persi = 0; double liv = 0;
        for (int k = 0; k < 12; k++) {
            double[] e = prova(w, h, lato, sfuma, chiaro, scuro, ombra, (k % 4) * 0.06 - 0.09, 100 + k);
            if (e == null) { persi++; continue; }
            double err = (e[0] / lato - 1) * 100;
            tot += err; n++; liv += e[1];
            if (Math.abs(err) > Math.abs(peggio)) peggio = err;
        }
        System.out.printf("%-46s lato %4.0f px: errore medio %+.2f%%, peggiore %+.2f%%, grandezza %.1f, non trovati %d su 12%n", nome, lato, n > 0 ? tot / n : Double.NaN, peggio, n > 0 ? liv / n : 0, persi);
    }

    public static void main(String[] a) {
        for (int[] im : new int[][] { { 640, 480 }, { 1280, 960 } }) {
            System.out.println("-- Immagine " + im[0] + "x" + im[1] + " --");
            for (double lato : new double[] { 60, 120, 240, 400 }) {
                if (lato > im[1] * 0.8) continue;
                serie("chiaro su scuro, bordo netto", im[0], im[1], lato, 0.7, 200, 70, 0);
                serie("chiaro su scuro, bordo sfumato", im[0], im[1], lato, 2.0, 200, 70, 0);
                serie("scuro su chiaro, bordo sfumato", im[0], im[1], lato, 2.0, 70, 200, 0);
                serie("chiaro su grigio, con ombra", im[0], im[1], lato, 1.2, 210, 140, lato * 0.03);
            }
        }
    }
}
