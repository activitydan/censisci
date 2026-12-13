package it.rilievo.app;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** La ricerca col tempo contato: non deve rompersi né dare forme lasciate da una ricerca di prima. Uso: ProvaLimite cartellaFoto fileCasi */
public class ProvaLimite {
    public static void main(String[] a) throws Exception {
        List<String> casi = Files.readAllLines(new File(a[1]).toPath());
        Tinta libera = new Tinta();
        Tinta stretta = new Tinta();
        int uguali = 0, fermate = 0, perse = 0, strane = 0, quanti = 0;
        String ultima = "";
        ProvaVera.Foto f = null;
        for (String riga : casi) {
            String[] p = riga.trim().split("\\s+");
            if (p.length < 3) continue;
            if (!p[0].equals(ultima)) {
                File[] file = new File(a[0]).listFiles((d, n) -> n.startsWith(p[0]));
                if (file == null || file.length == 0) continue;
                f = ProvaVera.carica(file[0], 1280);
                ultima = p[0];
            }
            float sx = Float.parseFloat(p[1]) / 100f * f.w, sy = Float.parseFloat(p[2]) / 100f * f.h;
            quanti++;
            libera.limite = 0L;
            boolean si = libera.cerca(f.y, f.u, f.v, f.w, f.h, sx, sy);
            for (long ms : new long[] { 1L, 5L, 20L }) {
                stretta.limite = ms;
                boolean poco = stretta.cerca(f.y, f.u, f.v, f.w, f.h, sx, sy);
                if (poco && !si) strane++;
                else if (!poco && si) perse++;
                else if (poco && stretta.forma == libera.forma && stretta.vertici == libera.vertici) uguali++;
                else if (poco) fermate++;
                if (poco) {
                    int n = stretta.forma == Tinta.QUADRILATERO ? 4 : stretta.vertici;
                    float[] da = stretta.forma == Tinta.QUADRILATERO ? stretta.angoli : stretta.contorno;
                    for (int i = 0; i < n * 2; i++) if (!(da[i] >= -2f && da[i] <= Math.max(f.w, f.h) + 2f)) strane++;
                }
            }
        }
        System.out.println("casi " + quanti + " x 3 limiti: uguali alla ricerca libera " + uguali + ", fermate prima con un'altra forma " + fermate + ", perse " + perse + ", strane " + strane);
    }
}
