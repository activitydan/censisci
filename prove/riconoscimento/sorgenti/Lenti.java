package it.rilievo.app;

import java.io.File;

/** Dice quanto dura la ricerca in ogni punto di una griglia. Uso: Lenti cartellaFoto numero larghezzaFinta */
public class Lenti {
    public static void main(String[] a) throws Exception {
        ProvaVera.Foto f = ProvaVera.carica(new File(a[0], a[1] + ".jpg"), Integer.parseInt(a[2]));
        Tinta t = new Tinta();
        int nx = 14, ny = Math.max(6, Math.round(14f * f.h / f.w));
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
            float sx = f.w * (0.05f + 0.9f * (i + 0.5f) / nx), sy = f.h * (0.05f + 0.9f * (j + 0.5f) / ny);
            System.out.print(a[1] + " " + (100f * sx / f.w) + " " + (100f * sy / f.h) + " ... ");
            System.out.flush();
            long t0 = System.nanoTime();
            boolean ok = t.cerca(f.y, f.u, f.v, f.w, f.h, sx, sy);
            long ms = (System.nanoTime() - t0) / 1000000;
            System.out.println((ok ? "si" : "no") + " " + ms + " ms" + (ms > 600 ? " LENTO" : ""));
        }
    }
}
